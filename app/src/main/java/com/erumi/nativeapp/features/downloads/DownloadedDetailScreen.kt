package com.erumi.nativeapp.features.downloads

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FileDownloadOff
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.erumi.nativeapp.core.image.ImageResolver
import com.erumi.nativeapp.domain.model.Anime
import com.erumi.nativeapp.domain.model.DownloadItem
import com.erumi.nativeapp.domain.model.DownloadStatus
import com.erumi.nativeapp.shared.ui.components.DownloadStatusBadge
import com.erumi.nativeapp.ui.components.ErumiImagePlaceholder
import com.erumi.nativeapp.ui.components.ShimmerLoadingPlaceholder
import com.erumi.nativeapp.ui.theme.*

@Composable
fun DownloadedDetailScreen(
    animeTitle: String,
    onBackClick: () -> Unit,
    onPlayEpisode: (String, Int, Long, String?, String?) -> Unit,
    onViewOnlineDetails: (String) -> Unit = {},
    viewModel: DownloadsViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val group = remember(state.animeGroups, animeTitle) {
        state.animeGroups.firstOrNull {
            it.animeTitle.trim().equals(animeTitle.trim(), ignoreCase = true)
        } ?: state.animeGroups.firstOrNull {
            it.animeId.equals(animeTitle.trim(), ignoreCase = true)
        }
    }

    var episodeToDelete by remember { mutableStateOf<DownloadItem?>(null) }
    var showDeleteAllDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = ErumiBackground,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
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
                    Text(
                        text = "Downloads",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = ErumiPrimaryText
                    )
                }

                if (group != null && group.episodes.isNotEmpty()) {
                    IconButton(onClick = { showDeleteAllDialog = true }) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = "Delete All",
                            tint = ErumiSecondaryText
                        )
                    }
                }
            }
        }
    ) { padding ->
        if (state.isLoading && group == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = ErumiPrimary)
            }
        } else if (group == null || group.episodes.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.FileDownloadOff,
                        contentDescription = null,
                        tint = ErumiMuted,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "No downloaded episodes found",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = ErumiPrimaryText
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onBackClick,
                        colors = ButtonDefaults.buttonColors(containerColor = ErumiPrimary)
                    ) {
                        Text("Back to Downloads", color = ErumiOnPrimary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            val context = LocalContext.current
            val imageResolver = remember { ImageResolver.getInstance(context) }
            var resolvedPoster by remember { mutableStateOf(group.poster) }

            LaunchedEffect(group.animeTitle, group.poster) {
                if (group.poster.isNullOrBlank()) {
                    val anime = Anime(
                        id = group.animeId,
                        title = group.animeTitle,
                        poster = null
                    )
                    resolvedPoster = imageResolver.resolvePosterUrl(anime)
                } else {
                    resolvedPoster = group.poster
                }
            }

            val sortedEpisodes = remember(group.episodes) {
                group.episodes.sortedBy { it.episodeNumber }
            }
            val completedEps = remember(sortedEpisodes) {
                sortedEpisodes.filter { it.status == DownloadStatus.COMPLETED }
            }
            val firstPlayableEp = completedEps.firstOrNull() ?: sortedEpisodes.firstOrNull()
            val totalStorageLabel = remember(group.totalDownloadedBytes) {
                com.erumi.nativeapp.core.utils.formatStorageBytes(group.totalDownloadedBytes)
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)
            ) {
                // 1. Anime Info Card Header
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(ErumiCardBg)
                            .border(1.dp, ErumiBorder, RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 82.dp, height = 114.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(ErumiElevatedSurface)
                        ) {
                            SubcomposeAsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(resolvedPoster)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = group.animeTitle,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                                loading = {
                                    ShimmerLoadingPlaceholder(modifier = Modifier.fillMaxSize())
                                },
                                error = {
                                    ErumiImagePlaceholder(
                                        modifier = Modifier.fillMaxSize(),
                                        title = group.animeTitle
                                    )
                                }
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = group.animeTitle,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = ErumiPrimaryText,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = ErumiSuccess,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "${group.completedCount} Episode(s) Ready Offline",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = ErumiSuccess
                                )
                            }

                            if (group.totalDownloadedBytes > 0L) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Total storage: $totalStorageLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ErumiSecondaryText
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            if (firstPlayableEp != null) {
                                Button(
                                    onClick = {
                                        onPlayEpisode(
                                            group.animeTitle,
                                            firstPlayableEp.episodeNumber,
                                            0L,
                                            group.animeId,
                                            resolvedPoster ?: group.poster
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = ErumiPrimary),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = null,
                                        tint = ErumiOnPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Play Episode ${firstPlayableEp.episodeNumber}",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                        color = ErumiOnPrimary
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Section Header
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Downloaded Episodes (${group.episodes.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = ErumiPrimaryText
                        )
                        Text(
                            text = "Ready to watch offline",
                            style = MaterialTheme.typography.labelSmall,
                            color = ErumiSecondaryText
                        )
                    }
                }

                // 3. Downloaded Episodes List (ONLY downloaded/in-progress episodes)
                items(
                    items = sortedEpisodes,
                    key = { it.id }
                ) { ep ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ErumiCardBg)
                            .border(1.dp, ErumiBorder, RoundedCornerShape(12.dp))
                            .clickable {
                                if (ep.status == DownloadStatus.COMPLETED) {
                                    onPlayEpisode(
                                        group.animeTitle,
                                        ep.episodeNumber,
                                        0L,
                                        group.animeId,
                                        resolvedPoster ?: group.poster
                                    )
                                }
                            }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            // Episode Badge
                            Box(
                                modifier = Modifier
                                    .size(width = 46.dp, height = 46.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(ErumiElevatedSurface),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "EP\n${ep.episodeNumber}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        lineHeight = 13.sp
                                    ),
                                    color = ErumiPrimary,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Episode ${ep.episodeNumber}",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = ErumiPrimaryText
                                )

                                Spacer(modifier = Modifier.height(2.dp))

                                DownloadStatusBadge(
                                    status = ep.status,
                                    progress = ep.progress,
                                    downloadedBytes = ep.downloadedBytes
                                )
                            }
                        }

                        // Right Action Buttons
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            when (ep.status) {
                                DownloadStatus.COMPLETED -> {
                                    IconButton(
                                        onClick = {
                                            onPlayEpisode(
                                                group.animeTitle,
                                                ep.episodeNumber,
                                                0L,
                                                group.animeId,
                                                resolvedPoster ?: group.poster
                                            )
                                        },
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(ErumiPrimary),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PlayArrow,
                                                contentDescription = "Play",
                                                tint = ErumiOnPrimary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                                DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED, DownloadStatus.PENDING -> {
                                    IconButton(
                                        onClick = { viewModel.pauseDownload(ep.id) },
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Pause,
                                            contentDescription = "Pause Download",
                                            tint = ErumiPrimary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                DownloadStatus.PAUSED -> {
                                    IconButton(
                                        onClick = { viewModel.resumeDownload(ep.id) },
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = "Resume Download",
                                            tint = ErumiPrimary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                else -> Unit
                            }

                            IconButton(
                                onClick = { episodeToDelete = ep },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = "Delete",
                                    tint = ErumiSecondaryText,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                // 4. Link to Online Details Page (at the bottom)
                item {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { onViewOnlineDetails(group.animeTitle) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ErumiSecondaryText),
                        border = BorderStroke(1.dp, ErumiBorder)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Language,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "View Full Anime Details (Online)",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
    }

    // Confirmation dialog before deleting single episode
    episodeToDelete?.let { ep ->
        AlertDialog(
            onDismissRequest = { episodeToDelete = null },
            title = {
                Text(
                    text = "Delete Episode ${ep.episodeNumber}?",
                    color = ErumiPrimaryText,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Are you sure you want to remove this downloaded episode from your device storage?",
                    color = ErumiSecondaryText
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val remainingCount = (group?.episodes?.size ?: 0) - 1
                        viewModel.deleteDownload(ep.id)
                        episodeToDelete = null
                        if (remainingCount <= 0) {
                            onBackClick()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ErumiError)
                ) {
                    Text("Delete", color = ErumiOnError)
                }
            },
            dismissButton = {
                TextButton(onClick = { episodeToDelete = null }) {
                    Text("Cancel", color = ErumiSecondaryText)
                }
            },
            containerColor = ErumiElevatedSurface
        )
    }

    // Confirmation dialog before deleting all downloaded episodes for this anime
    if (showDeleteAllDialog && group != null) {
        AlertDialog(
            onDismissRequest = { showDeleteAllDialog = false },
            title = {
                Text(
                    text = "Delete All Downloads?",
                    color = ErumiPrimaryText,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Are you sure you want to delete all ${group.episodes.size} downloaded episode(s) of \"${group.animeTitle}\"?",
                    color = ErumiSecondaryText
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteAnimeGroup(group)
                        showDeleteAllDialog = false
                        onBackClick()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ErumiError)
                ) {
                    Text("Delete All", color = ErumiOnError)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAllDialog = false }) {
                    Text("Cancel", color = ErumiSecondaryText)
                }
            },
            containerColor = ErumiElevatedSurface
        )
    }
}
