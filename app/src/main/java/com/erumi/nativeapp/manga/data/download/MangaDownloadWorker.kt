package com.erumi.nativeapp.manga.data.download

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.erumi.nativeapp.ErumiApplication
import com.erumi.nativeapp.manga.data.local.MangaDatabase
import com.erumi.nativeapp.manga.data.sources.MangaHttpClient
import com.erumi.nativeapp.manga.domain.models.MangaDownloadStatus
import com.erumi.nativeapp.manga.domain.models.MangaResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class MangaDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    private val db = MangaDatabase.getInstance(appContext)
    private val sources = ErumiApplication.container(appContext).mangaSourceManager
    private val progressMutex = Mutex()
    private var maxWrittenProgress = 0

    override suspend fun doWork(): Result {
        val downloadId = inputData.getString(KEY_DOWNLOAD_ID) ?: return Result.failure()
        val entity = db.downloadDao().get(downloadId) ?: return Result.failure()

        val safeMangaDir = safeSegment(entity.mangaId)
        val safeChapterDir = sha256Prefix(entity.chapterId)
        val downloadsRoot = File(applicationContext.filesDir, "manga_downloads")
        val dir = File(downloadsRoot, "$safeMangaDir/$safeChapterDir")
        if (!dir.canonicalPath.startsWith(downloadsRoot.canonicalPath + File.separator)) {
            return fail(downloadId, "Invalid download path", null)
        }
        if (!dir.exists() && !dir.mkdirs()) {
            return fail(downloadId, "Unable to create download directory", null)
        }

        try {
            db.downloadDao().updateStatus(
                id = downloadId,
                status = MangaDownloadStatus.DOWNLOADING.name,
                progress = 0,
                error = null,
                localDir = dir.absolutePath
            )

            val source = sources.get(entity.sourceId)
                ?: return fail(downloadId, "Source unavailable: ${entity.sourceId}", dir.absolutePath)

            val pages = when (val result = source.getChapterPages(entity.chapterUrl)) {
                is MangaResult.Success -> result.data
                is MangaResult.Error -> {
                    if (isStopped) return markCancelled(downloadId, 0, dir.absolutePath)
                    val altUrl = if (entity.chapterUrl.endsWith("/")) {
                        entity.chapterUrl.dropLast(1)
                    } else {
                        "${entity.chapterUrl}/"
                    }
                    when (val retryResult = source.getChapterPages(altUrl)) {
                        is MangaResult.Success -> retryResult.data
                        is MangaResult.Error -> return fail(downloadId, retryResult.message, dir.absolutePath)
                    }
                }
            }

            if (pages.isEmpty()) {
                return fail(downloadId, "No pages available to download", dir.absolutePath)
            }

            val semaphore = Semaphore(4)
            val completedCount = AtomicInteger(0)
            val anyFailed = AtomicBoolean(false)
            val existingPages = java.util.concurrent.ConcurrentHashMap<Int, File>()
            dir.listFiles()?.forEach { f ->
                if (f.isFile && !f.name.endsWith(".tmp") && f.length() > 0L) {
                    val idx = f.name.substringBefore('.').toIntOrNull()
                    if (idx != null && idx in pages.indices) {
                        existingPages[idx] = f
                    } else if (idx != null) {
                        // Clean up stale extra pages from a previous larger download
                        runCatching { f.delete() }
                    }
                }
            }

            coroutineScope {
                pages.mapIndexed { index, page ->
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            if (isStopped || anyFailed.get()) return@withPermit
                            val existing = existingPages[index]
                            if (existing == null || existing.length() == 0L) {
                                val ok = downloadImage(page.imageUrl, dir, index, entity.chapterUrl)
                                if (!ok) {
                                    anyFailed.set(true)
                                    return@withPermit
                                }
                                findDownloadedPage(dir, index)?.let { existingPages[index] = it }
                            }
                            val done = completedCount.incrementAndGet()
                            val progress = ((done * 100) / pages.size).coerceIn(0, 100)
                            val shouldReport = progressMutex.withLock {
                                if (progress > maxWrittenProgress) {
                                    maxWrittenProgress = progress
                                    db.downloadDao().updateStatus(
                                        downloadId,
                                        MangaDownloadStatus.DOWNLOADING.name,
                                        progress,
                                        null,
                                        dir.absolutePath
                                    )
                                    true
                                } else {
                                    false
                                }
                            }
                            if (shouldReport) {
                                setProgress(workDataOf("progress" to progress))
                            }
                        }
                    }
                }.awaitAll()
            }

            val pct = ((completedCount.get() * 100) / pages.size).coerceIn(0, 100)
            if (isStopped) {
                return markCancelled(downloadId, pct, dir.absolutePath)
            }

            if (anyFailed.get()) {
                return fail(downloadId, "Failed downloading chapter pages", dir.absolutePath, pct)
            }

            val missing = pages.indices.any { index ->
                val f = existingPages[index] ?: findDownloadedPage(dir, index)
                f == null || f.length() == 0L
            }
            if (missing) {
                return fail(downloadId, "Downloaded chapter failed validation", dir.absolutePath, pct)
            }

            db.downloadDao().updateStatus(
                downloadId,
                MangaDownloadStatus.COMPLETED.name,
                100,
                null,
                dir.absolutePath
            )
            return Result.success()
        } catch (e: CancellationException) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                runCatching {
                    markCancelled(downloadId, maxWrittenProgress, dir.absolutePath)
                }
            }
            throw e
        }
    }

    private suspend fun markCancelled(downloadId: String, progress: Int, localDir: String?): Result {
        db.downloadDao().updateStatus(
            downloadId,
            MangaDownloadStatus.CANCELLED.name,
            progress,
            "Cancelled",
            localDir
        )
        return Result.failure()
    }

    private fun findDownloadedPage(dir: File, index: Int): File? {
        val prefix = "%03d.".format(index)
        return dir.listFiles()?.firstOrNull { it.isFile && it.name.startsWith(prefix) && !it.name.endsWith(".tmp") }
    }

    private fun downloadImage(url: String, dir: File, index: Int, referer: String): Boolean {
        if (!url.startsWith("https://", ignoreCase = true) && !url.startsWith("http://", ignoreCase = true)) {
            return false
        }
        repeat(3) { attempt ->
            if (isStopped) return false
            if (downloadImageOnce(url, dir, index, referer)) return true
            if (attempt < 2 && !isStopped) {
                runCatching { Thread.sleep(500L * (attempt + 1)) }
            }
        }
        return false
    }

    private fun downloadImageOnce(url: String, dir: File, index: Int, referer: String): Boolean {
        val tmpFile = File(dir, "%03d.tmp".format(index))
        return runCatching {
            val resolvedReferer = MangaHttpClient.refererForImageUrl(url) ?: referer
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", MangaHttpClient.userAgentForImageUrl(url))
                .header("Accept", "image/avif,image/webp,image/apng,image/svg+xml,image/*,*/*;q=0.8")
                .header("Referer", resolvedReferer)
                .build()
            MangaHttpClient.client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return false
                val contentType = response.header("Content-Type")?.lowercase(Locale.US).orEmpty()
                if (contentType.isNotBlank() && !contentType.startsWith("image/") && !contentType.contains("octet-stream")) {
                    return false
                }
                val body = response.body ?: return false
                val cleanUrlPath = url.substringBefore('?').substringBefore('#').lowercase(Locale.US)
                val ext = when {
                    contentType.contains("webp") || cleanUrlPath.endsWith(".webp") -> "webp"
                    contentType.contains("png") || cleanUrlPath.endsWith(".png") -> "png"
                    contentType.contains("gif") || cleanUrlPath.endsWith(".gif") -> "gif"
                    contentType.contains("avif") || cleanUrlPath.endsWith(".avif") -> "avif"
                    else -> "jpg"
                }
                val outFile = File(dir, "%03d.$ext".format(index))
                var totalBytes = 0L
                body.byteStream().use { input ->
                    tmpFile.outputStream().use { output ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            if (isStopped) {
                                tmpFile.delete()
                                return false
                            }
                            val read = input.read(buf)
                            if (read == -1) break
                            output.write(buf, 0, read)
                            totalBytes += read
                        }
                        output.flush()
                    }
                }
                if (totalBytes <= 0L) {
                    tmpFile.delete()
                    return false
                }
                if (outFile.exists()) outFile.delete()
                if (!tmpFile.renameTo(outFile)) {
                    tmpFile.delete()
                    return false
                }
                true
            }
        }.getOrElse {
            runCatching { tmpFile.delete() }
            false
        }
    }

    private suspend fun fail(downloadId: String, message: String, localDir: String?, progress: Int = 0): Result {
        db.downloadDao().updateStatus(
            downloadId,
            MangaDownloadStatus.FAILED.name,
            progress.coerceIn(0, 100),
            message,
            localDir
        )
        return Result.failure()
    }

    private fun safeSegment(raw: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(80)
        return if (cleaned.isBlank() || cleaned == "." || cleaned == "..") "manga" else cleaned
    }

    private fun sha256Prefix(raw: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }.take(24)
    }

    companion object {
        const val KEY_DOWNLOAD_ID = "download_id"
    }
}
