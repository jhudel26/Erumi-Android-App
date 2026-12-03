package com.erumi.nativeapp.engine.sources

import com.erumi.nativeapp.core.common.Constants
import com.erumi.nativeapp.core.network.ApiClient
import com.erumi.nativeapp.core.utils.FuzzyMatcher
import com.erumi.nativeapp.domain.model.Anime
import com.erumi.nativeapp.domain.model.Episode
import com.erumi.nativeapp.domain.model.StreamSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.net.URLEncoder
import java.util.regex.Pattern

class AniNekoSource(private val client: OkHttpClient = ApiClient.okHttpClient) : AnimeSource {

    override val name: String = "AniNeko"

    companion object {
        private val ITEM_PATTERN = Pattern.compile("""<a\b[^>]*class=["'][^"']*nv-anime-thumb[^"']*["'][^>]*>[\s\S]*?</a>""", Pattern.CASE_INSENSITIVE)
        private val HREF_PATTERN = Pattern.compile("""href=["']([^"']+)["']""", Pattern.CASE_INSENSITIVE)
        private val SLUG_PATTERN = Pattern.compile("""/watch/([^/?#]+)""")
        private val TITLE_PATTERN = Pattern.compile("""<(?:h3|[^>]+class=["'][^"']*nv-anime-title[^"']*["'][^>]*)>([\s\S]*?)</(?:h3|[^>]+)>""", Pattern.CASE_INSENSITIVE)
        private val PANEL_PATTERN = Pattern.compile(
            """<div\b[^>]*class=["'][^"']*nv-server-grid[^"']*["'][^>]*data-id=["']([^"']+)["'][^>]*>([\s\S]*?)(?=<div\b[^>]*class=["'][^"']*nv-server-grid|${'$'})""",
            Pattern.CASE_INSENSITIVE
        )
        private val BTN_PATTERN = Pattern.compile("""data-video=["']([^"']+)["']""", Pattern.CASE_INSENSITIVE)
        private val HLS_PATTERNS = listOf(
            Pattern.compile("""const\s+src\s*=\s*["'](https?://[^"']+\.m3u8[^"']*)["']""", Pattern.CASE_INSENSITIVE),
            Pattern.compile("""file\s*:\s*["'](https?://[^"']+\.m3u8[^"']*)["']""", Pattern.CASE_INSENSITIVE),
            Pattern.compile("""["'](https?://[^"']+/master\.m3u8[^"']*)["']""", Pattern.CASE_INSENSITIVE),
            Pattern.compile("""["'](https?://[^"']+\.m3u8[^"']*)["']""", Pattern.CASE_INSENSITIVE)
        )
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
            val cleanT = FuzzyMatcher.cleanTitleForHiAnime(animeTitle)
            val searchUrl = "${Constants.ANINEKO_BASE_URL}/browser?keyword=${URLEncoder.encode(cleanT, "UTF-8")}"
            val searchReq = Request.Builder()
                .url(searchUrl)
                .build()

            val searchHtml = client.newCall(searchReq).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()
            } ?: return@withContext null

            data class ResultItem(val slug: String, val title: String)
            val results = mutableListOf<ResultItem>()

            val itemMatcher = ITEM_PATTERN.matcher(searchHtml)
            while (itemMatcher.find()) {
                val block = itemMatcher.group(0) ?: continue
                val hrefM = HREF_PATTERN.matcher(block)
                if (!hrefM.find()) continue
                val href = hrefM.group(1) ?: continue
                val slugM = SLUG_PATTERN.matcher(href)
                if (!slugM.find()) continue
                val slug = slugM.group(1) ?: continue

                val titleM = TITLE_PATTERN.matcher(block)
                val rawTitle = if (titleM.find()) titleM.group(1)?.replace(Regex("""<[^>]*>"""), "")?.trim() else slug.replace("-", " ")
                results.add(ResultItem(slug, rawTitle ?: slug.replace("-", " ")))
            }

            if (results.isEmpty()) return@withContext null

            // Never fall back to the first search hit — shared weak words ("magic",
            // "strongest") across isekai titles caused wrong-stream playback.
            val validResults = results.filter {
                FuzzyMatcher.isValidTitleMatch(cleanT, it.title, it.slug)
            }
            if (validResults.isEmpty()) return@withContext null

            val expected = cleanT.lowercase().replace(Regex("""[^a-z0-9]+"""), "-").trim('-')
            val expectedNoThe = expected.removePrefix("the-")
            var bestSlug: String? = null
            var bestScore = Int.MIN_VALUE
            val qInfo = FuzzyMatcher.parseSeasonAndPart(cleanT)
            val qSubs = FuzzyMatcher.extractSubtitleKeywords(cleanT)

