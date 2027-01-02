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

    @Volatile
    private var cachedCatalog: Pair<Long, List<CachedSeries>>? = null

    private data class CachedSeries(
        val manga: Manga,
        val status: String,
        val genres: List<String>,
        val popularityRank: Int,
        val likes: Int,
        val lastEdit: Long,
        val addedTime: Long
    )

    override suspend fun search(query: String, page: Int): MangaResult<MangaPagedResult> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return getPopular(page)
        return queryCatalog(
            page = page.coerceAtLeast(1),
            sort = MangaSortOption.POPULARITY,
            query = trimmed,
            genre = null,
            status = null
        )
    }

    override suspend fun getByGenre(genre: String, page: Int): MangaResult<MangaPagedResult> =
        queryCatalog(
            page = page.coerceAtLeast(1),
            sort = MangaSortOption.POPULARITY,
            query = null,
            genre = genre,
            status = null
        )

    override suspend fun browse(
        page: Int,
        sort: MangaSortOption,
        genre: String?,
        status: String?
    ): MangaResult<MangaPagedResult> = queryCatalog(
        page = page.coerceAtLeast(1),
        sort = sort,
        query = null,
        genre = genre,
        status = status
    )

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
                updatedAt = chapters.firstOrNull()?.uploadedAt,
                prefetchedChapters = chapters
            )
        }.fold(
            onSuccess = { MangaResult.Success(it) },
            onFailure = {
                if (it is kotlinx.coroutines.CancellationException) throw it
                MangaResult.Error(it.message ?: "Failed to load Flame Comics details", it)
            }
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
                            val fullUrl = when {
                                url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true) -> url
                                url.startsWith("/") -> "$CDN_BASE$url"
                                else -> "$CDN_BASE/$url"
                            }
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
                            val fullUrl = when {
                                url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true) -> url
                                url.startsWith("/") -> "$CDN_BASE$url"
                                else -> "$CDN_BASE/$url"
                            }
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

    private suspend fun loadCatalog(): List<CachedSeries> {
        val now = System.currentTimeMillis()
        cachedCatalog?.let { (ts, items) ->
            if (now - ts < CATALOG_CACHE_TTL_MS && items.isNotEmpty()) {
                return items
            }
        }
        val html = fetchHtml("$BASE_URL/browse")
        val nextData = extractNextData(html)
        val seriesArray = nextData?.get("props")?.takeIf { it.isJsonObject }?.asJsonObject
            ?.get("pageProps")?.takeIf { it.isJsonObject }?.asJsonObject
            ?.get("series")?.takeIf { it.isJsonArray }?.asJsonArray
            ?: error("Could not find Flame Comics catalog in NEXT_DATA")

        val parsed = mutableListOf<CachedSeries>()
        for (el in seriesArray) {
            val obj = el.takeIf { it.isJsonObject }?.asJsonObject ?: continue
            val id = obj.get("series_id").asStringOrNull() ?: continue
            val title = obj.get("title").asStringOrNull() ?: continue
            val typeStr = obj.get("type").asStringOrNull().orEmpty().lowercase(Locale.US)
            // Skip prose novels — Erumi only displays comics/manga/manhwa/manhua
            if ("novel" in typeStr) continue

            val cover = obj.get("cover").asStringOrNull()?.let { "$CDN_BASE/uploads/images/series/$id/$it" }
            val statusStr = obj.get("status").asStringOrNull().orEmpty()
            val categories = obj.get("categories")?.takeIf { it.isJsonArray }?.asJsonArray
                ?.mapNotNull { it.asStringOrNull()?.trim() }
                ?.filter { it.isNotEmpty() }
                .orEmpty()

            val contentType = when {
                "manhwa" in typeStr -> MangaContentType.MANHWA
                "manga" in typeStr -> MangaContentType.MANGA
                "manhua" in typeStr -> MangaContentType.MANHUA
                else -> MangaContentType.MANHWA
            }

            val popularityRank = obj.get("popularityRank").asIntOrNull() ?: Int.MAX_VALUE
            val likes = obj.get("likes").asIntOrNull() ?: 0
            val lastEdit = obj.get("last_edit").asLongOrNull() ?: 0L
            val addedTime = obj.get("time").asLongOrNull() ?: 0L

            parsed.add(
                CachedSeries(
                    manga = Manga(
                        id = "$ID:$id",
                        sourceId = ID,
                        url = "$BASE_URL/series/$id",
                        title = title,
                        coverUrl = cover,
                        status = parseStatus(statusStr),
                        contentType = contentType,
                        genres = categories
                    ),
                    status = statusStr.lowercase(Locale.US),
                    genres = categories.map { it.lowercase(Locale.US) },
                    popularityRank = popularityRank,
                    likes = likes,
                    lastEdit = lastEdit,
                    addedTime = addedTime
                )
            )
        }
        if (parsed.isNotEmpty()) {
            cachedCatalog = now to parsed
        }
        return parsed
    }

    private suspend fun queryCatalog(
        page: Int,
        sort: MangaSortOption,
        query: String?,
        genre: String?,
        status: String?
    ): MangaResult<MangaPagedResult> = withContext(Dispatchers.IO) {
        runCatching {
            val catalog = loadCatalog()
            val qTokens = query?.trim()?.lowercase(Locale.US)
                ?.split(Regex("""\s+"""))
                ?.filter { it.isNotBlank() }
                .orEmpty()
            val targetGenre = genre?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() }
            val targetStatus = status?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() && it != "all" }

            val filtered = catalog.filter { entry ->
                val matchesQuery = qTokens.isEmpty() || qTokens.all { tok ->
                    entry.manga.title.lowercase(Locale.US).contains(tok)
                }
                val matchesGenre = targetGenre == null || entry.genres.any { it == targetGenre }
                val matchesStatus = targetStatus == null || entry.status.contains(targetStatus)
                matchesQuery && matchesGenre && matchesStatus
            }

            val sorted = when (sort) {
                MangaSortOption.POPULARITY -> filtered.sortedWith(
                    compareBy<CachedSeries> { it.popularityRank }.thenByDescending { it.likes }
                )
                MangaSortOption.RATING -> filtered.sortedByDescending { it.likes }
                MangaSortOption.LATEST_UPDATES -> filtered.sortedByDescending { it.lastEdit }
                MangaSortOption.RECENTLY_ADDED -> filtered.sortedByDescending { it.addedTime }
                MangaSortOption.ALPHABETICAL -> filtered.sortedBy { it.manga.title.lowercase(Locale.US) }
            }

            val fromIndex = (page - 1) * PAGE_SIZE
            val pageItems = if (fromIndex >= sorted.size) {
                emptyList()
            } else {
                sorted.subList(fromIndex, minOf(fromIndex + PAGE_SIZE, sorted.size)).map { it.manga }
            }
            val hasNext = fromIndex + PAGE_SIZE < sorted.size

            MangaPagedResult(items = pageItems, hasNextPage = hasNext)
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
            if (token.isBlank()) continue
            val chNum = chNumStr.toFloatOrNull()
            val formattedNum = when {
                chNum != null && chNum % 1f == 0f -> chNum.toInt().toString()
                chNum != null -> chNum.toString()
                else -> chNumStr.removeSuffix(".00").removeSuffix(".0")
            }

            val displayName = buildString {
                append("Chapter ").append(formattedNum)
                if (chTitle.isNotBlank()) append(": ").append(chTitle)
            }
            val uploadedAt = obj.get("release_date").asLongOrNull()?.let { ts ->
                if (ts < 10_000_000_000L) ts * 1000L else ts
            }

            val chUrl = "$BASE_URL/series/$seriesId/$token"
            list.add(
                MangaChapter(
                    id = "$ID:$seriesId/$token",
                    mangaId = "$ID:$seriesId",
                    sourceId = ID,
                    url = chUrl,
                    name = displayName,
                    number = chNum,
                    uploadedAt = uploadedAt
                )
            )
        }
        return list.distinctBy { it.url }
    }

    private fun JsonElement?.asStringOrNull(): String? =
        if (this != null && !isJsonNull && isJsonPrimitive) asString else null

    private fun JsonElement?.asIntOrNull(): Int? =
        if (this != null && !isJsonNull && isJsonPrimitive) runCatching { asInt }.getOrNull() else null

    private fun JsonElement?.asLongOrNull(): Long? =
        if (this != null && !isJsonNull && isJsonPrimitive) runCatching { asLong }.getOrNull() else null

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
        private const val PAGE_SIZE = 24
        private const val CATALOG_CACHE_TTL_MS = 5 * 60 * 1000L

        val GENRES = listOf(
            "Academy", "Action", "Adventure", "Comedy", "Drama", "Fantasy",
            "Harem", "Historical", "Magic", "Martial Arts", "Mystery",
            "Romance", "School Life", "Shounen", "Supernatural"
        )
    }
}
