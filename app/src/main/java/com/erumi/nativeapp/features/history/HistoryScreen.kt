package com.erumi.nativeapp.features.history

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.erumi.nativeapp.domain.model.WatchProgress
import com.erumi.nativeapp.manga.domain.models.MangaHistoryEntry
import com.erumi.nativeapp.manga.presentation.components.MangaCoverImage
import com.erumi.nativeapp.manga.presentation.history.MangaHistoryViewModel
import com.erumi.nativeapp.ui.theme.ErumiBackground
import com.erumi.nativeapp.ui.theme.ErumiCardBg
import com.erumi.nativeapp.ui.theme.ErumiElevatedSurface
import com.erumi.nativeapp.ui.theme.ErumiError
import com.erumi.nativeapp.ui.theme.ErumiHairline
import com.erumi.nativeapp.ui.theme.ErumiMuted
import com.erumi.nativeapp.ui.theme.ErumiPrimary
import com.erumi.nativeapp.ui.theme.ErumiPrimaryText
import com.erumi.nativeapp.ui.theme.ErumiSecondaryText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class HistoryMediaFilter(val label: String) {
    ALL("All"),
    ANIME("Anime"),
    MANHUA("Manhua")
}

private sealed interface UnifiedHistoryItem {
    val sortTime: Long
    val uniqueKey: String
    val title: String

    data class AnimeWatch(val progress: WatchProgress) : UnifiedHistoryItem {
        override val sortTime: Long get() = progress.updatedAt
        override val uniqueKey: String get() = "anime_${progress.animeId}_${progress.episodeNumber}"
        override val title: String get() = progress.animeTitle
    }

    data class MangaRead(val entry: MangaHistoryEntry) : UnifiedHistoryItem {
        override val sortTime: Long get() = entry.openedAt
        override val uniqueKey: String get() = "manga_${entry.mangaId}"
        override val title: String get() = entry.title
    }
}

