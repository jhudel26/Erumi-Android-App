package com.erumi.nativeapp.features.home

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.erumi.nativeapp.ErumiApplication
import com.erumi.nativeapp.core.common.Resource
import com.erumi.nativeapp.domain.model.Anime
import com.erumi.nativeapp.domain.model.WatchProgress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val featuredAnime: Anime? = null,
    val spotlightAnime: List<Anime> = emptyList(),
    val continueWatching: List<WatchProgress> = emptyList(),
    val latestReleases: List<Anime> = emptyList(),
    val popularAnime: List<Anime> = emptyList(),
    val selectedGenre: String = "All",
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isGenreLoading: Boolean = false,
    val isOffline: Boolean = false,
    val error: String? = null,
    val genreError: String? = null
)

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val container = ErumiApplication.container(application)
    private val animeRepo = container.animeRepository
    private val libraryRepo = container.userLibraryRepository

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var latestJob: Job? = null
    private var popularJob: Job? = null
    private var genreJob: Job? = null
    private var hasShuffledSpotlight = false
    private val attemptedPosterBackfills = mutableSetOf<String>()

    init {
        loadData()
        observeContinueWatching()
    }

    fun isOnline(): Boolean {
        val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun refresh() {
        animeRepo.invalidateHomeCaches()
        _uiState.update { it.copy(isRefreshing = true) }
        loadData()
    }

    fun loadData() {
        if (!isOnline() && _uiState.value.latestReleases.isEmpty()) {
            _uiState.update { it.copy(isOffline = true, isLoading = false, isRefreshing = false, error = null) }
            return
        }

        latestJob?.cancel()
        latestJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = it.latestReleases.isEmpty(),
                    error = null,
                    genreError = null,
                    isOffline = false
                )
            }

            animeRepo.getLatestFlow(18).collect { res ->
                when (res) {
                    is Resource.Success -> {
                        val items = res.data.orEmpty()
                        _uiState.update { current ->
                            var spotlight = current.spotlightAnime.ifEmpty { items.take(6) }
                            if (!hasShuffledSpotlight && spotlight.size > 1) {
                                hasShuffledSpotlight = true
                                spotlight = spotlight.shuffled()
                            }
                            current.copy(
                                latestReleases = items,
                                spotlightAnime = spotlight,
                                featuredAnime = current.featuredAnime ?: items.firstOrNull(),
                                isLoading = false,
                                isRefreshing = false,
                                isOffline = false,
                                error = null
                            )
                        }
                    }
                    is Resource.Error -> {
                        val offline = !isOnline() && _uiState.value.latestReleases.isEmpty()
                        _uiState.update {
                            it.copy(
                                error = if (offline) null else res.message,
                                isLoading = false,
                                isRefreshing = false,
                                isOffline = offline
                            )
                        }
                    }
                    is Resource.Loading -> {
                        if (_uiState.value.latestReleases.isEmpty()) {
                            _uiState.update { it.copy(isLoading = true) }
                        }
                    }
                }
            }
        }

        popularJob?.cancel()
        popularJob = viewModelScope.launch {
            if (!isOnline()) return@launch
            animeRepo.getPopularFlow(20).collect { res ->
                if (res is Resource.Success) {
                    val items = res.data.orEmpty()
                    _uiState.update { current ->
                        val combined = (items.take(6) + current.latestReleases.take(3))
                            .distinctBy { it.title }
                            .take(6)
                        var spotlight = if (combined.isNotEmpty()) combined else current.spotlightAnime
                        if (!hasShuffledSpotlight && spotlight.size > 1) {
                            hasShuffledSpotlight = true
                            spotlight = spotlight.shuffled()
                        }
                        current.copy(
                            popularAnime = items,
                            spotlightAnime = spotlight,
                            featuredAnime = current.featuredAnime ?: items.firstOrNull()
                        )
                    }
                }
            }
        }
    }

    fun selectGenre(genre: String) {
        genreJob?.cancel()
        _uiState.update { it.copy(selectedGenre = genre, isGenreLoading = true, genreError = null) }
        genreJob = viewModelScope.launch {
            animeRepo.browseFlow(if (genre == "All") null else genre, page = 1, limit = 24).collect { res ->
                when (res) {
                    is Resource.Success -> {
                        _uiState.update {
                            it.copy(
                                latestReleases = res.data.orEmpty(),
                                isGenreLoading = false,
                                genreError = null
                            )
                        }
                    }
                    is Resource.Error -> {
                        _uiState.update {
                            it.copy(
                                isGenreLoading = false,
                                genreError = res.message
                            )
                        }
                    }
                    is Resource.Loading -> {
                        _uiState.update { it.copy(isGenreLoading = true, genreError = null) }
                    }
                }
            }
        }
    }

    private fun observeContinueWatching() {
        viewModelScope.launch {
            libraryRepo.continueWatchingFlow.collect { list ->
                _uiState.update { it.copy(continueWatching = list) }
                list.filter { it.poster.isNullOrBlank() && attemptedPosterBackfills.add(it.animeId) }
                    .forEach { missing ->
                        launch(Dispatchers.IO) {
                            try {
                                val details = animeRepo.getAnimeDetails(missing.animeTitle)
                                val poster = details?.poster
                                if (!poster.isNullOrBlank()) {
                                    libraryRepo.updateContinueWatchingPoster(missing.animeId, poster)
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {}
                        }
                    }
            }
        }
    }
}
