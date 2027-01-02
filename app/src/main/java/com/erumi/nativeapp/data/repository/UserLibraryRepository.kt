package com.erumi.nativeapp.data.repository

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import androidx.annotation.OptIn
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import com.erumi.nativeapp.core.database.AppDatabase
import com.erumi.nativeapp.core.database.entity.*
import com.erumi.nativeapp.core.download.ErumiDownloadService
import com.erumi.nativeapp.core.download.ErumiDownloadUtil
import com.erumi.nativeapp.core.network.StreamRefererRegistry
import com.erumi.nativeapp.domain.model.Anime
import com.erumi.nativeapp.domain.model.DownloadItem
import com.erumi.nativeapp.domain.model.DownloadStatus
import com.erumi.nativeapp.domain.model.WatchProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import okhttp3.Request
import com.erumi.nativeapp.core.network.ApiClient
import com.erumi.nativeapp.domain.model.SubtitleTrack

class UserLibraryRepository(
    private val context: Context,
    private val db: AppDatabase = AppDatabase.getInstance(context),
    private val gson: com.google.gson.Gson = com.google.gson.Gson()
) {
    private fun resolveSubsRootDir(): File {
        val base = context.applicationContext.getExternalFilesDir(null) ?: context.applicationContext.filesDir
        return File(base, "erumi_subtitles")
    }

    private fun safeDownloadKey(downloadId: String): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(downloadId.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(32)
    }

    private fun readOfflineSubtitles(downloadId: String): List<SubtitleTrack> {
        val subsRoot = resolveSubsRootDir()
        val subsRootCanon = runCatching { subsRoot.canonicalPath }.getOrNull()
        val perIdJson = File(File(subsRoot, safeDownloadKey(downloadId)), "subs.json")
        val safeLegacyName = "${downloadId.replace(Regex("[^a-zA-Z0-9._-]"), "_")}_subs.json"
        val legacyJson = File(subsRoot, safeLegacyName)
        val legacyValid = subsRootCanon != null &&
            runCatching { legacyJson.canonicalPath.startsWith(subsRootCanon + File.separator) }.getOrDefault(false)
        val target = when {
            perIdJson.exists() -> perIdJson
            legacyValid && legacyJson.exists() -> legacyJson
            else -> return emptyList()
        }
        return try {
            val type = object : com.google.gson.reflect.TypeToken<List<SubtitleTrack>>() {}.type
            val tracks = gson.fromJson<List<SubtitleTrack>>(target.readText(Charsets.UTF_8), type) ?: emptyList()
            tracks.filter { track ->
                val uri = Uri.parse(track.url)
                if (uri.scheme == "file") {
                    uri.path?.let { File(it).exists() } == true
                } else {
                    true
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    // ── Watch History ──
    val watchHistoryFlow: Flow<List<WatchProgress>> = db.watchHistoryDao().getAllHistoryFlow().map { list ->
        list.map {
            WatchProgress(
                animeId = it.animeId,
                animeTitle = it.animeTitle,
                poster = it.poster,
                episodeNumber = it.episodeNumber,
                positionMs = it.positionMs,
                durationMs = it.durationMs,
                updatedAt = it.watchedAt
            )
        }
    }

    suspend fun saveWatchProgress(
        animeId: String,
        animeTitle: String,
        poster: String?,
        episodeNumber: Int,
        positionMs: Long,
        durationMs: Long
    ) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val historyId = "${animeId}_$episodeNumber"

        // Don't overwrite an existing valid poster with null or blank
        val resolvedPoster = if (!poster.isNullOrBlank()) {
            poster
        } else {
            getPosterForAnime(animeId)
        }

        val existingHistory = db.watchHistoryDao().getHistoryForAnime(animeId)
            .firstOrNull { it.episodeNumber == episodeNumber }
        // Preserve substantial existing watch progress if a brief accidental reopen reports < 5s
        val effectivePositionMs = if (
            positionMs < 5_000L &&
            existingHistory != null &&
            existingHistory.positionMs > positionMs
        ) {
            existingHistory.positionMs
        } else {
            positionMs
        }
        val effectiveDurationMs = if (durationMs > 0L) durationMs else (existingHistory?.durationMs ?: 0L)

        db.withTransaction {
            db.watchHistoryDao().upsertHistory(
                WatchHistoryEntity(
                    id = historyId,
                    animeId = animeId,
                    animeTitle = animeTitle,
                    poster = resolvedPoster,
                    episodeNumber = episodeNumber,
                    positionMs = effectivePositionMs,
                    durationMs = effectiveDurationMs,
                    watchedAt = now
                )
            )

            // Only put in Continue Watching if not completed (e.g. less than 95% watched)
            val isFinished = effectiveDurationMs > 0 && (effectivePositionMs.toFloat() / effectiveDurationMs.toFloat()) >= 0.95f
            if (!isFinished && effectivePositionMs > 5_000) {
                db.continueWatchingDao().upsertContinueWatching(
                    ContinueWatchingEntity(
                        animeId = animeId,
                        animeTitle = animeTitle,
                        poster = resolvedPoster,
                        episodeNumber = episodeNumber,
                        positionMs = effectivePositionMs,
                        durationMs = effectiveDurationMs,
                        updatedAt = now
                    )
                )
            } else if (isFinished) {
                db.continueWatchingDao().removeByAnimeId(animeId)
            }
        }
    }

    suspend fun getPosterForAnime(animeId: String): String? = withContext(Dispatchers.IO) {
        val cwPoster = db.continueWatchingDao().getByAnimeId(animeId)?.poster
        if (!cwPoster.isNullOrBlank()) return@withContext cwPoster

        val histPoster = db.watchHistoryDao().getHistoryForAnime(animeId).firstOrNull { !it.poster.isNullOrBlank() }?.poster
        if (!histPoster.isNullOrBlank()) return@withContext histPoster

        val dlPoster = db.downloadDao().getDownloadByAnimeId(animeId)
            ?.takeIf { !it.poster.isNullOrBlank() }?.poster
        if (!dlPoster.isNullOrBlank()) return@withContext dlPoster

        val animePoster = db.animeDao().getAnimeById(animeId)?.poster
        if (!animePoster.isNullOrBlank()) return@withContext animePoster

        null
    }

    suspend fun updateContinueWatchingPoster(animeId: String, poster: String) = withContext(Dispatchers.IO) {
        if (poster.isBlank()) return@withContext
        db.continueWatchingDao().updatePosterIfMissing(animeId, poster)
        db.watchHistoryDao().updatePosterIfMissing(animeId, poster)
    }

    suspend fun removeContinueWatching(animeId: String) = withContext(Dispatchers.IO) {
        db.continueWatchingDao().removeByAnimeId(animeId)
    }

    /**
     * Removes one watch-history row and, when Continue Watching points at the same
     * anime + episode, clears that shelf entry so Home stays in sync.
     */
    suspend fun deleteHistoryEntry(animeId: String, episodeNumber: Int) = withContext(Dispatchers.IO) {
        val historyId = "${animeId}_$episodeNumber"
        db.withTransaction {
            db.watchHistoryDao().deleteById(historyId)
            val continueItem = db.continueWatchingDao().getByAnimeId(animeId)
            if (continueItem != null && continueItem.episodeNumber == episodeNumber) {
                db.continueWatchingDao().removeByAnimeId(animeId)
            }
        }
    }

    suspend fun clearHistory() = withContext(Dispatchers.IO) {
        db.withTransaction {
            db.watchHistoryDao().clearAllHistory()
            // Home "Continue Watching" is fed by a separate table; clear it with history.
            db.continueWatchingDao().clearAll()
        }
    }

    // ── Continue Watching Shelf ──
    val continueWatchingFlow: Flow<List<WatchProgress>> = db.continueWatchingDao().getContinueWatchingFlow().map { list ->
        list.map {
            WatchProgress(
                animeId = it.animeId,
                animeTitle = it.animeTitle,
                poster = it.poster,
                episodeNumber = it.episodeNumber,
                positionMs = it.positionMs,
                durationMs = it.durationMs,
                updatedAt = it.updatedAt
            )
        }
    }

    // ── Watchlist ──
    val watchlistFlow: Flow<List<Anime>> = db.watchlistDao().getWatchlistFlow().map { list ->
        list.map {
            Anime(
                id = it.animeId,
                title = it.title,
                poster = it.poster,
                banner = it.banner,
                releaseYear = it.releaseYear,
                score = it.score,
                status = it.status,
                format = it.format
            )
        }
    }

    fun isInWatchlistFlow(animeId: String): Flow<Boolean> = db.watchlistDao().isInWatchlistFlow(animeId)

    suspend fun toggleWatchlist(anime: Anime) = withContext(Dispatchers.IO) {
        db.withTransaction {
            val exists = db.watchlistDao().isInWatchlist(anime.id)
            if (exists) {
                db.watchlistDao().removeFromWatchlist(anime.id)
            } else {
                db.watchlistDao().insertWatchlist(
                    WatchlistEntity(
                        animeId = anime.id,
                        title = anime.title,
                        poster = anime.poster,
                        banner = anime.banner,
                        releaseYear = anime.releaseYear,
                        score = anime.score,
                        status = anime.status,
                        format = anime.format
                    )
                )
            }
        }
    }

    // ── Search History ──
    val recentSearchesFlow: Flow<List<String>> = db.searchHistoryDao().getRecentSearchesFlow().map { list ->
        list.map { it.query }
    }

    suspend fun addSearchQuery(query: String) = withContext(Dispatchers.IO) {
        if (query.isNotBlank()) {
            db.searchHistoryDao().insertSearch(SearchHistoryEntity(query.trim()))
        }
    }

    suspend fun removeSearchQuery(query: String) = withContext(Dispatchers.IO) {
        db.searchHistoryDao().deleteSearch(query)
    }

    suspend fun clearAllSearches() = withContext(Dispatchers.IO) {
        db.searchHistoryDao().clearAllSearches()
    }

    // ── Downloads ──
    private fun com.erumi.nativeapp.core.database.entity.DownloadEntity.toDownloadItem(
        subtitles: List<SubtitleTrack> = emptyList()
    ): DownloadItem = DownloadItem(
        id = id,
        animeId = animeId,
        animeTitle = animeTitle,
        episodeNumber = episodeNumber,
        poster = poster,
        streamUrl = streamUrl,
        localFilePath = localFilePath,
        status = status,
        progress = progress,
        downloadedBytes = downloadedBytes,
        totalBytes = totalBytes,
        error = error,
        subtitles = subtitles
    )

    val downloadsFlow: Flow<List<DownloadItem>> = db.downloadDao().getAllDownloadsFlow().map { list ->
        list.map { it.toDownloadItem() }
    }

    @OptIn(UnstableApi::class)
    suspend fun startDownload(
        animeId: String,
        animeTitle: String,
        poster: String?,
        episodeNumber: Int,
        streamUrl: String,
        referer: String? = null,
        subtitles: List<SubtitleTrack> = emptyList()
    ) = withContext(Dispatchers.IO) {
        val downloadId = "${animeId}_$episodeNumber"
        android.util.Log.d("ErumiDownload", "startDownload called for $downloadId, url=$streamUrl, referer=$referer")

        // 1. Register the referer in the global registry BEFORE queueing the download,
        //    so the OkHttp interceptor can inject the correct Referer/Origin for every request.
        if (!referer.isNullOrBlank()) {
            StreamRefererRegistry.register(streamUrl, referer)
            StreamRefererRegistry.register(downloadId, referer)
        }

        // 2. Clear any stale Media3 download entry only if one exists in Media3's index.
        val isReplacing = ErumiDownloadUtil.hasDownload(context, downloadId)
        if (isReplacing) {
            ErumiDownloadUtil.markReplacing(downloadId)
            try {
                DownloadService.sendRemoveDownload(
                    context,
                    ErumiDownloadService::class.java,
                    downloadId,
                    false
                )
                android.util.Log.d("ErumiDownload", "Sent remove for $downloadId (stale cleanup)")
            } catch (e: Exception) {
                ErumiDownloadUtil.clearReplacing(downloadId)
                android.util.Log.d("ErumiDownload", "Remove stale cleanup skipped: ${e.message}")
            }
        }

        // 3-4. Wipe stale Room record and insert fresh PENDING record atomically.
        val entity = DownloadEntity(
            id = downloadId,
            animeId = animeId,
            animeTitle = animeTitle,
            episodeNumber = episodeNumber,
            poster = poster,
            streamUrl = streamUrl,
            localFilePath = null,
            status = DownloadStatus.PENDING,
            progress = 0
        )
        db.withTransaction {
            db.downloadDao().deleteDownload(downloadId)
            db.downloadDao().insertOrUpdateDownload(entity)
        }

        // 4b. Prepare subtitle dir (clean stale dir first); fetch subtitles asynchronously so slow hosts never block video queueing.
        val subDir = File(resolveSubsRootDir(), safeDownloadKey(downloadId))
        if (subDir.exists()) {
            runCatching { subDir.deleteRecursively() }
        }

        // 5. Queue the download with Media3 immediately (validate scheme first).
        val validScheme = streamUrl.startsWith("https://", ignoreCase = true) ||
            streamUrl.startsWith("http://", ignoreCase = true)
        var enqueued = false
        try {
            if (!validScheme) {
                throw IllegalArgumentException("Unsupported stream URL scheme")
            }
            val mimeType = if (streamUrl.contains("m3u8", ignoreCase = true)) {
                MimeTypes.APPLICATION_M3U8
            } else {
                MimeTypes.VIDEO_MP4
            }
            val downloadRequest = DownloadRequest.Builder(downloadId, Uri.parse(streamUrl))
                .setMimeType(mimeType)
                .build()
            DownloadService.sendAddDownload(
                context,
                ErumiDownloadService::class.java,
                downloadRequest,
                true
            )
            enqueued = true
            android.util.Log.d("ErumiDownload", "sendAddDownload OK for $downloadId")
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) {
                if (isReplacing) ErumiDownloadUtil.clearReplacing(downloadId)
                throw e
            }
            ErumiDownloadUtil.clearReplacing(downloadId)
            android.util.Log.e("ErumiDownload", "sendAddDownload FAILED for $downloadId", e)
            if (db.downloadDao().getDownloadById(downloadId) != null) {
                db.downloadDao().insertOrUpdateDownload(
                    entity.copy(status = DownloadStatus.FAILED, error = e.message)
                )
            }
        }

        try {
            if (enqueued && subtitles.isNotEmpty()) {
                if (!subDir.exists()) subDir.mkdirs()

                val maxSubBytes = 2L * 1024L * 1024L
                val localSubs = kotlinx.coroutines.withTimeoutOrNull(15_000L) {
                    coroutineScope {
                        subtitles.mapIndexed { idx, sub ->
                            async {
                                try {
                                    val req = Request.Builder()
                                        .url(sub.url)
                                        .header("User-Agent", com.erumi.nativeapp.core.common.Constants.USER_AGENT)
                                        .apply {
                                            if (!referer.isNullOrBlank()) header("Referer", referer)
                                        }
                                        .build()
                                    val body = ApiClient.mediaOkHttpClient.newCall(req).execute().use { resp ->
                                        if (!resp.isSuccessful) {
                                            null
                                        } else {
                                            val rb = resp.body ?: return@use null
                                            if (rb.contentLength() > maxSubBytes) return@use null
                                            rb.byteStream().use bodyStream@{ input ->
                                                val out = java.io.ByteArrayOutputStream()
                                                val buf = ByteArray(4096)
                                                var total = 0L
                                                while (true) {
                                                    val r = input.read(buf)
                                                    if (r == -1) break
                                                    total += r
                                                    if (total > maxSubBytes) return@bodyStream null
                                                    out.write(buf, 0, r)
                                                }
                                                out.toString(Charsets.UTF_8.name())
                                            }
                                        }
                                    }
                                    if (!body.isNullOrBlank()) {
                                        val safeLang = sub.language.ifBlank { "und" }.replace(Regex("[^a-zA-Z0-9_-]"), "_")
                                        val subFile = File(subDir, "${safeLang}_$idx.vtt")
                                        subFile.writeText(body, Charsets.UTF_8)
                                        SubtitleTrack(
                                            label = sub.label,
                                            url = Uri.fromFile(subFile).toString(),
                                            language = sub.language
                                        )
                                    } else null
                                } catch (e: Exception) {
                                    if (e is kotlinx.coroutines.CancellationException) throw e
                                    android.util.Log.e("ErumiDownload", "Failed to download offline subtitle: ${sub.url}", e)
                                    null
                                }
                            }
                        }.awaitAll().filterNotNull()
                    }
                }.orEmpty()

                if (localSubs.isNotEmpty() && db.downloadDao().getDownloadById(downloadId) != null) {
                    runCatching {
                        val jsonFile = File(subDir, "subs.json")
                        jsonFile.writeText(gson.toJson(localSubs), Charsets.UTF_8)
                        android.util.Log.d("ErumiDownload", "Saved ${localSubs.size} offline subtitles for $downloadId")
                    }.onFailure {
                        android.util.Log.e("ErumiDownload", "Failed to persist subs.json for $downloadId", it)
                    }
                }
            }

            // Guard against stale replacing flag if onDownloadRemoved never fired; delay clearing to win against async remove callback.
            if (enqueued && isReplacing) {
                kotlinx.coroutines.delay(5_000L)
            }
        } finally {
            if (isReplacing) {
                ErumiDownloadUtil.clearReplacing(downloadId)
            }
        }
    }

    /** Delete only the Room record (Media3 state untouched). */
    suspend fun getDownloadByEpisode(animeTitle: String, episodeNumber: Int): DownloadItem? = withContext(Dispatchers.IO) {
        val entity = db.downloadDao().getDownloadByEpisode(animeTitle, episodeNumber) ?: return@withContext null
        entity.toDownloadItem(readOfflineSubtitles(entity.id))
    }

    suspend fun getDownloadById(id: String): DownloadItem? = withContext(Dispatchers.IO) {
        val entity = db.downloadDao().getDownloadById(id) ?: return@withContext null
        entity.toDownloadItem(readOfflineSubtitles(entity.id))
    }

    @OptIn(UnstableApi::class)
    suspend fun deleteDownload(id: String) = withContext(Dispatchers.IO) {
        val existing = db.downloadDao().getDownloadById(id)
        db.downloadDao().deleteDownload(id)
        StreamRefererRegistry.unregister(id)
        existing?.streamUrl?.let { StreamRefererRegistry.unregister(it) }
        if (ErumiDownloadUtil.hasDownload(context, id)) {
            try {
                DownloadService.sendRemoveDownload(
                    context,
                    ErumiDownloadService::class.java,
                    id,
                    true
                )
            } catch (_: Exception) {
                // Ignored
            }
        }

        // Clean up offline subtitle files from storage (exact directory + exact legacy files)
        try {
            val subsRoot = resolveSubsRootDir()
            File(subsRoot, safeDownloadKey(id)).deleteRecursively()
            if (subsRoot.exists()) {
                val safeLegacyPrefix = "${id}_"
                subsRoot.listFiles()?.forEach { file ->
                    if (file.isFile && file.name.startsWith(safeLegacyPrefix)) {
                        // Ensure prefix belongs to exact episode (not _1 matching _10)
                        val suffix = file.name.removePrefix(safeLegacyPrefix)
                        if (!suffix.firstOrNull()?.isDigit().let { it == true }) {
                            file.delete()
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Ignored
        }
    }

    @OptIn(UnstableApi::class)
    suspend fun pauseDownload(id: String) = withContext(Dispatchers.IO) {
        try {
            ErumiDownloadUtil.pauseDownload(context, id)
            db.downloadDao().updateStatus(id, DownloadStatus.PAUSED)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.e("UserLibraryRepo", "Failed to pause download: $id", e)
        }
    }

    @OptIn(UnstableApi::class)
    suspend fun resumeDownload(id: String) = withContext(Dispatchers.IO) {
        try {
            ErumiDownloadUtil.resumeDownload(context, id)
            db.downloadDao().updateStatus(id, DownloadStatus.PENDING)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.e("UserLibraryRepo", "Failed to resume download: $id", e)
        }
    }

    suspend fun pauseAllDownloads() = withContext(Dispatchers.IO) {
        try {
            val activeDownloads = db.downloadDao().getDownloadsByStatus(
                listOf(DownloadStatus.DOWNLOADING, DownloadStatus.PENDING, DownloadStatus.QUEUED)
            )
            activeDownloads.forEach { download ->
                pauseDownload(download.id)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.e("UserLibraryRepo", "Failed to pause all downloads", e)
        }
    }

    suspend fun resumeAllDownloads() = withContext(Dispatchers.IO) {
        try {
            val pausedDownloads = db.downloadDao().getDownloadsByStatus(
                listOf(DownloadStatus.PAUSED)
            )
            pausedDownloads.forEach { download ->
                resumeDownload(download.id)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.e("UserLibraryRepo", "Failed to resume all downloads", e)
        }
    }

    suspend fun getActiveDownloadCount(): Int = withContext(Dispatchers.IO) {
        try {
            db.downloadDao().countDownloadsByStatus(
                listOf(DownloadStatus.DOWNLOADING, DownloadStatus.PENDING, DownloadStatus.QUEUED)
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            0
        }
    }
}
