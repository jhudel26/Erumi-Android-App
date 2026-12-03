package com.erumi.nativeapp.core.download

import android.content.Context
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
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

@OptIn(UnstableApi::class)
object ErumiDownloadUtil {

    private const val TAG = "ErumiDownload"
    private const val DOWNLOAD_CONTENT_DIRECTORY = "erumi_downloads"

    private val scopeLock = Any()
    private var scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dbSyncMutex = Mutex()
    private val replacingIds = ConcurrentHashMap.newKeySet<String>()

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

    fun hasDownload(context: Context, downloadId: String): Boolean {
        return try {
            val manager = getDownloadManager(context)
            manager.currentDownloads.any { it.request.id == downloadId } ||
                manager.downloadIndex.getDownload(downloadId) != null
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
                    val currentDownloads = manager.currentDownloads
                    val activeDownloads = currentDownloads.filter {
                        it.state == Download.STATE_DOWNLOADING ||
                            it.state == Download.STATE_QUEUED ||
                            it.state == Download.STATE_RESTARTING
                    }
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
                            val status = if (download.state == Download.STATE_DOWNLOADING) {
                                DownloadStatus.DOWNLOADING
                            } else {
                                DownloadStatus.PENDING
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

    @Synchronized
    fun getDownloadManager(context: Context): DownloadManager {
        var manager = downloadManager
        if (manager == null) {
            val appContext = context.applicationContext
            val upstreamFactory = ErumiDataSourceFactory()
            val executor = Executors.newFixedThreadPool(3).also { downloadExecutor = it }
            manager = DownloadManager(
                appContext,
                getDatabaseProvider(appContext),
                getDownloadCache(appContext),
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
                            Download.STATE_FAILED -> DownloadStatus.FAILED
                            Download.STATE_STOPPED -> DownloadStatus.PAUSED
                            else -> DownloadStatus.PENDING
                        }
                        val rawProg = download.percentDownloaded
                        val progress = if (rawProg >= 0f) rawProg.toInt().coerceIn(0, 100) else 0
                        val downloadedBytes = download.bytesDownloaded
                        val totalBytes = download.contentLength.coerceAtLeast(0L)

                        if (finalException != null) {
                            Log.e(TAG, "Download error for ${download.request.id}:", finalException)
                        }

                        activeScope().launch {
                            dbSyncMutex.withLock {
                                val db = AppDatabase.getInstance(appContext)
                                db.downloadDao().updateProgress(
                                    id = download.request.id,
                                    status = status,
                                    progress = progress,
                                    downloadedBytes = downloadedBytes,
                                    totalBytes = totalBytes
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
            downloadManager = manager
        }
        return manager
    }

    fun updateRequirements(context: Context, wifiOnly: Boolean) {
        val req = if (wifiOnly) {
            Requirements(Requirements.NETWORK_UNMETERED)
        } else {
            Requirements(0)
        }
        try {
            getDownloadManager(context).requirements = req
        } catch (e: Exception) {
            Log.w(TAG, "Failed to update download requirements", e)
        }
    }

    fun pauseDownload(context: Context, downloadId: String) {
        try {
            val downloadManager = getDownloadManager(context)
            val download = downloadManager.currentDownloads.firstOrNull { it.request.id == downloadId }
            if (download != null) {
                downloadManager.setStopReason(downloadId, 1)
                Log.d(TAG, "Paused download: $downloadId")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to pause download: $downloadId", e)
        }
    }

    fun resumeDownload(context: Context, downloadId: String) {
        try {
            val downloadManager = getDownloadManager(context)
            downloadManager.setStopReason(downloadId, 0)
            Log.d(TAG, "Resumed download: $downloadId")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to resume download: $downloadId", e)
        }
    }

    fun getDownloadState(context: Context, downloadId: String): Int? {
        return try {
            val downloadManager = getDownloadManager(context)
            downloadManager.currentDownloads.firstOrNull { it.request.id == downloadId }?.state
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get download state: $downloadId", e)
            null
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

    @Synchronized
    fun release() {
        progressPollerJob?.cancel()
        progressPollerJob = null
        synchronized(scopeLock) {
            scope.cancel()
        }
        runCatching { downloadManager?.release() }
        downloadManager = null
        runCatching { downloadExecutor?.shutdownNow() }
        downloadExecutor = null
        runCatching { downloadCache?.release() }
        downloadCache = null
        databaseProvider = null
        replacingIds.clear()
    }
}
