package com.erumi.nativeapp.features.watchlist

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.erumi.nativeapp.domain.model.Anime
import com.erumi.nativeapp.manga.domain.models.MangaLibraryItem
import com.erumi.nativeapp.manga.domain.models.MangaLibraryStatus
import com.erumi.nativeapp.manga.presentation.library.MangaLibraryViewModel
import com.erumi.nativeapp.shared.ui.components.MediaPosterCard
import com.erumi.nativeapp.ui.theme.ErumiBackground
import com.erumi.nativeapp.ui.theme.ErumiCardBg
import com.erumi.nativeapp.ui.theme.ErumiElevatedSurface
import com.erumi.nativeapp.ui.theme.ErumiError
import com.erumi.nativeapp.ui.theme.ErumiHairline
import com.erumi.nativeapp.ui.theme.ErumiMuted
import com.erumi.nativeapp.ui.theme.ErumiPrimary
import com.erumi.nativeapp.ui.theme.ErumiPrimaryText
import com.erumi.nativeapp.ui.theme.ErumiSecondaryText

enum class LibraryMediaFilter(val label: String) {
    ALL("All"),
    ANIME("Anime"),
    MANHUA("Manhua")
}

@Composable
fun WatchlistScreen(
    onAnimeClick: (Anime) -> Unit,
    onMangaClick: (mangaId: String, title: String) -> Unit = { _, _ -> },
    viewModel: WatchlistViewModel = viewModel(),
    mangaViewModel: MangaLibraryViewModel = viewModel()
) {
    val animeState by viewModel.uiState.collectAsState()
    val mangaItems by mangaViewModel.items.collectAsState()

    var selectedTab by rememberSaveable { mutableStateOf(LibraryMediaFilter.ALL) }
    var selectedMangaStatus by remember { mutableStateOf<MangaLibraryStatus?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var isSearchActive by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }

    var animeToRemove by remember { mutableStateOf<Anime?>(null) }
    var mangaToManage by remember { mutableStateOf<MangaLibraryItem?>(null) }

    BackHandler(enabled = isSearchActive) {
        searchQuery = ""
        isSearchActive = false
    }

    LaunchedEffect(isSearchActive) {
        if (isSearchActive) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    val normalizedQuery = remember(searchQuery) { searchQuery.trim() }

    val filteredAnime = remember(animeState.watchlist, normalizedQuery) {
        val base = animeState.watchlist.distinctBy { it.id.ifBlank { it.title } }
        if (normalizedQuery.isEmpty()) base
        else base.filter { it.title.contains(normalizedQuery, ignoreCase = true) }
    }

    val filteredManga = remember(mangaItems, selectedMangaStatus, normalizedQuery, selectedTab) {
        mangaItems
            .asSequence()
            .distinctBy { it.mangaId }
            .filter { selectedTab != LibraryMediaFilter.MANHUA || selectedMangaStatus == null || it.status == selectedMangaStatus }
            .filter { normalizedQuery.isEmpty() || it.title.contains(normalizedQuery, ignoreCase = true) }
            .sortedByDescending { it.updatedAt }
            .toList()
    }

    val totalSavedCount = animeState.watchlist.size + mangaItems.size

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ErumiBackground)
            .statusBarsPadding()
    ) {
        // Editorial Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Library",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = ErumiPrimaryText
                )
                Text(
                    text = when (selectedTab) {
                        LibraryMediaFilter.ALL -> "${animeState.watchlist.size} Anime \u00b7 ${mangaItems.size} Manhua"
                        LibraryMediaFilter.ANIME -> "${filteredAnime.size} Saved Anime"
                        LibraryMediaFilter.MANHUA -> "${filteredManga.size} Saved Manhua"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = ErumiMuted
                )
            }

            if (totalSavedCount > 0) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(ErumiElevatedSurface)
                        .border(0.5.dp, ErumiHairline, CircleShape)
                        .clickable {
                            isSearchActive = !isSearchActive
                            if (!isSearchActive) searchQuery = ""
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isSearchActive) Icons.Default.Close else Icons.Default.Search,
                        contentDescription = if (isSearchActive) "Close search" else "Filter library",
                        tint = ErumiPrimaryText,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Inline Filter Input
        AnimatedVisibility(visible = isSearchActive) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 10.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ErumiElevatedSurface)
                    .border(0.5.dp, ErumiHairline, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = ErumiMuted,
                        modifier = Modifier.size(18.dp)
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Filter saved titles...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ErumiMuted
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = ErumiPrimaryText),
                            cursorBrush = SolidColor(ErumiPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(searchFocusRequester)
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Clear",
                            tint = ErumiMuted,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { searchQuery = "" }
                        )
                    }
                }
            }
        }

        // Clean Filter Pills (No heavy header bar box)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(LibraryMediaFilter.entries) { tab ->
                val selected = selectedTab == tab
                LibraryStatusPill(
                    label = tab.label,
                    selected = selected,
                    onClick = { selectedTab = tab }
                )
            }
            if (selectedTab == LibraryMediaFilter.MANHUA && mangaItems.isNotEmpty()) {
                items(MangaLibraryStatus.entries) { status ->
                    val count = mangaItems.count { it.status == status }
                    if (count > 0 || selectedMangaStatus == status) {
                        LibraryStatusPill(
                            label = "${status.displayLabel()} ($count)",
                            selected = selectedMangaStatus == status,
                            onClick = {
                                selectedMangaStatus = if (selectedMangaStatus == status) null else status
                            }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        val showAnimeSection = (selectedTab == LibraryMediaFilter.ALL || selectedTab == LibraryMediaFilter.ANIME) && filteredAnime.isNotEmpty()
        val showMangaSection = (selectedTab == LibraryMediaFilter.ALL || selectedTab == LibraryMediaFilter.MANHUA) && filteredManga.isNotEmpty()

        if (!showAnimeSection && !showMangaSection) {
            LibraryEmptyState(
                hasSavedItems = totalSavedCount > 0,
                selectedTab = selectedTab,
                query = normalizedQuery
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (showAnimeSection) {
                    if (selectedTab == LibraryMediaFilter.ALL) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "hdr_anime") {
                            LibrarySectionHeader(title = "Anime Watchlist", count = filteredAnime.size)
                        }
                    }
                    items(
                        items = filteredAnime,
                        key = { "anime_${it.id.ifBlank { it.title }}" }
                    ) { anime ->
                        MediaPosterCard(
                            anime = anime,
                            onClick = { onAnimeClick(anime) },
                            onLongClick = { animeToRemove = anime },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                if (showMangaSection) {
                    if (selectedTab == LibraryMediaFilter.ALL) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "hdr_manhua") {
                            LibrarySectionHeader(
                                title = "Manhua Library",
                                count = filteredManga.size,
                                modifier = if (showAnimeSection) Modifier.padding(top = 6.dp) else Modifier
                            )
                        }
                    }
                    items(
                        items = filteredManga,
                        key = { "manga_${it.mangaId}" }
                    ) { item ->
                        MediaPosterCard(
                            title = item.title,
                            coverUrl = item.coverUrl,
                            onClick = { onMangaClick(item.mangaId, item.title) },
                            onLongClick = { mangaToManage = item },
                            subtitle = item.latestChapter ?: item.status.displayLabel(),
                            badgeText = item.status.shortBadgeLabel(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }

    // Confirm remove Anime
    animeToRemove?.let { target ->
        AlertDialog(
            onDismissRequest = { animeToRemove = null },
            containerColor = ErumiElevatedSurface,
            titleContentColor = ErumiPrimaryText,
            textContentColor = ErumiSecondaryText,
            title = { Text("Remove from Library", style = MaterialTheme.typography.titleMedium) },
            text = { Text("Remove \"${target.title}\" from your saved anime watchlist?") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.removeFromWatchlist(target)
                    animeToRemove = null
                }) {
                    Text("Remove", color = ErumiError, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { animeToRemove = null }) {
                    Text("Cancel", color = ErumiSecondaryText)
                }
            }
        )
    }

    // Manage Manhua Reading Status or Remove
    mangaToManage?.let { target ->
        AlertDialog(
            onDismissRequest = { mangaToManage = null },
            containerColor = ErumiElevatedSurface,
            titleContentColor = ErumiPrimaryText,
            textContentColor = ErumiSecondaryText,
            title = {
                Text(
                    text = target.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Reading Status",
                        style = MaterialTheme.typography.labelMedium,
                        color = ErumiMuted,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                    MangaLibraryStatus.entries.forEach { status ->
                        val isCurrent = target.status == status
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isCurrent) ErumiPrimary.copy(alpha = 0.14f) else Color.Transparent)
                                .clickable {
                                    mangaViewModel.updateStatus(target.mangaId, status)
                                    mangaToManage = null
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = status.displayLabel(),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = if (isCurrent) ErumiPrimary else ErumiPrimaryText
                            )
                            if (isCurrent) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = ErumiPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    HorizontalDivider(color = ErumiHairline, thickness = 0.5.dp)
                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                mangaViewModel.remove(target.mangaId)
                                mangaToManage = null
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = null,
                            tint = ErumiError,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Remove from Library",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = ErumiError
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { mangaToManage = null }) {
                    Text("Close", color = ErumiSecondaryText)
                }
            }
        )
    }
}

@Composable
private fun LibrarySectionHeader(
    title: String,
    count: Int,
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
        Text(
            text = "$count",
            style = MaterialTheme.typography.labelMedium,
            color = ErumiPrimary
        )
    }
}

@Composable
private fun LibraryStatusPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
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
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = if (selected) ErumiPrimary else ErumiSecondaryText,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun LibraryEmptyState(
    hasSavedItems: Boolean,
    selectedTab: LibraryMediaFilter,
    query: String
) {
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
                imageVector = Icons.Default.Bookmarks,
                contentDescription = null,
                tint = ErumiMuted,
                modifier = Modifier.size(44.dp)
            )
            Text(
                text = when {
                    query.isNotEmpty() -> "No matches for \"$query\""
                    hasSavedItems -> "No saved ${selectedTab.label.lowercase()} yet"
                    else -> "Your Library is Empty"
                },
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = ErumiPrimaryText
            )
            Text(
                text = when {
                    query.isNotEmpty() -> "Try a shorter keyword or switch filter tabs."
                    else -> "Bookmark anime or manhua from any details page to build your collection."
                },
                style = MaterialTheme.typography.bodySmall,
                color = ErumiMuted
            )
        }
    }
}

private fun MangaLibraryStatus.displayLabel(): String = when (this) {
    MangaLibraryStatus.READING -> "Reading"
    MangaLibraryStatus.COMPLETED -> "Completed"
    MangaLibraryStatus.ON_HOLD -> "On Hold"
    MangaLibraryStatus.PLAN_TO_READ -> "Plan to Read"
    MangaLibraryStatus.DROPPED -> "Dropped"
}

private fun MangaLibraryStatus.shortBadgeLabel(): String = when (this) {
    MangaLibraryStatus.READING -> "Reading"
    MangaLibraryStatus.COMPLETED -> "Done"
    MangaLibraryStatus.ON_HOLD -> "Hold"
    MangaLibraryStatus.PLAN_TO_READ -> "Planned"
    MangaLibraryStatus.DROPPED -> "Dropped"
}
