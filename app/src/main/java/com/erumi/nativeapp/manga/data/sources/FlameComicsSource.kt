package com.erumi.nativeapp.manga.data.sources

import com.erumi.nativeapp.manga.domain.models.Manga
import com.erumi.nativeapp.manga.domain.models.MangaChapter
import com.erumi.nativeapp.manga.domain.models.MangaContentType
import com.erumi.nativeapp.manga.domain.models.MangaDetails
import com.erumi.nativeapp.manga.domain.models.MangaPage
import com.erumi.nativeapp.manga.domain.models.MangaPagedResult
import com.erumi.nativeapp.manga.domain.models.MangaPublicationStatus
import com.erumi.nativeapp.manga.domain.models.MangaResult
import com.erumi.nativeapp.manga.domain.models.MangaSortOption
import com.erumi.nativeapp.manga.domain.models.MangaSourceInfo
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.net.URLEncoder
import java.util.Locale

/**
 * Modern SSR adapter for Flame Comics (https://flamecomics.xyz/).
 * Popular dedicated source for high-quality Action, Cultivation, and Martial Arts manhwa/manhua.
 */
class FlameComicsSource(
    private val client: OkHttpClient = MangaHttpClient.client
) : MangaSource {

    override val info = MangaSourceInfo(
        id = ID,
        name = "Flame Comics",
        baseUrl = BASE_URL,
        supportsDownloads = true
    )

    override fun supportedGenres(): List<String> = GENRES

    override suspend fun getPopular(page: Int): MangaResult<MangaPagedResult> =
        browse(page = page.coerceAtLeast(1), sort = MangaSortOption.POPULARITY, genre = null, status = null)

    override suspend fun getLatest(page: Int): MangaResult<MangaPagedResult> =
        browse(page = page.coerceAtLeast(1), sort = MangaSortOption.LATEST_UPDATES, genre = null, status = null)

    override suspend fun search(query: String, page: Int): MangaResult<MangaPagedResult> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return getPopular(page)
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val url = if (page > 1) {
            "$BASE_URL/browse?search=$encoded&page=$page"
        } else {
            "$BASE_URL/browse?search=$encoded"
        }
        return fetchSeriesList(url)
    }

    override suspend fun getByGenre(genre: String, page: Int): MangaResult<MangaPagedResult> {
        val slug = genre.trim().lowercase(Locale.US).replace(' ', '-')
        val url = if (page > 1) {
            "$BASE_URL/genre/$slug?page=$page"
        } else {
            "$BASE_URL/genre/$slug"
        }
        return fetchSeriesList(url)
    }

    override suspend fun browse(
        page: Int,
        sort: MangaSortOption,
        genre: String?,
        status: String?
    ): MangaResult<MangaPagedResult> {
        if (!genre.isNullOrBlank()) return getByGenre(genre, page)
        val path = when (sort) {
            MangaSortOption.POPULARITY, MangaSortOption.RATING -> "popular"
            MangaSortOption.LATEST_UPDATES -> "latest"
            MangaSortOption.RECENTLY_ADDED -> "new"
            MangaSortOption.ALPHABETICAL -> "alphabetical"
        }
        val url = if (page > 1) {
            "$BASE_URL/browse?order=$path&page=$page"
        } else {
            "$BASE_URL/browse?order=$path"
        }
        return fetchSeriesList(url)
    }

    override suspend fun getDetails(mangaUrl: String): MangaResult<MangaDetails> = withContext(Dispatchers.IO) {
        runCatching {
            val absolute = absolutize(mangaUrl)
            val html = fetchHtml(absolute)
            val doc = Jsoup.parse(html, absolute)

            val nextData = extractNextData(html)
            val seriesObj = nextData?.get("props")?.takeIf { it.isJsonObject }?.asJsonObject
                ?.get("pageProps")?.takeIf { it.isJsonObject }?.asJsonObject
                ?.get("series")?.takeIf { it.isJsonObject }?.asJsonObject

            val title = seriesObj?.get("title").asStringOrNull()
                ?: doc.selectFirst("h1")?.text()?.trim()
                ?: doc.selectFirst("meta[property=og:title]")?.attr("content")?.removeSuffix(" - Flame Comics")?.trim()
                ?: error("Title unavailable for $absolute")

            val seriesId = seriesObj?.get("series_id").asStringOrNull()
                ?: mangaUrl.substringAfter("/series/").substringBefore('/')
            val cover = seriesObj?.get("cover").asStringOrNull()?.let { "$CDN_BASE/uploads/images/series/$seriesId/$it" }
                ?: doc.selectFirst("meta[property=og:image]")?.attr("content")

            val description = seriesObj?.get("description").asStringOrNull()
                ?: doc.selectFirst("meta[name=description]")?.attr("content")

            val author = seriesObj?.get("author")?.takeIf { it.isJsonArray }?.asJsonArray
                ?.firstOrNull().asStringOrNull()
            val statusStr = seriesObj?.get("status").asStringOrNull()
            val tags = seriesObj?.get("tags")?.takeIf { it.isJsonArray }?.asJsonArray
                ?.mapNotNull { it.asStringOrNull() }.orEmpty()

            val chaptersArray = nextData?.getAsJsonObject("props")
                ?.getAsJsonObject("pageProps")
                ?.getAsJsonArray("chapters")
            val chapters = if (chaptersArray != null) parseChapters(chaptersArray, seriesId) else emptyList()

            val manga = Manga(
                id = "$ID:$seriesId",
                sourceId = ID,
                url = "$BASE_URL/series/$seriesId",
                title = title,
                coverUrl = cover,
                latestChapter = chapters.firstOrNull()?.name,
                status = parseStatus(statusStr),
                contentType = MangaContentType.MANHUA,
                genres = tags
            )

            MangaDetails(
                manga = manga,
                description = description,
                author = author,
                artist = author,
                chapterCount = chapters.size,
                updatedAt = chapters.firstOrNull()?.uploadedAt
            )
        }.fold(
            onSuccess = { MangaResult.Success(it) },
            onFailure = { MangaResult.Error(it.message ?: "Failed to load Flame Comics details", it) }
        )
    }

    override suspend fun getChapters(mangaUrl: String): MangaResult<List<MangaChapter>> = withContext(Dispatchers.IO) {
        runCatching {
            val absolute = absolutize(mangaUrl)
            val html = fetchHtml(absolute)
            val nextData = extractNextData(html)

            val pageProps = nextData?.getAsJsonObject("props")?.getAsJsonObject("pageProps")
            if (pageProps == null) {
                error("Could not find pageProps in NEXT_DATA for $absolute")
            }

            // Get series metadata from pageProps.series
            val seriesObj = pageProps.getAsJsonObject("series")

            // Get chapters from pageProps.chapters (TOP LEVEL - not inside series!)
            val chaptersArray = pageProps.getAsJsonArray("chapters")
            if (chaptersArray == null) {
                error("Could not find chapters array in pageProps for $absolute")
            }

            val seriesId = seriesObj?.get("series_id").asStringOrNull() ?: mangaUrl.substringAfter("/series/").substringBefore('/')
            parseChapters(chaptersArray, seriesId)
        }.fold(
            onSuccess = { MangaResult.Success(it) },
            onFailure = {
                if (it is kotlinx.coroutines.CancellationException) throw it
                MangaResult.Error(it.message ?: "Failed to load Flame Comics chapters", it)
            }
        )
    }

    override suspend fun getChapterPages(chapterUrl: String): MangaResult<List<MangaPage>> = withContext(Dispatchers.IO) {
        runCatching {
            val absolute = absolutize(chapterUrl)
            val html = fetchHtml(absolute)
            val nextData = extractNextData(html)

            // Try primary path: props.pageProps.chapter
            var chapterObj = nextData?.get("props")?.takeIf { it.isJsonObject }?.asJsonObject
                ?.get("pageProps")?.takeIf { it.isJsonObject }?.asJsonObject
                ?.get("chapter")?.takeIf { it.isJsonObject }?.asJsonObject

            // Fallback paths
            if (chapterObj == null) {
                chapterObj = nextData?.get("props")?.takeIf { it.isJsonObject }?.asJsonObject
                    ?.get("pageProps")?.takeIf { it.isJsonObject }?.asJsonObject
                    ?.get("data")?.takeIf { it.isJsonObject }?.asJsonObject
                    ?.get("chapter")?.takeIf { it.isJsonObject }?.asJsonObject
            }
            if (chapterObj == null) {
                chapterObj = nextData?.get("props")?.takeIf { it.isJsonObject }?.asJsonObject
                    ?.get("pageProps")?.takeIf { it.isJsonObject }?.asJsonObject
                    ?.get("chapterData")?.takeIf { it.isJsonObject }?.asJsonObject
            }

            // Try to find chapter object by searching for keys containing "chapter"
            if (chapterObj == null) {
                val pageProps = nextData?.get("props")?.takeIf { it.isJsonObject }?.asJsonObject
                    ?.get("pageProps")?.takeIf { it.isJsonObject }?.asJsonObject
                pageProps?.keySet()?.forEach { key ->
                    if (key.lowercase(Locale.US).contains("chapter")) {
                        val obj = pageProps.get(key)?.takeIf { it.isJsonObject }?.asJsonObject
                        if (obj != null) {
                            chapterObj = obj
                        }
                    }
                }
            }

            val seriesId = chapterObj?.get("series_id").asStringOrNull()
                ?: absolute.substringAfter("/series/").substringBefore('/')
            val token = chapterObj?.get("token").asStringOrNull()
                ?: absolute.substringAfterLast('/')

            val pages = mutableListOf<MangaPage>()
            val imagesObj = chapterObj?.get("images")?.takeIf { it.isJsonObject }?.asJsonObject
            if (imagesObj != null) {
                imagesObj.entrySet()
                    .sortedBy { it.key.toIntOrNull() ?: Int.MAX_VALUE }
                    .forEachIndexed { index, entry ->
                        val imgObj = entry.value.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEachIndexed
                        val fileName = imgObj.get("name").asStringOrNull()
                        if (!fileName.isNullOrBlank()) {
                            val imgUrl = "$CDN_BASE/uploads/images/series/$seriesId/$token/$fileName"
                            pages.add(MangaPage(index = index, imageUrl = imgUrl))
                        }
                    }
            }

            // Additional fallback: check for "pages" array or "page_urls"
            if (pages.isEmpty()) {
                val pagesArray = chapterObj?.get("pages")?.takeIf { it.isJsonArray }?.asJsonArray
                if (pagesArray != null) {
                    pagesArray.forEachIndexed { index, pageEl ->
                        val pageObj = pageEl.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEachIndexed
                        val url = pageObj.get("url")?.asStringOrNull()
                            ?: pageObj.get("image_url")?.asStringOrNull()
                            ?: pageObj.get("src")?.asStringOrNull()
                        if (!url.isNullOrBlank()) {
                            val fullUrl = if (url.startsWith("http")) url else "$CDN_BASE$url"
                            pages.add(MangaPage(index = index, imageUrl = fullUrl))
                        }
                    }
                }
            }

            // Check for "page_urls" array
            if (pages.isEmpty()) {
                val pageUrls = chapterObj?.get("page_urls")?.takeIf { it.isJsonArray }?.asJsonArray
                if (pageUrls != null) {
                    pageUrls.forEachIndexed { index, urlEl ->
                        val url = urlEl.asStringOrNull()
                        if (!url.isNullOrBlank()) {
                            val fullUrl = if (url.startsWith("http")) url else "$CDN_BASE$url"
                            pages.add(MangaPage(index = index, imageUrl = fullUrl))
                        }
                    }
                }
            }

            // Check for "images" as array (not object)
            if (pages.isEmpty()) {
                val imagesArray = chapterObj?.get("images")?.takeIf { it.isJsonArray }?.asJsonArray
                if (imagesArray != null) {
                    imagesArray.forEachIndexed { index, imgEl ->
                        val imgObj = imgEl.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEachIndexed
                        val url = imgObj.get("url")?.asStringOrNull()
                            ?: imgObj.get("src")?.asStringOrNull()
                            ?: imgObj.get("name")?.asStringOrNull()?.let { "$CDN_BASE/uploads/images/series/$seriesId/$token/$it" }
                        if (!url.isNullOrBlank()) {
                            pages.add(MangaPage(index = index, imageUrl = url))
                        }
                    }
                }
            }

            if (pages.isEmpty()) {
                // Fallback to preload image links in head
                val preloadRegex = Regex("""https://cdn\.flamecomics\.xyz/uploads/images/series/[^"'\s]+\.(?:jpg|webp|png)""")
                val matched = preloadRegex.findAll(html).map { it.value }.distinct().toList()
                if (matched.isNotEmpty()) {
                    matched.forEachIndexed { idx, url ->
                        pages.add(MangaPage(index = idx, imageUrl = url))
                    }
                }
            }

            if (pages.isEmpty()) error("No reader pages found for $absolute")
            pages
        }.fold(
            onSuccess = { MangaResult.Success(it) },
            onFailure = {
                if (it is kotlinx.coroutines.CancellationException) throw it
                MangaResult.Error(it.message ?: "Failed to load Flame Comics pages", it)
            }
        )
    }

    private suspend fun fetchSeriesList(url: String): MangaResult<MangaPagedResult> = withContext(Dispatchers.IO) {
        runCatching {
            val html = fetchHtml(url)
            val nextData = extractNextData(html)
            val seriesArray = nextData?.get("props")?.takeIf { it.isJsonObject }?.asJsonObject
                ?.get("pageProps")?.takeIf { it.isJsonObject }?.asJsonObject
                ?.get("series")?.takeIf { it.isJsonArray }?.asJsonArray

            val items = mutableListOf<Manga>()
            if (seriesArray != null) {
                for (el in seriesArray) {
                    val obj = el.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                    val id = obj.get("series_id").asStringOrNull() ?: continue
                    val title = obj.get("title").asStringOrNull() ?: continue
                    val cover = obj.get("cover").asStringOrNull()?.let { "$CDN_BASE/uploads/images/series/$id/$it" }
                    val typeStr = obj.get("type").asStringOrNull().orEmpty()

                    val contentType = when {
                        "manhwa" in typeStr.lowercase(Locale.US) -> MangaContentType.MANHWA
                        "manga" in typeStr.lowercase(Locale.US) -> MangaContentType.MANGA
                        else -> MangaContentType.MANHUA
                    }

                    items.add(
                        Manga(
                            id = "$ID:$id",
                            sourceId = ID,
                            url = "$BASE_URL/series/$id",
                            title = title,
                            coverUrl = cover,
                            contentType = contentType
                        )
                    )
                }
            }

            MangaPagedResult(items = items, hasNextPage = false)
        }.fold(
            onSuccess = { MangaResult.Success(it) },
            onFailure = {
                if (it is kotlinx.coroutines.CancellationException) throw it
                MangaResult.Error(it.message ?: "Failed to load Flame Comics series", it)
            }
        )
    }

    private fun parseChapters(chaptersArray: com.google.gson.JsonArray, seriesId: String): List<MangaChapter> {
        val list = mutableListOf<MangaChapter>()
        for (el in chaptersArray) {
            val obj = el.takeIf { it.isJsonObject }?.asJsonObject ?: continue
            val chNumStr = obj.get("chapter").asStringOrNull().orEmpty()
            val chTitle = obj.get("title").asStringOrNull().orEmpty()
            val token = obj.get("token").asStringOrNull().orEmpty()
            val chNum = chNumStr.toFloatOrNull()

            val displayName = buildString {
                append("Chapter ").append(chNumStr.removeSuffix(".00"))
                if (chTitle.isNotBlank()) append(": ").append(chTitle)
            }

            val chUrl = "$BASE_URL/series/$seriesId/$token"
            list.add(
                MangaChapter(
                    id = "$ID:$seriesId/$token",
                    mangaId = "$ID:$seriesId",
                    sourceId = ID,
                    url = chUrl,
                    name = displayName,
                    number = chNum
                )
            )
        }
        return list
    }

    private fun JsonElement?.asStringOrNull(): String? =
        if (this != null && !isJsonNull && isJsonPrimitive) asString else null

    private fun extractNextData(html: String): JsonObject? {
        val match = Regex("""<script id="__NEXT_DATA__" type="application/json">([^<]+)</script>""").find(html)
            ?: return null
        return runCatching {
            JsonParser.parseString(match.groupValues[1]).asJsonObject
        }.getOrNull()
    }

    private fun fetchHtml(url: String): String {
        val request = Request.Builder()
            .url(url)
            .get()
            .header("User-Agent", MangaHttpClient.USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Referer", BASE_URL)
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code} for $url")
            return response.body?.string().orEmpty()
        }
    }

    private fun parseStatus(text: String?): MangaPublicationStatus = when (text?.lowercase(Locale.US)?.trim()) {
        "ongoing" -> MangaPublicationStatus.ONGOING
        "completed" -> MangaPublicationStatus.COMPLETED
        "dropped" -> MangaPublicationStatus.CANCELLED
        "hiatus" -> MangaPublicationStatus.ON_HOLD
        else -> MangaPublicationStatus.UNKNOWN
    }

    private fun absolutize(url: String): String {
        val trimmed = url.trim()
        return when {
            trimmed.startsWith("http") -> trimmed
            trimmed.startsWith("/") -> "$BASE_URL$trimmed"
            else -> "$BASE_URL/$trimmed"
        }
    }

    companion object {
        const val ID = "flamecomics"
        const val BASE_URL = "https://flamecomics.xyz"
        private const val CDN_BASE = "https://cdn.flamecomics.xyz"

        val GENRES = listOf(
            "Action", "Adventure", "Cultivation", "Fantasy", "Martial Arts",
            "Magic", "Comedy", "Drama", "Shounen", "Supernatural"
        )
    }
}
