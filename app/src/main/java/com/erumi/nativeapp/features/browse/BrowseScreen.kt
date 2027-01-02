package com.erumi.nativeapp.features.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.lifecycle.viewmodel.compose.viewModel
import com.erumi.nativeapp.domain.model.Anime
import com.erumi.nativeapp.shared.ui.components.ErumiPullToRefreshBox
import com.erumi.nativeapp.shared.ui.components.MediaEmptyState
import com.erumi.nativeapp.shared.ui.components.MediaPosterCard
import com.erumi.nativeapp.shared.ui.components.ShimmerLoader
import com.erumi.nativeapp.shared.ui.components.ShimmerType
import com.erumi.nativeapp.ui.components.ErrorView
import com.erumi.nativeapp.ui.theme.ErumiBackground
import com.erumi.nativeapp.ui.theme.ErumiCardBg
import com.erumi.nativeapp.ui.theme.ErumiElevatedSurface
import com.erumi.nativeapp.ui.theme.ErumiHairline
import com.erumi.nativeapp.ui.theme.ErumiPrimary
import com.erumi.nativeapp.ui.theme.ErumiPrimaryText
import com.erumi.nativeapp.ui.theme.ErumiSecondary
import com.erumi.nativeapp.ui.theme.ErumiSecondaryText
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

private val ANIME_GENRES = listOf(
    "All", "Action", "Adventure", "Comedy", "Drama", "Fantasy", "Romance",
    "Sci-Fi", "Mystery", "Supernatural", "Psychological", "Thriller", "Horror", "Sports", "Slice of Life"
)

private val ANIME_FORMATS = listOf("All", "TV", "MOVIE", "OVA", "ONA")

private val ANIME_STATUSES = listOf("All", "RELEASING", "FINISHED", "NOT_YET_RELEASED")

private val ANIME_SORTS = listOf(
    "TRENDING_DESC" to "Trending",
    "POPULARITY_DESC" to "Most Popular",
    "SCORE_DESC" to "Top Rated",
    "START_DATE_DESC" to "Newest",
    "TITLE_ROMAJI" to "A–Z"
)

