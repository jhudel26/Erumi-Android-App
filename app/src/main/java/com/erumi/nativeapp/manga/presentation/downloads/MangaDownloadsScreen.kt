package com.erumi.nativeapp.manga.presentation.downloads

import android.app.Application
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FileDownloadOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.erumi.nativeapp.ErumiApplication
import com.erumi.nativeapp.manga.data.repository.chapterCanonicalKey
import com.erumi.nativeapp.manga.data.repository.parseChapterNumberFromName
import com.erumi.nativeapp.manga.domain.models.MangaDownloadItem
import com.erumi.nativeapp.manga.domain.models.MangaDownloadStatus
import com.erumi.nativeapp.manga.domain.models.MangaReadingProgress
import com.erumi.nativeapp.manga.presentation.components.MangaCoverImage
import com.erumi.nativeapp.ui.theme.ErumiBackground
import com.erumi.nativeapp.ui.theme.ErumiBorder
import com.erumi.nativeapp.ui.theme.ErumiCardBg
import com.erumi.nativeapp.ui.theme.ErumiElevatedSurface
import com.erumi.nativeapp.ui.theme.ErumiError
import com.erumi.nativeapp.ui.theme.ErumiMuted
import com.erumi.nativeapp.ui.theme.ErumiPrimary
import com.erumi.nativeapp.ui.theme.ErumiPrimaryText
import com.erumi.nativeapp.ui.theme.ErumiSecondary
import com.erumi.nativeapp.ui.theme.ErumiSecondaryText
import com.erumi.nativeapp.ui.theme.ErumiSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

data class MangaDownloadGroup(
    val groupKey: String,
    val mangaId: String,
    val mangaTitle: String,
    val coverUrl: String?,
    val chapters: List<MangaDownloadItem>,
    val completedCount: Int,
    val downloadingCount: Int,
    val failedCount: Int,
    val isAnyDownloading: Boolean,
    val overallProgress: Int,
    val totalBytes: Long = 0L
)

private fun mangaStatusPriority(status: MangaDownloadStatus): Int = when (status) {
    MangaDownloadStatus.COMPLETED -> 5
    MangaDownloadStatus.DOWNLOADING -> 4
    MangaDownloadStatus.QUEUED, MangaDownloadStatus.PENDING -> 3
    MangaDownloadStatus.PAUSED -> 2
    MangaDownloadStatus.FAILED -> 1
    MangaDownloadStatus.CANCELLED -> 0
}

private fun calculateDirBytes(localDir: String?): Long {
    if (localDir.isNullOrBlank()) return 0L
    val dir = File(localDir)
    if (!dir.exists()) return 0L
    return runCatching {
        dir.walkBottomUp().filter { it.isFile && !it.name.endsWith(".tmp") }.sumOf { it.length() }
    }.getOrDefault(0L)
}

