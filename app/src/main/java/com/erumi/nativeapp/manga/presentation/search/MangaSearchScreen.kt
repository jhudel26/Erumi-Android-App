package com.erumi.nativeapp.manga.presentation.search

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.erumi.nativeapp.ErumiApplication
import com.erumi.nativeapp.manga.domain.models.Manga
import com.erumi.nativeapp.manga.domain.models.MangaResult
import com.erumi.nativeapp.shared.ui.components.MediaEmptyState
import com.erumi.nativeapp.shared.ui.components.MediaErrorState
import com.erumi.nativeapp.shared.ui.components.MediaPosterCard
import com.erumi.nativeapp.shared.ui.components.MediaSearchBar
import com.erumi.nativeapp.shared.ui.components.ShimmerLoader
import com.erumi.nativeapp.shared.ui.components.ShimmerType
import com.erumi.nativeapp.ui.theme.ErumiBackground
import com.erumi.nativeapp.ui.theme.ErumiMuted
import com.erumi.nativeapp.ui.theme.ErumiPrimary
import com.erumi.nativeapp.ui.theme.ErumiPrimaryText
import com.erumi.nativeapp.ui.theme.ErumiSecondaryText
import com.erumi.nativeapp.ui.theme.ErumiSurface
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val results: List<Manga> = emptyList(),
    val history: List<String> = emptyList(),
    val page: Int = 1,
    val hasNext: Boolean = false,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
    val searched: Boolean = false
)

class MangaSearchViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = ErumiApplication.container(application).mangaRepository
    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState = _uiState.asStateFlow()
    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            repo.observeSearchHistory().collect { history ->
                _uiState.update { it.copy(history = history) }
            }
        }
    }

    fun onQueryChange(query: String) {
        _uiState.update { it.copy(query = query) }
        searchJob?.cancel()
        if (query.isBlank()) {
            _uiState.update {
                it.copy(
                    results = emptyList(),
                    page = 1,
                    hasNext = false,
                    searched = false,
                    error = null,
                    isLoading = false,
                    isLoadingMore = false
                )
            }
            return
        }
        searchJob = viewModelScope.launch {
            delay(400)
            performSearch(query, page = 1, reset = true)
        }
    }

    fun searchNow(query: String = _uiState.value.query) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch { performSearch(query, page = 1, reset = true) }
    }

    fun loadMore() {
        val state = _uiState.value
        val trimmed = state.query.trim()
        if (trimmed.isBlank() || !state.hasNext || state.isLoading || state.isLoadingMore || state.results.isEmpty()) {
            return
        }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            performSearch(trimmed, page = state.page + 1, reset = false)
        }
    }

    fun clearHistory() {
        viewModelScope.launch { repo.clearSearchHistory() }
    }

    fun deleteSearchHistory(query: String) {
        viewModelScope.launch { repo.deleteSearchHistory(query) }
    }

    private suspend fun performSearch(query: String, page: Int, reset: Boolean) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isLoadingMore = false,
                    error = null,
                    searched = false,
                    results = emptyList(),
                    hasNext = false
                )
            }
            return
        }
        if (reset) {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    isLoadingMore = false,
                    error = null,
                    searched = true,
                    page = 1,
                    query = if (it.query.trim() == trimmed) it.query else trimmed
                )
            }
        }
        repo.searchProgressive(trimmed, page).collect { result ->
            when (result) {
                is MangaResult.Success -> _uiState.update {
                    val combined = if (reset) result.data.items else (it.results + result.data.items)
                    it.copy(
                        results = combined.distinctBy { m -> m.id },
                        page = page,
                        hasNext = result.data.hasNextPage,
                        isLoading = false,
                        isLoadingMore = false,
                        error = null
                    )
                }
                is MangaResult.Error -> _uiState.update {
                    it.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        error = if (it.results.isEmpty() || reset) result.message else null
                    )
                }
            }
        }
    }
}

@Composable
fun MangaSearchScreen(
    onMangaClick: (Manga) -> Unit,
    onBackClick: () -> Unit = {},
    viewModel: MangaSearchViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val gridState = rememberLazyGridState()
    val currentState by rememberUpdatedState(state)
    val searchFocusRequester = remember { FocusRequester() }
    val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        if (state.query.isEmpty()) {
            searchFocusRequester.requestFocus()
        }
    }

    LaunchedEffect(gridState) {
        snapshotFlow {
            val info = gridState.layoutInfo
            val total = info.totalItemsCount
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            total > 0 && lastVisible >= total - 5
        }
            .distinctUntilChanged()
            .filter { it }
            .collect {
                if (currentState.hasNext && !currentState.isLoading && !currentState.isLoadingMore) {
                    viewModel.loadMore()
                }
            }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ErumiBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBackClick) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = ErumiPrimaryText
                )
            }
            Text(
                text = "Search",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = ErumiPrimaryText
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        MediaSearchBar(
            query = state.query,
            onQueryChange = viewModel::onQueryChange,
            placeholder = "Search manhua, manhwa, manga by title...",
            onSearch = {
                keyboardController?.hide()
                viewModel.searchNow()
            },
            modifier = Modifier.focusRequester(searchFocusRequester)
        )

        Spacer(modifier = Modifier.height(16.dp))

        when {
            state.isLoading -> ShimmerLoader(
                type = ShimmerType.SEARCH,
                columns = GridCells.Adaptive(112.dp),
                itemCount = 9
            )
            state.error != null -> MediaErrorState(state.error!!, onRetry = { viewModel.searchNow() })
            state.searched && state.results.isEmpty() -> MediaEmptyState(
                message = "No results found for \"${state.query}\"",
                subtitle = "Try searching with different keywords"
            )
            state.results.isNotEmpty() -> {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(112.dp),
                    state = gridState,
                    contentPadding = PaddingValues(bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = "${state.results.size} results found",
                            style = MaterialTheme.typography.labelMedium.copy(color = ErumiSecondaryText),
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }
                    items(state.results, key = { it.id }) { manga ->
                        MediaPosterCard(manga = manga, onClick = { onMangaClick(manga) }, modifier = Modifier.fillMaxWidth())
                    }
                    if (state.isLoadingMore) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    color = ErumiPrimary,
                                    modifier = Modifier.size(26.dp),
                                    strokeWidth = 2.5.dp
                                )
                            }
                        }
                    }
                }
            }
            else -> {
                if (state.history.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Recent Searches",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = ErumiPrimaryText
                        )
                        TextButton(onClick = viewModel::clearHistory) {
                            Text("Clear All", color = ErumiSecondaryText, fontSize = 12.sp)
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = 16.dp)
                    ) {
                        state.history.forEach { query ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(ErumiSurface)
                                    .clickable { viewModel.searchNow(query) }
                                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = query,
                                    style = MaterialTheme.typography.bodyMedium.copy(color = ErumiPrimaryText),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { viewModel.deleteSearchHistory(query) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Remove",
                                        tint = ErumiMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
