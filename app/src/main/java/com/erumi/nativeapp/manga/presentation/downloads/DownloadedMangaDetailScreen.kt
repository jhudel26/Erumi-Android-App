package com.erumi.nativeapp.manga.presentation.downloads

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FileDownloadOff
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.erumi.nativeapp.manga.data.repository.parseChapterNumberFromName
import com.erumi.nativeapp.manga.domain.models.MangaDownloadItem
import com.erumi.nativeapp.manga.domain.models.MangaDownloadStatus
import com.erumi.nativeapp.manga.domain.models.MangaReadingProgress
import com.erumi.nativeapp.manga.presentation.components.MangaCoverImage
import com.erumi.nativeapp.shared.ui.components.DownloadStatusBadge
import com.erumi.nativeapp.ui.theme.ErumiBackground
import com.erumi.nativeapp.ui.theme.ErumiBorder
import com.erumi.nativeapp.ui.theme.ErumiCardBg
import com.erumi.nativeapp.ui.theme.ErumiElevatedSurface
import com.erumi.nativeapp.ui.theme.ErumiError
import com.erumi.nativeapp.ui.theme.ErumiMuted
import com.erumi.nativeapp.ui.theme.ErumiPrimary
import com.erumi.nativeapp.ui.theme.ErumiPrimaryText
import com.erumi.nativeapp.ui.theme.ErumiSecondaryText
import com.erumi.nativeapp.ui.theme.ErumiSuccess
import java.util.Locale

