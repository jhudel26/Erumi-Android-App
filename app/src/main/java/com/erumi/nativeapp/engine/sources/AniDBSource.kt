package com.erumi.nativeapp.engine.sources

import com.erumi.nativeapp.core.common.Constants
import com.erumi.nativeapp.core.network.ApiClient
import com.erumi.nativeapp.core.utils.FuzzyMatcher
import com.erumi.nativeapp.core.utils.JsonUtils
import com.erumi.nativeapp.core.utils.asStringOrNull
import com.erumi.nativeapp.domain.model.Anime
import com.erumi.nativeapp.domain.model.Episode
import com.erumi.nativeapp.domain.model.StreamSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.regex.Pattern

class AniDBSource(private val client: OkHttpClient = ApiClient.okHttpClient) : AnimeSource {

    override val name: String = "AniDB"
    private val gson get() = JsonUtils.gson

    companion object {
        private val ANIME_SLUG_PATTERN = Pattern.compile("""anime/([a-z0-9-]+)-(\d+)""", Pattern.CASE_INSENSITIVE)
        private val M3U8_PATTERN = Pattern.compile("""file:\s*['"]([^'"]+)['"]""")
    }

    override suspend fun search(query: String): List<Anime> = emptyList()
    override suspend fun getLatest(limit: Int): List<Anime> = emptyList()
    override suspend fun getPopular(limit: Int): List<Anime> = emptyList()
    override suspend fun browse(genre: String?, page: Int, limit: Int): List<Anime> = emptyList()
    override suspend fun getEpisodes(animeTitle: String, showId: String?): List<Episode> = emptyList()

    override suspend fun resolveStream(
        animeTitle: String,
        episodeNumber: Int,
        audio: String
    ): StreamSource? = withContext(Dispatchers.IO) {
        try {
            val q = URLEncoder.encode(animeTitle.trim(), "UTF-8")
            val searchUrl = "${Constants.ANIDB_BASE_URL}/search/suggestions?q=$q"
            val req = Request.Builder()
                .url(searchUrl)
                .header("Referer", "${Constants.ANIDB_BASE_URL}/")
                .build()

            val page = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()
            } ?: return@withContext null
            val matcher = ANIME_SLUG_PATTERN.matcher(page)

            data class MatchItem(val slug: String, val id: String)
            val matches = mutableListOf<MatchItem>()
            while (matcher.find()) {
                val slug = matcher.group(1) ?: continue
                val id = matcher.group(2) ?: continue
                matches.add(MatchItem(slug, id))
            }
            if (matches.isEmpty()) return@withContext null

            var bestId: String? = null
            var bestScore = Double.NEGATIVE_INFINITY

            for (m in matches) {
                val tCand = m.slug.replace("-", " ")
                // Skip slug hits that aren't a real title match for the query.
                if (!FuzzyMatcher.isValidTitleMatch(animeTitle, tCand, m.slug)) continue

                val score = FuzzyMatcher.scoreMatchedCandidate(animeTitle, tCand, m.slug)
                if (score > bestScore) {
                    bestScore = score
                    bestId = m.id
                }
            }

            // Hard floor: refuse a weak "best" so we don't stream a different series.
            if (bestId.isNullOrBlank() || bestScore < 55.0) return@withContext null

            val epUrl = "${Constants.ANIDB_BASE_URL}/api/frontend/anime/$bestId/episodes"
            val reqEp = Request.Builder()
                .url(epUrl)
                .header("Referer", "${Constants.ANIDB_BASE_URL}/")
                .build()

            val epJson = client.newCall(reqEp).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()
            } ?: return@withContext null
            val epElement = try {
                gson.fromJson(epJson, com.google.gson.JsonElement::class.java)
            } catch (e: Exception) {
                null
            } ?: return@withContext null

            val epArray = when {
                epElement.isJsonArray -> epElement.asJsonArray
                epElement.isJsonObject -> {
                    epElement.asJsonObject.get("episodes")?.takeIf { it.isJsonArray }?.asJsonArray
                        ?: epElement.asJsonObject.get("data")?.takeIf { it.isJsonArray }?.asJsonArray
                }
                else -> null
            } ?: return@withContext null

