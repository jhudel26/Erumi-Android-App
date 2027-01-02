package com.erumi.nativeapp.manga.presentation.discover

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.erumi.nativeapp.ErumiApplication
import com.erumi.nativeapp.manga.data.sources.MangaSourceManager
import com.erumi.nativeapp.manga.domain.models.Manga
import com.erumi.nativeapp.manga.domain.models.MangaResult
import com.erumi.nativeapp.manga.domain.models.MangaSortOption
import com.erumi.nativeapp.manga.domain.models.MangaSourceInfo
import com.erumi.nativeapp.shared.ui.components.ErumiPullToRefreshBox
import com.erumi.nativeapp.shared.ui.components.MediaEmptyState
import com.erumi.nativeapp.shared.ui.components.MediaErrorState
import com.erumi.nativeapp.shared.ui.components.MediaPosterCard
import com.erumi.nativeapp.shared.ui.components.ShimmerLoader
import com.erumi.nativeapp.shared.ui.components.ShimmerType
import com.erumi.nativeapp.ui.theme.ErumiBackground
import com.erumi.nativeapp.ui.theme.ErumiBorder
import com.erumi.nativeapp.ui.theme.ErumiCardBg
import com.erumi.nativeapp.ui.theme.ErumiElevatedSurface
import com.erumi.nativeapp.ui.theme.ErumiPrimary
import com.erumi.nativeapp.ui.theme.ErumiPrimaryText
import com.erumi.nativeapp.ui.theme.ErumiSecondary
import com.erumi.nativeapp.ui.theme.ErumiSecondaryText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DiscoverUiState(
    val contentType: String = "All",
    val genre: String = "All",
    val status: String = "All",
    val sort: MangaSortOption = MangaSortOption.POPULARITY,
    val genres: List<String> = emptyList(),
    val sources: List<MangaSourceInfo> = emptyList(),
    val activeSourceId: String = MangaSourceManager.AUTO_SOURCE_ID,
    val items: List<Manga> = emptyList(),
    val page: Int = 1,
    val hasNext: Boolean = false,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null
)

class MangaDiscoverViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = ErumiApplication.container(application).mangaRepository
    private val _uiState = MutableStateFlow(DiscoverUiState())
    val uiState = _uiState.asStateFlow()
    private var loadJob: Job? = null

    init {
        viewModelScope.launch {
            repo.observeActiveSourceId().collect { sourceId ->
                loadJob?.cancel()
                val sourceGenres = try {
                    repo.getGenres()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    emptyList()
                }
                _uiState.update {
                    it.copy(
                        genres = listOf("All") + sourceGenres,
                        genre = if (it.genre == "All" || it.genre in sourceGenres) it.genre else "All",
                        sources = repo.listSources(),
                        activeSourceId = sourceId,
                        page = 1,
                        isLoading = true,
                        isLoadingMore = false,
                        error = null
                    )
                }
                loadJob = launch { loadPage(1, reset = true) }
            }
        }
    }

    fun selectSource(sourceId: String) {
        viewModelScope.launch {
            repo.setActiveSource(sourceId)
        }
    }

    fun setContentType(value: String) {
        _uiState.update { it.copy(contentType = value) }
        refresh()
    }

    fun setGenre(value: String) {
        _uiState.update { it.copy(genre = value) }
        refresh()
    }

    fun setStatus(value: String) {
        _uiState.update { it.copy(status = value) }
        refresh()
    }

    fun setSort(sort: MangaSortOption) {
        _uiState.update { it.copy(sort = sort) }
        refresh()
    }

    fun resetFilters() {
        _uiState.update {
            it.copy(
                contentType = "All",
                genre = "All",
                status = "All",
                sort = MangaSortOption.POPULARITY
            )
        }
        refresh()
    }

    fun refresh(isPull: Boolean = false) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = !isPull || it.items.isEmpty(),
                    isRefreshing = isPull,
                    isLoadingMore = false,
                    error = null,
                    page = 1
                )
            }
            loadPage(1, reset = true)
        }
    }

    fun loadNext() {
        val state = _uiState.value
        if (!state.hasNext || state.isLoadingMore || state.isLoading || state.items.isEmpty()) return
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            loadPage(state.page + 1, reset = false)
        }
    }

    private suspend fun loadPage(page: Int, reset: Boolean) {
        val state = _uiState.value
        val genre = state.genre.takeUnless { it == "All" }
        val status = state.status.takeUnless { it == "All" }?.lowercase()
        repo.browseProgressive(page, state.sort, genre, status)
            .collect { result ->
                when (result) {
                    is MangaResult.Success -> {
                        val filtered = result.data.items.filter { manga ->
                            when (state.contentType) {
                                "Manga" -> manga.contentType.name.equals("MANGA", true) || manga.contentType.name == "UNKNOWN"
                                "Manhwa" -> manga.contentType.name.equals("MANHWA", true) || manga.contentType.name == "UNKNOWN"
                                "Manhua" -> manga.contentType.name.equals("MANHUA", true) || manga.contentType.name == "UNKNOWN"
                                else -> true
                            }
                        }
                        _uiState.update {
                            val combined = if (reset) filtered else (it.items + filtered)
                            it.copy(
                                items = combined.distinctBy { m -> m.id },
                                page = page,
                                hasNext = result.data.hasNextPage,
                                isLoading = false,
                                isRefreshing = false,
                                isLoadingMore = false,
                                error = null
                            )
                        }
                    }
                    is MangaResult.Error -> {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isRefreshing = false,
                                isLoadingMore = false,
                                error = if (reset || it.items.isEmpty()) result.message else null
                            )
                        }
                    }
                }
            }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MangaDiscoverScreen(
    onMangaClick: (Manga) -> Unit,
    showHeader: Boolean = true,
    onSearchClick: (() -> Unit)? = null,
    viewModel: MangaDiscoverViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val gridState = rememberLazyGridState()
    val currentState by rememberUpdatedState(state)
    var showFilterSheet by remember { mutableStateOf(false) }
    var showSourceSheet by remember { mutableStateOf(false) }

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
                if (currentState.hasNext && !currentState.isLoadingMore && !currentState.isLoading) {
                    viewModel.loadNext()
                }
            }
    }

    val activeFilterCount = remember(state.contentType, state.genre, state.status, state.sort) {
        var count = 0
        if (state.contentType != "All") count++
        if (state.genre != "All") count++
        if (state.status != "All") count++
        if (state.sort != MangaSortOption.POPULARITY) count++
        count
    }

    val activeSourceName = remember(state.activeSourceId, state.sources) {
        if (state.activeSourceId == MangaSourceManager.AUTO_SOURCE_ID) {
            "All Sources"
        } else {
            state.sources.firstOrNull { it.id == state.activeSourceId }?.name ?: "Source"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ErumiBackground)
            .then(if (showHeader) Modifier.statusBarsPadding() else Modifier)
    ) {
        if (showHeader) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Manhua",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = ErumiPrimaryText
                    )
                    Text(
                        text = "Comics, manhwa & webtoons across sources",
                        style = MaterialTheme.typography.bodySmall,
                        color = ErumiSecondaryText
                    )
                }
                if (onSearchClick != null) {
                    IconButton(
                        onClick = onSearchClick,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(ErumiElevatedSurface)
                            .border(0.5.dp, ErumiBorder, androidx.compose.foundation.shape.CircleShape)
                    ) {
                        Icon(
                            imageVector = androidx.compose.material.icons.Icons.Default.Search,
                            contentDescription = "Search Manhua",
                            tint = ErumiPrimaryText,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = state.activeSourceId != MangaSourceManager.AUTO_SOURCE_ID,
                onClick = { showSourceSheet = true },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Public,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                trailingIcon = {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = { Text(activeSourceName) },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = ErumiCardBg,
                    labelColor = ErumiPrimaryText,
                    iconColor = ErumiSecondary,
                    selectedContainerColor = ErumiPrimary.copy(alpha = 0.2f),
                    selectedLabelColor = ErumiPrimary,
                    selectedLeadingIconColor = ErumiPrimary,
                    selectedTrailingIconColor = ErumiPrimary
                )
            )

            FilterChip(
                selected = activeFilterCount > 0,
                onClick = { showFilterSheet = true },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = {
                    Text(if (activeFilterCount > 0) "Filters ($activeFilterCount)" else "Filters")
                },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = ErumiCardBg,
                    labelColor = ErumiPrimaryText,
                    iconColor = ErumiSecondaryText,
                    selectedContainerColor = ErumiPrimary,
                    selectedLabelColor = com.erumi.nativeapp.ui.theme.ErumiOnPrimary,
                    selectedLeadingIconColor = com.erumi.nativeapp.ui.theme.ErumiOnPrimary
                )
            )

            if (state.sort != MangaSortOption.POPULARITY) {
                FilterChip(
                    selected = true,
                    onClick = { viewModel.setSort(MangaSortOption.POPULARITY) },
                    label = { Text(sortLabel(state.sort)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ErumiElevatedSurface,
                        selectedLabelColor = ErumiPrimary
                    )
                )
            }
            if (state.contentType != "All") {
                FilterChip(
                    selected = true,
                    onClick = { viewModel.setContentType("All") },
                    label = { Text(state.contentType) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ErumiElevatedSurface,
                        selectedLabelColor = ErumiPrimary
                    )
                )
            }
            if (state.status != "All") {
                FilterChip(
                    selected = true,
                    onClick = { viewModel.setStatus("All") },
                    label = { Text(state.status) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ErumiElevatedSurface,
                        selectedLabelColor = ErumiPrimary
                    )
                )
            }
            if (state.genre != "All") {
                FilterChip(
                    selected = true,
                    onClick = { viewModel.setGenre("All") },
                    label = { Text(state.genre) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ErumiElevatedSurface,
                        selectedLabelColor = ErumiPrimary
                    )
                )
            }
            if (activeFilterCount > 0) {
                TextButton(onClick = viewModel::resetFilters) {
                    Text("Reset", color = ErumiSecondary)
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        ErumiPullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { viewModel.refresh(isPull = true) },
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            when {
                state.isLoading && state.items.isEmpty() -> ShimmerLoader(
                    type = ShimmerType.GRID,
                    columns = GridCells.Adaptive(112.dp),
                    itemCount = 12,
                    modifier = Modifier.fillMaxSize()
                )
                state.error != null && state.items.isEmpty() -> MediaErrorState(
                    state.error.orEmpty(),
                    onRetry = { viewModel.refresh() }
                )
                !state.isLoading && state.items.isEmpty() -> MediaEmptyState(
                    message = "No titles match your filters",
                    subtitle = "Try resetting filters or choosing another source",
                    modifier = Modifier.fillMaxSize()
                )
                else -> {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(112.dp),
                        state = gridState,
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                    items(state.items, key = { it.id }) { manga ->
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
            }
        }
    }

    if (showFilterSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showFilterSheet = false },
            sheetState = sheetState,
            containerColor = ErumiElevatedSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Filter & Sort",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = ErumiPrimaryText
                    )
                    if (activeFilterCount > 0) {
                        TextButton(onClick = viewModel::resetFilters) {
                            Text("Reset All", color = ErumiSecondary)
                        }
                    }
                }

                Text("Format", style = MaterialTheme.typography.labelLarge, color = ErumiPrimary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("All", "Manhua", "Manhwa", "Manga").forEach { option ->
                        FilterChip(
                            selected = state.contentType == option,
                            onClick = { viewModel.setContentType(option) },
                            label = { Text(option) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ErumiPrimary,
                                selectedLabelColor = com.erumi.nativeapp.ui.theme.ErumiOnPrimary
                            )
                        )
                    }
                }

                Text("Sort By", style = MaterialTheme.typography.labelLarge, color = ErumiPrimary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MangaSortOption.entries.forEach { option ->
                        FilterChip(
                            selected = state.sort == option,
                            onClick = { viewModel.setSort(option) },
                            label = { Text(sortLabel(option)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ErumiPrimary,
                                selectedLabelColor = com.erumi.nativeapp.ui.theme.ErumiOnPrimary
                            )
                        )
                    }
                }

                Text("Publication Status", style = MaterialTheme.typography.labelLarge, color = ErumiPrimary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("All", "Ongoing", "Completed", "Hiatus").forEach { option ->
                        FilterChip(
                            selected = state.status == option,
                            onClick = { viewModel.setStatus(option) },
                            label = { Text(option) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ErumiPrimary,
                                selectedLabelColor = com.erumi.nativeapp.ui.theme.ErumiOnPrimary
                            )
                        )
                    }
                }

                if (state.genres.isNotEmpty()) {
                    Text("Genre", style = MaterialTheme.typography.labelLarge, color = ErumiPrimary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        state.genres.take(30).forEach { genre ->
                            FilterChip(
                                selected = state.genre == genre,
                                onClick = { viewModel.setGenre(genre) },
                                label = { Text(genre) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ErumiPrimary,
                                    selectedLabelColor = com.erumi.nativeapp.ui.theme.ErumiOnPrimary
                                )
                            )
                        }
                    }
                }

                Button(
                    onClick = { showFilterSheet = false },
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(top = 6.dp, bottom = 20.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ErumiPrimary),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Done", color = com.erumi.nativeapp.ui.theme.ErumiOnPrimary, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showSourceSheet) {
        val sourceSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showSourceSheet = false },
            sheetState = sourceSheetState,
            containerColor = ErumiElevatedSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "Select Source",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = ErumiPrimaryText
                )
                Spacer(modifier = Modifier.height(10.dp))
                val sourceEntries = listOf(
                    MangaSourceManager.AUTO_SOURCE_ID to "All Sources (Auto)"
                ) + state.sources.map { it.id to it.name }
                sourceEntries.forEachIndexed { idx, (id, name) ->
                    val selected = state.activeSourceId == id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewModel.selectSource(id)
                                showSourceSheet = false
                            }
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = name,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) ErumiPrimary else ErumiPrimaryText
                            )
                        )
                        if (selected) {
                            Icon(imageVector = Icons.Default.Check, contentDescription = null, tint = ErumiPrimary)
                        }
                    }
                    if (idx < sourceEntries.lastIndex) {
                        HorizontalDivider(color = ErumiBorder, thickness = 0.5.dp)
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}

private fun sortLabel(option: MangaSortOption): String = when (option) {
    MangaSortOption.POPULARITY -> "Popularity"
    MangaSortOption.LATEST_UPDATES -> "Latest Updates"
    MangaSortOption.RECENTLY_ADDED -> "New Releases"
    MangaSortOption.ALPHABETICAL -> "A–Z"
    MangaSortOption.RATING -> "Top Rated"
}
