package com.erumi.nativeapp.engine.sources

import com.erumi.nativeapp.core.common.Constants
import com.erumi.nativeapp.core.network.ApiClient
import com.erumi.nativeapp.core.utils.FuzzyMatcher
import com.erumi.nativeapp.core.utils.JsonUtils
import com.erumi.nativeapp.core.utils.asDoubleOrNull
import com.erumi.nativeapp.core.utils.asIntOrNull
import com.erumi.nativeapp.core.utils.asStringOrNull
import com.erumi.nativeapp.domain.model.Anime
import com.erumi.nativeapp.domain.model.AnimeRelation
import com.erumi.nativeapp.domain.model.Episode
import com.erumi.nativeapp.domain.model.StreamSource
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class AniListSource(private val client: OkHttpClient = ApiClient.okHttpClient) : AnimeSource {

    override val name: String = "AniList"
    private val gson get() = JsonUtils.gson

    override suspend fun search(query: String): List<Anime> = withContext(Dispatchers.IO) {
        val clean = FuzzyMatcher.cleanForSearch(query)
        android.util.Log.d("ErumiAniList", "search: query='$query' -> clean='$clean'")
        if (clean.isBlank()) return@withContext emptyList()
        val results = fetchCatalog(searchQuery = clean, limit = 40)
        android.util.Log.d("ErumiAniList", "search returned ${results.size} results")
        results
    }

    override suspend fun getLatest(limit: Int): List<Anime> = withContext(Dispatchers.IO) {
        val res = fetchCatalog(sortBy = "UPDATED_AT_DESC", limit = limit)
        if (res.isNotEmpty()) res else fetchCatalog(sortBy = "TRENDING_DESC", limit = limit)
    }

    override suspend fun getPopular(limit: Int): List<Anime> = withContext(Dispatchers.IO) {
        fetchCatalog(sortBy = "POPULARITY_DESC", limit = limit)
    }

    override suspend fun browse(genre: String?, page: Int, limit: Int): List<Anime> = withContext(Dispatchers.IO) {
        val g = if (!genre.isNullOrBlank() && !genre.equals("All", ignoreCase = true)) genre else null
        fetchCatalog(genre = g, page = page, limit = limit, sortBy = "TRENDING_DESC")
    }

    override suspend fun getEpisodes(animeTitle: String, showId: String?): List<Episode> {
        return emptyList()
    }

    override suspend fun resolveStream(animeTitle: String, episodeNumber: Int, audio: String): StreamSource? {
        return null
    }

    fun fetchCatalog(
        sortBy: String = "TRENDING_DESC",
        limit: Int = 18,
        page: Int = 1,
        searchQuery: String? = null,
        genre: String? = null,
        year: Int? = null,
        format: String? = null,
        status: String? = null
    ): List<Anime> {
        val query = """
            query (${'$'}page: Int, ${'$'}perPage: Int, ${'$'}sort: [MediaSort], ${'$'}search: String, ${'$'}genre: String, ${'$'}seasonYear: Int, ${'$'}format: MediaFormat, ${'$'}status: MediaStatus) {
              Page (page: ${'$'}page, perPage: ${'$'}perPage) {
                media (sort: ${'$'}sort, type: ANIME, isAdult: false, search: ${'$'}search, genre: ${'$'}genre, seasonYear: ${'$'}seasonYear, format: ${'$'}format, status: ${'$'}status) {
                  id
                  title { romaji english userPreferred native }
                  synonyms
                  status
                  format
                  episodes
                  nextAiringEpisode { episode }
                  seasonYear
                  coverImage { extraLarge large medium }
                  bannerImage
                  averageScore
                  description(asHtml: false)
                  genres
                }
              }
            }
        """.trimIndent()

        val variables = JsonObject().apply {
            addProperty("page", page)
            addProperty("perPage", limit)
            val sortArr = com.google.gson.JsonArray()
            sortArr.add(if (!searchQuery.isNullOrBlank()) "SEARCH_MATCH" else sortBy)
            add("sort", sortArr)
            if (!searchQuery.isNullOrBlank()) addProperty("search", searchQuery)
            if (!genre.isNullOrBlank()) addProperty("genre", genre)
            if (year != null) addProperty("seasonYear", year)
            if (!format.isNullOrBlank()) addProperty("format", format)
            if (!status.isNullOrBlank()) addProperty("status", status)
        }

        val reqBody = JsonObject().apply {
            addProperty("query", query)
            add("variables", variables)
        }

        val request = Request.Builder()
            .url(Constants.ANILIST_GQL_URL)
            .header("Content-Type", "application/json")
            .post(reqBody.toString().toRequestBody("application/json".toMediaType()))
            .build()

        return try {
            val text = client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) null else response.body?.string()
            } ?: return emptyList()

            val root = runCatching { gson.fromJson(text, JsonObject::class.java) }.getOrNull() ?: return emptyList()
            val mediaList = root.get("data")?.takeIf { it.isJsonObject }?.asJsonObject
                ?.get("Page")?.takeIf { it.isJsonObject }?.asJsonObject
                ?.get("media")?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()

            val list = mutableListOf<Anime>()
            for (elem in mediaList) {
                if (elem.isJsonObject) {
                    parseMediaToAnime(elem.asJsonObject)?.let { list.add(it) }
                }
            }
            list
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.e("ErumiAniList", "fetchCatalog error: ${e.message}", e)
            emptyList()
        }
    }

    suspend fun fetchDetailedMetadata(title: String, year: Int? = null): Anime? = withContext(Dispatchers.IO) {
        val searchQueries = buildList {
            val cleaned = FuzzyMatcher.cleanForSearch(title)
            if (cleaned.isNotBlank()) add(cleaned)
            if (!title.equals(cleaned, ignoreCase = true)) add(title)
            FuzzyMatcher.searchCorePrefix(title)?.let { prefix ->
                val cleanedPrefix = FuzzyMatcher.cleanForSearch(prefix)
                if (cleanedPrefix.isNotBlank() && cleanedPrefix !in this) add(cleanedPrefix)
            }
        }.distinct()

        for (searchTerm in searchQueries) {
            val hit = executeDetailedMetadataSearch(title = title, searchTerm = searchTerm, year = year)
            if (hit != null) return@withContext hit
        }
        null
    }

    private fun executeDetailedMetadataSearch(title: String, searchTerm: String, year: Int?): Anime? {
        val query = """
            query (${'$'}search: String) {
              Page(page: 1, perPage: 15) {
                media (search: ${'$'}search, type: ANIME, sort: SEARCH_MATCH) {
                  id
                  title { romaji english userPreferred native }
                  synonyms
                  status
                  format
                  episodes
                  nextAiringEpisode { episode }
                  seasonYear
                  coverImage { extraLarge large medium }
                  bannerImage
                  averageScore
                  description(asHtml: false)
                  genres
                  relations {
                    edges {
                      relationType
                      node {
                        id
                        title { romaji english }
                        episodes
                        format
                        seasonYear
                        status
                      }
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val variables = JsonObject().apply {
            addProperty("search", searchTerm)
        }

        val reqBody = JsonObject().apply {
            addProperty("query", query)
            add("variables", variables)
        }

        val request = Request.Builder()
            .url(Constants.ANILIST_GQL_URL)
            .header("Content-Type", "application/json")
            .post(reqBody.toString().toRequestBody("application/json".toMediaType()))
            .build()

        return try {
            val text = client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) null else response.body?.string()
            } ?: return null

            val root = runCatching { gson.fromJson(text, JsonObject::class.java) }.getOrNull() ?: return null
            val mediaList = root.get("data")?.takeIf { it.isJsonObject }?.asJsonObject
                ?.get("Page")?.takeIf { it.isJsonObject }?.asJsonObject
                ?.get("media")?.takeIf { it.isJsonArray }?.asJsonArray ?: return null

            if (mediaList.isEmpty) return null

            val targetInfo = FuzzyMatcher.parseSeasonAndPart(title)
            var bestM: JsonObject? = null
            var bestScore = Int.MIN_VALUE

            for (elem in mediaList) {
                if (!elem.isJsonObject) continue
                val m = elem.asJsonObject
                val tObj = m.get("title")?.takeIf { it.isJsonObject }?.asJsonObject
                val tEng = tObj?.get("english").asStringOrNull().orEmpty()
                val tRom = tObj?.get("romaji").asStringOrNull().orEmpty()
                val tPref = tObj?.get("userPreferred").asStringOrNull().orEmpty()
                val synonyms = parseSynonyms(m)
                val nameCandidates = (listOf(tEng, tRom, tPref) + synonyms).filter { it.isNotBlank() }
                // Reject AniList hits that only share weak fantasy words with the full query.
                if (nameCandidates.none { FuzzyMatcher.isValidTitleMatch(title, it) }) continue

                var score = 0
                val bestNameSim = nameCandidates.maxOf { name ->
                    FuzzyMatcher.titleSimilarity(title, name) * 100.0 +
                        FuzzyMatcher.wordOverlapRatio(title, name) * 80.0
                }
                score += bestNameSim.toInt()

                val cInfoEng = FuzzyMatcher.parseSeasonAndPart(tEng)
                val cInfoRom = FuzzyMatcher.parseSeasonAndPart(tRom)
                val cSeason = cInfoEng.season ?: cInfoRom.season ?: 1
                val cPart = cInfoEng.part ?: cInfoRom.part

                val tSeason = targetInfo.season ?: 1
                if (tSeason == cSeason) score += 50
                else if (tSeason > 1 && cSeason == 1) score -= 40
                else if (tSeason == 1 && cSeason > 1) score -= 40
                else score -= 60

                if (targetInfo.part != null && cPart != null) {
                    if (targetInfo.part == cPart) score += 40 else score -= 60
                }

                val mYear = m.get("seasonYear").asIntOrNull()
                if (year != null && mYear != null) {
                    if (year == mYear) score += 30
                    else if (kotlin.math.abs(year - mYear) <= 1) score += 15
                }

                if (score > bestScore) {
                    bestScore = score
                    bestM = m
                }
            }

            // Prefer no metadata over swapping the user onto a different series.
            if (bestM == null) return null
            parseMediaToAnime(bestM, includeRelations = true, fallbackTitle = title)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.e("ErumiAniList", "fetchDetailedMetadata error for '$title': ${e.message}", e)
            null
        }
    }

    suspend fun fetchById(anilistId: Int): Anime? = withContext(Dispatchers.IO) {
        val query = """
            query (${'$'}id: Int) {
              Media(id: ${'$'}id, type: ANIME) {
                id
                title { romaji english userPreferred native }
                synonyms
                status
                format
                episodes
                nextAiringEpisode { episode }
                seasonYear
                coverImage { extraLarge large medium }
                bannerImage
                averageScore
                description(asHtml: false)
                genres
              }
            }
        """.trimIndent()

        val variables = JsonObject().apply {
            addProperty("id", anilistId)
        }

        val reqBody = JsonObject().apply {
            addProperty("query", query)
            add("variables", variables)
        }

        val request = Request.Builder()
            .url(Constants.ANILIST_GQL_URL)
            .header("Content-Type", "application/json")
            .post(reqBody.toString().toRequestBody("application/json".toMediaType()))
            .build()

        try {
            val text = client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) null else response.body?.string()
            } ?: return@withContext null

            val root = runCatching { gson.fromJson(text, JsonObject::class.java) }.getOrNull() ?: return@withContext null
            val media = root.get("data")?.takeIf { it.isJsonObject }?.asJsonObject
                ?.get("Media")?.takeIf { it.isJsonObject }?.asJsonObject ?: return@withContext null

            parseMediaToAnime(media)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.e("ErumiAniList", "Error fetching by ID $anilistId: ${e.message}")
            null
        }
    }

    private fun parseMediaToAnime(
        media: JsonObject,
        includeRelations: Boolean = false,
        fallbackTitle: String = "Unknown"
    ): Anime? {
        val tObj = media.get("title")?.takeIf { it.isJsonObject }?.asJsonObject
        val english = tObj?.get("english").asStringOrNull()
        val romaji = tObj?.get("romaji").asStringOrNull()
        val native = tObj?.get("native").asStringOrNull()
        val userPref = tObj?.get("userPreferred").asStringOrNull()
        val title = english ?: userPref ?: romaji ?: fallbackTitle

        val cover = media.get("coverImage")?.takeIf { it.isJsonObject }?.asJsonObject
        val poster = cover?.get("extraLarge").asStringOrNull()
            ?: cover?.get("large").asStringOrNull()
            ?: if (!includeRelations) cover?.get("medium").asStringOrNull() else null

        val banner = media.get("bannerImage").asStringOrNull()
        val score = media.get("averageScore").asDoubleOrNull()?.div(10.0)
        val statusRaw = media.get("status").asStringOrNull()
        val eps = resolveEpisodeCount(media, statusRaw)
        val itemYear = media.get("seasonYear").asIntOrNull()
        val desc = media.get("description").asStringOrNull()
        val synonyms = parseSynonyms(media)

        val genres = mutableListOf<String>()
        media.getAsJsonArray("genres")?.forEach { g ->
            g.asStringOrNull()?.let { genres.add(it) }
        }

        val relations = if (!includeRelations) emptyList() else buildList {
            media.get("relations")?.takeIf { it.isJsonObject }?.asJsonObject
                ?.getAsJsonArray("edges")?.forEach { edgeElem ->
                    if (!edgeElem.isJsonObject) return@forEach
                    val edge = edgeElem.asJsonObject
                    val relType = edge.get("relationType").asStringOrNull() ?: "RELATION"
                    val node = edge.get("node")?.takeIf { it.isJsonObject }?.asJsonObject
                    if (node != null && relType in listOf("SEQUEL", "PREQUEL", "SIDE_STORY")) {
                        val nId = node.get("id").asIntOrNull() ?: return@forEach
                        val nTitleObj = node.get("title")?.takeIf { it.isJsonObject }?.asJsonObject
                        val nTitle = nTitleObj?.get("english").asStringOrNull()
                            ?: nTitleObj?.get("romaji").asStringOrNull() ?: "Unknown"
                        add(
                            AnimeRelation(
                                relationType = relType,
                                id = nId,
                                title = nTitle,
                                format = node.get("format").asStringOrNull(),
                                year = node.get("seasonYear").asIntOrNull(),
                                status = node.get("status").asStringOrNull()
                            )
                        )
                    }
                }
        }

        val mediaId = media.get("id").asIntOrNull() ?: return null
        return Anime(
            id = "anilist-$mediaId",
            title = title,
            englishName = english,
            romajiName = romaji,
            nativeName = native,
            synonyms = synonyms,
            poster = poster,
            banner = banner,
            description = desc,
            genres = genres,
            releaseYear = itemYear,
            episodes = eps,
            score = score,
            status = if (includeRelations) statusRaw else statusRaw?.replace("_", " "),
            format = media.get("format").asStringOrNull() ?: if (includeRelations) null else "TV",
            relations = relations
        )
    }

    /**
     * Prefer real aired count for currently airing shows:
     * nextAiringEpisode.episode - 1. Never invent "12" when AniList episodes is null.
     */
    private fun resolveEpisodeCount(media: JsonObject, statusRaw: String?): Int {
        val catalogEps = media.get("episodes")?.asIntOrNull()
        val nextEp = media.get("nextAiringEpisode")
            ?.takeIf { it.isJsonObject }
            ?.asJsonObject
            ?.get("episode")
            ?.asIntOrNull()
        val status = statusRaw?.uppercase(java.util.Locale.US).orEmpty()
        val isAiring = status in setOf("RELEASING", "NOT_YET_RELEASED", "UPCOMING")
        if (nextEp != null && nextEp >= 1) {
            return (nextEp - 1).coerceAtLeast(0)
        }
        return when {
            catalogEps != null && catalogEps > 0 -> catalogEps
            isAiring -> 0
            else -> catalogEps ?: 0
        }
    }

    private fun parseSynonyms(media: JsonObject): List<String> {
        val arr = media.get("synonyms")?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
        return arr.mapNotNull { el ->
            el.asStringOrNull()?.trim()?.takeIf { it.isNotEmpty() }
        }
    }
}