internal fun consolidateMangaDownloads(
    items: List<MangaDownloadItem>,
    sizeResolver: (MangaDownloadItem) -> Long = { calculateDirBytes(it.localDir) }
): List<MangaDownloadGroup> {
    return items
        .filter { it.status != MangaDownloadStatus.CANCELLED }
        .groupBy { it.mangaTitle.trim().lowercase().ifBlank { it.mangaId } }
        .map { (groupKey, chList) ->
            val consolidated = chList
                .groupBy { item ->
                    val parsedNum = parseChapterNumberFromName(item.chapterName)
                    chapterCanonicalKey(item.chapterName, parsedNum, item.chapterId)
                }
                .values
                .map { candidates ->
                    candidates.maxWith(
                        compareBy<MangaDownloadItem> { mangaStatusPriority(it.status) }
                            .thenBy { it.progress }
                            .thenBy { it.createdAt }
                    )
                }
                .sortedWith(
                    compareBy<MangaDownloadItem> { parseChapterNumberFromName(it.chapterName) ?: Float.MAX_VALUE }
                        .thenBy { it.createdAt }
                        .thenBy { it.chapterName }
                )

            val title = consolidated.firstOrNull { it.mangaTitle.isNotBlank() }?.mangaTitle?.trim() ?: groupKey
            val cover = consolidated.firstOrNull { !it.coverUrl.isNullOrBlank() }?.coverUrl
            val primaryMangaId = consolidated.firstOrNull { it.mangaId.isNotBlank() }?.mangaId ?: groupKey
            val completed = consolidated.count { it.status == MangaDownloadStatus.COMPLETED }
            val downloading = consolidated.count {
                it.status == MangaDownloadStatus.DOWNLOADING ||
                    it.status == MangaDownloadStatus.QUEUED ||
                    it.status == MangaDownloadStatus.PENDING
            }
            val failed = consolidated.count { it.status == MangaDownloadStatus.FAILED }
            val active = consolidated.filter {
                it.status == MangaDownloadStatus.DOWNLOADING ||
                    it.status == MangaDownloadStatus.QUEUED ||
                    it.status == MangaDownloadStatus.PENDING
            }
            val avgProg = when {
                active.isNotEmpty() -> active.sumOf { it.progress } / active.size
                consolidated.isNotEmpty() && completed == consolidated.size -> 100
                consolidated.isNotEmpty() -> consolidated.sumOf { it.progress } / consolidated.size
                else -> 0
            }
            val totalBytes = consolidated.sumOf { sizeResolver(it) }

            MangaDownloadGroup(
                groupKey = groupKey,
                mangaId = primaryMangaId,
                mangaTitle = title,
                coverUrl = cover,
                chapters = consolidated,
                completedCount = completed,
                downloadingCount = downloading,
                failedCount = failed,
                isAnyDownloading = downloading > 0,
                overallProgress = avgProg,
                totalBytes = totalBytes
            )
        }
}

class MangaDownloadsViewModel(application: Application) : AndroidViewModel(application) {
    private val container = ErumiApplication.container(application)
    private val manager = container.mangaDownloadManager
    private val repo = container.mangaRepository
    @Volatile
    private var latestRawDownloads: List<MangaDownloadItem> = emptyList()
    private val completedSizeCache = java.util.concurrent.ConcurrentHashMap<String, Long>()