@Composable
fun HistoryScreen(
    onBackClick: () -> Unit,
    onResumeWatch: (WatchProgress) -> Unit,
    onOpenManga: (MangaHistoryEntry) -> Unit = {},
    onOpenStats: (() -> Unit)? = null,
    viewModel: HistoryViewModel = viewModel(),
    mangaViewModel: MangaHistoryViewModel = viewModel()
) {
    val animeState by viewModel.uiState.collectAsState()
    val mangaItems by mangaViewModel.items.collectAsState()

    var filterMode by rememberSaveable { mutableStateOf(HistoryMediaFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var isSearchActive by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }

    var showConfirmClear by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<UnifiedHistoryItem?>(null) }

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

    val combinedItems = remember(animeState.historyItems, mangaItems, filterMode, normalizedQuery) {
        val list = buildList {
            if (filterMode == HistoryMediaFilter.ALL || filterMode == HistoryMediaFilter.ANIME) {
                animeState.historyItems.forEach { add(UnifiedHistoryItem.AnimeWatch(it)) }
            }
            if (filterMode == HistoryMediaFilter.ALL || filterMode == HistoryMediaFilter.MANHUA) {
                mangaItems.forEach { add(UnifiedHistoryItem.MangaRead(it)) }
            }
        }
        list.asSequence()
            .filter { normalizedQuery.isEmpty() || it.title.contains(normalizedQuery, ignoreCase = true) }
            .sortedByDescending { it.sortTime }
            .toList()
    }

    val totalCount = animeState.historyItems.size + mangaItems.size

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ErumiBackground)
            .statusBarsPadding()
    ) {
        // Editorial Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBackClick) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = ErumiPrimaryText
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column {
                    Text(
                        text = "History",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = ErumiPrimaryText
                    )
                    Text(
                        text = "${animeState.historyItems.size} Watched \u00b7 ${mangaItems.size} Read",
                        style = MaterialTheme.typography.labelSmall,
                        color = ErumiMuted
                    )
                }
            }

            Row {
                if (onOpenStats != null) {
                    IconButton(onClick = onOpenStats) {
                        Icon(
                            imageVector = Icons.Rounded.BarChart,
                            contentDescription = "Statistics",
                            tint = ErumiPrimary
                        )
                    }
                }
                if (totalCount > 0) {
                    IconButton(
                        onClick = {
                            isSearchActive = !isSearchActive
                            if (!isSearchActive) searchQuery = ""
                        }
                    ) {
                        Icon(
                            imageVector = if (isSearchActive) Icons.Default.Close else Icons.Default.Search,
                            contentDescription = if (isSearchActive) "Close search" else "Filter history",
                            tint = ErumiPrimaryText
                        )
                    }
                    IconButton(onClick = { showConfirmClear = true }) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = "Clear history",
                            tint = ErumiError
                        )
                    }
                }
            }
        }

        // Inline Search Input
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
                                text = "Search watch or reading history...",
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

        // Lightweight Filter Pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HistoryMediaFilter.entries.forEach { tab ->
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

        Spacer(modifier = Modifier.height(6.dp))

        if (combinedItems.isEmpty()) {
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
                        imageVector = Icons.Default.History,
                        contentDescription = null,
                        tint = ErumiMuted,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = if (normalizedQuery.isNotEmpty()) "No matching history" else "No Recent Activity",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = ErumiPrimaryText
                    )
                    Text(
                        text = if (normalizedQuery.isNotEmpty()) {
                            "Try another keyword or clear the search filter."
                        } else {
                            "Episodes you watch and chapters you read will show up here for instant resume."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = ErumiMuted
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(items = combinedItems, key = { it.uniqueKey }) { item ->
                    when (item) {
                        is UnifiedHistoryItem.AnimeWatch -> AnimeHistoryRow(
                            progress = item.progress,
                            onResume = { onResumeWatch(item.progress) },
                            onDelete = { pendingDelete = item }
                        )
                        is UnifiedHistoryItem.MangaRead -> MangaHistoryRow(
                            entry = item.entry,
                            onOpen = { onOpenManga(item.entry) },
                            onDelete = { pendingDelete = item }
                        )
                    }
                }
            }
        }
    }

    if (showConfirmClear) {
        AlertDialog(
            onDismissRequest = { showConfirmClear = false },
            containerColor = ErumiElevatedSurface,
            titleContentColor = ErumiPrimaryText,
            textContentColor = ErumiSecondaryText,
            title = { Text("Clear History", style = MaterialTheme.typography.titleMedium) },
            text = {
                val baseMsg = when (filterMode) {
                    HistoryMediaFilter.ALL -> "Clear both watch history and reading history across all titles?"
                    HistoryMediaFilter.ANIME -> "Clear all anime watch history?"
                    HistoryMediaFilter.MANHUA -> "Clear all manhua reading history?"
                }
                Text(
                    if (searchQuery.isNotBlank()) {
                        "$baseMsg\n\nNote: This clears all entries for this tab, not just your current search filter."
                    } else {
                        baseMsg
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    when (filterMode) {
                        HistoryMediaFilter.ALL -> {
                            viewModel.clearAllHistory()
                            mangaViewModel.clear()
                        }
                        HistoryMediaFilter.ANIME -> viewModel.clearAllHistory()
                        HistoryMediaFilter.MANHUA -> mangaViewModel.clear()
                    }
                    showConfirmClear = false
                }) {
                    Text("Clear", color = ErumiError, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmClear = false }) {
                    Text("Cancel", color = ErumiSecondaryText)
                }
            }
        )
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = ErumiElevatedSurface,
            titleContentColor = ErumiPrimaryText,
            textContentColor = ErumiSecondaryText,
            title = { Text("Remove Entry", style = MaterialTheme.typography.titleMedium) },
            text = { Text("Remove \"${target.title}\" from your history?") },
            confirmButton = {
                TextButton(onClick = {
                    when (target) {
                        is UnifiedHistoryItem.AnimeWatch -> viewModel.deleteHistoryEntry(target.progress)
                        is UnifiedHistoryItem.MangaRead -> mangaViewModel.remove(target.entry.mangaId)
                    }
                    pendingDelete = null
                }) {
                    Text("Remove", color = ErumiError, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel", color = ErumiSecondaryText)
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AnimeHistoryRow(
    progress: WatchProgress,
    onResume: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = ErumiCardBg,
        modifier = Modifier
            .fillMaxWidth()
            .border(0.5.dp, ErumiHairline, RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(onClick = onResume, onLongClick = onDelete)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(62.dp)
                    .height(86.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(ErumiElevatedSurface)
            ) {
                AsyncImage(
                    model = progress.poster,
                    contentDescription = progress.animeTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "ANIME",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                        color = ErumiPrimary
                    )
                    Text(
                        text = "\u00b7 ${formatRelativeDate(progress.updatedAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ErumiMuted
                    )
                }
                Text(
                    text = progress.animeTitle,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = ErumiPrimaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Episode ${progress.episodeNumber} \u00b7 ${progress.progressPercentage}% watched",
                    style = MaterialTheme.typography.labelSmall,
                    color = ErumiSecondaryText
                )
                Spacer(modifier = Modifier.height(2.dp))
                LinearProgressIndicator(
                    progress = { progress.progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(100.dp)),
                    color = ErumiPrimary,
                    trackColor = ErumiElevatedSurface
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(ErumiPrimary.copy(alpha = 0.14f))
                        .clickable(onClick = onResume),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Resume",
                        tint = ErumiPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Delete",
                        tint = ErumiMuted,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MangaHistoryRow(
    entry: MangaHistoryEntry,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = ErumiCardBg,
        modifier = Modifier
            .fillMaxWidth()
            .border(0.5.dp, ErumiHairline, RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(onClick = onOpen, onLongClick = onDelete)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MangaCoverImage(
                url = entry.coverUrl,
                contentDescription = entry.title,
                modifier = Modifier
                    .width(62.dp)
                    .height(86.dp)
                    .clip(RoundedCornerShape(8.dp))
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "MANHUA",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                        color = ErumiPrimary
                    )
                    Text(
                        text = "\u00b7 ${formatRelativeDate(entry.openedAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ErumiMuted
                    )
                }
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = ErumiPrimaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append(entry.chapterName?.takeIf { it.isNotBlank() } ?: "Opened details")
                        if (entry.pageIndex > 0) {
                            append(" \u00b7 Page ${entry.pageIndex + 1}")
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = ErumiSecondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(ErumiPrimary.copy(alpha = 0.14f))
                        .clickable(onClick = onOpen),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.MenuBook,
                        contentDescription = "Continue reading",
                        tint = ErumiPrimary,
                        modifier = Modifier.size(17.dp)
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Delete",
                        tint = ErumiMuted,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}

private val shortDateFormatter = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat = SimpleDateFormat("MMM d", Locale.US)
}

private fun formatRelativeDate(timestampMs: Long): String {
    if (timestampMs <= 0L) return ""
    val diffMs = System.currentTimeMillis() - timestampMs
    val minutes = diffMs / 60_000L
    val hours = diffMs / 3_600_000L
    val days = diffMs / 86_400_000L
    return when {
        minutes < 2 -> "Just now"
        minutes < 60 -> "${minutes}m ago"
        hours < 24 -> "${hours}h ago"
        days == 1L -> "Yesterday"
        days < 7 -> "${days}d ago"
        else -> shortDateFormatter.get()?.format(Date(timestampMs)).orEmpty()
    }
}