            for (r in validResults) {
                var score = 0
                val slug = r.slug.lowercase()
                val slugNoThe = slug.removePrefix("the-")
                val t = r.title.lowercase()
                val cInfo = FuzzyMatcher.parseSeasonAndPart("$t ${slug.replace("-", " ")}")

                score += (FuzzyMatcher.titleSimilarity(cleanT, r.title) * 100).toInt()
                score += (FuzzyMatcher.wordOverlapRatio(cleanT, "$t ${slug.replace("-", " ")}") * 80).toInt()

                if (slug == expected || slugNoThe == expectedNoThe) score += 2500
                else if (t == cleanT.lowercase()) score += 2000
                else if (slug.startsWith(expected) || expected.startsWith(slug)) score += 1200
                else if (cleanT.lowercase() in t || t in cleanT.lowercase()) score += 800

                if (qInfo.season != null && cInfo.season != null) {
                    if (qInfo.season == cInfo.season) score += 1500 else score -= 4000
                } else if (qInfo.season != null && qInfo.season > 1 && cInfo.season == 1) {
                    score -= 4000
                }

                if (qInfo.part != null && cInfo.part != null) {
                    if (qInfo.part == cInfo.part) score += 1500 else score -= 4000
                }

                if (qSubs.isNotEmpty()) {
                    val fullWords = FuzzyMatcher.cleanWords("$t ${slug.replace("-", " ")}").toSet()
                    val subHits = qSubs.intersect(fullWords)
                    score += subHits.size * 200
                }

                if ("movie" in slug || "movie" in t) score -= 700
                if ("special" in slug || "special" in t) score -= 600

                if (score > bestScore) {
                    bestScore = score
                    bestSlug = r.slug
                }
            }

            // Hard floor: refuse a weak "best" so we don't stream a different series.
            if (bestSlug.isNullOrBlank() || bestScore < 55) return@withContext null

            val watchUrl = "${Constants.ANINEKO_BASE_URL}/watch/$bestSlug/ep-$episodeNumber"
            val watchReq = Request.Builder()
                .url(watchUrl)
                .header("Referer", "${Constants.ANINEKO_BASE_URL}/watch/$bestSlug")
                .build()

            val watchHtml = client.newCall(watchReq).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()
            } ?: return@withContext null
            val preferredEmbeds = mutableListOf<String>()
            val fallbackEmbeds = mutableListOf<String>()

            val panelMatcher = PANEL_PATTERN.matcher(watchHtml)
            while (panelMatcher.find()) {
                val rawAudio = panelMatcher.group(1)?.lowercase() ?: ""
                val panelAudio = if ("dub" in rawAudio) "dub" else "sub"
                val targetList = if (panelAudio.equals(audio, ignoreCase = true)) preferredEmbeds else fallbackEmbeds
                val btnMatcher = BTN_PATTERN.matcher(panelMatcher.group(2) ?: "")
                while (btnMatcher.find()) {
                    val videoUrl = btnMatcher.group(1) ?: continue
                    targetList.add(android.text.Html.fromHtml(videoUrl, android.text.Html.FROM_HTML_MODE_LEGACY).toString())
                }
            }
            val embedUrls = preferredEmbeds.ifEmpty { fallbackEmbeds }

            for (embed in embedUrls) {
                try {
                    val embedReq = Request.Builder()
                        .url(embed)
                        .header("Referer", "${Constants.ANINEKO_BASE_URL}/")
                        .build()

                    val embedHtml = client.newCall(embedReq).execute().use { resp ->
                        if (!resp.isSuccessful) null else resp.body?.string()
                    } ?: continue

                    for (pattern in HLS_PATTERNS) {
                        val m = pattern.matcher(embedHtml)
                        if (m.find()) {
                            val hlsUrl = m.group(1) ?: continue
                            val origin = try {
                                val parsedOrigin = URI(embed.trim())
                                "${parsedOrigin.scheme}://${parsedOrigin.host}/"
                            } catch (e: Exception) {
                                "${Constants.ANINEKO_BASE_URL}/"
                            }
                            return@withContext StreamSource(
                                provider = "anineko",
                                server = "AniNeko Server",
                                url = hlsUrl,
                                directUrl = hlsUrl,
                                quality = "Auto",
                                audio = audio,
                                isHls = true,
                                referer = origin
                            )
                        }
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    continue
                }
            }
            null
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }
}