@Composable
fun BrowseScreen(
    onAnimeClick: (Anime) -> Unit,
    onSearchClick: () -> Unit = {},
    viewModel: BrowseViewModel = viewModel()
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ErumiBackground)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Anime",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = ErumiPrimaryText
                )
                Text(
                    text = "Trending series, movies & seasonal picks",
                    style = MaterialTheme.typography.bodySmall,
                    color = ErumiSecondaryText
                )
            }
            IconButton(
                onClick = onSearchClick,
                modifier = Modifier
                    .size(38.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(ErumiElevatedSurface)
                    .border(0.5.dp, ErumiHairline, androidx.compose.foundation.shape.CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Search Anime",
                    tint = ErumiPrimaryText,
                    modifier = Modifier.size(19.dp)
                )
            }
        }

        AnimeExploreContent(
            onAnimeClick = onAnimeClick,
            viewModel = viewModel
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AnimeExploreContent(
    onAnimeClick: (Anime) -> Unit,
    viewModel: BrowseViewModel
) {
    val state by viewModel.uiState.collectAsState()
    val gridState = rememberLazyGridState()
    val currentState by rememberUpdatedState(state)
    var showFilterSheet by remember { mutableStateOf(false) }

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
                    viewModel.loadNext()
                }
            }
    }

    val activeFilterCount = remember(state.selectedGenre, state.selectedFormat, state.selectedStatus, state.selectedSort) {
        var count = 0
        if (state.selectedGenre != "All") count++
        if (state.selectedFormat != "All") count++
        if (state.selectedStatus != "All") count++
        if (state.selectedSort != "TRENDING_DESC") count++
        count
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = activeFilterCount > 0,
                onClick = { showFilterSheet = true },
                leadingIcon = {
                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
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
            if (state.selectedSort != "TRENDING_DESC") {
                val label = ANIME_SORTS.firstOrNull { it.first == state.selectedSort }?.second ?: state.selectedSort
                FilterChip(
                    selected = true,
                    onClick = { viewModel.setSort("TRENDING_DESC") },
                    label = { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ErumiElevatedSurface,
                        selectedLabelColor = ErumiPrimary
                    )
                )
            }
            if (state.selectedFormat != "All") {
                FilterChip(
                    selected = true,
                    onClick = { viewModel.setFormat("All") },
                    label = { Text(state.selectedFormat) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ErumiElevatedSurface,
                        selectedLabelColor = ErumiPrimary
                    )
                )
            }
            if (state.selectedStatus != "All") {
                FilterChip(
                    selected = true,
                    onClick = { viewModel.setStatus("All") },
                    label = { Text(animeStatusLabel(state.selectedStatus)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ErumiElevatedSurface,
                        selectedLabelColor = ErumiPrimary
                    )
                )
            }
            if (state.selectedGenre != "All") {
                FilterChip(
                    selected = true,
                    onClick = { viewModel.filterByGenre("All") },
                    label = { Text(state.selectedGenre) },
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

        ErumiPullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { viewModel.refresh() },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            when {
                state.isLoading && state.animeList.isEmpty() -> {
                    ShimmerLoader(
                        type = ShimmerType.GRID,
                        columns = GridCells.Adaptive(minSize = 112.dp),
                        itemCount = 12,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                state.error != null && state.animeList.isEmpty() -> {
                    ErrorView(
                        message = state.error.orEmpty(),
                        onRetry = { viewModel.refresh(initial = true) },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                state.animeList.isEmpty() -> {
                    MediaEmptyState(
                        message = "No anime found",
                        subtitle = "Try resetting filters or choosing another genre",
                        modifier = Modifier.fillMaxSize()
                    )
                }
                else -> {
                    val uniqueAnimeList = remember(state.animeList) {
                        state.animeList.distinctBy { it.id.ifBlank { it.title } }
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 112.dp),
                        state = gridState,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(
                            items = uniqueAnimeList,
                            key = { it.id.ifBlank { it.title } }
                        ) { anime ->
                            MediaPosterCard(
                                anime = anime,
                                onClick = { onAnimeClick(anime) },
                                modifier = Modifier.fillMaxWidth()
                            )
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
                        text = "Filter & Sort Anime",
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
                    ANIME_FORMATS.forEach { fmt ->
                        FilterChip(
                            selected = state.selectedFormat == fmt,
                            onClick = { viewModel.setFormat(fmt) },
                            label = { Text(fmt) },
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
                    ANIME_SORTS.forEach { (key, label) ->
                        FilterChip(
                            selected = state.selectedSort == key,
                            onClick = { viewModel.setSort(key) },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ErumiPrimary,
                                selectedLabelColor = com.erumi.nativeapp.ui.theme.ErumiOnPrimary
                            )
                        )
                    }
                }

                Text("Status", style = MaterialTheme.typography.labelLarge, color = ErumiPrimary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ANIME_STATUSES.forEach { status ->
                        FilterChip(
                            selected = state.selectedStatus == status,
                            onClick = { viewModel.setStatus(status) },
                            label = { Text(animeStatusLabel(status)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ErumiPrimary,
                                selectedLabelColor = com.erumi.nativeapp.ui.theme.ErumiOnPrimary
                            )
                        )
                    }
                }

                Text("Genre", style = MaterialTheme.typography.labelLarge, color = ErumiPrimary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ANIME_GENRES.forEach { genre ->
                        FilterChip(
                            selected = state.selectedGenre == genre,
                            onClick = { viewModel.filterByGenre(genre) },
                            label = { Text(genre) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ErumiPrimary,
                                selectedLabelColor = com.erumi.nativeapp.ui.theme.ErumiOnPrimary
                            )
                        )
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
}

private fun animeStatusLabel(status: String): String = when (status) {
    "RELEASING" -> "Airing"
    "FINISHED" -> "Completed"
    "NOT_YET_RELEASED" -> "Upcoming"
    else -> "All"
}
