package com.erumi.nativeapp.features.downloads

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.erumi.nativeapp.domain.model.DownloadStatus
import com.erumi.nativeapp.manga.domain.models.MangaDownloadStatus
import com.erumi.nativeapp.manga.presentation.downloads.MangaDownloadGroup
import com.erumi.nativeapp.manga.presentation.downloads.MangaDownloadGroupCard
import com.erumi.nativeapp.manga.presentation.downloads.MangaDownloadsViewModel
import com.erumi.nativeapp.ui.theme.ErumiBackground
import com.erumi.nativeapp.ui.theme.ErumiCardBg
import com.erumi.nativeapp.ui.theme.ErumiElevatedSurface
import com.erumi.nativeapp.ui.theme.ErumiError
import com.erumi.nativeapp.ui.theme.ErumiHairline
import com.erumi.nativeapp.ui.theme.ErumiMuted
import com.erumi.nativeapp.ui.theme.ErumiPrimary
import com.erumi.nativeapp.ui.theme.ErumiPrimaryText
import com.erumi.nativeapp.ui.theme.ErumiSecondaryText
import java.util.Locale

enum class DownloadsMediaFilter(val label: String) {
    ALL("All"),
    ANIME("Anime"),
    MANHUA("Manhua")
}

@Composable
fun DownloadsScreen(
    onAnimeClick: (String) -> Unit,
    onMangaClick: (String) -> Unit = {},
    onBackClick: (() -> Unit)? = null,
    viewModel: DownloadsViewModel = viewModel(),
    mangaViewModel: MangaDownloadsViewModel = viewModel()
) {
    val animeState by viewModel.uiState.collectAsState()
    val mangaGroups by mangaViewModel.groups.collectAsState()

    var filterMode by rememberSaveable { mutableStateOf(DownloadsMediaFilter.ALL) }
    var mangaStorageBytes by remember { mutableLongStateOf(0L) }
    val expandedMangaIds = remember { mutableStateMapOf<String, Boolean>() }

    var animeGroupToDelete by remember { mutableStateOf<AnimeDownloadGroup?>(null) }
    var mangaGroupToDelete by remember { mutableStateOf<MangaDownloadGroup?>(null) }

    val mangaCompletedCount = remember(mangaGroups) { mangaGroups.sumOf { it.completedCount } }
    LaunchedEffect(mangaGroups.size, mangaCompletedCount) {
        mangaStorageBytes = mangaViewModel.storageBytes()
    }

    val animeStorageBytes = remember(animeState.animeGroups) {
        animeState.animeGroups.sumOf { it.totalDownloadedBytes }
    }
    val totalStorageBytes = animeStorageBytes + mangaStorageBytes

    val totalAnimeEpisodes = remember(animeState.animeGroups) {
        animeState.animeGroups.sumOf { it.completedCount }
    }
    val totalMangaChapters = remember(mangaGroups) {
        mangaGroups.sumOf { it.completedCount }
    }

    val anyAnimeActive = remember(animeState.animeGroups) {
        animeState.animeGroups.any { it.isAnyDownloading }
    }
    val anyAnimePaused = remember(animeState.rawDownloads) {
        animeState.rawDownloads.any { it.status == DownloadStatus.PAUSED }
    }
    val anyMangaActive = remember(mangaGroups) {
        mangaGroups.any { it.isAnyDownloading }
    }
    val anyMangaFailed = remember(mangaGroups) {
        mangaGroups.any { it.failedCount > 0 }
    }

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
                .padding(horizontal = if (onBackClick != null) 8.dp else 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (onBackClick != null) {
                IconButton(onClick = onBackClick) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = ErumiPrimaryText
                    )
                }
            }
            Column {
                Text(
                    text = "Downloads",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = ErumiPrimaryText
                )
                val epLabel = if (totalAnimeEpisodes == 1) "Episode" else "Episodes"
                val chLabel = if (totalMangaChapters == 1) "Chapter" else "Chapters"
                Text(
                    text = "$totalAnimeEpisodes $epLabel \u00b7 $totalMangaChapters $chLabel Offline",
                    style = MaterialTheme.typography.labelMedium,
                    color = ErumiMuted
                )
            }
        }

        // Offline Storage & Queue Actions Summary Card
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = ErumiElevatedSurface,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .border(0.5.dp, ErumiHairline, RoundedCornerShape(14.dp))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "OFFLINE STORAGE",
                            style = MaterialTheme.typography.labelSmall,
                            color = ErumiMuted
                        )
                        Text(
                            text = formatStorageBytes(totalStorageBytes),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = ErumiPrimaryText
                        )
                    }
                    Text(
                        text = "Anime ${formatStorageBytes(animeStorageBytes)} \u00b7 Manhua ${formatStorageBytes(mangaStorageBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ErumiSecondaryText
                    )
                }

                if (anyAnimeActive || anyAnimePaused || anyMangaActive || anyMangaFailed) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (anyAnimeActive) {
                            DownloadQueuePill(
                                label = "Pause Anime",
                                onClick = { viewModel.pauseAllDownloads() }
                            )
                        }
                        if (anyAnimePaused) {
                            DownloadQueuePill(
                                label = "Resume Anime",
                                highlight = true,
                                onClick = { viewModel.resumeAllDownloads() }
                            )
                        }
                        if (anyMangaActive) {
                            DownloadQueuePill(
                                label = "Cancel Chapters",
                                onClick = { mangaViewModel.cancelAll(mangaGroups) }
                            )
                        }
                        if (anyMangaFailed) {
                            DownloadQueuePill(
                                label = "Retry Failed",
                                highlight = true,
                                onClick = { mangaViewModel.retryAllFailed(mangaGroups) }
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Lightweight Filter Pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DownloadsMediaFilter.entries.forEach { tab ->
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

        val showAnime = (filterMode == DownloadsMediaFilter.ALL || filterMode == DownloadsMediaFilter.ANIME) && animeState.animeGroups.isNotEmpty()
        val showManga = (filterMode == DownloadsMediaFilter.ALL || filterMode == DownloadsMediaFilter.MANHUA) && mangaGroups.isNotEmpty()

        if (!showAnime && !showManga) {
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
                        imageVector = Icons.Default.CloudDownload,
                        contentDescription = null,
                        tint = ErumiMuted,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = when (filterMode) {
                            DownloadsMediaFilter.ALL -> "No Offline Downloads"
                            DownloadsMediaFilter.ANIME -> "No Downloaded Anime"
                            DownloadsMediaFilter.MANHUA -> "No Downloaded Manhua"
                        },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = ErumiPrimaryText
                    )
                    Text(
                        text = "Download episodes or chapters from any series page to watch and read offline.",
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
                contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = if (onBackClick != null) 28.dp else 104.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (showAnime) {
                    if (filterMode == DownloadsMediaFilter.ALL) {
                        item(key = "dl_hdr_anime") {
                            Text(
                                text = "Anime Episodes",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = ErumiPrimaryText,
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }
                    }
                    items(
                        items = animeState.animeGroups,
                        key = { "anime_grp_${it.animeId}_${it.animeTitle.lowercase()}" }
                    ) { group ->
                        AnimeDownloadGroupCard(
                            group = group,
                            onClick = { onAnimeClick(group.animeTitle) },
                            onPause = { viewModel.pauseGroup(group) },
                            onResume = { viewModel.resumeGroup(group) },
                            onDelete = { animeGroupToDelete = group }
                        )
                    }
                }

                if (showManga) {
                    if (filterMode == DownloadsMediaFilter.ALL) {
                        item(key = "dl_hdr_manhua") {
                            Text(
                                text = "Manhua Chapters",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = ErumiPrimaryText,
                                modifier = Modifier.padding(top = if (showAnime) 8.dp else 0.dp, bottom = 2.dp)
                            )
                        }
                    }
                    items(
                        items = mangaGroups,
                        key = { "manga_grp_${it.groupKey}" }
                    ) { group ->
                        val expanded = expandedMangaIds[group.groupKey] == true
                        MangaDownloadGroupCard(
                            group = group,
                            expanded = expanded,
                            onToggleExpand = { expandedMangaIds[group.groupKey] = !expanded },
                            onClick = { onMangaClick(group.groupKey) },
                            onDeleteClick = { mangaGroupToDelete = group },
                            onCancelChapter = { mangaViewModel.cancelChapter(it) },
                            onRetryChapter = { mangaViewModel.retryChapter(it) },
                            onDeleteChapter = { mangaViewModel.deleteChapter(it) }
                        )
                    }
                }
            }
        }
    }

    animeGroupToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { animeGroupToDelete = null },
            containerColor = ErumiElevatedSurface,
            titleContentColor = ErumiPrimaryText,
            textContentColor = ErumiSecondaryText,
            title = { Text("Delete Downloads", style = MaterialTheme.typography.titleMedium) },
            text = { Text("Remove all downloaded episodes for \"${target.animeTitle}\"?") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteAnimeGroup(target)
                    animeGroupToDelete = null
                }) {
                    Text("Delete", color = ErumiError, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { animeGroupToDelete = null }) {
                    Text("Cancel", color = ErumiSecondaryText)
                }
            }
        )
    }

    mangaGroupToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { mangaGroupToDelete = null },
            containerColor = ErumiElevatedSurface,
            titleContentColor = ErumiPrimaryText,
            textContentColor = ErumiSecondaryText,
            title = { Text("Delete Chapters", style = MaterialTheme.typography.titleMedium) },
            text = { Text("Remove all downloaded chapters for \"${target.mangaTitle}\"?") },
            confirmButton = {
                TextButton(onClick = {
                    mangaViewModel.deleteGroup(target)
                    mangaGroupToDelete = null
                }) {
                    Text("Delete", color = ErumiError, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { mangaGroupToDelete = null }) {
                    Text("Cancel", color = ErumiSecondaryText)
                }
            }
        )
    }
}