@Composable
fun DownloadedMangaDetailScreen(
    mangaKey: String,
    onBackClick: () -> Unit,
    onReadChapter: (
        mangaUrl: String,
        chapterUrl: String,
        mangaId: String,
        title: String,
        cover: String?,
        chapterId: String,
        chapterName: String,
        chapterNumber: Float?
    ) -> Unit,
    onViewOnlineDetails: (String) -> Unit = {},
    viewModel: MangaDownloadsViewModel = viewModel()
) {
    val groups by viewModel.groups.collectAsState()
    val readChapterKeys by viewModel.readChapterKeys.collectAsState()
    val progressByManga by viewModel.readingProgressByManga.collectAsState()
    val (readChapterIds, readChapterUrls) = readChapterKeys
    val group = remember(groups, mangaKey) {
        val trimmed = mangaKey.trim()
        groups.firstOrNull {
            it.groupKey.equals(trimmed, ignoreCase = true)
        } ?: groups.firstOrNull {
            it.mangaId.equals(trimmed, ignoreCase = true)
        } ?: groups.firstOrNull {
            it.mangaTitle.trim().equals(trimmed, ignoreCase = true)
        } ?: groups.firstOrNull { grp ->
            grp.chapters.any { it.mangaId.equals(trimmed, ignoreCase = true) }
        }
    }

    var chapterToDelete by remember { mutableStateOf<MangaDownloadItem?>(null) }
    var showDeleteAllDialog by remember { mutableStateOf(false) }
    var onlineTarget by remember { mutableStateOf(mangaKey) }
    val readingProgress = remember(group, progressByManga) {
        val grp = group ?: return@remember null
        progressByManga[grp.mangaId]
            ?: grp.chapters.firstNotNullOfOrNull { progressByManga[it.mangaId] }
    }

    LaunchedEffect(group?.groupKey) {
        if (group != null) {
            onlineTarget = viewModel.resolveOnlineTarget(group)
        }
    }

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

                if (group != null && group.chapters.isNotEmpty()) {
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
        if (group == null || group.chapters.isEmpty()) {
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
                        text = "No downloaded chapters found",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = ErumiPrimaryText
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onBackClick,
                        colors = ButtonDefaults.buttonColors(containerColor = ErumiPrimary)
                    ) {
                        Text("Back to Downloads", color = com.erumi.nativeapp.ui.theme.ErumiOnPrimary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            val completedChapters = remember(group.chapters) {
                group.chapters.filter { it.status == MangaDownloadStatus.COMPLETED }
            }
            val resumeChapter = remember(completedChapters, readingProgress) {
                val prog = readingProgress
                if (prog != null) {
                    completedChapters.firstOrNull {
                        it.chapterId == prog.chapterId ||
                            it.chapterUrl.trimEnd('/') == prog.chapterUrl.trimEnd('/')
                    }
                } else {
                    null
                }
            }
            val primaryReadChapter = resumeChapter ?: completedChapters.firstOrNull()

            fun openChapter(ch: MangaDownloadItem) {
                onReadChapter(
                    onlineTarget,
                    ch.chapterUrl,
                    ch.mangaId,
                    group.mangaTitle,
                    ch.coverUrl ?: group.coverUrl,
                    ch.chapterId,
                    ch.chapterName,
                    parseChapterNumberFromName(ch.chapterName)
                )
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
                // 1. Manhua Info Card Header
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
                            MangaCoverImage(
                                url = group.coverUrl,
                                contentDescription = group.mangaTitle,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = group.mangaTitle,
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
                                    text = "${group.completedCount} Chapter(s) Ready Offline",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = ErumiSuccess
                                )
                            }

                            if (group.totalBytes > 0L) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Total storage: ${formatDetailStorageBytes(group.totalBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ErumiSecondaryText
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            if (primaryReadChapter != null) {
                                val ctaText = if (resumeChapter != null) {
                                    "Resume ${formatCompactChapterName(primaryReadChapter)}"
                                } else {
                                    "Read ${formatCompactChapterName(primaryReadChapter)}"
                                }
                                Button(
                                    onClick = { openChapter(primaryReadChapter) },
                                    colors = ButtonDefaults.buttonColors(containerColor = ErumiPrimary),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = null,
                                        tint = com.erumi.nativeapp.ui.theme.ErumiOnPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = ctaText,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                        color = com.erumi.nativeapp.ui.theme.ErumiOnPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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
                            text = "Downloaded Chapters (${group.chapters.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = ErumiPrimaryText
                        )
                        Text(
                            text = "Ready to read offline",
                            style = MaterialTheme.typography.labelSmall,
                            color = ErumiSecondaryText
                        )
                    }
                }

                // 3. Downloaded Chapters List (ONLY downloaded / active chapters, zero duplicates)
                items(
                    items = group.chapters,
                    key = { it.id }
                ) { ch ->
                    val normChUrl = ch.chapterUrl.trim().substringBefore('#').trimEnd('/')
                    val isRead = ch.chapterId in readChapterIds ||
                        normChUrl in readChapterUrls ||
                        (readingProgress != null && (
                            readingProgress.chapterId == ch.chapterId ||
                                readingProgress.chapterUrl.trim().substringBefore('#').trimEnd('/') == normChUrl
                            ))
                    val parsedNum = parseChapterNumberFromName(ch.chapterName)
                    val badgeLabel = if (parsedNum != null) {
                        val formatted = if (parsedNum % 1f == 0f) {
                            parsedNum.toInt().toString()
                        } else {
                            parsedNum.toString()
                        }
                        "CH\n$formatted"
                    } else {
                        "CH"
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isRead) ErumiCardBg.copy(alpha = 0.65f) else ErumiCardBg)
                            .border(
                                1.dp,
                                if (isRead) ErumiBorder.copy(alpha = 0.6f) else ErumiBorder,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable(enabled = ch.status == MangaDownloadStatus.COMPLETED) {
                                openChapter(ch)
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
                            Box(
                                modifier = Modifier
                                    .size(width = 46.dp, height = 46.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isRead) ErumiElevatedSurface.copy(alpha = 0.6f) else ErumiElevatedSurface),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = badgeLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (isRead) FontWeight.SemiBold else FontWeight.ExtraBold,
                                        lineHeight = 13.sp
                                    ),
                                    color = if (isRead) ErumiMuted else ErumiPrimary,
                                    textAlign = TextAlign.Center
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ch.chapterName,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = if (isRead) FontWeight.Normal else FontWeight.Bold
                                    ),
                                    color = if (isRead) ErumiMuted else ErumiPrimaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Spacer(modifier = Modifier.height(2.dp))

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    DownloadStatusBadge(
                                        status = ch.status,
                                        progress = ch.progress
                                    )
                                    if (isRead) {
                                        Text(
                                            text = "• Read",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ErumiMuted
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            when (ch.status) {
                                MangaDownloadStatus.COMPLETED -> {
                                    IconButton(
                                        onClick = { openChapter(ch) },
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(if (isRead) ErumiElevatedSurface else ErumiPrimary),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PlayArrow,
                                                contentDescription = if (isRead) "Re-read" else "Read",
                                                tint = if (isRead) ErumiMuted else ErumiBackground,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                                MangaDownloadStatus.DOWNLOADING,
                                MangaDownloadStatus.QUEUED,
                                MangaDownloadStatus.PENDING -> {
                                    IconButton(
                                        onClick = { viewModel.cancelChapter(ch.id) },
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Cancel Download",
                                            tint = ErumiSecondaryText,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                MangaDownloadStatus.FAILED,
                                MangaDownloadStatus.PAUSED -> {
                                    IconButton(
                                        onClick = { viewModel.retryChapter(ch) },
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = "Retry Download",
                                            tint = ErumiPrimary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                else -> Unit
                            }

                            IconButton(
                                onClick = { chapterToDelete = ch },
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
                        onClick = { onViewOnlineDetails(onlineTarget) },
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
                            text = "View Full Manhua Details (Online)",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
    }

    chapterToDelete?.let { ch ->
        AlertDialog(
            onDismissRequest = { chapterToDelete = null },
            title = {
                Text(
                    text = "Delete ${ch.chapterName}?",
                    color = ErumiPrimaryText,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Are you sure you want to remove this downloaded chapter from your device storage?",
                    color = ErumiSecondaryText
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val remainingCount = (group?.chapters?.size ?: 0) - 1
                        viewModel.deleteChapter(ch.id)
                        chapterToDelete = null
                        if (remainingCount <= 0) {
                            onBackClick()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ErumiError)
                ) {
                    Text("Delete", color = com.erumi.nativeapp.ui.theme.ErumiOnError)
                }
            },
            dismissButton = {
                TextButton(onClick = { chapterToDelete = null }) {
                    Text("Cancel", color = ErumiSecondaryText)
                }
            },
            containerColor = ErumiElevatedSurface
        )
    }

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
                    text = "Are you sure you want to delete all ${group.chapters.size} downloaded chapter(s) of \"${group.mangaTitle}\"?",
                    color = ErumiSecondaryText
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteGroup(group)
                        showDeleteAllDialog = false
                        onBackClick()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ErumiError)
                ) {
                    Text("Delete All", color = com.erumi.nativeapp.ui.theme.ErumiOnError)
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

private fun formatCompactChapterName(item: MangaDownloadItem): String {
    val num = parseChapterNumberFromName(item.chapterName)
    return if (num != null) {
        val formatted = if (num % 1f == 0f) num.toInt().toString() else num.toString()
        "Chapter $formatted"
    } else {
        item.chapterName
    }
}

private fun formatDetailStorageBytes(bytes: Long): String =
    com.erumi.nativeapp.core.utils.formatStorageBytes(bytes, showBytesBelowKb = true)
