package com.erumi.nativeapp.features.browse

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.erumi.nativeapp.ErumiApplication
import com.erumi.nativeapp.domain.model.Anime
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BrowseUiState(
    val selectedGenre: String = "All",
    val selectedSort: String = "TRENDING_DESC",
    val selectedFormat: String = "All",
    val selectedStatus: String = "All",
    val page: Int = 1,
    val hasNext: Boolean = true,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val animeList: List<Anime> = emptyList(),
    val error: String? = null
)

class BrowseViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = ErumiApplication.container(application).animeRepository

    private val _uiState = MutableStateFlow(BrowseUiState())
    val uiState: StateFlow<BrowseUiState> = _uiState.asStateFlow()

    private var browseJob: Job? = null

    init {
        refresh(initial = true)
    }

    fun filterByGenre(genre: String) {
        _uiState.update { it.copy(selectedGenre = genre) }
        refresh()
    }

    fun setSort(sort: String) {
        _uiState.update { it.copy(selectedSort = sort) }
        refresh()
    }

    fun setFormat(format: String) {
        _uiState.update { it.copy(selectedFormat = format) }
        refresh()
    }

    fun setStatus(status: String) {
        _uiState.update { it.copy(selectedStatus = status) }
        refresh()
    }

    fun resetFilters() {
        _uiState.update {
            it.copy(
                selectedGenre = "All",
                selectedSort = "TRENDING_DESC",
                selectedFormat = "All",
                selectedStatus = "All"
            )
        }
        refresh()
    }

    fun refresh(initial: Boolean = false) {
        browseJob?.cancel()
        browseJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = initial || it.animeList.isEmpty(),
                    isRefreshing = !initial,
                    isLoadingMore = false,
                    page = 1,
                    error = null
                )
            }
            loadPage(page = 1, reset = true)
        }
    }

    fun loadNext() {
        val state = _uiState.value
        if (!state.hasNext || state.isLoading || state.isLoadingMore || state.animeList.isEmpty()) return
        browseJob?.cancel()
        browseJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            loadPage(page = state.page + 1, reset = false)
        }
    }

    private suspend fun loadPage(page: Int, reset: Boolean) {
        val state = _uiState.value
        val result = repository.browseFiltered(
            genre = state.selectedGenre,
            sortBy = state.selectedSort,
            format = state.selectedFormat,
            status = state.selectedStatus,
            page = page,
            limit = 30
        )
        result.fold(
            onSuccess = { items ->
                _uiState.update { current ->
                    val combined = if (reset) items else (current.animeList + items)
                    current.copy(
                        animeList = combined.distinctBy { it.id.ifBlank { it.title } },
                        page = page,
                        hasNext = items.size >= 24,
                        isLoading = false,
                        isRefreshing = false,
                        isLoadingMore = false,
                        error = null
                    )
                }
            },
            onFailure = { throwable ->
                _uiState.update { current ->
                    current.copy(
                        isLoading = false,
                        isRefreshing = false,
                        isLoadingMore = false,
                        error = if (reset || current.animeList.isEmpty()) {
                            throwable.message ?: "Failed to browse anime"
                        } else null
                    )
                }
            }
        )
    }
}