@Composable
private fun AnimeDownloadGroupCard(
    group: AnimeDownloadGroup,
    onClick: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onDelete: () -> Unit
) {
    val hasPaused = group.episodes.any { it.status == DownloadStatus.PAUSED }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ErumiCardBg,
        modifier = Modifier
            .fillMaxWidth()
            .border(0.5.dp, ErumiHairline, RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(56.dp)
                    .height(78.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(ErumiElevatedSurface)
            ) {
                AsyncImage(
                    model = group.poster,
                    contentDescription = group.animeTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = group.animeTitle,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = ErumiPrimaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${group.completedCount}/${group.episodes.size} Episodes \u00b7 ${formatStorageBytes(group.totalDownloadedBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ErumiSecondaryText
                )
                if (group.isAnyDownloading) {
                    Spacer(modifier = Modifier.height(2.dp))
                    LinearProgressIndicator(
                        progress = { (group.overallProgress / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(100.dp)),
                        color = ErumiPrimary,
                        trackColor = ErumiElevatedSurface
                    )
                    Text(
                        text = "Downloading ${group.downloadingCount} \u00b7 ${group.overallProgress}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = ErumiPrimary
                    )
                } else if (group.failedCount > 0) {
                    Text(
                        text = "${group.failedCount} failed \u00b7 Tap to manage",
                        style = MaterialTheme.typography.labelSmall,
                        color = ErumiError
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (group.isAnyDownloading) {
                    IconButton(onClick = onPause) {
                        Icon(Icons.Default.Pause, contentDescription = "Pause", tint = ErumiPrimary)
                    }
                } else if (hasPaused) {
                    IconButton(onClick = onResume) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Resume", tint = ErumiPrimary)
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = ErumiMuted)
                }
            }
        }
    }
}

@Composable
private fun DownloadQueuePill(
    label: String,
    highlight: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (highlight) ErumiPrimary.copy(alpha = 0.16f) else ErumiCardBg,
        modifier = Modifier
            .border(0.5.dp, if (highlight) ErumiPrimary else ErumiHairline, RoundedCornerShape(8.dp))
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = if (highlight) ErumiPrimary else ErumiSecondaryText,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

private fun formatStorageBytes(bytes: Long): String =
    com.erumi.nativeapp.core.utils.formatStorageBytes(bytes)
