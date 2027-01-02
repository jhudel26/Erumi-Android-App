package com.erumi.nativeapp.manga.presentation.details

import android.app.Application
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.text.HtmlCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.erumi.nativeapp.ErumiApplication
import com.erumi.nativeapp.domain.model.DownloadStatus
import com.erumi.nativeapp.manga.data.sources.MangaHttpClient
import com.erumi.nativeapp.manga.domain.models.MangaChapter
import com.erumi.nativeapp.manga.domain.models.MangaDetails
import com.erumi.nativeapp.manga.domain.models.MangaDownloadItem
import com.erumi.nativeapp.manga.domain.models.MangaLibraryStatus
import com.erumi.nativeapp.manga.domain.models.MangaReadingProgress
import com.erumi.nativeapp.manga.domain.models.MangaResult
import com.erumi.nativeapp.manga.presentation.components.MangaCoverImage
import com.erumi.nativeapp.shared.ui.components.DownloadStatusBadge
import com.erumi.nativeapp.shared.ui.components.ErumiPullToRefreshBox
import com.erumi.nativeapp.shared.ui.components.MediaEmptyState
import com.erumi.nativeapp.shared.ui.components.MediaErrorState
import com.erumi.nativeapp.shared.ui.components.MediaSearchBar
import com.erumi.nativeapp.shared.ui.components.ShimmerLoader
import com.erumi.nativeapp.shared.ui.components.ShimmerType
import com.erumi.nativeapp.ui.theme.ErumiBackground
import com.erumi.nativeapp.ui.theme.ErumiBorder
import com.erumi.nativeapp.ui.theme.ErumiCardBg
import com.erumi.nativeapp.ui.theme.ErumiElevatedSurface
import com.erumi.nativeapp.ui.theme.ErumiError
import com.erumi.nativeapp.ui.theme.ErumiGold
import com.erumi.nativeapp.ui.theme.ErumiHairline
import com.erumi.nativeapp.ui.theme.ErumiMuted
import com.erumi.nativeapp.ui.theme.ErumiPrimary
import com.erumi.nativeapp.ui.theme.ErumiPrimaryText
import com.erumi.nativeapp.ui.theme.ErumiSecondary
import com.erumi.nativeapp.ui.theme.ErumiSecondaryText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

data class DetailsUiState(
    val details: MangaDetails? = null,
    val chapters: List<MangaChapter> = emptyList(),
    val progress: MangaReadingProgress? = null,
    val libraryStatus: MangaLibraryStatus? = null,
    val newestFirst: Boolean = true,
    val chapterQuery: String = "",
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val chapterError: String? = null,
    val downloadItems: Map<String, MangaDownloadItem> = emptyMap(),
    val downloadItemsByUrl: Map<String, MangaDownloadItem> = emptyMap()
) {
    val inLibrary: Boolean get() = libraryStatus != null

    fun findDownloadItem(chapter: MangaChapter): MangaDownloadItem? =
        downloadItems[chapter.id] ?: downloadItemsByUrl[chapter.url.trimEnd('/')]
}

