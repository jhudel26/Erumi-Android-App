package com.erumi.nativeapp.features.downloads

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.erumi.nativeapp.ErumiApplication
import com.erumi.nativeapp.domain.model.DownloadItem
import com.erumi.nativeapp.domain.model.DownloadStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AnimeDownloadGroup(
    val animeId: String,
    val animeTitle: String,
    val poster: String?,
    val episodes: List<DownloadItem>,
    val completedCount: Int,
    val downloadingCount: Int,
    val failedCount: Int,
    val totalDownloadedBytes: Long,
    val isAnyDownloading: Boolean,
    val overallProgress: Int
)

data class DownloadsUiState(
    val animeGroups: List<AnimeDownloadGroup> = emptyList(),
    val rawDownloads: List<DownloadItem> = emptyList(),
    val isLoading: Boolean = true
)

class DownloadsViewModel(application: Application) : AndroidViewModel(application) {

    private val libraryRepo = ErumiApplication.container(application).userLibraryRepository
    private val _uiState = MutableStateFlow(DownloadsUiState())
    val uiState: StateFlow<DownloadsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            libraryRepo.downloadsFlow
                .map { items -> consolidateAnimeDownloads(items) to items }
                .flowOn(Dispatchers.Default)
                .collect { (grouped, items) ->
                    _uiState.update {
                        it.copy(
                            animeGroups = grouped,
                            rawDownloads = items,
                            isLoading = false
                        )
                    }
                }
        }
    }

    fun deleteAnimeGroup(group: AnimeDownloadGroup) {
        viewModelScope.launch {
            val groupKey = group.animeTitle.trim().lowercase().ifBlank { group.animeId }
            val matchingIds = _uiState.value.rawDownloads
                .filter { it.animeTitle.trim().lowercase().ifBlank { it.animeId } == groupKey }
                .map { it.id }
                .ifEmpty { group.episodes.map { it.id } }
            matchingIds.distinct().forEach { id ->
                libraryRepo.deleteDownload(id)
            }
        }
    }

    fun deleteDownload(id: String) {
        viewModelScope.launch {
            libraryRepo.deleteDownload(id)
        }
    }

    fun pauseDownload(id: String) {
        viewModelScope.launch {
            libraryRepo.pauseDownload(id)
        }
    }

    fun resumeDownload(id: String) {
        viewModelScope.launch {
            libraryRepo.resumeDownload(id)
        }
    }

    fun pauseAllDownloads() {
        viewModelScope.launch {
            libraryRepo.pauseAllDownloads()
        }
    }

    fun resumeAllDownloads() {
        viewModelScope.launch {
            libraryRepo.resumeAllDownloads()
        }
    }

    fun pauseGroup(group: AnimeDownloadGroup) {
        viewModelScope.launch {
            group.episodes
                .filter {
                    it.status == DownloadStatus.DOWNLOADING ||
                        it.status == DownloadStatus.PENDING ||
                        it.status == DownloadStatus.QUEUED
                }
                .forEach { libraryRepo.pauseDownload(it.id) }
        }
    }

    fun resumeGroup(group: AnimeDownloadGroup) {
        viewModelScope.launch {
            group.episodes
                .filter { it.status == DownloadStatus.PAUSED }
                .forEach { libraryRepo.resumeDownload(it.id) }
        }
    }
}

private fun animeStatusPriority(status: DownloadStatus): Int = when (status) {
    DownloadStatus.COMPLETED -> 5
    DownloadStatus.DOWNLOADING -> 4
    DownloadStatus.PENDING, DownloadStatus.QUEUED -> 3
    DownloadStatus.PAUSED -> 2
    DownloadStatus.FAILED -> 1
    DownloadStatus.CANCELLED -> 0
}

internal fun consolidateAnimeDownloads(items: List<DownloadItem>): List<AnimeDownloadGroup> {
    return items
        .filter { it.status != DownloadStatus.CANCELLED }
        .groupBy { it.animeTitle.trim().lowercase().ifBlank { it.animeId } }
        .map { (_, epList) ->
            val consolidatedEps = epList
                .groupBy { it.episodeNumber }
                .values
                .map { candidates ->
                    candidates.maxWith(
                        compareBy<DownloadItem> { animeStatusPriority(it.status) }
                            .thenBy { it.progress }
                            .thenBy { it.downloadedBytes }
                    )
                }
                .sortedBy { it.episodeNumber }

            val displayTitle = consolidatedEps.first().animeTitle.trim()
                .ifBlank { consolidatedEps.first().animeId }
            val poster = consolidatedEps.firstOrNull { !it.poster.isNullOrBlank() }?.poster
            val animeId = consolidatedEps.first().animeId
            val completed = consolidatedEps.count { it.status == DownloadStatus.COMPLETED }
            val downloading = consolidatedEps.count {
                it.status == DownloadStatus.DOWNLOADING ||
                    it.status == DownloadStatus.PENDING ||
                    it.status == DownloadStatus.QUEUED
            }
            val failed = consolidatedEps.count { it.status == DownloadStatus.FAILED }
            val totalBytes = consolidatedEps.sumOf { it.downloadedBytes }
            val isAnyDownloading = downloading > 0
            val avgProgress = when {
                downloading > 0 -> {
                    val activeEps = consolidatedEps.filter {
                        it.status == DownloadStatus.DOWNLOADING ||
                            it.status == DownloadStatus.PENDING ||
                            it.status == DownloadStatus.QUEUED
                    }
                    activeEps.sumOf { it.progress } / activeEps.size.coerceAtLeast(1)
                }
                consolidatedEps.isNotEmpty() && completed == consolidatedEps.size -> 100
                consolidatedEps.isNotEmpty() -> consolidatedEps.sumOf { it.progress } / consolidatedEps.size
                else -> 0
            }

            AnimeDownloadGroup(
                animeId = animeId,
                animeTitle = displayTitle,
                poster = poster,
                episodes = consolidatedEps,
                completedCount = completed,
                downloadingCount = downloading,
                failedCount = failed,
                totalDownloadedBytes = totalBytes,
                isAnyDownloading = isAnyDownloading,
                overallProgress = avgProgress
            )
        }
        .sortedBy { it.animeTitle.lowercase(java.util.Locale.US) }
}