    val groups = manager.observeDownloads().map { list ->
        latestRawDownloads = list
        val validDirs = list.mapNotNull { it.localDir }.toSet()
        completedSizeCache.keys.retainAll(validDirs)
        withContext(Dispatchers.IO) {
            consolidateMangaDownloads(list) { item ->
                val dir = item.localDir
                if (item.status == MangaDownloadStatus.COMPLETED && !dir.isNullOrBlank()) {
                    completedSizeCache.getOrPut(dir) { calculateDirBytes(dir) }
                } else {
                    calculateDirBytes(dir)
                }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val readChapterKeys = repo.observeReadChapterKeys()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet<String>() to emptySet<String>())

    val readingProgressByManga = repo.observeContinueReading()
        .map { list -> list.associateBy { it.mangaId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    suspend fun storageBytes(): Long = withContext(Dispatchers.IO) {
        manager.storageUsageBytes()
    }

    suspend fun getReadingProgress(mangaId: String): MangaReadingProgress? =
        repo.getProgress(mangaId)

    suspend fun resolveOnlineTarget(group: MangaDownloadGroup): String {
        val cached = repo.getCachedMangaUrl(group.mangaId)
        if (!cached.isNullOrBlank()) return cached
        return group.chapters.firstNotNullOfOrNull { repo.getCachedMangaUrl(it.mangaId) }
            ?: group.mangaId
    }

    fun deleteGroup(group: MangaDownloadGroup) = viewModelScope.launch {
        val matchingIds = latestRawDownloads
            .filter { it.mangaTitle.trim().lowercase().ifBlank { it.mangaId } == group.groupKey }
            .map { it.id }
            .ifEmpty { group.chapters.map { it.id } }
        matchingIds.distinct().forEach { id ->
            manager.delete(id)
        }
    }

    fun deleteChapter(id: String) = viewModelScope.launch {
        manager.delete(id)
    }

    fun cancelChapter(id: String) = viewModelScope.launch {
        manager.cancel(id)
    }

    fun retryChapter(item: MangaDownloadItem) = viewModelScope.launch {
        manager.enqueue(
            mangaId = item.mangaId,
            sourceId = item.sourceId,
            mangaTitle = item.mangaTitle,
            chapterId = item.chapterId,
            chapterUrl = item.chapterUrl,
            chapterName = item.chapterName,
            coverUrl = item.coverUrl
        )
    }

    fun cancelAll(groups: List<MangaDownloadGroup>) = viewModelScope.launch {
        groups.flatMap { it.chapters }
            .filter { it.status == MangaDownloadStatus.DOWNLOADING || it.status == MangaDownloadStatus.QUEUED }
            .forEach { manager.cancel(it.id) }
    }

    fun retryAllFailed(groups: List<MangaDownloadGroup>) = viewModelScope.launch {
        groups.flatMap { it.chapters }
            .filter { it.status == MangaDownloadStatus.FAILED }
            .forEach { item ->
                manager.enqueue(
                    mangaId = item.mangaId,
                    sourceId = item.sourceId,
                    mangaTitle = item.mangaTitle,
                    chapterId = item.chapterId,
                    chapterUrl = item.chapterUrl,
                    chapterName = item.chapterName,
                    coverUrl = item.coverUrl
                )
            }
    }
}

@Composable
fun MangaDownloadsScreen(
    onMangaClick: (mangaId: String) -> Unit,
    viewModel: MangaDownloadsViewModel = viewModel()
) {
    val groups by viewModel.groups.collectAsState()
    var storage by remember { mutableLongStateOf(0L) }
    var groupToDelete by remember { mutableStateOf<MangaDownloadGroup?>(null) }
    val expandedGroups = remember { mutableStateMapOf<String, Boolean>() }

    LaunchedEffect(groups) {
        storage = viewModel.storageBytes()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ErumiBackground)
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        Text(
            text = "Downloads",
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = ErumiPrimaryText,
            modifier = Modifier.padding(top = 12.dp)
        )
        Text(
            text = if (storage > 0L) {
                "Tap a title to open details \u2022 ${formatBytes(storage)} used"
            } else {
                "Tap any downloaded manhua to view and read its chapters"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = ErumiSecondaryText
        )

        Spacer(modifier = Modifier.height(12.dp))

        val hasDownloading = groups.any { it.isAnyDownloading }
        val hasFailed = groups.any { it.failedCount > 0 }

        if (hasDownloading || hasFailed) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (hasDownloading) {
                    Button(
                        onClick = { viewModel.cancelAll(groups) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = ErumiCardBg)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Cancel,
                            contentDescription = null,
                            tint = ErumiPrimaryText,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Cancel All", color = ErumiPrimaryText)
                    }
                }
                if (hasFailed) {
                    Button(
                        onClick = { viewModel.retryAllFailed(groups) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = ErumiPrimary)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = ErumiBackground,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Retry Failed", color = ErumiBackground, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        if (groups.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.FileDownloadOff,
                        contentDescription = "No Downloads",
                        tint = ErumiMuted,
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "No offline downloads yet",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = ErumiPrimaryText
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Download chapters from the details page to read anytime",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ErumiSecondaryText
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(
                    items = groups,
                    key = { it.groupKey }
                ) { group ->
                    val expanded = expandedGroups[group.groupKey] == true
                    MangaDownloadGroupCard(
                        group = group,
                        expanded = expanded,
                        onToggleExpand = { expandedGroups[group.groupKey] = !expanded },
                        onClick = { onMangaClick(group.groupKey) },
                        onDeleteClick = { groupToDelete = group },
                        onCancelChapter = viewModel::cancelChapter,
                        onRetryChapter = viewModel::retryChapter,
                        onDeleteChapter = viewModel::deleteChapter
                    )
                }
            }
        }
    }

    groupToDelete?.let { group ->
        AlertDialog(
            onDismissRequest = { groupToDelete = null },
            containerColor = ErumiElevatedSurface,
            title = {
                Text(
                    text = "Delete Downloads?",
                    color = ErumiPrimaryText,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Are you sure you want to remove all ${group.chapters.size} downloaded chapter(s) of \"${group.mangaTitle}\" from your device?",
                    color = ErumiSecondaryText
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteGroup(group)
                        groupToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ErumiError)
                ) {
                    Text("Delete", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { groupToDelete = null }) {
                    Text("Cancel", color = ErumiSecondaryText)
                }
            }
        )
    }
}

@Composable
fun MangaDownloadGroupCard(
    group: MangaDownloadGroup,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onCancelChapter: (String) -> Unit,
    onRetryChapter: (MangaDownloadItem) -> Unit,
    onDeleteChapter: (String) -> Unit
) {
    val completedChapters = group.chapters.filter { it.status == MangaDownloadStatus.COMPLETED }
    val baseSummary = when {
        completedChapters.isEmpty() -> "${group.chapters.size} chapter(s) \u2022 Queued"
        completedChapters.size == 1 -> "${completedChapters.first().chapterName} downloaded"
        else -> "${completedChapters.size} chapters downloaded"
    }
    val chapterSummary = if (group.totalBytes > 0L) {
        "$baseSummary \u2022 ${formatBytes(group.totalBytes)}"
    } else {
        baseSummary
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ErumiCardBg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onClick() }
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
                        .size(width = 64.dp, height = 86.dp)
                        .clip(RoundedCornerShape(8.dp))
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
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = ErumiPrimaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    Text(
                        text = chapterSummary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = ErumiSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    if (group.isAnyDownloading) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LinearProgressIndicator(
                                progress = { (group.overallProgress / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = ErumiPrimary,
                                trackColor = ErumiElevatedSurface
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${group.overallProgress}%",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = ErumiSecondary
                            )
                        }
                        Text(
                            text = "${group.downloadingCount} downloading \u2022 In progress",
                            style = MaterialTheme.typography.labelSmall,
                            color = ErumiMuted
                        )
                    } else if (group.failedCount > 0 && group.completedCount == 0) {
                        Text(
                            text = "${group.failedCount} failed \u2022 Expand to retry",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = ErumiError
                        )
                    } else {
                        Text(
                            text = "\u2713 ${group.completedCount} Ready Offline",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = ErumiSuccess
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onToggleExpand) {
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (expanded) "Collapse chapters" else "Show chapters",
                        tint = ErumiSecondaryText
                    )
                }
                IconButton(onClick = onDeleteClick) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = "Delete All Chapters",
                        tint = ErumiSecondaryText
                    )
                }
            }
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ErumiElevatedSurface.copy(alpha = 0.6f))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                group.chapters.forEachIndexed { idx, ch ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ch.chapterName,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = ErumiPrimaryText,
                                    fontWeight = FontWeight.Medium
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val detailText = when (ch.status) {
                                MangaDownloadStatus.COMPLETED -> "Completed"
                                MangaDownloadStatus.DOWNLOADING -> "Downloading ${ch.progress}%"
                                MangaDownloadStatus.QUEUED -> "Queued"
                                MangaDownloadStatus.FAILED -> ch.error ?: "Failed"
                                MangaDownloadStatus.PAUSED -> "Paused (${ch.progress}%)"
                                else -> "Pending"
                            }
                            Text(
                                text = detailText,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (ch.status == MangaDownloadStatus.FAILED) ErumiError else ErumiSecondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        when (ch.status) {
                            MangaDownloadStatus.DOWNLOADING, MangaDownloadStatus.QUEUED -> {
                                IconButton(
                                    onClick = { onCancelChapter(ch.id) },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Cancel", tint = ErumiSecondaryText, modifier = Modifier.size(18.dp))
                                }
                            }
                            MangaDownloadStatus.FAILED, MangaDownloadStatus.PAUSED -> {
                                IconButton(
                                    onClick = { onRetryChapter(ch) },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "Retry", tint = ErumiPrimary, modifier = Modifier.size(18.dp))
                                }
                            }
                            else -> Unit
                        }
                        IconButton(
                            onClick = { onDeleteChapter(ch.id) },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete chapter", tint = ErumiSecondaryText, modifier = Modifier.size(18.dp))
                        }
                    }
                    if (idx < group.chapters.lastIndex) {
                        HorizontalDivider(color = ErumiBorder, thickness = 0.5.dp)
                    }
                }
            }
        }
    }
}

private fun formatBytes(bytes: Long): String =
    com.erumi.nativeapp.core.utils.formatStorageBytes(bytes, showBytesBelowKb = true)
