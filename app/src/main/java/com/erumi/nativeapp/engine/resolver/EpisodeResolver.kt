package com.erumi.nativeapp.engine.resolver

import android.os.SystemClock
import com.erumi.nativeapp.core.utils.FuzzyMatcher
import com.erumi.nativeapp.domain.model.Anime
import com.erumi.nativeapp.domain.model.Episode
import com.erumi.nativeapp.domain.model.StreamSource
import com.erumi.nativeapp.engine.sources.AllAnimeSource
import com.erumi.nativeapp.engine.sources.AniDBSource
import com.erumi.nativeapp.engine.sources.AniListSource
import com.erumi.nativeapp.engine.sources.AniNekoSource
import com.erumi.nativeapp.engine.sources.HiAnimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

class EpisodeResolver(
    private val hiAnimeSource: HiAnimeSource = HiAnimeSource(),
    private val aniDBSource: AniDBSource = AniDBSource(),
    private val aniNekoSource: AniNekoSource = AniNekoSource(),
    private val aniListSource: AniListSource = AniListSource(),
    private val allAnimeSource: AllAnimeSource = AllAnimeSource()
) {

    companion object {
        val TITLE_ANILIST_OVERRIDES = mapOf(
            "magic repo man" to 202250
        )
        private const val EPISODES_TTL_MS = 30 * 60 * 1000L
        private const val STREAM_TTL_MS = 15 * 60 * 1000L
        private const val MAX_CACHE_ENTRIES = 100
    }

    private data class TimedEntry<T>(val value: T, val createdAt: Long)

    private fun <T> createLruMap(): MutableMap<String, TimedEntry<T>> =
        java.util.Collections.synchronizedMap(
            object : java.util.LinkedHashMap<String, TimedEntry<T>>(32, 0.75f, true) {
                override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, TimedEntry<T>>) =
                    size > MAX_CACHE_ENTRIES
            }
        )

    private val episodesMemoryCache = createLruMap<List<Episode>>()
    private val streamMemoryCache = createLruMap<StreamSource>()
    private val aliasesMemoryCache = createLruMap<List<String>>()
    private val anilistEpisodeCountCache = createLruMap<Int>()

    private fun nowMs(): Long = SystemClock.elapsedRealtime()

    fun invalidateStream(animeTitle: String, episodeNumber: Int, audio: String) {
        val key = "${animeTitle.trim()}-$episodeNumber-${audio.trim()}".lowercase(Locale.US)
        streamMemoryCache.remove(key)
    }

    fun clearAllCaches() {
        synchronized(episodesMemoryCache) { episodesMemoryCache.clear() }
        synchronized(streamMemoryCache) { streamMemoryCache.clear() }
        synchronized(aliasesMemoryCache) { aliasesMemoryCache.clear() }
        synchronized(anilistEpisodeCountCache) { anilistEpisodeCountCache.clear() }
    }

    private fun <T> getValidCached(cache: MutableMap<String, TimedEntry<T>>, key: String, ttlMs: Long): T? {
        synchronized(cache) {
            val entry = cache[key] ?: return null
            if (nowMs() - entry.createdAt > ttlMs) {
                cache.remove(key)
                return null
            }
            return entry.value
        }
    }

    suspend fun getEpisodes(
        animeTitle: String,
        totalCatalogEpisodes: Int? = null,
        knownAliases: List<String> = emptyList()
    ): List<Episode> = withContext(Dispatchers.IO) {
        val cleanTitle = animeTitle.trim()
        val cacheKey = cleanTitle.lowercase(Locale.US)
        getValidCached(episodesMemoryCache, cacheKey, EPISODES_TTL_MS)?.let { return@withContext it }

        android.util.Log.d("ErumiResolver", "getEpisodes for: $cleanTitle")

        // 1. Primary HiAnime lookup (includes safe core-prefix search validated against full cleanTitle)
        val directEps = hiAnimeSource.getEpisodes(cleanTitle)
        if (directEps.isNotEmpty()) {
            episodesMemoryCache[cacheKey] = TimedEntry(directEps, nowMs())
            return@withContext directEps
        }

        // 2. Caller-provided validated aliases (e.g. romaji/synonyms from AniList metadata)
        val sanitizedKnownAliases = expandAliasesWithBracketCleanup(knownAliases)
            .filter { !it.equals(cleanTitle, ignoreCase = true) && !FuzzyMatcher.hasIncompatibleSeasonOrPart(cleanTitle, it) }
        val knownAliasKeys = sanitizedKnownAliases.map { it.lowercase(Locale.US) }.toSet()
        if (sanitizedKnownAliases.isNotEmpty()) {
            for (alt in sanitizedKnownAliases) {
                val eps = hiAnimeSource.getEpisodes(alt)
                if (eps.isNotEmpty()) {
                    episodesMemoryCache[cacheKey] = TimedEntry(eps, nowMs())
                    return@withContext eps
                }
            }
        }

        // 3. Strict validated AniList resolution (no unvalidated fallback to unrelated series)
        val altKeys = resolveValidatedAliases(cleanTitle)
        for (alt in altKeys) {
            if (alt.lowercase(Locale.US) in knownAliasKeys) continue
            if (alt.equals(cleanTitle, ignoreCase = true)) continue
            if (FuzzyMatcher.hasIncompatibleSeasonOrPart(cleanTitle, alt)) continue
            android.util.Log.d("ErumiResolver", "  Trying alt: $alt")
            val eps = hiAnimeSource.getEpisodes(alt)
            android.util.Log.d("ErumiResolver", "    -> ${eps.size} episodes found")
            if (eps.isNotEmpty()) {
                episodesMemoryCache[cacheKey] = TimedEntry(eps, nowMs())
                return@withContext eps
            }
        }

        // Last resort: return fabricated episodes ONLY for display — do NOT cache them for 30 min,
        // so subsequent opens retry HiAnime cleanly once transient errors clear.
        val resolvedCatalogCount = getValidCached(anilistEpisodeCountCache, cacheKey, EPISODES_TTL_MS)
        val count = when {
            totalCatalogEpisodes != null && totalCatalogEpisodes > 0 -> totalCatalogEpisodes
            resolvedCatalogCount != null && resolvedCatalogCount > 0 -> resolvedCatalogCount
            else -> 0
        }
        if (count > 0) {
            return@withContext (1..count).map { epNum ->
                Episode(episodeNumber = epNum, title = "Episode $epNum")
            }
        }

        emptyList()
    }

    suspend fun resolveStream(
        animeTitle: String,
        episodeNumber: Int,
        audio: String = "sub"
    ): StreamSource? = withContext(Dispatchers.IO) {
        if (episodeNumber <= 0) return@withContext null
        val cleanTitle = animeTitle.trim()
        val titleKey = cleanTitle.lowercase(Locale.US)
        val audioKey = audio.trim().lowercase(Locale.US)
        val cacheKey = "$titleKey-$episodeNumber-$audioKey"
        getValidCached(streamMemoryCache, cacheKey, STREAM_TTL_MS)?.let { return@withContext it }

        android.util.Log.d("ErumiResolver", "Resolving stream for: $cleanTitle (ep $episodeNumber)")

        // 0. Fast path: reuse already-resolved HiAnime episode ID if present in episode cache
        val cachedEps = getValidCached(episodesMemoryCache, titleKey, EPISODES_TTL_MS)
        val cachedEp = cachedEps?.firstOrNull { it.episodeNumber == episodeNumber }
            ?: if (cachedEps?.size == 1 && episodeNumber == 1) cachedEps.first() else null
        var failedCachedEpId: String? = null
        if (cachedEp != null && cachedEp.epId.isNotBlank()) {
            val fastStream = hiAnimeSource.resolveStreamByEpisodeId(
                epId = cachedEp.epId,
                episodeTitle = cachedEp.title,
                audio = audioKey,
                logContext = "$cleanTitle ep $episodeNumber"
            )
            if (fastStream != null) {
                streamMemoryCache[cacheKey] = TimedEntry(fastStream, nowMs())
                return@withContext fastStream
            }
            failedCachedEpId = cachedEp.epId
        }

        // 1. Primary: HiAnime with selected title (skip if fast-path already tried the same epId)
        if (failedCachedEpId == null) {
            val hiStream = hiAnimeSource.resolveStream(cleanTitle, episodeNumber, audioKey)
            if (hiStream != null) {
                android.util.Log.d("ErumiResolver", "\u2713 Primary HiAnime match found for: $cleanTitle")
                streamMemoryCache[cacheKey] = TimedEntry(hiStream, nowMs())
                return@withContext hiStream
            }
        }
        android.util.Log.d("ErumiResolver", "✗ Primary HiAnime failed for: $cleanTitle")

        // 1b. Trusted AniList aliases (strictly validated; cached from getEpisodes when available)
        val altKeys = resolveValidatedAliases(cleanTitle)
        for (cand in altKeys) {
            if (cand.equals(cleanTitle, ignoreCase = true)) continue
            if (FuzzyMatcher.hasIncompatibleSeasonOrPart(cleanTitle, cand)) continue
            val altStream = hiAnimeSource.resolveStream(cand, episodeNumber, audioKey)
            if (altStream != null) {
                android.util.Log.d("ErumiResolver", "\u2713 Alt key success: $cand")
                streamMemoryCache[cacheKey] = TimedEntry(altStream, nowMs())
                return@withContext altStream
            }
        }

        // 2. AniDB Fallback (direct + season-compatible validated alts)
        resolveWithFallbackSource(cleanTitle, altKeys) { target ->
            aniDBSource.resolveStream(target, episodeNumber, audioKey)
        }?.let { stream ->
            streamMemoryCache[cacheKey] = TimedEntry(stream, nowMs())
            return@withContext stream
        }

        // 3. AniNeko Fallback (direct + season-compatible validated alts)
        resolveWithFallbackSource(cleanTitle, altKeys) { target ->
            aniNekoSource.resolveStream(target, episodeNumber, audioKey)
        }?.let { stream ->
            streamMemoryCache[cacheKey] = TimedEntry(stream, nowMs())
            return@withContext stream
        }

        null
    }

    private suspend inline fun resolveWithFallbackSource(
        cleanTitle: String,
        altKeys: List<String>,
        crossinline block: suspend (String) -> StreamSource?
    ): StreamSource? {
        block(cleanTitle)?.let { return it }
        for (cand in altKeys) {
            if (cand.equals(cleanTitle, ignoreCase = true)) continue
            if (FuzzyMatcher.hasIncompatibleSeasonOrPart(cleanTitle, cand)) continue
            block(cand)?.let { return it }
        }
        return null
    }

    private suspend fun resolveValidatedAliases(cleanTitle: String): List<String> {
        val cacheKey = cleanTitle.lowercase(Locale.US)
        getValidCached(aliasesMemoryCache, cacheKey, EPISODES_TTL_MS)?.let { return it }

        var match = pickValidAniListMatch(cleanTitle, aniListSource.search(cleanTitle))
        if (match == null) {
            val prefix = FuzzyMatcher.searchCorePrefix(cleanTitle)
            if (!prefix.isNullOrBlank() && !prefix.equals(cleanTitle, ignoreCase = true)) {
                match = pickValidAniListMatch(cleanTitle, aniListSource.search(prefix))
            }
        }
        if (match == null) {
            val overrideId = TITLE_ANILIST_OVERRIDES.entries
                .firstOrNull { cleanTitle.contains(it.key, ignoreCase = true) }
                ?.value
            if (overrideId != null) {
                match = aniListSource.fetchById(overrideId)
            }
        }

        if (match == null) {
            // Do not cache emptyList() for 30 min so transient AniList outages can retry.
            return emptyList()
        }

        if (match.episodes > 0) {
            anilistEpisodeCountCache[cacheKey] = TimedEntry(match.episodes, nowMs())
        }
        val aliases = buildCandidateAliases(match)
        aliasesMemoryCache[cacheKey] = TimedEntry(aliases, nowMs())
        return aliases
    }

    private fun expandAliasesWithBracketCleanup(rawAliases: List<String>): List<String> =
        buildList {
            for (alias in rawAliases) {
                val trimmed = alias.trim()
                if (trimmed.isEmpty()) continue
                add(trimmed)
                val cleaned = trimmed.replace("[", " ").replace("]", " ")
                    .replace("【", " ").replace("】", " ")
                    .replace(Regex("""\s+"""), " ").trim()
                if (cleaned.isNotEmpty() && cleaned != trimmed) {
                    add(cleaned)
                }
            }
        }.distinctBy { it.lowercase() }

    /**
     * HiAnime search keys taken from a strictly validated AniList media object.
     */
    private fun buildCandidateAliases(match: Anime): List<String> {
        val raw = buildList {
            match.englishName?.let { add(it) }
            match.romajiName?.let { add(it) }
            add(match.title)
            match.nativeName?.let { add(it) }
            addAll(match.synonyms)
        }
        return expandAliasesWithBracketCleanup(raw)
    }

    /**
     * Picks the first AniList hit that strictly validates against [query].
     * Never falls back to unvalidated hits — better to fail cleanly than stream a wrong anime.
     */
    private fun pickValidAniListMatch(query: String, items: List<Anime>): Anime? {
        return items.mapNotNull { item ->
            val names = listOfNotNull(item.englishName, item.romajiName, item.title, item.nativeName) + item.synonyms
            if (names.none { FuzzyMatcher.isValidTitleMatch(query, it) }) return@mapNotNull null
            val bestSim = names.maxOfOrNull { FuzzyMatcher.titleSimilarity(query, it) } ?: 0.0
            item to bestSim
        }.maxByOrNull { it.second }?.first
    }
}
