package com.erumi.nativeapp.core.sync

import android.content.Context
import android.os.Build
import androidx.room.withTransaction
import com.erumi.nativeapp.core.database.AppDatabase
import com.erumi.nativeapp.core.database.entity.ContinueWatchingEntity
import com.erumi.nativeapp.core.database.entity.WatchHistoryEntity
import com.erumi.nativeapp.core.database.entity.WatchlistEntity
import com.erumi.nativeapp.core.utils.JsonUtils
import com.erumi.nativeapp.manga.data.local.MangaChapterEntity
import com.erumi.nativeapp.manga.data.local.MangaDatabase
import com.erumi.nativeapp.manga.data.local.MangaEntity
import com.erumi.nativeapp.manga.data.local.MangaHistoryEntity
import com.erumi.nativeapp.manga.data.local.MangaLibraryEntity
import com.erumi.nativeapp.manga.data.local.MangaReadingProgressEntity
import com.erumi.nativeapp.manga.data.sources.MangaSourceManager
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.URI
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

sealed class SyncOutcome<out T> {
    data class Success<T>(val data: T) : SyncOutcome<T>()
    data class Error(val message: String) : SyncOutcome<Nothing>()
}

class DesktopSyncManager(
    context: Context,
    val preferences: SyncPreferences = SyncPreferences(context.applicationContext),
    private val animeDb: AppDatabase = AppDatabase.getInstance(context.applicationContext),
    private val mangaDb: MangaDatabase = MangaDatabase.getInstance(context.applicationContext),
    private val sourceManager: MangaSourceManager = MangaSourceManager(),
    private val gson: Gson = JsonUtils.gson
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val mapSetType = object : TypeToken<Map<String, List<String>>>() {}.type
    private val syncMutex = Mutex()
    private val maxResponseBytes = 16L * 1024L * 1024L

    // Dedicated client: no redirects (prevents X-Erumi-Sync-Code leak), no streaming interceptor, no POST retry.
    private val syncClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .callTimeout(25, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    private fun isAllowedSyncHost(baseUrl: String): Boolean = runCatching {
        val host = URI(baseUrl).host?.takeIf { it.isNotBlank() } ?: return@runCatching false
        if (host.equals("169.254.169.254", ignoreCase = true) ||
            host.equals("metadata.google.internal", ignoreCase = true)
        ) {
            return@runCatching false
        }
        val addresses = runCatching { InetAddress.getAllByName(host) }.getOrNull()
            ?.takeIf { it.isNotEmpty() }
            ?: return@runCatching false
        if (addresses.any { it.isLinkLocalAddress || it.isAnyLocalAddress || it.isMulticastAddress }) {
            return@runCatching false
        }
        true
    }.getOrDefault(false)

    private fun readBodyBounded(response: okhttp3.Response): String? {
        val body = response.body ?: return ""
        val contentLength = body.contentLength()
        if (contentLength > maxResponseBytes) return null
        return body.byteStream().use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0L
            while (true) {
                val read = input.read(buf)
                if (read == -1) break
                total += read
                if (total > maxResponseBytes) return@use null
                out.write(buf, 0, read)
            }
            out.toString(Charsets.UTF_8.name())
        }
    }

    suspend fun testConnection(rawUrl: String): SyncOutcome<SyncInfoResponse> = withContext(Dispatchers.IO) {
        val baseUrl = SyncPreferences.normalizeServerUrl(rawUrl)
        if (baseUrl.isBlank()) {
            return@withContext SyncOutcome.Error("Enter your ErumiDesktop server URL (e.g. http://192.168.1.10:3000).")
        }
        if (!isAllowedSyncHost(baseUrl)) {
            return@withContext SyncOutcome.Error("Sync server host is not allowed.")
        }
        try {
            val req = Request.Builder()
                .url("$baseUrl/api/sync/info")
                .get()
                .build()
            syncClient.newCall(req).execute().use { resp ->
                val body = readBodyBounded(resp)
                    ?: return@withContext SyncOutcome.Error("Server response exceeded maximum size.")
                if (!resp.isSuccessful) {
                    return@withContext SyncOutcome.Error("Server returned HTTP ${resp.code}.")
                }
                val info = gson.fromJson(body, SyncInfoResponse::class.java)
                if (info == null || !info.success) {
                    return@withContext SyncOutcome.Error(info?.error ?: "Invalid response from ErumiDesktop.")
                }
                if (!info.enabled) {
                    return@withContext SyncOutcome.Error("Sync is disabled on ErumiDesktop.")
                }
                SyncOutcome.Success(info)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SyncOutcome.Error("Cannot reach desktop: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    suspend fun syncNow(
        serverUrlOverride: String? = null,
        pairingCodeOverride: String? = null
    ): SyncOutcome<SyncStats> = withContext(Dispatchers.IO) {
        if (!syncMutex.tryLock()) {
            return@withContext SyncOutcome.Error("Sync is already in progress.")
        }
        try {
            val saved = preferences.getSettings()
            val baseUrl = SyncPreferences.normalizeServerUrl(serverUrlOverride ?: saved.serverUrl)
            val pairingCode = (pairingCodeOverride ?: saved.pairingCode).trim().uppercase(Locale.US)

            if (baseUrl.isBlank()) {
                return@withContext SyncOutcome.Error("Set your ErumiDesktop server URL first.")
            }
            if (!isAllowedSyncHost(baseUrl)) {
                return@withContext SyncOutcome.Error("Sync server host is not allowed.")
            }
            if (pairingCode.length < 4 || !pairingCode.all { it.isLetterOrDigit() }) {
                return@withContext SyncOutcome.Error("Enter the 6-character Pairing Code from ErumiDesktop → Mobile / LAN.")
            }

            val requestPayload = buildSyncRequest()
            val reqJson = gson.toJson(requestPayload)
            val req = Request.Builder()
                .url("$baseUrl/api/sync")
                .header("X-Erumi-Sync-Code", pairingCode)
                .post(reqJson.toRequestBody(jsonMediaType))
                .build()

            val response = syncClient.newCall(req).execute().use { resp ->
                val body = readBodyBounded(resp)
                    ?: return@withContext SyncOutcome.Error("Sync response exceeded maximum size.")
                val parsed = runCatching { gson.fromJson(body, SyncResponse::class.java) }.getOrNull()
                if (resp.code == 401) {
                    return@withContext SyncOutcome.Error("Invalid pairing code. Check ErumiDesktop → Mobile / LAN.")
                }
                if (!resp.isSuccessful || parsed == null || !parsed.success) {
                    return@withContext SyncOutcome.Error(parsed?.error ?: "Sync failed (HTTP ${resp.code}).")
                }
                parsed
            }

            // Persist server config only after authentication & sync response succeeded.
            preferences.saveServerConfig(baseUrl, pairingCode)

            val merged = response.data
            if (merged != null) {
                applyMergedData(merged)
            }

            val stats = response.stats ?: SyncStats(
                animeLibraryCount = merged?.animeLibrary?.size ?: 0,
                animeHistoryCount = merged?.animeHistory?.size ?: 0,
                mangaLibraryCount = merged?.mangaLibrary?.size ?: 0,
                mangaHistoryCount = merged?.mangaHistory?.size ?: 0,
                mangaReadChaptersCount = merged?.mangaReadChapters?.values?.sumOf { it.size } ?: 0
            )
            val now = System.currentTimeMillis()
            val mergedAt = if (response.mergedAt in 1L..now + 60_000L) response.mergedAt else now
            val summary = "${stats.animeLibraryCount} anime · ${stats.mangaLibraryCount} manhua · ${stats.animeHistoryCount + stats.mangaHistoryCount} history"
            preferences.saveLastSync(mergedAt, summary)
            SyncOutcome.Success(stats)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SyncOutcome.Error("Sync failed: ${e.message ?: e.javaClass.simpleName}")
        } finally {
            syncMutex.unlock()
        }
    }

    suspend fun getPendingReadUrlsForManga(mangaUrl: String): Set<String> = withContext(Dispatchers.IO) {
        val norm = normalizeUrl(mangaUrl)
        if (norm.isBlank()) return@withContext emptySet()
        val map = loadPendingReadMap()
        map[norm]?.map { normalizeUrl(it) }?.filter { it.isNotBlank() }?.toSet() ?: emptySet()
    }

    private suspend fun loadPendingReadMap(): MutableMap<String, MutableList<String>> {
        val raw = preferences.getPendingReadChaptersJson()
        if (raw.isBlank()) return mutableMapOf()
        val parsed = runCatching { gson.fromJson<Map<String, List<String>>>(raw, mapSetType) }.getOrNull()
            ?: return mutableMapOf()
        val out = mutableMapOf<String, MutableList<String>>()
        parsed.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotEmpty()) {
                out[normalizeUrl(k)] = v.toMutableList()
            }
        }
        return out
    }

    private suspend fun buildSyncRequest(): SyncRequest {
        // 1. Anime Library
        val animeLib = animeDb.watchlistDao().getAll().map { item ->
            SyncAnimeLibraryItem(
                animeId = item.animeId,
                title = item.title,
                normalizedTitle = normalizeTitle(item.title),
                poster = item.poster,
                banner = item.banner,
                releaseYear = item.releaseYear,
                score = item.score,
                status = item.status,
                format = item.format,
                addedAt = item.addedAt
            )
        }

        // 2. Anime Watch History (+ Continue Watching merge so nothing is missed)
        val histByKey = LinkedHashMap<String, SyncAnimeHistoryItem>()
        animeDb.watchHistoryDao().getAllHistory().forEach { h ->
            val norm = normalizeTitle(h.animeTitle)
            if (norm.isBlank() || h.episodeNumber <= 0) return@forEach
            val key = "${norm}_${h.episodeNumber}"
            val pct = if (h.durationMs > 0L) ((h.positionMs.toDouble() / h.durationMs.toDouble()) * 100.0).toInt().coerceIn(0, 100) else 0
            histByKey[key] = SyncAnimeHistoryItem(
                animeId = h.animeId,
                animeTitle = h.animeTitle,
                normalizedTitle = norm,
                poster = h.poster,
                episodeNumber = h.episodeNumber,
                episodeIndex = (h.episodeNumber - 1).coerceAtLeast(0),
                positionMs = h.positionMs.coerceAtLeast(0L),
                durationMs = h.durationMs.coerceAtLeast(0L),
                percent = pct,
                updatedAt = h.watchedAt
            )
        }
        animeDb.continueWatchingDao().getAll().forEach { cw ->
            val norm = normalizeTitle(cw.animeTitle)
            if (norm.isBlank() || cw.episodeNumber <= 0) return@forEach
            val key = "${norm}_${cw.episodeNumber}"
            val existing = histByKey[key]
            if (existing == null || cw.updatedAt > existing.updatedAt) {
                val pct = if (cw.durationMs > 0L) ((cw.positionMs.toDouble() / cw.durationMs.toDouble()) * 100.0).toInt().coerceIn(0, 100) else 0
                histByKey[key] = SyncAnimeHistoryItem(
                    animeId = cw.animeId,
                    animeTitle = cw.animeTitle,
                    normalizedTitle = norm,
                    poster = cw.poster ?: existing?.poster,
                    episodeNumber = cw.episodeNumber,
                    episodeIndex = (cw.episodeNumber - 1).coerceAtLeast(0),
                    positionMs = cw.positionMs.coerceAtLeast(0L),
                    durationMs = cw.durationMs.coerceAtLeast(0L),
                    percent = pct,
                    updatedAt = cw.updatedAt
                )
            }
        }

        // 3. Manga cache lookup for URLs
        val allMangaById = mangaDb.mangaDao().getAll().associateBy { it.id }

        // 4. Manga Library
        val mangaLib = mangaDb.libraryDao().getAll().mapNotNull { item ->
            val url = allMangaById[item.mangaId]?.url.orEmpty()
            val srcName = sourceManager.get(item.sourceId)?.info?.name ?: item.sourceId
            SyncMangaLibraryItem(
                mangaId = item.mangaId,
                sourceId = item.sourceId,
                sourceName = srcName,
                url = url,
                title = item.title,
                coverUrl = item.coverUrl,
                contentType = item.contentType,
                status = item.status,
                latestChapter = item.latestChapter,
                addedAt = item.addedAt,
                updatedAt = item.updatedAt
            )
        }

        // 5. Manga Reading Progress (+ fallback MangaHistoryEntity rows)
        val mangaHistByKey = LinkedHashMap<String, SyncMangaHistoryItem>()
        mangaDb.progressDao().getAll().forEach { p ->
            val mangaUrl = allMangaById[p.mangaId]?.url.orEmpty()
            if (mangaUrl.isBlank() && p.mangaTitle.isBlank()) return@forEach
            val key = if (mangaUrl.isNotBlank()) "u:${normalizeUrl(mangaUrl)}" else "id:${p.mangaId}"
            val srcName = sourceManager.get(p.sourceId)?.info?.name ?: p.sourceId
            mangaHistByKey[key] = SyncMangaHistoryItem(
                mangaId = p.mangaId,
                sourceId = p.sourceId,
                sourceName = srcName,
                url = mangaUrl,
                title = p.mangaTitle,
                coverUrl = p.coverUrl,
                contentType = allMangaById[p.mangaId]?.contentType ?: "MANHUA",
                chapterId = p.chapterId,
                chapterUrl = p.chapterUrl,
                chapterName = p.chapterName,
                chapterNumber = p.chapterNumber,
                pageIndex = p.pageIndex.coerceAtLeast(0),
                pageOffsetRatio = 0f,
                pageCount = p.pageCount.coerceAtLeast(0),
                scrollRatio = (p.percentage / 100f).coerceIn(0f, 1f),
                percentage = p.percentage.coerceIn(0f, 100f),
                updatedAt = p.updatedAt
            )
        }
        mangaDb.historyDao().getAll().forEach { h ->
            val mangaUrl = allMangaById[h.mangaId]?.url.orEmpty()
            val key = if (mangaUrl.isNotBlank()) "u:${normalizeUrl(mangaUrl)}" else "id:${h.mangaId}"
            if (mangaHistByKey.containsKey(key)) return@forEach
            val srcName = sourceManager.get(h.sourceId)?.info?.name ?: h.sourceId
            val chUrl = h.chapterId?.let { cid -> mangaDb.chapterDao().getById(cid)?.url }.orEmpty()
            mangaHistByKey[key] = SyncMangaHistoryItem(
                mangaId = h.mangaId,
                sourceId = h.sourceId,
                sourceName = srcName,
                url = mangaUrl,
                title = h.title,
                coverUrl = h.coverUrl,
                contentType = allMangaById[h.mangaId]?.contentType ?: "MANHUA",
                chapterId = h.chapterId,
                chapterUrl = chUrl,
                chapterName = h.chapterName.orEmpty(),
                pageIndex = h.pageIndex.coerceAtLeast(0),
                updatedAt = h.openedAt
            )
        }

        // 6. Manga Read Chapters (include pending synced URLs too)
        val readMap = LinkedHashMap<String, LinkedHashSet<String>>()
        mangaDb.chapterDao().getAllRead().forEach { ch ->
            val mUrl = allMangaById[ch.mangaId]?.url.orEmpty()
            if (mUrl.isBlank() || ch.url.isBlank()) return@forEach
            readMap.getOrPut(normalizeUrl(mUrl)) { linkedSetOf() }.add(ch.url)
        }
        loadPendingReadMap().forEach { (mUrl, chList) ->
            val bucket = readMap.getOrPut(mUrl) { linkedSetOf() }
            chList.forEach { if (it.isNotBlank()) bucket.add(it) }
        }

        val deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".trim().ifBlank { "Android" }.take(60)
        return SyncRequest(
            deviceName = deviceName,
            animeLibrary = animeLib,
            animeHistory = histByKey.values.toList(),
            mangaLibrary = mangaLib,
            mangaHistory = mangaHistByKey.values.toList(),
            mangaReadChapters = readMap.mapValues { it.value.toList() }
        )
    }

    private suspend fun applyMergedData(data: SyncData) {
        val now = System.currentTimeMillis()
        val maxTs = now + 60_000L

        // ── 1 & 2. Apply Anime Library, History & Continue Watching in a transaction ──
        animeDb.withTransaction {
            val localWatchlist = animeDb.watchlistDao().getAll()
            val watchlistById = localWatchlist.associateBy { it.animeId }.toMutableMap()
            val watchlistByNormTitle = localWatchlist.associateBy { normalizeTitle(it.title) }.toMutableMap()

            data.animeLibrary.orEmpty().forEach { item ->
                val title = item.title.orEmpty().trim()
                if (title.isBlank()) return@forEach
                val norm = normalizeTitle(item.normalizedTitle ?: title)
                val existing = item.animeId?.takeIf { it.isNotBlank() }?.let { watchlistById[it] }
                    ?: watchlistByNormTitle[norm]
                val resolvedId = existing?.animeId
                    ?: item.animeId?.takeIf { it.isNotBlank() }
                    ?: "anime_${shortHash(norm.ifBlank { title })}"
                val incomingAdded = item.addedAt.takeIf { it in 1L..maxTs } ?: now
                val resolvedAdded = when {
                    existing != null && existing.addedAt > 0L -> minOf(existing.addedAt, incomingAdded)
                    else -> incomingAdded
                }
                val entity = WatchlistEntity(
                    animeId = resolvedId,
                    title = existing?.title?.ifBlank { title } ?: title,
                    poster = existing?.poster?.takeIf { it.isNotBlank() } ?: item.poster?.takeIf { it.isNotBlank() },
                    banner = existing?.banner?.takeIf { it.isNotBlank() } ?: item.banner?.takeIf { it.isNotBlank() },
                    releaseYear = existing?.releaseYear ?: item.releaseYear,
                    score = existing?.score ?: item.score,
                    status = existing?.status ?: item.status,
                    format = existing?.format ?: item.format,
                    addedAt = resolvedAdded
                )
                if (entity != existing) {
                    animeDb.watchlistDao().insertWatchlist(entity)
                }
                watchlistById[resolvedId] = entity
                if (norm.isNotBlank()) watchlistByNormTitle[norm] = entity
            }

            val localHistory = animeDb.watchHistoryDao().getAllHistory()
            val animeIdByNormTitle = HashMap<String, String>()
            val existingHistAnimeIds = HashSet<String>()
            watchlistByNormTitle.forEach { (norm, wl) -> if (norm.isNotBlank()) animeIdByNormTitle[norm] = wl.animeId }
            localHistory.forEach { h ->
                existingHistAnimeIds.add(h.animeId)
                val norm = normalizeTitle(h.animeTitle)
                if (norm.isNotBlank()) animeIdByNormTitle.putIfAbsent(norm, h.animeId)
            }
            val localHistById = localHistory.associateBy { it.id }.toMutableMap()
            val latestPerAnime = HashMap<String, WatchHistoryEntity>()

            localHistory.forEach { h ->
                val prev = latestPerAnime[h.animeId]
                if (prev == null || h.watchedAt > prev.watchedAt) latestPerAnime[h.animeId] = h
            }

            data.animeHistory.orEmpty().forEach { item ->
                val title = item.animeTitle.orEmpty().trim()
                if (title.isBlank() || item.episodeNumber <= 0) return@forEach
                val norm = normalizeTitle(item.normalizedTitle ?: title)
                val resolvedAnimeId = item.animeId?.takeIf { it.isNotBlank() && it in existingHistAnimeIds }
                    ?: animeIdByNormTitle[norm]
                    ?: item.animeId?.takeIf { it.isNotBlank() }
                    ?: "anime_${shortHash(norm.ifBlank { title })}"
                animeIdByNormTitle.putIfAbsent(norm, resolvedAnimeId)
                existingHistAnimeIds.add(resolvedAnimeId)

                val histId = "${resolvedAnimeId}_${item.episodeNumber}"
                val existing = localHistById[histId]
                val incomingTs = item.updatedAt.takeIf { it in 1L..maxTs } ?: now
                val finalEntity = if (existing == null || incomingTs > existing.watchedAt) {
                    WatchHistoryEntity(
                        id = histId,
                        animeId = resolvedAnimeId,
                        animeTitle = existing?.animeTitle?.ifBlank { title } ?: title,
                        poster = item.poster?.takeIf { it.isNotBlank() } ?: existing?.poster,
                        episodeNumber = item.episodeNumber,
                        positionMs = item.positionMs.coerceAtLeast(0L),
                        durationMs = if (item.durationMs > 0L) item.durationMs else (existing?.durationMs ?: 0L),
                        watchedAt = incomingTs
                    )
                } else {
                    existing
                }

                if (existing == null || incomingTs > existing.watchedAt) {
                    animeDb.watchHistoryDao().upsertHistory(finalEntity)
                    localHistById[histId] = finalEntity
                }
                val prevLatest = latestPerAnime[resolvedAnimeId]
                if (prevLatest == null || finalEntity.watchedAt > prevLatest.watchedAt) {
                    latestPerAnime[resolvedAnimeId] = finalEntity
                }
            }

            latestPerAnime.forEach { (animeId, latest) ->
                val isFinished = latest.durationMs > 0L && (latest.positionMs.toFloat() / latest.durationMs.toFloat()) >= 0.95f
                val localCw = animeDb.continueWatchingDao().getByAnimeId(animeId)
                if (isFinished) {
                    if (localCw == null || latest.watchedAt >= localCw.updatedAt) {
                        animeDb.continueWatchingDao().removeByAnimeId(animeId)
                    }
                } else if (latest.positionMs > 5_000L) {
                    if (localCw == null || latest.watchedAt > localCw.updatedAt) {
                        animeDb.continueWatchingDao().upsertContinueWatching(
                            ContinueWatchingEntity(
                                animeId = animeId,
                                animeTitle = latest.animeTitle,
                                poster = latest.poster ?: localCw?.poster,
                                episodeNumber = latest.episodeNumber,
                                positionMs = latest.positionMs,
                                durationMs = latest.durationMs,
                                updatedAt = latest.watchedAt
                            )
                        )
                    }
                }
            }
        }

        // ── 3, 4 & 5. Apply Manga Library, Progress, History & Read Chapters in a transaction ──
        val pending = loadPendingReadMap()
        mangaDb.withTransaction {
            val allManga = mangaDb.mangaDao().getAll().toMutableList()
            val mangaByNormUrl = allManga.filter { normalizeUrl(it.url).isNotBlank() }
                .associateBy { normalizeUrl(it.url) }.toMutableMap()
            val mangaById = allManga.associateBy { it.id }.toMutableMap()

            suspend fun ensureMangaEntity(
                sourceIdRaw: String,
                urlRaw: String,
                titleRaw: String,
                coverUrl: String?,
                contentType: String,
                latestChapter: String?,
                preferredId: String?
            ): MangaEntity {
                val normUrl = normalizeUrl(urlRaw)
                val existing = (if (normUrl.isNotBlank()) mangaByNormUrl[normUrl] else null)
                    ?: if (normUrl.isBlank()) preferredId?.takeIf { it.isNotBlank() }?.let { mangaById[it] } else null
                if (existing != null) return existing

                val resolvedSourceId = sourceIdRaw.takeIf { it.isNotBlank() && sourceManager.isRegistered(it) }
                    ?: sourceManager.findSourceForUrl(urlRaw)?.info?.id
                    ?: sourceIdRaw.ifBlank { "auto" }
                val resolvedId = preferredId?.takeIf {
                    it.isNotBlank() && it.contains(":") && !it.startsWith("http") && it !in mangaById
                } ?: "${resolvedSourceId}:${shortHash(normUrl.ifBlank { titleRaw })}"
                val stub = MangaEntity(
                    id = resolvedId,
                    sourceId = resolvedSourceId,
                    url = urlRaw.trim().ifBlank { normUrl },
                    title = titleRaw.trim().ifBlank { "Untitled" },
                    coverUrl = coverUrl?.takeIf { it.isNotBlank() },
                    description = null,
                    author = null,
                    artist = null,
                    genres = "",
                    status = "UNKNOWN",
                    contentType = contentType.ifBlank { "MANHUA" }.uppercase(Locale.US),
                    rating = null,
                    alternativeTitles = "",
                    latestChapter = latestChapter?.takeIf { it.isNotBlank() },
                    chapterCount = 0,
                    updatedAt = now
                )
                mangaDb.mangaDao().upsert(stub)
                if (normUrl.isNotBlank()) mangaByNormUrl[normUrl] = stub
                mangaById[resolvedId] = stub
                return stub
            }

            val allowedStatuses = setOf("READING", "COMPLETED", "ON_HOLD", "PLAN_TO_READ", "DROPPED")
            data.mangaLibrary.orEmpty().forEach { item ->
                val itemTitle = item.title.orEmpty()
                val itemUrl = item.url.orEmpty()
                if (itemTitle.isBlank() && itemUrl.isBlank()) return@forEach
                val entity = ensureMangaEntity(
                    sourceIdRaw = item.sourceId.orEmpty(),
                    urlRaw = itemUrl,
                    titleRaw = itemTitle,
                    coverUrl = item.coverUrl,
                    contentType = item.contentType.orEmpty(),
                    latestChapter = item.latestChapter,
                    preferredId = item.mangaId
                )
                val local = mangaDb.libraryDao().get(entity.id)
                val incomingUpdated = item.updatedAt.takeIf { it in 1L..maxTs } ?: now
                val incomingAdded = item.addedAt.takeIf { it in 1L..maxTs } ?: incomingUpdated
                val normStatus = item.status.orEmpty().uppercase(Locale.US).takeIf { it in allowedStatuses } ?: "READING"
                if (local == null || incomingUpdated > local.updatedAt) {
                    val resolvedAdded = when {
                        local != null && local.addedAt > 0L -> minOf(local.addedAt, incomingAdded)
                        else -> incomingAdded
                    }
                    mangaDb.libraryDao().upsert(
                        MangaLibraryEntity(
                            mangaId = entity.id,
                            sourceId = entity.sourceId,
                            title = itemTitle.ifBlank { entity.title },
                            coverUrl = item.coverUrl?.takeIf { it.isNotBlank() } ?: local?.coverUrl ?: entity.coverUrl,
                            contentType = item.contentType.orEmpty().ifBlank { entity.contentType }.uppercase(Locale.US),
                            status = normStatus,
                            latestChapter = item.latestChapter?.takeIf { it.isNotBlank() } ?: local?.latestChapter,
                            addedAt = resolvedAdded,
                            updatedAt = incomingUpdated
                        )
                    )
                }
            }

            val historyByMangaId = mangaDb.historyDao().getAll().associateBy { it.mangaId }.toMutableMap()
            data.mangaHistory.orEmpty().forEach { item ->
                val itemTitle = item.title.orEmpty()
                val itemUrl = item.url.orEmpty()
                if (itemTitle.isBlank() && itemUrl.isBlank()) return@forEach
                val entity = ensureMangaEntity(
                    sourceIdRaw = item.sourceId.orEmpty(),
                    urlRaw = itemUrl,
                    titleRaw = itemTitle,
                    coverUrl = item.coverUrl,
                    contentType = item.contentType.orEmpty(),
                    latestChapter = null,
                    preferredId = item.mangaId
                )
                val incomingTs = item.updatedAt.takeIf { it in 1L..maxTs } ?: now
                val existingProgress = mangaDb.progressDao().get(entity.id)
                val chUrl = item.chapterUrl.orEmpty().trim()
                val chId = if (chUrl.isNotBlank()) {
                    mangaDb.chapterDao().getByUrl(chUrl)?.id
                        ?: item.chapterId?.takeIf { it.isNotBlank() }
                        ?: "${entity.id}:ch:${shortHash(normalizeUrl(chUrl))}"
                } else {
                    item.chapterId?.takeIf { it.isNotBlank() } ?: "${entity.id}:ch:unknown"
                }
                val pct = when {
                    item.percentage > 0f -> item.percentage.coerceIn(0f, 100f)
                    item.scrollRatio > 0f -> (item.scrollRatio * 100f).coerceIn(0f, 100f)
                    item.pageCount > 0 -> (((item.pageIndex + 1f) / item.pageCount.toFloat()) * 100f).coerceIn(0f, 100f)
                    else -> 0f
                }

                if (chUrl.isNotBlank() && (existingProgress == null || incomingTs > existingProgress.updatedAt)) {
                    mangaDb.progressDao().upsert(
                        MangaReadingProgressEntity(
                            mangaId = entity.id,
                            sourceId = entity.sourceId,
                            mangaTitle = itemTitle.ifBlank { entity.title },
                            coverUrl = item.coverUrl?.takeIf { it.isNotBlank() } ?: existingProgress?.coverUrl ?: entity.coverUrl,
                            chapterId = chId,
                            chapterUrl = chUrl,
                            chapterName = item.chapterName.orEmpty().ifBlank { existingProgress?.chapterName ?: "Chapter" },
                            chapterNumber = item.chapterNumber ?: existingProgress?.chapterNumber,
                            pageIndex = item.pageIndex.coerceAtLeast(0),
                            pageCount = item.pageCount.coerceAtLeast(0),
                            percentage = pct,
                            updatedAt = incomingTs
                        )
                    )
                }

                val existingHist = historyByMangaId[entity.id]
                if (existingHist == null || incomingTs > existingHist.openedAt) {
                    val newHist = MangaHistoryEntity(
                        mangaId = entity.id,
                        sourceId = entity.sourceId,
                        title = itemTitle.ifBlank { entity.title },
                        coverUrl = item.coverUrl?.takeIf { it.isNotBlank() } ?: existingHist?.coverUrl ?: entity.coverUrl,
                        chapterId = chId,
                        chapterName = item.chapterName.orEmpty().ifBlank { existingHist?.chapterName },
                        pageIndex = item.pageIndex.coerceAtLeast(0),
                        openedAt = incomingTs
                    )
                    mangaDb.historyDao().upsert(newHist)
                    historyByMangaId[entity.id] = newHist
                }
            }

            data.mangaReadChapters.orEmpty().forEach { (mUrlRaw, chUrls) ->
                val normMangaUrl = normalizeUrl(mUrlRaw)
                if (normMangaUrl.isBlank() || chUrls.isNullOrEmpty()) return@forEach
                val bucket = pending.getOrPut(normMangaUrl) { mutableListOf() }
                val bucketNorms = bucket.map { normalizeUrl(it) }.toMutableSet()
                val mangaEntity = mangaByNormUrl[normMangaUrl]
                val cachedChapters = if (mangaEntity != null) mangaDb.chapterDao().getForManga(mangaEntity.id) else emptyList()
                val byNormChUrl = cachedChapters.associateBy { normalizeUrl(it.url) }
                val toMarkIds = mutableListOf<String>()
                chUrls.forEach chLoop@{ chUrl ->
                    val normCh = normalizeUrl(chUrl)
                    if (normCh.isBlank()) return@chLoop
                    val matched: MangaChapterEntity? = byNormChUrl[normCh]
                    if (matched != null) {
                        if (!matched.isRead) toMarkIds.add(matched.id)
                        // Remove resolved chapter from pending list so JSON doesn't grow forever
                        if (bucketNorms.remove(normCh)) {
                            bucket.removeAll { normalizeUrl(it) == normCh }
                        }
                    } else if (bucketNorms.add(normCh)) {
                        bucket.add(chUrl)
                    }
                }
                if (bucket.isEmpty()) {
                    pending.remove(normMangaUrl)
                }
                if (toMarkIds.isNotEmpty()) {
                    toMarkIds.chunked(500).forEach { chunk ->
                        mangaDb.chapterDao().setReadStatus(chunk, true)
                    }
                }
            }
        }
        preferences.savePendingReadChaptersJson(gson.toJson(pending))
    }

    private fun normalizeTitle(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return raw.trim().lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), " ").trim()
    }

    private fun normalizeUrl(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val trimmed = raw.trim().substringBefore('#').trimEnd('/')
        return runCatching {
            val u = URI(trimmed)
            if (u.scheme.isNullOrBlank() || u.host.isNullOrBlank()) return@runCatching trimmed.lowercase(Locale.US)
            var host = u.host.lowercase(Locale.US)
            when (host) {
                "asuracomic.net", "www.asuracomic.net", "asura.gg", "www.asurascans.com" -> host = "asurascans.com"
                "www.manganato.com", "chapmanganato.com", "chapmanganato.to", "www.natomanga.com" -> host = "natomanga.com"
            }
            val port = if (u.port > 0 && u.port != 80 && u.port != 443) ":${u.port}" else ""
            val path = (u.rawPath ?: "").trimEnd('/')
            val query = if (!u.rawQuery.isNullOrBlank()) "?${u.rawQuery}" else ""
            "${u.scheme.lowercase(Locale.US)}://$host$port$path$query"
        }.getOrElse { trimmed.lowercase(Locale.US) }
    }

    private fun shortHash(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(16)
    }
}
