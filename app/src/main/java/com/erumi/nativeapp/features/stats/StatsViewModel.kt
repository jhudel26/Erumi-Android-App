package com.erumi.nativeapp.features.stats

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.erumi.nativeapp.core.database.AppDatabase
import com.erumi.nativeapp.manga.data.local.MangaDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray

data class StatsUiState(
    val isLoading: Boolean = true,
    val stats: WatchReadStats = WatchReadStats(),
    val error: String? = null
)

class StatsViewModel(application: Application) : AndroidViewModel(application) {
    private val appDb = AppDatabase.getInstance(application)
    private val mangaDb = MangaDatabase.getInstance(application)

    private val _uiState = MutableStateFlow(StatsUiState())
    val uiState: StateFlow<StatsUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isLoading = true, error = null) }
            runCatching {
                val watchHistory = appDb.watchHistoryDao().getAllHistory()
                val watchlist = appDb.watchlistDao().getAll()
                val readChapters = mangaDb.chapterDao().getAllRead()
                val mangaLibrary = mangaDb.libraryDao().getAll()
                val mangaHistory = mangaDb.historyDao().getAll()
                val allMangaById = mangaDb.mangaDao().getAll().associateBy { it.id }

                val animeGenresById = HashMap<String, List<String>>()
                watchHistory.map { it.animeId }.distinct().forEach { animeId ->
                    val raw = appDb.animeDao().getAnimeById(animeId)?.genres.orEmpty()
                    animeGenresById[animeId] = parseGenres(raw)
                }

                val watchInputs = watchHistory.map { h ->
                    StatsWatchInput(
                        animeId = h.animeId,
                        animeTitle = h.animeTitle,
                        positionMs = h.positionMs,
                        durationMs = h.durationMs,
                        watchedAtMs = h.watchedAt,
                        genres = animeGenresById[h.animeId].orEmpty()
                    )
                }

                val libraryInputs = mangaLibrary.map { item ->
                    StatsMangaLibraryInput(
                        mangaId = item.mangaId,
                        sourceId = item.sourceId,
                        status = item.status,
                        contentType = item.contentType,
                        genres = parseGenres(allMangaById[item.mangaId]?.genres.orEmpty())
                    )
                }

                val historyInputs = mangaHistory.map { entry ->
                    StatsMangaHistoryInput(
                        mangaId = entry.mangaId,
                        sourceId = entry.sourceId,
                        openedAtMs = entry.openedAt
                    )
                }

                StatsCalculator.compute(
                    watchInputs = watchInputs,
                    animeWatchlistCount = watchlist.size,
                    readChaptersCount = readChapters.size,
                    readChapterMangaIds = readChapters.map { it.mangaId }.toSet(),
                    mangaLibrary = libraryInputs,
                    mangaHistory = historyInputs
                )
            }.onSuccess { stats ->
                _uiState.update { it.copy(isLoading = false, stats = stats, error = null) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isLoading = false, error = err.message ?: "Failed to load statistics")
                }
            }
        }
    }

    private fun parseGenres(raw: String): List<String> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        if (trimmed.startsWith("[")) {
            val arr = runCatching { JSONArray(trimmed) }.getOrNull()
            if (arr != null) {
                return List(arr.length()) { arr.optString(it) }.filter { it.isNotBlank() }
            }
        }
        return trimmed.split(',').map { it.trim() }.filter { it.isNotBlank() }
    }
}
