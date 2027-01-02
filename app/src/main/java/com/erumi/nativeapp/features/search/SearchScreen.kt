package com.erumi.nativeapp.features.search

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.erumi.nativeapp.domain.model.Anime
import com.erumi.nativeapp.manga.domain.models.Manga
import com.erumi.nativeapp.manga.presentation.search.MangaSearchViewModel
import com.erumi.nativeapp.shared.ui.components.MediaPosterCard
import com.erumi.nativeapp.shared.ui.components.ShimmerPosterCard
import com.erumi.nativeapp.shared.ui.components.rememberShimmerBrush
import com.erumi.nativeapp.ui.theme.ErumiBackground
import com.erumi.nativeapp.ui.theme.ErumiCardBg
import com.erumi.nativeapp.ui.theme.ErumiElevatedSurface
import com.erumi.nativeapp.ui.theme.ErumiError
import com.erumi.nativeapp.ui.theme.ErumiHairline
import com.erumi.nativeapp.ui.theme.ErumiMuted
import com.erumi.nativeapp.ui.theme.ErumiPrimary
import com.erumi.nativeapp.ui.theme.ErumiPrimaryText
import com.erumi.nativeapp.ui.theme.ErumiSecondaryText

enum class SearchMediaFilter(val label: String) {
    ALL("All"),
    ANIME("Anime"),
    MANHUA("Manhua")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    onAnimeClick: (Anime) -> Unit,
    onMangaClick: (Manga) -> Unit = {},
    onBackClick: () -> Unit = {},
    viewModel: SearchViewModel = viewModel(),
    mangaViewModel: MangaSearchViewModel = viewModel()
) {
    val animeState by viewModel.uiState.collectAsState()
    val mangaState by mangaViewModel.uiState.collectAsState()

    var filterMode by rememberSaveable { mutableStateOf(SearchMediaFilter.ALL) }
    var queryText by rememberSaveable { mutableStateOf(animeState.query) }

    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        if (queryText.isBlank()) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    fun updateQuery(newValue: String) {
        queryText = newValue
        viewModel.onQueryChange(newValue)
        mangaViewModel.onQueryChange(newValue)
    }

    fun submitSearch(term: String) {
        val trimmed = term.trim()
        if (trimmed.isBlank()) return
        queryText = trimmed
        keyboardController?.hide()
        viewModel.performSearch(trimmed)
        mangaViewModel.searchNow(trimmed)
    }

    val popularTags = remember {
        listOf(
            "Solo Leveling",
            "Frieren",
            "Jujutsu Kaisen",
            "Omniscient Reader",
            "One Piece",
            "Nano Machine",
            "Demon Slayer",
            "Bleach"
        )
    }

    val uniqueAnimeResults = remember(animeState.searchResults) {
        animeState.searchResults.distinctBy { it.id.ifBlank { it.title } }
    }
    val uniqueMangaResults = remember(mangaState.results) {
        mangaState.results.distinctBy { it.id.ifBlank { it.url } }
    }
    val mergedHistory = remember(animeState.recentSearches, mangaState.history) {
        (animeState.recentSearches + mangaState.history).distinct()
    }

    val showResultsMode = queryText.isNotBlank() || animeState.hasSearched || mangaState.searched

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ErumiBackground)
            .statusBarsPadding()
    ) {
        // Editorial Top Search Bar with Back button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(onClick = onBackClick) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = ErumiPrimaryText
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ErumiElevatedSurface)
                    .border(0.5.dp, ErumiHairline, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 11.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = ErumiMuted,
                        modifier = Modifier.size(18.dp)
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        if (queryText.isEmpty()) {
                            Text(
                                text = "Search anime, manhua, manga...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ErumiMuted,
                                maxLines = 1
                            )
                        }
                        BasicTextField(
                            value = queryText,
                            onValueChange = ::updateQuery,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = ErumiPrimaryText),
                            cursorBrush = SolidColor(ErumiPrimary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { submitSearch(queryText) }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                        )
                    }
                    if (queryText.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Clear search",
                            tint = ErumiMuted,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { updateQuery("") }
                        )
                    }
                }
            }
        }

        // Lightweight Filter Pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SearchMediaFilter.entries.forEach { tab ->
                val selected = filterMode == tab
                Surface(
                    shape = RoundedCornerShape(100.dp),
                    color = if (selected) ErumiPrimary.copy(alpha = 0.16f) else ErumiCardBg,
                    modifier = Modifier
                        .border(
                            0.5.dp,
                            if (selected) ErumiPrimary else ErumiHairline,
                            RoundedCornerShape(100.dp)
                        )
                        .clip(RoundedCornerShape(100.dp))
                        .clickable { filterMode = tab }
                ) {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = if (selected) ErumiPrimary else ErumiSecondaryText,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (!showResultsMode) {
            // Discovery / Recent Searches Idle View
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                if (mergedHistory.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.History,
                                    contentDescription = null,
                                    tint = ErumiPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Recent Searches",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = ErumiPrimaryText
                                )
                            }
                            TextButton(onClick = {
                                viewModel.clearAllRecentSearches()
                                mangaViewModel.clearHistory()
                            }) {
                                Text("Clear", color = ErumiMuted, style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            mergedHistory.take(12).forEach { term ->
                                Surface(
                                    shape = RoundedCornerShape(100.dp),
                                    color = ErumiCardBg,
                                    modifier = Modifier
                                        .border(0.5.dp, ErumiHairline, RoundedCornerShape(100.dp))
                                        .clip(RoundedCornerShape(100.dp))
                                        .clickable { submitSearch(term) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = term,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = ErumiPrimaryText
                                        )
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Remove",
                                            tint = ErumiMuted,
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clickable {
                                                    viewModel.deleteRecentSearch(term)
                                                    mangaViewModel.deleteSearchHistory(term)
                                                }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                            contentDescription = null,
                            tint = ErumiPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Popular Searches",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = ErumiPrimaryText
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        popularTags.forEach { tag ->
                            Surface(
                                shape = RoundedCornerShape(100.dp),
                                color = ErumiElevatedSurface,
                                modifier = Modifier
                                    .border(0.5.dp, ErumiHairline, RoundedCornerShape(100.dp))
                                    .clip(RoundedCornerShape(100.dp))
                                    .clickable { submitSearch(tag) }
                            ) {
                                Text(
                                    text = tag,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ErumiSecondaryText,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }
        } else {
            val includeAnime = filterMode == SearchMediaFilter.ALL || filterMode == SearchMediaFilter.ANIME
            val includeManga = filterMode == SearchMediaFilter.ALL || filterMode == SearchMediaFilter.MANHUA

            val trimmedQuery = queryText.trim()
            val animeMatchesQuery = animeState.query.trim().equals(trimmedQuery, ignoreCase = true)
            val mangaMatchesQuery = mangaState.query.trim().equals(trimmedQuery, ignoreCase = true)
            val bothLoadedAndEmpty =
                (!includeAnime || (animeMatchesQuery && animeState.hasSearched && !animeState.isSearching && animeState.error == null && uniqueAnimeResults.isEmpty())) &&
                    (!includeManga || (mangaMatchesQuery && mangaState.searched && !mangaState.isLoading && mangaState.error == null && uniqueMangaResults.isEmpty()))

            if (bothLoadedAndEmpty && trimmedQuery.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = ErumiMuted,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = "No results for \"$queryText\"",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = ErumiPrimaryText
                        )
                        Text(
                            text = "Check spelling, try an alternate title, or switch All / Anime / Manhua tabs.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ErumiMuted
                        )
                    }
                }
            } else {
                val shimmerBrush = rememberShimmerBrush()
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(112.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding(),
                    contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 28.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (includeAnime) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "search_hdr_anime") {
                            SearchSectionHeader(
                                title = "Anime Results",
                                count = uniqueAnimeResults.size,
                                isLoading = animeState.isSearching
                            )
                        }
                        if (animeState.isSearching && uniqueAnimeResults.isEmpty()) {
                            items(6, key = { "anime_shimmer_$it" }) {
                                ShimmerPosterCard(modifier = Modifier.fillMaxWidth(), brush = shimmerBrush)
                            }
                        } else if (animeState.error != null && uniqueAnimeResults.isEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }, key = "anime_err") {
                                SearchInlineError(
                                    message = animeState.error ?: "Failed to search anime",
                                    onRetry = { viewModel.performSearch(queryText) }
                                )
                            }
                        } else if (uniqueAnimeResults.isEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }, key = "anime_none") {
                                Text(
                                    text = "No anime matches found.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ErumiMuted
                                )
                            }
                        } else {
                            items(
                                items = uniqueAnimeResults,
                                key = { "anime_${it.id.ifBlank { it.title }}" }
                            ) { anime ->
                                MediaPosterCard(
                                    anime = anime,
                                    onClick = { onAnimeClick(anime) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    if (includeManga) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "search_hdr_manga") {
                            SearchSectionHeader(
                                title = "Manhua & Manga Results",
                                count = uniqueMangaResults.size,
                                isLoading = mangaState.isLoading,
                                modifier = if (includeAnime) Modifier.padding(top = 8.dp) else Modifier
                            )
                        }
                        if (mangaState.isLoading && uniqueMangaResults.isEmpty()) {
                            items(6, key = { "manga_shimmer_$it" }) {
                                ShimmerPosterCard(modifier = Modifier.fillMaxWidth(), brush = shimmerBrush)
                            }
                        } else if (mangaState.error != null && uniqueMangaResults.isEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }, key = "manga_err") {
                                SearchInlineError(
                                    message = mangaState.error ?: "Failed to search manhua",
                                    onRetry = { mangaViewModel.searchNow(queryText) }
                                )
                            }
                        } else if (uniqueMangaResults.isEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }, key = "manga_none") {
                                Text(
                                    text = "No manhua matches found on active source.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ErumiMuted
                                )
                            }
                        } else {
                            items(
                                items = uniqueMangaResults,
                                key = { "manga_${it.id.ifBlank { it.url }}" }
                            ) { manga ->
                                MediaPosterCard(
                                    manga = manga,
                                    onClick = { onMangaClick(manga) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            if (mangaState.hasNext) {
                                item(span = { GridItemSpan(maxLineSpan) }, key = "manga_load_more") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (mangaState.isLoadingMore) {
                                            CircularProgressIndicator(
                                                color = ErumiPrimary,
                                                modifier = Modifier.size(26.dp),
                                                strokeWidth = 2.5.dp
                                            )
                                        } else {
                                            OutlinedButton(
                                                onClick = { mangaViewModel.loadMore() },
                                                shape = RoundedCornerShape(10.dp),
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = ErumiPrimary)
                                            ) {
                                                Text("Load More Manhua")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchSectionHeader(
    title: String,
    count: Int,
    isLoading: Boolean,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = ErumiPrimaryText
        )
        if (isLoading) {
            CircularProgressIndicator(
                color = ErumiPrimary,
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp
            )
        } else {
            Text(
                text = "$count",
                style = MaterialTheme.typography.labelMedium,
                color = ErumiPrimary
            )
        }
    }
}

@Composable
private fun SearchInlineError(
    message: String,
    onRetry: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = ErumiCardBg,
        modifier = Modifier
            .fillMaxWidth()
            .border(0.5.dp, ErumiHairline, RoundedCornerShape(10.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = ErumiError,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
            Button(
                onClick = onRetry,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ErumiPrimary, contentColor = com.erumi.nativeapp.ui.theme.ErumiOnPrimary)
            ) {
                Text("Retry", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
            }
        }
    }
}