class MangaDetailsViewModel(
    application: Application,
    private val mangaUrl: String
) : AndroidViewModel(application) {
    private val container = ErumiApplication.container(application)
    private val repo = container.mangaRepository
    private val downloads = container.mangaDownloadManager
    private val _uiState = MutableStateFlow(DetailsUiState())
    val uiState = _uiState.asStateFlow()
    private var refreshJob: Job? = null

    init {
        refresh()
        observeDownloads()
    }

    private fun observeDownloads() {
        viewModelScope.launch {
            downloads.observeDownloads().collect { downloadList ->
                val map = downloadList.associateBy { it.chapterId }
                val byUrl = downloadList.associateBy { it.chapterUrl.trimEnd('/') }
                _uiState.update { it.copy(downloadItems = map, downloadItemsByUrl = byUrl) }
            }
        }
    }

    fun refresh() = refreshInternal(pullToRefresh = false)

    fun pullToRefresh() = refreshInternal(pullToRefresh = true)

    private fun refreshInternal(pullToRefresh: Boolean) {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            _uiState.update {
                if (pullToRefresh) it.copy(isRefreshing = true, error = null, chapterError = null)
                else it.copy(isLoading = true, error = null, chapterError = null)
            }
            when (val detailsResult = repo.getDetails(mangaUrl)) {
                is MangaResult.Success -> {
                    val details = detailsResult.data
                    val chaptersResult = try {
                        repo.getChapters(mangaUrl, details.manga.id, forceRefresh = pullToRefresh)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        MangaResult.Error(e.message ?: "Failed to load chapters", e)
                    }
                    val chapters = (chaptersResult as? MangaResult.Success)?.data.orEmpty()
                    val progress = repo.getProgress(details.manga.id)
                    val library = repo.getLibraryItem(details.manga.id)
                    repo.recordHistoryOpen(
                        mangaId = details.manga.id,
                        sourceId = details.manga.sourceId,
                        title = details.manga.title,
                        coverUrl = details.manga.coverUrl,
                        chapterId = progress?.chapterId,
                        chapterName = progress?.chapterName,
                        pageIndex = progress?.pageIndex ?: 0
                    )
                    _uiState.update {
                        it.copy(
                            details = details,
                            chapters = chapters,
                            progress = progress,
                            libraryStatus = library?.status,
                            isLoading = false,
                            isRefreshing = false,
                            error = null,
                            chapterError = (chaptersResult as? MangaResult.Error)?.message
                        )
                    }
                }
                is MangaResult.Error -> {
                    _uiState.update { it.copy(isLoading = false, isRefreshing = false, error = detailsResult.message) }
                }
            }
        }
    }

    fun setLibraryStatus(status: MangaLibraryStatus?) {
        val details = _uiState.value.details ?: return
        viewModelScope.launch {
            if (status == null) {
                repo.removeFromLibrary(details.manga.id)
                _uiState.update { it.copy(libraryStatus = null) }
            } else if (_uiState.value.libraryStatus == null) {
                repo.addToLibrary(details.manga, status)
                _uiState.update { it.copy(libraryStatus = status) }
            } else {
                repo.updateLibraryStatus(details.manga.id, status)
                _uiState.update { it.copy(libraryStatus = status) }
            }
        }
    }

    fun toggleSort() {
        _uiState.update { it.copy(newestFirst = !it.newestFirst) }
    }

    fun setChapterQuery(query: String) {
        _uiState.update { it.copy(chapterQuery = query) }
    }

    fun downloadChapter(chapter: MangaChapter) {
        val details = _uiState.value.details ?: return
        viewModelScope.launch {
            downloads.enqueue(
                mangaId = details.manga.id,
                sourceId = details.manga.sourceId,
                mangaTitle = details.manga.title,
                chapterId = chapter.id,
                chapterUrl = chapter.url,
                chapterName = chapter.name,
                coverUrl = details.manga.coverUrl
            )
        }
    }

    fun cancelDownload(chapterId: String) {
        val item = _uiState.value.downloadItems[chapterId]
            ?: _uiState.value.chapters.firstOrNull { it.id == chapterId }?.let { _uiState.value.findDownloadItem(it) }
            ?: return
        viewModelScope.launch {
            downloads.cancel(item.id)
        }
    }

    fun countPendingDownloads(): Int {
        return _uiState.value.chapters.count { ch ->
            val st = _uiState.value.findDownloadItem(ch)?.status
            !ch.isDownloaded &&
                st != DownloadStatus.COMPLETED &&
                st != DownloadStatus.DOWNLOADING &&
                st != DownloadStatus.QUEUED
        }
    }

    fun downloadAllChapters() {
        downloadChapters(_uiState.value.chapters)
    }

    fun downloadChapters(chaptersToDownload: List<MangaChapter>) {
        val details = _uiState.value.details ?: return
        viewModelScope.launch {
            chaptersToDownload.forEach { chapter ->
                val st = _uiState.value.findDownloadItem(chapter)?.status
                if (!chapter.isDownloaded &&
                    st != DownloadStatus.COMPLETED &&
                    st != DownloadStatus.DOWNLOADING &&
                    st != DownloadStatus.QUEUED
                ) {
                    downloads.enqueue(
                        mangaId = details.manga.id,
                        sourceId = details.manga.sourceId,
                        mangaTitle = details.manga.title,
                        chapterId = chapter.id,
                        chapterUrl = chapter.url,
                        chapterName = chapter.name,
                        coverUrl = details.manga.coverUrl
                    )
                }
            }
        }
    }

    fun markChaptersRead(chapterIds: List<String>, isRead: Boolean) {
        if (chapterIds.isEmpty()) return
        val idSet = chapterIds.toSet()
        _uiState.update { current ->
            current.copy(
                chapters = current.chapters.map { ch ->
                    if (ch.id in idSet) ch.copy(isRead = isRead) else ch
                }
            )
        }
        viewModelScope.launch {
            repo.markChaptersRead(chapterIds, isRead)
        }
    }

    class Factory(
        private val application: Application,
        private val mangaUrl: String
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MangaDetailsViewModel(application, mangaUrl) as T
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun MangaDetailsScreen(
    mangaUrlEncoded: String,
    onBack: () -> Unit,
    onReadChapter: (mangaUrl: String, chapterUrl: String, mangaId: String, title: String, cover: String?, chapterId: String, chapterName: String, chapterNumber: Float?) -> Unit,
    viewModel: MangaDetailsViewModel = viewModel(
        factory = MangaDetailsViewModel.Factory(
            application = LocalContext.current.applicationContext as Application,
            mangaUrl = mangaUrlEncoded
        )
    )
) {
    val state by viewModel.uiState.collectAsState()
    var showLibrarySheet by remember { mutableStateOf(false) }
    var showDownloadAllConfirm by remember { mutableStateOf(false) }
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedChapterIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    BackHandler(enabled = isSelectionMode) {
        isSelectionMode = false
        selectedChapterIds = emptySet()
    }

    when {
        state.isLoading && state.details == null -> ShimmerLoader(
            type = ShimmerType.DETAILS,
            modifier = Modifier.background(ErumiBackground).fillMaxSize()
        )
        state.error != null && state.details == null -> MediaErrorState(
            state.error!!,
            onRetry = viewModel::refresh,
            modifier = Modifier.background(ErumiBackground)
        )
        else -> {
            val details = state.details ?: return
            val filtered = remember(state.chapters, state.chapterQuery, state.newestFirst) {
                val query = state.chapterQuery.trim()
                state.chapters
                    .filter { query.isBlank() || it.name.contains(query, ignoreCase = true) }
                    .let { if (state.newestFirst) it else it.asReversed() }
            }
            val context = LocalContext.current
            val chapterDateFormatter = remember { java.text.DateFormat.getDateInstance() }
            val listState = rememberLazyListState()
            val showStickyTopBar by remember {
                derivedStateOf {
                    listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 280
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ErumiBackground)
            ) {
                ErumiPullToRefreshBox(
                    isRefreshing = state.isRefreshing,
                    onRefresh = viewModel::pullToRefresh,
                    modifier = Modifier.fillMaxSize()
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding(),
                        contentPadding = PaddingValues(bottom = if (isSelectionMode) 118.dp else 24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                item {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        // Dimmed Backdrop Header
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                        ) {
                            details.manga.coverUrl?.takeIf { it.isNotBlank() }?.let { coverUrl ->
                                val referer = MangaHttpClient.refererForImageUrl(coverUrl)
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(coverUrl)
                                        .apply {
                                            if (referer != null) {
                                                setHeader("User-Agent", MangaHttpClient.userAgentForImageUrl(coverUrl))
                                                setHeader("Referer", referer)
                                            }
                                        }
                                        .build(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .alpha(0.32f)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                Color.Black.copy(alpha = 0.45f),
                                                ErumiBackground.copy(alpha = 0.65f),
                                                ErumiBackground
                                            )
                                        )
                                    )
                            )
                        }

                        // Floating Top Navigation
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.55f))
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                            }
                            Spacer(Modifier.weight(1f))
                            IconButton(
                                onClick = { showLibrarySheet = true },
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.55f))
                            ) {
                                Icon(
                                    imageVector = if (state.inLibrary) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                    contentDescription = "Library Status",
                                    tint = if (state.inLibrary) ErumiPrimary else Color.White
                                )
                            }
                        }

                        // Poster & Main Metadata Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 112.dp, start = 16.dp, end = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            MangaCoverImage(
                                url = details.manga.coverUrl,
                                contentDescription = details.manga.title,
                                modifier = Modifier.width(120.dp).aspectRatio(0.7f)
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(top = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = details.manga.title,
                                    color = ErumiPrimaryText,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 19.sp,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                                details.alternativeTitles.firstOrNull { it.isNotBlank() }?.let { alt ->
                                    Text(
                                        text = alt,
                                        color = ErumiMuted,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                details.author?.takeIf { it.isNotBlank() }?.let {
                                    Text("Author: $it", color = ErumiSecondaryText, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                details.artist?.takeIf { it.isNotBlank() && it != details.author }?.let {
                                    Text("Artist: $it", color = ErumiSecondaryText, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Spacer(Modifier.height(2.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    details.manga.rating?.takeIf { it > 0 }?.let { rating ->
                                        Surface(color = ErumiGold.copy(alpha = 0.2f), shape = RoundedCornerShape(4.dp)) {
                                            Text(
                                                text = "\u2605 ${String.format(Locale.US, "%.1f", rating)}",
                                                style = MaterialTheme.typography.labelSmall.copy(color = ErumiGold, fontWeight = FontWeight.Bold),
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Surface(color = ErumiElevatedSurface, shape = RoundedCornerShape(4.dp)) {
                                        Text(
                                            text = details.manga.status.name.replace('_', ' ').lowercase().replaceFirstChar { it.titlecase() },
                                            style = MaterialTheme.typography.labelSmall.copy(color = ErumiSecondary),
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Surface(color = ErumiElevatedSurface, shape = RoundedCornerShape(4.dp)) {
                                        Text(
                                            text = sourceDisplayName(details.manga.sourceId),
                                            style = MaterialTheme.typography.labelSmall.copy(color = ErumiSecondaryText),
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (details.manga.genres.isNotEmpty()) {
                    item {
                        FlowRow(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            details.manga.genres.distinct().forEach { genre ->
                                Surface(
                                    color = ErumiElevatedSurface,
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(
                                        text = genre,
                                        style = MaterialTheme.typography.labelSmall.copy(color = ErumiSecondaryText),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                details.description?.takeIf { it.isNotBlank() }?.let { rawDescription ->
                    item {
                        val cleanDescription = remember(rawDescription) {
                            HtmlCompat.fromHtml(rawDescription, HtmlCompat.FROM_HTML_MODE_LEGACY)
                                .toString()
                                .trim()
                        }
                        var isExpanded by remember { mutableStateOf(false) }
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                            Text(
                                text = cleanDescription,
                                color = ErumiSecondaryText,
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                maxLines = if (isExpanded) Int.MAX_VALUE else 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (cleanDescription.length > 120) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = if (isExpanded) "Show Less" else "Read More",
                                    color = ErumiPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable { isExpanded = !isExpanded }
                                )
                            }
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val progress = state.progress
                        val startChapter = progress?.let { p ->
                            state.chapters.firstOrNull {
                                it.id == p.chapterId || (p.chapterUrl.isNotBlank() && it.url.trimEnd('/') == p.chapterUrl.trimEnd('/'))
                            }
                        } ?: state.chapters.minByOrNull { it.number ?: Float.MAX_VALUE }
                            ?: state.chapters.lastOrNull()
                        val ctaLabel = when {
                            progress != null && startChapter != null -> {
                                val chNum = startChapter.number?.let { n ->
                                    if (n % 1f == 0f) n.toInt().toString() else n.toString()
                                }
                                if (chNum != null) "Resume Ch. $chNum" else "Resume"
                            }
                            progress != null -> "Resume"
                            startChapter != null -> {
                                val chNum = startChapter.number?.let { n ->
                                    if (n % 1f == 0f) n.toInt().toString() else n.toString()
                                }
                                if (chNum != null) "Start Ch. $chNum" else "Start Reading"
                            }
                            else -> "Start Reading"
                        }
                        Button(
                            onClick = {
                                val chapter = startChapter ?: return@Button
                                onReadChapter(
                                    details.manga.url,
                                    chapter.url,
                                    details.manga.id,
                                    details.manga.title,
                                    details.manga.coverUrl,
                                    chapter.id,
                                    chapter.name,
                                    chapter.number
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ErumiPrimary),
                            shape = RoundedCornerShape(10.dp),
                            enabled = startChapter != null,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = com.erumi.nativeapp.ui.theme.ErumiOnPrimary)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = ctaLabel,
                                color = com.erumi.nativeapp.ui.theme.ErumiOnPrimary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = { showLibrarySheet = true },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            val label = state.libraryStatus?.let { st ->
                                st.name.replace('_', ' ').lowercase().replaceFirstChar { it.titlecase() }
                            } ?: "Add to Library"
                            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                if (state.chapterError != null) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(ErumiError.copy(alpha = 0.14f))
                                .border(1.dp, ErumiError.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = state.chapterError ?: "Failed to load chapters",
                                color = ErumiPrimaryText,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = viewModel::refresh) {
                                Text("Retry", color = ErumiPrimary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Chapters (${state.chapters.size})",
                                color = ErumiPrimaryText,
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f)
                            )
                            if (state.chapters.isNotEmpty()) {
                                TextButton(onClick = {
                                    isSelectionMode = !isSelectionMode
                                    if (!isSelectionMode) selectedChapterIds = emptySet()
                                }) {
                                    Icon(
                                        Icons.Default.Checklist,
                                        contentDescription = "Batch Select",
                                        modifier = Modifier.size(16.dp),
                                        tint = if (isSelectionMode) ErumiPrimary else ErumiSecondaryText
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        if (isSelectionMode) "Done" else "Select",
                                        color = if (isSelectionMode) ErumiPrimary else ErumiSecondaryText,
                                        fontSize = 13.sp
                                    )
                                }
                                if (!isSelectionMode) {
                                    TextButton(onClick = { showDownloadAllConfirm = true }) {
                                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp), tint = ErumiPrimary)
                                        Spacer(Modifier.width(4.dp))
                                        Text("All", color = ErumiPrimary, fontSize = 13.sp)
                                    }
                                }
                            }
                            TextButton(onClick = viewModel::toggleSort) {
                                Icon(Icons.Default.SwapVert, contentDescription = null, modifier = Modifier.size(16.dp), tint = ErumiSecondaryText)
                                Spacer(Modifier.width(2.dp))
                                Text(if (state.newestFirst) "Newest" else "Oldest", color = ErumiSecondaryText, fontSize = 13.sp)
                            }
                        }

                        if (state.chapters.size > 10) {
                            MediaSearchBar(
                                query = state.chapterQuery,
                                onQueryChange = viewModel::setChapterQuery,
                                placeholder = "Filter chapters..."
                            )
                        }
                    }
                }

                if (filtered.isEmpty() && !state.isLoading && state.chapterError == null) {
                    item {
                        MediaEmptyState(
                            message = if (state.chapterQuery.isNotBlank()) "No chapters matching \"${state.chapterQuery}\"" else "No chapters available",
                            subtitle = if (state.chapterQuery.isNotBlank()) "Try a different chapter number" else "Pull or tap retry to refresh",
                            modifier = Modifier.padding(vertical = 24.dp)
                        )
                    }
                }

                val uniqueFiltered = filtered.distinctBy { it.id }
                items(uniqueFiltered, key = { it.id }) { chapter ->
                    val downloadItem = state.findDownloadItem(chapter)
                    val dlStatus = downloadItem?.status
                    val isDownloading = dlStatus == DownloadStatus.DOWNLOADING || dlStatus == DownloadStatus.QUEUED
                    val isCompleted = dlStatus == DownloadStatus.COMPLETED || chapter.isDownloaded
                    val isFailed = dlStatus == DownloadStatus.FAILED
                    val isSelected = chapter.id in selectedChapterIds

                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .let {
                                    if (isSelected) it.background(ErumiPrimary.copy(alpha = 0.12f)) else it
                                }
                                .combinedClickable(
                                    onClick = {
                                        if (isSelectionMode) {
                                            selectedChapterIds = if (isSelected) {
                                                selectedChapterIds - chapter.id
                                            } else {
                                                selectedChapterIds + chapter.id
                                            }
                                        } else {
                                            onReadChapter(
                                                details.manga.url,
                                                chapter.url,
                                                details.manga.id,
                                                details.manga.title,
                                                details.manga.coverUrl,
                                                chapter.id,
                                                chapter.name,
                                                chapter.number
                                            )
                                        }
                                    },
                                    onLongClick = {
                                        isSelectionMode = true
                                        selectedChapterIds = selectedChapterIds + chapter.id
                                    }
                                )
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isSelectionMode) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) ErumiPrimary else Color.Transparent)
                                        .border(1.5.dp, if (isSelected) ErumiPrimary else ErumiMuted, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = com.erumi.nativeapp.ui.theme.ErumiOnPrimary, modifier = Modifier.size(14.dp))
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = chapter.name,
                                    color = if (chapter.isRead) ErumiMuted else ErumiPrimaryText,
                                    fontWeight = if (chapter.isRead) FontWeight.Normal else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                chapter.uploadedAt?.let {
                                    Text(
                                        text = chapterDateFormatter.format(java.util.Date(it)),
                                        color = ErumiMuted,
                                        fontSize = 11.sp
                                    )
                                }
                                if (isDownloading && downloadItem != null) {
                                    DownloadStatusBadge(
                                        status = dlStatus,
                                        progress = downloadItem.progress
                                    )
                                } else if (isCompleted) {
                                    DownloadStatusBadge(status = DownloadStatus.COMPLETED)
                                } else if (isFailed) {
                                    DownloadStatusBadge(status = DownloadStatus.FAILED)
                                }
                            }

                            when {
                                isDownloading -> {
                                    IconButton(onClick = { viewModel.cancelDownload(chapter.id) }) {
                                        Icon(Icons.Default.Close, contentDescription = "Cancel Download", tint = ErumiSecondaryText)
                                    }
                                }
                                isFailed -> {
                                    IconButton(onClick = { viewModel.downloadChapter(chapter) }) {
                                        Icon(Icons.Default.Refresh, contentDescription = "Retry Download", tint = ErumiError)
                                    }
                                }
                                !isCompleted -> {
                                    IconButton(onClick = { viewModel.downloadChapter(chapter) }) {
                                        Icon(Icons.Default.Download, contentDescription = "Download", tint = ErumiSecondaryText)
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = ErumiCardBg, thickness = 1.dp)
                    }
                }
            }
                }

                // Scrolled Sticky Top Bar
                AnimatedVisibility(
                    visible = showStickyTopBar,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.TopCenter)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ErumiBackground.copy(alpha = 0.96f))
                            .statusBarsPadding()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = onBack) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = ErumiPrimaryText)
                            }
                            Text(
                                text = details.manga.title,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = ErumiPrimaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            val resumeTarget = state.progress?.let { prog ->
                                state.chapters.firstOrNull {
                                    it.id == prog.chapterId || (prog.chapterUrl.isNotBlank() && it.url.trimEnd('/') == prog.chapterUrl.trimEnd('/'))
                                }
                            } ?: state.chapters.minByOrNull { it.number ?: Float.MAX_VALUE }
                                ?: state.chapters.lastOrNull()
                            if (resumeTarget != null) {
                                IconButton(
                                    onClick = {
                                        onReadChapter(
                                            details.manga.url,
                                            resumeTarget.url,
                                            details.manga.id,
                                            details.manga.title,
                                            details.manga.coverUrl,
                                            resumeTarget.id,
                                            resumeTarget.name,
                                            resumeTarget.number
                                        )
                                    }
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = "Read", tint = ErumiPrimary)
                                }
                            }
                            IconButton(onClick = { showLibrarySheet = true }) {
                                Icon(
                                    imageVector = if (state.inLibrary) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                    contentDescription = "Library Status",
                                    tint = if (state.inLibrary) ErumiPrimary else ErumiPrimaryText
                                )
                            }
                        }
                        HorizontalDivider(color = ErumiHairline, thickness = 0.5.dp)
                    }
                }

                // Floating Batch Action Bar
                AnimatedVisibility(
                    visible = isSelectionMode,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    val visibleIds = remember(filtered) { filtered.map { it.id }.toSet() }
                    val allSelected = visibleIds.isNotEmpty() && visibleIds.all { it in selectedChapterIds }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ErumiElevatedSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(0.75.dp, ErumiPrimary.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${selectedChapterIds.size} selected",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = ErumiPrimaryText
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    TextButton(onClick = {
                                        selectedChapterIds = if (allSelected) emptySet() else visibleIds
                                    }) {
                                        Text(if (allSelected) "None" else "Select All", color = ErumiSecondaryText)
                                    }
                                    TextButton(onClick = {
                                        isSelectionMode = false
                                        selectedChapterIds = emptySet()
                                    }) {
                                        Text("Close", color = ErumiMuted)
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                TextButton(
                                    enabled = selectedChapterIds.isNotEmpty(),
                                    onClick = {
                                        viewModel.markChaptersRead(selectedChapterIds.toList(), true)
                                        isSelectionMode = false
                                        selectedChapterIds = emptySet()
                                    }
                                ) {
                                    Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp), tint = ErumiPrimary)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Read", color = ErumiPrimary, fontSize = 12.sp)
                                }
                                TextButton(
                                    enabled = selectedChapterIds.isNotEmpty(),
                                    onClick = {
                                        viewModel.markChaptersRead(selectedChapterIds.toList(), false)
                                        isSelectionMode = false
                                        selectedChapterIds = emptySet()
                                    }
                                ) {
                                    Icon(Icons.Default.VisibilityOff, contentDescription = null, modifier = Modifier.size(16.dp), tint = ErumiSecondaryText)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Unread", color = ErumiSecondaryText, fontSize = 12.sp)
                                }
                                TextButton(
                                    enabled = selectedChapterIds.size == 1,
                                    onClick = {
                                        val anchorId = selectedChapterIds.firstOrNull()
                                        val anchor = anchorId?.let { id -> state.chapters.firstOrNull { it.id == id } }
                                        if (anchor != null) {
                                            val anchorNum = anchor.number
                                            val prevAndSelf = if (anchorNum != null) {
                                                state.chapters
                                                    .filter { ch -> ch.id == anchor.id || (ch.number != null && ch.number <= anchorNum) }
                                                    .map { it.id }
                                            } else {
                                                val idx = state.chapters.indexOfFirst { it.id == anchor.id }
                                                val isNewestFirst = if (state.chapters.size >= 2) {
                                                    val first = state.chapters.first().number
                                                    val last = state.chapters.last().number
                                                    if (first != null && last != null && first != last) first > last else true
                                                } else true
                                                if (idx >= 0) {
                                                    if (isNewestFirst) {
                                                        state.chapters.subList(idx, state.chapters.size).map { it.id }
                                                    } else {
                                                        state.chapters.subList(0, idx + 1).map { it.id }
                                                    }
                                                } else emptyList()
                                            }
                                            viewModel.markChaptersRead(prevAndSelf, true)
                                        }
                                        isSelectionMode = false
                                        selectedChapterIds = emptySet()
                                    }
                                ) {
                                    Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp), tint = ErumiSecondaryText)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Prev Read", color = ErumiSecondaryText, fontSize = 12.sp)
                                }
                                TextButton(
                                    enabled = selectedChapterIds.isNotEmpty(),
                                    onClick = {
                                        val chosen = state.chapters.filter { it.id in selectedChapterIds }
                                        viewModel.downloadChapters(chosen)
                                        isSelectionMode = false
                                        selectedChapterIds = emptySet()
                                    }
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp), tint = ErumiPrimaryText)
                                    Spacer(Modifier.width(4.dp))
                                    Text("DL", color = ErumiPrimaryText, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLibrarySheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showLibrarySheet = false },
            sheetState = sheetState,
            containerColor = ErumiElevatedSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "Library Status",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = ErumiPrimaryText
                )
                Spacer(modifier = Modifier.height(10.dp))
                MangaLibraryStatus.entries.forEach { status ->
                    val selected = state.libraryStatus == status
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewModel.setLibraryStatus(status)
                                showLibrarySheet = false
                            }
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = status.name.replace('_', ' ').lowercase().replaceFirstChar { it.titlecase() },
                            color = if (selected) ErumiPrimary else ErumiPrimaryText,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                        )
                        if (selected) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = ErumiPrimary)
                        }
                    }
                    HorizontalDivider(color = ErumiBorder, thickness = 0.5.dp)
                }
                if (state.inLibrary) {
                    TextButton(
                        onClick = {
                            viewModel.setLibraryStatus(null)
                            showLibrarySheet = false
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                    ) {
                        Text("Remove from Library", color = ErumiError, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showDownloadAllConfirm) {
        val pendingCount = remember(state.chapters, state.downloadItems) { viewModel.countPendingDownloads() }
        AlertDialog(
            onDismissRequest = { showDownloadAllConfirm = false },
            containerColor = ErumiElevatedSurface,
            title = { Text("Download All Chapters?", color = ErumiPrimaryText) },
            text = {
                Text(
                    text = if (pendingCount > 0) {
                        "Queue $pendingCount chapter(s) for offline reading?"
                    } else {
                        "All available chapters are already downloaded or queued."
                    },
                    color = ErumiSecondaryText
                )
            },
            confirmButton = {
                if (pendingCount > 0) {
                    Button(
                        onClick = {
                            viewModel.downloadAllChapters()
                            showDownloadAllConfirm = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ErumiPrimary)
                    ) {
                        Text("Download ($pendingCount)", color = com.erumi.nativeapp.ui.theme.ErumiOnPrimary, fontWeight = FontWeight.Bold)
                    }
                } else {
                    TextButton(onClick = { showDownloadAllConfirm = false }) {
                        Text("OK", color = ErumiPrimary)
                    }
                }
            },
            dismissButton = {
                if (pendingCount > 0) {
                    TextButton(onClick = { showDownloadAllConfirm = false }) {
                        Text("Cancel", color = ErumiSecondaryText)
                    }
                }
            }
        )
    }
}

private fun sourceDisplayName(sourceId: String): String = when (sourceId.lowercase()) {
    "manhuaplus" -> "ManhuaPlus"
    "mangadex" -> "MangaDex"
    "manganato" -> "Manganato"
    "asurascans" -> "Asura Scans"
    "flamecomics" -> "Flame Comics"
    "manhuascan" -> "ManhuaScan"
    "elftoon" -> "ElfToon"
    else -> sourceId.replaceFirstChar { it.titlecase() }
}
