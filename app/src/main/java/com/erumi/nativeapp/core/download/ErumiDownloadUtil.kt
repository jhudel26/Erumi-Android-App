package com.erumi.nativeapp.core.download

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.DatabaseProvider
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.scheduler.Requirements
import com.erumi.nativeapp.core.database.AppDatabase
import com.erumi.nativeapp.core.network.ErumiDataSourceFactory
import com.erumi.nativeapp.domain.model.DownloadStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@OptIn(UnstableApi::class)
object ErumiDownloadUtil {

    private const val TAG = "ErumiDownload"
    private const val DOWNLOAD_CONTENT_DIRECTORY = "erumi_downloads"

    private val scopeLock = Any()
    private var scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dbSyncMutex = Mutex()
    private val replacingIds = ConcurrentHashMap.newKeySet<String>()

    private val stateLock = Any()

    @Volatile
    private var databaseProvider: DatabaseProvider? = null

    @Volatile
    private var downloadCache: SimpleCache? = null

    @Volatile
    private var downloadManager: DownloadManager? = null

    @Volatile
    private var downloadExecutor: ExecutorService? = null

    @Volatile
    private var progressPollerJob: Job? = null

    private fun activeScope(): CoroutineScope = synchronized(scopeLock) {
        if (!scope.isActive) {
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        }
        scope
    }

    fun markReplacing(downloadId: String) {
        replacingIds.add(downloadId)
    }

    fun clearReplacing(downloadId: String) {
        replacingIds.remove(downloadId)
    }

    private val mainHandler = Handler(Looper.getMainLooper())

