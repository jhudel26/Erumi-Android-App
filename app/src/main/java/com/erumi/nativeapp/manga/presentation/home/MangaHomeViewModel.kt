package com.erumi.nativeapp.manga.presentation.home

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.erumi.nativeapp.ErumiApplication
import com.erumi.nativeapp.manga.domain.models.Manga
import com.erumi.nativeapp.manga.domain.models.MangaLibraryItem
import com.erumi.nativeapp.manga.domain.models.MangaReadingProgress
import com.erumi.nativeapp.manga.domain.models.MangaResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MangaHomeUiState(
    val spotlightManga: List<Manga> = emptyList(),
    val continueReading: List<MangaReadingProgress> = emptyList(),
    val trending: List<Manga> = emptyList(),
    val popular: List<Manga> = emptyList(),
    val recentlyUpdated: List<Manga> = emptyList(),
    val latestChapters: List<Manga> = emptyList(),
    val recommended: List<Manga> = emptyList(),
    val newReleases: List<Manga> = emptyList(),
    val library: List<MangaLibraryItem> = emptyList(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isOffline: Boolean = false,
    val error: String? = null,
    val isFirstLoad: Boolean = true
)

class MangaHomeViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = ErumiApplication.container(application).mangaRepository
    private val _uiState = MutableStateFlow(MangaHomeUiState())
    val uiState: StateFlow<MangaHomeUiState> = _uiState.asStateFlow()
    private var refreshJob: Job? = null
    private var readNowJob: Job? = null

    init {
        observeLocal()
        observeActiveSource()
    }

    fun isOnline(): Boolean {
        val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun observeActiveSource() {
        viewModelScope.launch {
            repo.observeActiveSourceId().collect {
                refresh()
            }
        }
    }

    private fun observeLocal() {
        viewModelScope.launch {
            repo.observeContinueReading().collect { list ->
                _uiState.update { it.copy(continueReading = list) }
            }
        }
        viewModelScope.launch {
            repo.observeLibrary().collect { list ->
                _uiState.update { it.copy(library = list) }
            }
        }
    }

    fun refresh(isPull: Boolean = false) {
        if (!isOnline() && _uiState.value.popular.isEmpty()) {
            _uiState.update { it.copy(isOffline = true, isLoading = false, isRefreshing = false, error = null) }
            return
        }

        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = it.popular.isEmpty(),
                    isRefreshing = isPull,
                    error = null,
                    isOffline = false
                )
            }
            val (popular, latest, newest) = try {
                coroutineScope {
                    // firstSuccessOrTerminalError() returns the FIRST Success snapshot
                    // (fast source wins), or the terminal Error if every source failed.
                    val p = async { repo.getPopularProgressive(1).firstSuccessOrTerminalError() }
                    val l = async { repo.getLatestProgressive(1).firstSuccessOrTerminalError() }
                    val n = async {
                        repo.browseProgressive(
                            1, com.erumi.nativeapp.manga.domain.models.MangaSortOption.RECENTLY_ADDED
                        ).firstSuccessOrTerminalError()
                    }
                    Triple(p.await(), l.await(), n.await())
                }
            } catch (e: CancellationException) {
                throw e
            }

            val popularItems = (popular as? MangaResult.Success)?.data?.items.orEmpty()
            val latestItems = (latest as? MangaResult.Success)?.data?.items.orEmpty()
            val newItems = (newest as? MangaResult.Success)?.data?.items.orEmpty()

            val error = listOf(popular, latest, newest)
                .filterIsInstance<MangaResult.Error>()
                .firstOrNull()?.message

            val offline = !isOnline() && popularItems.isEmpty() && latestItems.isEmpty() && newItems.isEmpty()
            if (offline) {
                _uiState.update { it.copy(isOffline = true, isLoading = false, isRefreshing = false, error = null) }
                return@launch
            }

            if (popularItems.isEmpty() && latestItems.isEmpty() && newItems.isEmpty() && error != null) {
                _uiState.update { it.copy(isLoading = false, isRefreshing = false, error = error, isOffline = false) }
                return@launch
            }

            var spotlight = (popularItems + latestItems).distinctBy { it.title }.take(6)
            if (_uiState.value.isFirstLoad && spotlight.size > 1) {
                spotlight = spotlight.shuffled()
            }

            val trendingSlice = popularItems.take(12)
            val trendingIds = trendingSlice.map { it.id }.toSet()
            val remainingPopular = popularItems.filterNot { it.id in trendingIds }
            val popularSection = if (remainingPopular.size >= 6) remainingPopular else popularItems
            val recommendedPool = (popularItems.drop(6) + newItems.drop(4))
                .distinctBy { it.id }
                .filterNot { it.id in trendingIds.take(4).toSet() }
                .take(12)

            _uiState.update {
                it.copy(
                    spotlightManga = spotlight,
                    trending = trendingSlice,
                    popular = popularSection,
                    recentlyUpdated = latestItems,
                    latestChapters = latestItems.filter { m -> !m.latestChapter.isNullOrBlank() },
                    recommended = recommendedPool,
                    newReleases = newItems,
                    isLoading = false,
                    isRefreshing = false,
                    isOffline = false,
                    error = null,
                    isFirstLoad = false
                )
            }
        }
    }

    fun pullToRefresh() = refresh(isPull = true)

    fun openReadNow(
        manga: Manga,
        onOpenReader: (
            mangaUrl: String,
            chapterUrl: String,
            mangaId: String,
            title: String,
            cover: String?,
            chapterId: String,
            chapterName: String,
            chapterNumber: Float?
        ) -> Unit,
        onFallbackDetails: (Manga) -> Unit
    ) {
        val existingProgress = _uiState.value.continueReading.firstOrNull {
            it.mangaId == manga.id || it.mangaId == manga.url
        }
        if (existingProgress != null) {
            onOpenReader(
                existingProgress.mangaId,
                existingProgress.chapterUrl,
                existingProgress.mangaId,
                existingProgress.mangaTitle,
                existingProgress.coverUrl,
                existingProgress.chapterId,
                existingProgress.chapterName,
                existingProgress.chapterNumber
            )
            return
        }

        readNowJob?.cancel()
        readNowJob = viewModelScope.launch {
            val result = try {
                repo.getChapters(manga.url, manga.id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            val chapters = (result as? MangaResult.Success)?.data.orEmpty()
            val firstChapter = chapters.minByOrNull { it.number ?: Float.MAX_VALUE }
                ?: chapters.lastOrNull()
            if (firstChapter != null) {
                onOpenReader(
                    manga.url,
                    firstChapter.url,
                    manga.id,
                    manga.title,
                    manga.coverUrl,
                    firstChapter.id,
                    firstChapter.name,
                    firstChapter.number
                )
            } else {
                onFallbackDetails(manga)
            }
        }
    }
}

/**
 * Returns the first Success snapshot a progressive aggregation emits (the fastest
 * source wins), or the terminal Error when every source failed.
 */
private suspend fun <T> kotlinx.coroutines.flow.Flow<MangaResult<T>>.firstSuccessOrTerminalError(): MangaResult<T>? =
    firstOrNull { it is MangaResult.Success || it is MangaResult.Error }