            var targetEpId: String? = null
            for (elem in epArray) {
                if (!elem.isJsonObject) continue
                val obj = elem.asJsonObject
                val num = obj.get("number").asStringOrNull()
                if (num == episodeNumber.toString() || num?.toDoubleOrNull()?.toInt() == episodeNumber) {
                    targetEpId = obj.get("id").asStringOrNull()
                    break
                }
            }

            if (targetEpId == null && epArray.size() == 1 && episodeNumber == 1) {
                targetEpId = epArray[0]?.takeIf { it.isJsonObject }?.asJsonObject?.get("id").asStringOrNull()
            }
            if (targetEpId == null) return@withContext null

            val langUrl = "${Constants.ANIDB_BASE_URL}/api/frontend/episode/$targetEpId/languages"
            val reqLang = Request.Builder()
                .url(langUrl)
                .header("Referer", "${Constants.ANIDB_BASE_URL}/")
                .build()

            val langJson = client.newCall(reqLang).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()
            } ?: return@withContext null
            val langElem = try {
                gson.fromJson(langJson, com.google.gson.JsonElement::class.java)
            } catch (e: Exception) {
                null
            } ?: return@withContext null

            val langArray = when {
                langElem.isJsonArray -> langElem.asJsonArray
                langElem.isJsonObject -> langElem.asJsonObject.get("languages")?.takeIf { it.isJsonArray }?.asJsonArray
                else -> null
            }
            if (langArray == null || langArray.isEmpty) return@withContext null

            val pref = if (audio.equals("dub", ignoreCase = true)) "eng" else "jpn"
            var embedUrl: String? = null
            var actualAudio = if (audio.equals("dub", ignoreCase = true)) "dub" else "sub"
            for (elem in langArray) {
                if (!elem.isJsonObject) continue
                val obj = elem.asJsonObject
                if (obj.get("code").asStringOrNull()?.equals(pref, ignoreCase = true) == true) {
                    embedUrl = obj.get("embed_url").asStringOrNull()
                    break
                }
            }
            if (embedUrl == null) {
                val fallbackObj = langArray[0]?.takeIf { it.isJsonObject }?.asJsonObject
                embedUrl = fallbackObj?.get("embed_url").asStringOrNull()
                val fallbackCode = fallbackObj?.get("code").asStringOrNull()
                if (fallbackCode != null) {
                    actualAudio = if (fallbackCode.equals("eng", ignoreCase = true)) "dub" else "sub"
                }
            }
            if (embedUrl.isNullOrBlank()) return@withContext null

            if (!embedUrl.startsWith("https://", ignoreCase = true) && !embedUrl.startsWith("http://", ignoreCase = true)) {
                return@withContext null
            }
            val reqEmbed = Request.Builder()
                .url(embedUrl)
                .header("Referer", "${Constants.ANIDB_BASE_URL}/")
                .build()

            val embedPage = client.newCall(reqEmbed).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()
            } ?: return@withContext null
            val m3u8Matcher = M3U8_PATTERN.matcher(embedPage)
            if (m3u8Matcher.find()) {
                val streamUrl = m3u8Matcher.group(1) ?: return@withContext null
                if (!streamUrl.startsWith("http://", ignoreCase = true) && !streamUrl.startsWith("https://", ignoreCase = true)) {
                    return@withContext null
                }
                val embedReferer = ApiClient.safeOrigin(embedUrl)?.let { "$it/" } ?: "${Constants.ANIDB_BASE_URL}/"
                return@withContext StreamSource(
                    provider = "anidb",
                    server = "AniDB Server",
                    url = streamUrl,
                    directUrl = streamUrl,
                    quality = "1080p",
                    audio = actualAudio,
                    isHls = streamUrl.contains("m3u8", ignoreCase = true),
                    referer = embedReferer
                )
            }
            null
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }
}
