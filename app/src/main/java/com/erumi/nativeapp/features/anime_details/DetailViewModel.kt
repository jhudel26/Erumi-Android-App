package com.erumi.nativeapp.features.anime_details

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.erumi.nativeapp.ErumiApplication
import com.erumi.nativeapp.core.utils.FuzzyMatcher
import com.erumi.nativeapp.domain.model.Anime
import com.erumi.nativeapp.domain.model.DownloadItem
import com.erumi.nativeapp.domain.model.DownloadStatus
import com.erumi.nativeapp.domain.model.Episode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

data class DetailUiState(
    val anime: Anime? = null,
    val episodes: List<Episode> = emptyList(),
    val downloadsMap: Map<Int, DownloadItem> = emptyMap(),
    val watchedEpisodes: Set<Int> = emptySet(),
    val isInWatchlist: Boolean = false,
    val lastWatchedEpisode: Int? = null,
    val lastWatchedPositionMs: Long = 0L,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val selectedChunk: Int = 0
)

class DetailViewModel(
    application: Application,
    private val animeTitle: String
) : AndroidViewModel(application) {

    private val container = ErumiApplication.container(application)
    private val animeRepo = container.animeRepository
    private val libraryRepo = container.userLibraryRepository
    private val preferencesDataStore = container.userPreferencesDataStore
    private val downloadResolveSemaphore = Semaphore(3)

    private val _uiState = MutableStateFlow(DetailUiState())
    val uiState: StateFlow<DetailUiState> = _uiState.asStateFlow()

    // Persistent collectors launched once - cancelled and re-launched on loadDetails() retry (B6/A7)
    private var loadDetailsJob: Job? = null
    private var watchlistCollectorJob: Job? = null
    private var continueWatchingJob: Job? = null
    private var watchHistoryJob: Job? = null
    private var downloadsJob: Job? = null

    init {
        loadDetails()
    }

    fun refresh() {
        loadDetails(isPullToRefresh = true)
    }

    fun loadDetails(isPullToRefresh: Boolean = false) {
        // Cancel stale jobs/collectors before re-launching (B6/A7 - prevents accumulation on retry)
        loadDetailsJob?.cancel()
        watchlistCollectorJob?.cancel()
        continueWatchingJob?.cancel()
        watchHistoryJob?.cancel()
        downloadsJob?.cancel()

        loadDetailsJob = viewModelScope.launch {
            _uiState.update {
                if (isPullToRefresh) it.copy(isRefreshing = true, error = null)
                else it.copy(isLoading = true, error = null)
            }

            // 1. Fetch detailed metadata for art/synopsis only.
            // Playback identity MUST stay the user-selected title (same as Erumi streaming android).
            // AniList SEARCH_MATCH can return a different long isekai title that only shares
            // weak words ("magic"/"strongest") - never let that replace the play title.
            val metadata = try {
                animeRepo.getAnimeDetails(animeTitle)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            val baseAnime = mergeMetadataPreservingSelectedTitle(animeTitle, metadata)

            _uiState.update { it.copy(anime = baseAnime) }

            // 2. Episode list: prefer HiAnime (via validated english/romaji/synonyms). Pass aired
            // count from AniList only as a last-resort hint - never invent 12 eps.
            val knownAliases = if (baseAnime.id != "temp_${animeTitle.hashCode()}") {
                listOfNotNull(baseAnime.englishName, baseAnime.romajiName) + baseAnime.synonyms
            } else {
                emptyList()
            }
            try {
                val eps = animeRepo.getEpisodes(
                    animeTitle,
                    totalEpisodes = baseAnime.episodes.takeIf { it > 0 },
                    knownAliases = knownAliases
                )
                _uiState.update { it.copy(episodes = eps, isLoading = false, isRefreshing = false, error = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = if (metadata == null && it.episodes.isEmpty()) {
                            e.message ?: "Failed to load anime details"
                        } else null
                    )
                }
            }

            // 3. Observe watchlist status (persistent, cancelled on retry)
            watchlistCollectorJob = viewModelScope.launch {
                libraryRepo.isInWatchlistFlow(baseAnime.id).collectLatest { inWatchlist ->
                    _uiState.update { it.copy(isInWatchlist = inWatchlist) }
                }
            }
        }

        // 4. Check continue watching state for this anime
        continueWatchingJob = viewModelScope.launch {
            libraryRepo.continueWatchingFlow.collect { list ->
                val progress = list.firstOrNull { it.animeTitle.equals(animeTitle, ignoreCase = true) }
                _uiState.update {
                    it.copy(
                        lastWatchedEpisode = progress?.episodeNumber,
                        lastWatchedPositionMs = progress?.positionMs ?: 0L
                    )
                }
            }
        }

        // 4.5 Observe completed watched episodes for this anime
        watchHistoryJob = viewModelScope.launch {
            libraryRepo.watchHistoryFlow.collect { historyList ->
                val targetId = _uiState.value.anime?.id
                val watched = historyList
                    .asSequence()
                    .filter {
                        (it.animeTitle.equals(animeTitle, ignoreCase = true) || (targetId != null && it.animeId == targetId)) &&
                            it.progressFraction >= 0.85f
                    }
                    .map { it.episodeNumber }
                    .toSet()
                _uiState.update { it.copy(watchedEpisodes = watched) }
            }
        }

        // 5. Observe download statuses for episodes of this anime
        downloadsJob = viewModelScope.launch {
            libraryRepo.downloadsFlow.collect { downloads ->
                val filtered = downloads
                    .filter { it.animeTitle.equals(animeTitle, ignoreCase = true) }
                    .associateBy { it.episodeNumber }
                _uiState.update { current ->
                    // Preserve optimistic in-flight PENDING entries (streamUrl blank) until Room catches up.
                    val merged = filtered.toMutableMap()
                    current.downloadsMap.forEach { (epNum, item) ->
                        if (epNum !in merged &&
                            item.status == DownloadStatus.PENDING &&
                            item.streamUrl.isBlank()
                        ) {
                            merged[epNum] = item
                        }
                    }
                    val resolvedEpisodes = if (current.episodes.isEmpty() && merged.isNotEmpty()) {
                        merged.keys.sorted().map { epNum ->
                            Episode(episodeNumber = epNum, title = "Episode $epNum")
                        }
                    } else {
                        current.episodes
                    }
                    current.copy(downloadsMap = merged, episodes = resolvedEpisodes)
                }
            }
        }
    }

    fun toggleWatchlist() {
        val currentAnime = _uiState.value.anime ?: return
        viewModelScope.launch {
            libraryRepo.toggleWatchlist(currentAnime)
        }
    }

    fun downloadEpisode(episodeNumber: Int) {
        val currentAnime = _uiState.value.anime ?: return
        var shouldEnqueue = false
        _uiState.update { current ->
            val existing = current.downloadsMap[episodeNumber]
            if (existing?.status == DownloadStatus.COMPLETED ||
                existing?.status == DownloadStatus.DOWNLOADING ||
                existing?.status == DownloadStatus.QUEUED ||
                existing?.status == DownloadStatus.PENDING
            ) {
                current
            } else {
                shouldEnqueue = true
                val updated = current.downloadsMap.toMutableMap()
                updated[episodeNumber] = DownloadItem(
                    id = existing?.id ?: "${currentAnime.id}_$episodeNumber",
                    animeId = currentAnime.id,
                    animeTitle = currentAnime.title,
                    episodeNumber = episodeNumber,
                    poster = currentAnime.poster,
                    streamUrl = "",
                    status = DownloadStatus.PENDING,
                    progress = 0
                )
                current.copy(downloadsMap = updated)
            }
        }
        if (!shouldEnqueue) return

        viewModelScope.launch {
            val audioPref = try {
                preferencesDataStore.userSettingsFlow.first().defaultAudio
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                "sub"
            }
            val stream = try {
                downloadResolveSemaphore.withPermit {
                    animeRepo.resolveStream(animeTitle, episodeNumber, audioPref)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (stream == null) {
                _uiState.update { current ->
                    val failedDownloads = current.downloadsMap.toMutableMap()
                    failedDownloads[episodeNumber] = DownloadItem(
                        id = current.downloadsMap[episodeNumber]?.id ?: "${currentAnime.id}_$episodeNumber",
                        animeId = currentAnime.id,
                        animeTitle = currentAnime.title,
                        episodeNumber = episodeNumber,
                        poster = currentAnime.poster,
                        streamUrl = "",
                        status = DownloadStatus.FAILED,
                        error = "Stream not available"
                    )
                    current.copy(downloadsMap = failedDownloads)
                }
                return@launch
            }

            libraryRepo.startDownload(
                animeId = currentAnime.id,
                animeTitle = currentAnime.title,
                poster = currentAnime.poster,
                episodeNumber = episodeNumber,
                streamUrl = stream.url,
                referer = stream.referer,
                subtitles = stream.subtitles
            )
        }
    }

    fun deleteDownload(episodeNumber: Int) {
        val currentAnime = _uiState.value.anime ?: return
        val downloadId = _uiState.value.downloadsMap[episodeNumber]?.id ?: "${currentAnime.id}_$episodeNumber"
        viewModelScope.launch {
            libraryRepo.deleteDownload(downloadId)
        }
    }

    fun selectChunk(index: Int) {
        _uiState.update { it.copy(selectedChunk = index) }
    }

    /**
     * Keep [selectedTitle] as the series identity for play/download/history.
     * Only adopt AniList names when they validate as the same series.
     * Romaji/synonyms are kept when English validates - HiAnime needs those keys.
     */
    private fun mergeMetadataPreservingSelectedTitle(selectedTitle: String, metadata: Anime?): Anime {
        if (metadata == null) {
            return Anime(id = "temp_${selectedTitle.hashCode()}", title = selectedTitle)
        }
        val nameCandidates = listOfNotNull(
            metadata.englishName,
            metadata.romajiName,
            metadata.title
        ) + metadata.synonyms
        val isSameSeries = nameCandidates.any { FuzzyMatcher.isValidTitleMatch(selectedTitle, it) }
        return if (isSameSeries) {
            metadata.copy(title = selectedTitle)
        } else {
            // Wrong AniList hit - keep posters/synopsis empty rather than swap series.
            Anime(id = "temp_${selectedTitle.hashCode()}", title = selectedTitle)
        }
    }

    fun markEpisodeAsWatched(episodeNumber: Int) {
        markEpisodesWatched(listOf(episodeNumber))
    }

    fun markEpisodesWatched(episodeNumbers: List<Int>) {
        val currentAnime = _uiState.value.anime ?: return
        if (episodeNumbers.isEmpty()) return
        viewModelScope.launch {
            val nominalDurationMs = 24 * 60 * 1000L
            episodeNumbers.distinct().forEach { epNum ->
                libraryRepo.saveWatchProgress(
                    animeId = currentAnime.id,
                    animeTitle = animeTitle,
                    poster = currentAnime.poster,
                    episodeNumber = epNum,
                    positionMs = nominalDurationMs,
                    durationMs = nominalDurationMs
                )
            }
        }
    }

    fun downloadEpisodes(episodeNumbers: List<Int>) {
        episodeNumbers.distinct().forEach { epNum ->
            downloadEpisode(epNum)
        }
    }
}