    private fun <T> runOnMainThreadBlocking(block: () -> T): T {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            return block()
        }
        val latch = CountDownLatch(1)
        var result: Result<T>? = null
        mainHandler.post {
            result = runCatching(block)
            latch.countDown()
        }
        if (!latch.await(10, TimeUnit.SECONDS)) {
            throw IllegalStateException("Timed out waiting for DownloadManager on main thread")
        }
        return result!!.getOrThrow()
    }

    private fun postToMainThread(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    fun hasDownload(context: Context, downloadId: String): Boolean {
        return try {
            val manager = getDownloadManager(context)
            runOnMainThreadBlocking {
                manager.currentDownloads.any { it.request.id == downloadId } ||
                    manager.downloadIndex.getDownload(downloadId) != null
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed checking download existence: $downloadId", e)
            false
        }
    }

    private fun startProgressPoller(context: Context, manager: DownloadManager) {
        synchronized(scopeLock) {
            if (progressPollerJob?.isActive == true) return
            val appContext = context.applicationContext
            progressPollerJob = activeScope().launch {
                while (isActive) {
                    val activeDownloads = runCatching {
                        runOnMainThreadBlocking {
                            manager.currentDownloads.filter {
                                it.state == Download.STATE_DOWNLOADING ||
                                    it.state == Download.STATE_QUEUED ||
                                    it.state == Download.STATE_RESTARTING
                            }
                        }
                    }.onFailure {
                        Log.w(TAG, "Stopping progress poller", it)
                    }.getOrNull() ?: break
                    if (activeDownloads.isEmpty()) {
                        break
                    }
                    val db = AppDatabase.getInstance(appContext)
                    dbSyncMutex.withLock {
                        for (download in activeDownloads) {
                            val existing = db.downloadDao().getDownloadById(download.request.id)
                            if (existing != null && existing.status in setOf(
                                    DownloadStatus.COMPLETED,
                                    DownloadStatus.FAILED,
                                    DownloadStatus.PAUSED
                                )
                            ) {
                                continue
                            }
                            val rawProgress = download.percentDownloaded
                            val progress = if (rawProgress >= 0f) rawProgress.toInt().coerceIn(0, 100) else 0
                            val status = when (download.state) {
                                Download.STATE_DOWNLOADING -> DownloadStatus.DOWNLOADING
                                Download.STATE_QUEUED -> DownloadStatus.QUEUED
                                else -> DownloadStatus.PENDING
                            }
                            db.downloadDao().updateProgress(
                                id = download.request.id,
                                status = status,
                                progress = progress,
                                downloadedBytes = download.bytesDownloaded,
                                totalBytes = download.contentLength.coerceAtLeast(0L)
                            )
                        }
                    }
                    delay(1000)
                }
            }
        }
    }

    @Synchronized
    fun getDatabaseProvider(context: Context): DatabaseProvider {
        var provider = databaseProvider
        if (provider == null) {
            provider = StandaloneDatabaseProvider(context.applicationContext)
            databaseProvider = provider
        }
        return provider
    }

    @Synchronized
    fun getDownloadCache(context: Context): SimpleCache {
        var cache = downloadCache
        if (cache == null) {
            val app = context.applicationContext
            val baseDir = app.getExternalFilesDir(null) ?: app.filesDir
            val downloadDir = File(baseDir, DOWNLOAD_CONTENT_DIRECTORY)
            cache = SimpleCache(downloadDir, NoOpCacheEvictor(), getDatabaseProvider(app))
            downloadCache = cache
        }
        return cache
    }

    fun getDownloadManager(context: Context): DownloadManager {
        downloadManager?.let { return it }
        val appContext = context.applicationContext
        val upstreamFactory = ErumiDataSourceFactory()
        val provider = getDatabaseProvider(appContext)
        val cache = getDownloadCache(appContext)
        val executor = Executors.newFixedThreadPool(3)
        // Construct DownloadManager on main thread WITHOUT holding stateLock to prevent deadlocks.
        val created = runOnMainThreadBlocking {
            downloadManager?.let { existing ->
                executor.shutdownNow()
                return@runOnMainThreadBlocking existing
            }
            DownloadManager(
                appContext,
                provider,
                cache,
                upstreamFactory,
                executor
            ).apply {
                maxParallelDownloads = 3
                addListener(object : DownloadManager.Listener {
                    override fun onDownloadChanged(
                        downloadManager: DownloadManager,
                        download: Download,
                        finalException: Exception?
                    ) {
                        val status = when (download.state) {
                            Download.STATE_COMPLETED -> DownloadStatus.COMPLETED
                            Download.STATE_DOWNLOADING -> DownloadStatus.DOWNLOADING
                            Download.STATE_QUEUED -> DownloadStatus.QUEUED
                            Download.STATE_FAILED -> DownloadStatus.FAILED
                            Download.STATE_STOPPED -> DownloadStatus.PAUSED
                            Download.STATE_REMOVING -> return
                            else -> DownloadStatus.PENDING
                        }
                        val rawProg = download.percentDownloaded
                        val progress = if (rawProg >= 0f) rawProg.toInt().coerceIn(0, 100) else 0
                        val downloadedBytes = download.bytesDownloaded
                        val totalBytes = download.contentLength.coerceAtLeast(0L)
                        val errorMsg = if (status == DownloadStatus.FAILED) {
                            finalException?.message?.takeIf { it.isNotBlank() } ?: "Download failed"
                        } else {
                            null
                        }

                        if (finalException != null) {
                            Log.e(TAG, "Download error for ${download.request.id}:", finalException)
                        }

                        activeScope().launch {
                            dbSyncMutex.withLock {
                                val db = AppDatabase.getInstance(appContext)
                                db.downloadDao().updateProgressWithError(
                                    id = download.request.id,
                                    status = status,
                                    progress = progress,
                                    downloadedBytes = downloadedBytes,
                                    totalBytes = totalBytes,
                                    error = errorMsg
                                )
                            }
                        }

                        if (download.state == Download.STATE_DOWNLOADING || download.state == Download.STATE_QUEUED) {
                            startProgressPoller(appContext, downloadManager)
                        }
                    }

                    override fun onDownloadRemoved(
                        downloadManager: DownloadManager,
                        download: Download
                    ) {
                        val id = download.request.id
                        if (replacingIds.remove(id)) {
                            Log.d(TAG, "onDownloadRemoved ignored during replacement: id=$id")
                            return
                        }
                        Log.d(TAG, "onDownloadRemoved: id=$id")
                        activeScope().launch {
                            dbSyncMutex.withLock {
                                val db = AppDatabase.getInstance(appContext)
                                db.downloadDao().deleteDownload(id)
                            }
                        }
                    }
                })
            }
        }
        var shouldShutdownExtra = false
        val winner = synchronized(stateLock) {
            val current = downloadManager
            if (current != null && current !== created) {
                shouldShutdownExtra = true
                current
            } else {
                downloadManager = created
                if (downloadExecutor == null) {
                    downloadExecutor = executor
                } else if (downloadExecutor !== executor) {
                    shouldShutdownExtra = true
                }
                created
            }
        }
        if (shouldShutdownExtra) {
            runCatching { executor.shutdownNow() }
        }
        return winner
    }

    fun updateRequirements(context: Context, wifiOnly: Boolean) {
        val req = if (wifiOnly) {
            Requirements(Requirements.NETWORK_UNMETERED)
        } else {
            Requirements(0)
        }
        try {
            val manager = getDownloadManager(context)
            postToMainThread {
                runCatching { manager.requirements = req }
                    .onFailure { Log.w(TAG, "Failed to update download requirements", it) }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to update download requirements", e)
        }
    }

    fun pauseDownload(context: Context, downloadId: String) {
        try {
            val manager = getDownloadManager(context)
            postToMainThread {
                runCatching {
                    val download = manager.currentDownloads.firstOrNull { it.request.id == downloadId }
                    if (download != null) {
                        manager.setStopReason(downloadId, 1)
                        Log.d(TAG, "Paused download: $downloadId")
                    }
                }.onFailure { Log.e(TAG, "Failed to pause download: $downloadId", it) }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to pause download: $downloadId", e)
        }
    }

    fun resumeDownload(context: Context, downloadId: String) {
        try {
            val manager = getDownloadManager(context)
            postToMainThread {
                runCatching {
                    manager.setStopReason(downloadId, 0)
                    Log.d(TAG, "Resumed download: $downloadId")
                }.onFailure { Log.e(TAG, "Failed to resume download: $downloadId", it) }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to resume download: $downloadId", e)
        }
    }

    fun buildReadOnlyCacheDataSource(context: Context, referer: String? = null): DataSource.Factory {
        val app = context.applicationContext
        val upstreamFactory = ErumiDataSourceFactory(customReferer = referer)
        val cacheFactory = CacheDataSource.Factory()
            .setCache(getDownloadCache(app))
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setCacheWriteDataSinkFactory(null)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        return DefaultDataSource.Factory(app, cacheFactory)
    }

    fun release() {
        synchronized(scopeLock) {
            progressPollerJob?.cancel()
            progressPollerJob = null
            scope.cancel()
        }
        val manager: DownloadManager?
        val executor: ExecutorService?
        val cache: SimpleCache?
        synchronized(stateLock) {
            manager = downloadManager
            downloadManager = null
            executor = downloadExecutor
            downloadExecutor = null
            cache = downloadCache
            downloadCache = null
            databaseProvider = null
        }
        if (manager != null) {
            runCatching { runOnMainThreadBlocking { manager.release() } }
        }
        val terminated = if (executor != null) {
            runCatching {
                executor.shutdownNow()
                executor.awaitTermination(2, TimeUnit.SECONDS)
            }.getOrDefault(false)
        } else {
            true
        }
        if (terminated) {
            runCatching { cache?.release() }
        }
        replacingIds.clear()
    }
}
