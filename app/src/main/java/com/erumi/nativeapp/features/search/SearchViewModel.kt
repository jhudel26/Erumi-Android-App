package com.erumi.nativeapp.features.search

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.erumi.nativeapp.ErumiApplication
import com.erumi.nativeapp.core.common.Resource
import com.erumi.nativeapp.domain.model.Anime
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val searchResults: List<Anime> = emptyList(),
    val recentSearches: List<String> = emptyList(),
    val isSearching: Boolean = false,
    val hasSearched: Boolean = false,
    val error: String? = null
)

class SearchViewModel(application: Application) : AndroidViewModel(application) {

    private val container = ErumiApplication.container(application)
    private val animeRepo = container.animeRepository
    private val libraryRepo = container.userLibraryRepository

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private var debounceJob: Job? = null
    private var activeSearchJob: Job? = null

    init {
        observeRecentSearches()
    }

    private fun observeRecentSearches() {
        viewModelScope.launch {
            libraryRepo.recentSearchesFlow.collect { searches ->
                _uiState.update { it.copy(recentSearches = searches) }
            }
        }
    }

    fun onQueryChange(newQuery: String) {
        _uiState.update { it.copy(query = newQuery) }
        debounceJob?.cancel()

        if (newQuery.isBlank()) {
            activeSearchJob?.cancel()
            _uiState.update {
                it.copy(
                    searchResults = emptyList(),
                    isSearching = false,
                    hasSearched = false,
                    error = null
                )
            }
            return
        }

        debounceJob = viewModelScope.launch {
            delay(400)
            performSearch(newQuery, saveToHistory = false)
        }
    }

    fun performSearch(queryToSearch: String, saveToHistory: Boolean = true) {
        val q = queryToSearch.trim()
        if (q.isBlank()) return

        debounceJob?.cancel()
        activeSearchJob?.cancel()

        _uiState.update {
            it.copy(
                query = if (it.query.trim() == q) it.query else q,
                isSearching = true,
                hasSearched = true,
                error = null
            )
        }

        activeSearchJob = viewModelScope.launch {
            animeRepo.searchFlow(q).collect { resource ->
                when (resource) {
                    is Resource.Success -> {
                        val results = resource.data.orEmpty()
                        if (saveToHistory && results.isNotEmpty()) libraryRepo.addSearchQuery(q)
                        _uiState.update {
                            it.copy(
                                searchResults = results,
                                isSearching = false,
                                error = null
                            )
                        }
                    }
                    is Resource.Error -> {
                        _uiState.update {
                            it.copy(
                                searchResults = emptyList(),
                                isSearching = false,
                                error = resource.message
                            )
                        }
                    }
                    is Resource.Loading -> {
                        _uiState.update { it.copy(isSearching = true) }
                    }
                }
            }
        }
    }

    fun deleteRecentSearch(query: String) {
        viewModelScope.launch {
            libraryRepo.removeSearchQuery(query)
        }
    }

    fun clearAllRecentSearches() {
        viewModelScope.launch {
            libraryRepo.clearAllSearches()
        }
    }
}
