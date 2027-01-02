package com.erumi.nativeapp.core.notifications

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.erumi.nativeapp.ErumiApplication
import com.erumi.nativeapp.core.database.AppDatabase
import com.erumi.nativeapp.manga.data.local.MangaDatabase
import com.erumi.nativeapp.manga.domain.models.MangaLibraryStatus
import com.erumi.nativeapp.manga.domain.models.MangaResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.util.concurrent.TimeUnit

class LibraryUpdateWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = ErumiApplication.container(applicationContext)
        val prefs = container.libraryUpdatePreferences
        val appDb = AppDatabase.getInstance(applicationContext)
        val mangaDb = MangaDatabase.getInstance(applicationContext)

        val known = prefs.getKnownState()
        val updates = mutableListOf<LibraryUpdateItem>()

        // 1. Check ongoing/active anime in Watchlist
        val watchlist = runCatching { appDb.watchlistDao().getAll() }.getOrDefault(emptyList())
        for (anime in watchlist) {
            if (isStopped) break
            if (!LibraryUpdateEvaluator.isCheckableAnimeStatus(anime.status)) continue
            try {
                val episodes = container.animeRepository.getEpisodes(anime.title)
                val currentCount = episodes.size
                if (currentCount <= 0) continue
                val key = "anime:${anime.animeId}"
                val prevCount = known[key]?.toInt()
                if (LibraryUpdateEvaluator.shouldNotifyEpisodeUpdate(prevCount, currentCount)) {
                    val diff = currentCount - (prevCount ?: 0)
                    val label = if (diff == 1) {
                        "Episode $currentCount available"
                    } else {
                        "$diff new episodes (up to Ep $currentCount)"
                    }
                    updates.add(
                        LibraryUpdateItem(
                            mediaType = "anime",
                            key = key,
                            title = anime.title,
                            subtitle = label,
                            navTarget = anime.title
                        )
                    )
                }
                known[key] = currentCount.toDouble()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Anime update check skipped for ${anime.title}: ${e.message}")
            }
            delay(350L)
        }

        // 2. Check Reading / Plan-to-Read manhua & manga in Library
        val library = runCatching { mangaDb.libraryDao().getAll() }.getOrDefault(emptyList())
        val checkableManga = library.filter {
            it.status == MangaLibraryStatus.READING.name || it.status == MangaLibraryStatus.PLAN_TO_READ.name
        }
        for (item in checkableManga) {
            if (isStopped) break
            try {
                val cachedUrl = container.mangaRepository.getCachedMangaUrl(item.mangaId) ?: item.mangaId
                val result = container.mangaRepository.getChapters(
                    mangaUrl = cachedUrl,
                    mangaId = item.mangaId,
                    forceRefresh = true
                )
                if (result is MangaResult.Success && result.data.isNotEmpty()) {
                    val latest = result.data.maxOfOrNull {
                        it.number ?: LibraryUpdateEvaluator.parseChapterBaseline(it.name) ?: -1f
                    }?.takeIf { it >= 0f }
                    val key = "manga:${item.mangaId}"
                    val prevLatest = known[key]?.toFloat()
                    if (LibraryUpdateEvaluator.shouldNotifyChapterUpdate(prevLatest, latest)) {
                        val formatted = latest?.let { n ->
                            if (n % 1f == 0f) n.toInt().toString() else n.toString()
                        }.orEmpty()
                        updates.add(
                            LibraryUpdateItem(
                                mediaType = "manga",
                                key = key,
                                title = item.title,
                                subtitle = if (formatted.isNotBlank()) "Chapter $formatted available" else "New chapter available",
                                navTarget = cachedUrl.ifBlank { item.mangaId }
                            )
                        )
                    }
                    if (latest != null) {
                        known[key] = latest.toDouble()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Manga update check skipped for ${item.title}: ${e.message}")
            }
            delay(350L)
        }

        val nowMs = System.currentTimeMillis()
        prefs.saveKnownState(known)
        prefs.recordCheckedAt(nowMs)

        if (updates.isNotEmpty()) {
            prefs.appendNotifications(updates, nowMs)
            LibraryUpdateNotifier.notifyUpdates(applicationContext, updates)
        }
        return Result.success()
    }

    companion object {
        private const val TAG = "ErumiLibraryUpdates"
    }
}

object LibraryUpdateScheduler {
    private const val PERIODIC_WORK_NAME = "erumi_library_updates_periodic"
    private const val ONETIME_WORK_NAME = "erumi_library_updates_now"

    fun syncSchedule(context: Context, settings: LibraryUpdateSettings) {
        val wm = WorkManager.getInstance(context)
        if (!settings.enabled) {
            wm.cancelUniqueWork(PERIODIC_WORK_NAME)
            return
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (settings.wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<LibraryUpdateWorker>(
            settings.intervalHours.toLong(),
            TimeUnit.HOURS
        )
            .setConstraints(constraints)
            .build()
        wm.enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun checkNow(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<LibraryUpdateWorker>()
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            ONETIME_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }
}
