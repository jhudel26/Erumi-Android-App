package com.erumi.nativeapp.manga.presentation.reader

import android.app.Application
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.erumi.nativeapp.ErumiApplication
import com.erumi.nativeapp.manga.data.sources.MangaHttpClient
import com.erumi.nativeapp.manga.domain.models.MAX_AUTO_SCROLL_SECONDS
import com.erumi.nativeapp.manga.domain.models.MIN_AUTO_SCROLL_SECONDS
import com.erumi.nativeapp.manga.domain.models.MangaChapter
import com.erumi.nativeapp.manga.domain.models.MangaImageScale
import com.erumi.nativeapp.manga.domain.models.MangaPage
import com.erumi.nativeapp.manga.domain.models.MangaReaderSettings
import com.erumi.nativeapp.manga.domain.models.MangaReadingDirection
import com.erumi.nativeapp.manga.domain.models.MangaReadingMode
import com.erumi.nativeapp.manga.domain.models.MangaReadingProgress
import com.erumi.nativeapp.manga.domain.models.MangaResult
import com.erumi.nativeapp.manga.presentation.components.MangaErrorState
import com.erumi.nativeapp.shared.ui.components.RunningSpriteLoader
import com.erumi.nativeapp.shared.ui.components.rememberShimmerBrush
import com.erumi.nativeapp.ui.theme.ErumiBackground
import com.erumi.nativeapp.ui.theme.ErumiBorder
import com.erumi.nativeapp.ui.theme.ErumiElevatedSurface
import com.erumi.nativeapp.ui.theme.ErumiPrimary
import com.erumi.nativeapp.ui.theme.ErumiPrimaryText
import com.erumi.nativeapp.ui.theme.ErumiSecondaryText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

data class ReaderArgs(
    val mangaUrl: String,
    val chapterUrl: String,
    val mangaId: String,
    val title: String,
    val coverUrl: String?,
    val chapterId: String,
    val chapterName: String,
    val chapterNumber: Float?,
    val downloadedOnly: Boolean = false
)

data class ReaderUiState(
    val pages: List<MangaPage> = emptyList(),
    val currentPage: Int = 0,
    val settings: MangaReaderSettings = MangaReaderSettings(),
    val controlsVisible: Boolean = false,
    val autoScrollEnabled: Boolean = false,
    val isLoading: Boolean = true,
    val error: String? = null,
    val chapters: List<MangaChapter> = emptyList()
)

class MangaReaderViewModel(
    application: Application,
    private val args: ReaderArgs
) : AndroidViewModel(application) {
    private val container = ErumiApplication.container(application)
    private val repo = container.mangaRepository
    private val prefs = container.mangaPreferencesDataStore
    private val _uiState = MutableStateFlow(ReaderUiState())
    val uiState = _uiState.asStateFlow()
    private var loadJob: Job? = null
    private var saveJob: Job? = null
    private val saveScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val saveMutex = kotlinx.coroutines.sync.Mutex()

    init {
        viewModelScope.launch {
            prefs.readerSettings.collect { settings ->
                _uiState.update { it.copy(settings = settings) }
            }
        }
        load()
    }

    fun load() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val (progress, result, chaptersResult) = coroutineScope {
                val progressDeferred = async { repo.getProgress(args.mangaId) }
                val pagesDeferred = async { repo.getPages(args.chapterUrl, args.chapterId) }
                val chaptersDeferred = async {
                    if (args.downloadedOnly) {
                        MangaResult.Success(repo.getDownloadedChaptersForManga(args.mangaId, args.title))
                    } else {
                        repo.getChapters(args.mangaUrl, args.mangaId)
                    }
                }
                Triple(progressDeferred.await(), pagesDeferred.await(), chaptersDeferred.await())
            }
            val startPage = if (progress?.chapterId == args.chapterId) progress.pageIndex else 0
            when (result) {
                is MangaResult.Success -> {
                    val chapters = when (chaptersResult) {
                        is MangaResult.Success -> chaptersResult.data
                        else -> emptyList()
                    }
                    _uiState.update {
                        it.copy(
                            pages = result.data,
                            currentPage = startPage.coerceIn(0, (result.data.size - 1).coerceAtLeast(0)),
                            chapters = chapters,
                            isLoading = false
                        )
                    }
                }
                is MangaResult.Error -> {
                    _uiState.update { it.copy(isLoading = false, error = result.message) }
                }
            }
        }
    }

    fun toggleControls() {
        _uiState.update { it.copy(controlsVisible = !it.controlsVisible) }
    }

    fun toggleAutoScroll() {
        _uiState.update { it.copy(autoScrollEnabled = !it.autoScrollEnabled) }
    }

    fun setAutoScrollEnabled(enabled: Boolean) {
        _uiState.update { it.copy(autoScrollEnabled = enabled) }
    }

    fun updateAutoScrollInterval(seconds: Int) {
        val clamped = seconds.coerceIn(MIN_AUTO_SCROLL_SECONDS, MAX_AUTO_SCROLL_SECONDS)
        val updated = _uiState.value.settings.copy(autoScrollIntervalSec = clamped)
        _uiState.update { it.copy(settings = updated) }
        updateSettings(updated)
    }

    fun onPageChanged(index: Int) {
        if (_uiState.value.currentPage == index) return
        _uiState.update { it.copy(currentPage = index) }
        scheduleSave(index)
    }

    fun updateSettings(settings: MangaReaderSettings) {
        viewModelScope.launch { prefs.updateReaderSettings(settings) }
    }

    fun saveNow() {
        val state = _uiState.value
        if (state.pages.isEmpty()) return
        val pageCount = state.pages.size
        val page = state.currentPage.coerceIn(0, pageCount - 1)
        val percentage = if (pageCount <= 1) 100f else ((page + 1f) / pageCount) * 100f
        val safeSourceId = args.mangaId.substringBefore(':').takeIf {
            it.isNotBlank() && !it.equals("http", ignoreCase = true) && !it.equals("https", ignoreCase = true)
        } ?: "manhuaplus"
        saveScope.launch {
            if (!prefs.readerSettings.first().autoSaveProgress) return@launch
            saveMutex.lock()
            try {
                repo.saveProgress(
                    MangaReadingProgress(
                        mangaId = args.mangaId,
                        sourceId = safeSourceId,
                        mangaTitle = args.title,
                        coverUrl = args.coverUrl,
                        chapterId = args.chapterId,
                        chapterUrl = args.chapterUrl,
                        chapterName = args.chapterName,
                        chapterNumber = args.chapterNumber,
                        pageIndex = page,
                        pageCount = pageCount,
                        percentage = percentage,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            } finally {
                saveMutex.unlock()
            }
        }
    }

    override fun onCleared() {
        saveJob?.cancel()
        loadJob?.cancel()
        super.onCleared()
    }

    private fun scheduleSave(@Suppress("UNUSED_PARAMETER") index: Int) {
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(800)
            saveNow()
        }
    }

    fun adjacentChapter(next: Boolean): MangaChapter? {
        val list = _uiState.value.chapters
        val normTarget = args.chapterUrl.trimEnd('/')
        val idx = list.indexOfFirst { it.url.trimEnd('/') == normTarget }
        if (idx < 0) return null
        val isNewestFirst = if (list.size >= 2) {
            val firstNum = list.first().number
            val lastNum = list.last().number
            if (firstNum != null && lastNum != null && firstNum != lastNum) {
                firstNum > lastNum
            } else {
                true
            }
        } else {
            true
        }
        return if (isNewestFirst) {
            if (next) list.getOrNull(idx - 1) else list.getOrNull(idx + 1)
        } else {
            if (next) list.getOrNull(idx + 1) else list.getOrNull(idx - 1)
        }
    }

    class Factory(
        private val application: Application,
        private val args: ReaderArgs
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MangaReaderViewModel(application, args) as T
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun MangaReaderScreen(
    argsEncoded: ReaderArgs,
    onBack: () -> Unit,
    onOpenChapter: (ReaderArgs) -> Unit,
    viewModel: MangaReaderViewModel = viewModel(
        factory = MangaReaderViewModel.Factory(
            LocalContext.current.applicationContext as Application,
            argsEncoded
        )
    )
) {
    val state by viewModel.uiState.collectAsState()
    var showSettings by remember { mutableStateOf(false) }
    var showChapterPicker by remember { mutableStateOf(false) }
    var seekRequest by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var sliderDragPage by remember { mutableStateOf<Float?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = remember(context) {
        var ctx: android.content.Context? = context
        while (ctx is android.content.ContextWrapper) {
            if (ctx is android.app.Activity) break
            ctx = ctx.baseContext
        }
        ctx as? android.app.Activity
    }

    // Preload upcoming 3 pages via Coil so scrolling/swiping feels instant
    LaunchedEffect(state.currentPage, state.pages) {
        if (state.pages.isEmpty()) return@LaunchedEffect
        val loader = coil.Coil.imageLoader(context)
        val start = (state.currentPage + 1).coerceAtLeast(0)
        val end = (state.currentPage + 3).coerceAtMost(state.pages.lastIndex)
        for (idx in start..end) {
            val url = state.pages[idx].imageUrl
            if (url.isBlank() || url.startsWith("file://") || url.startsWith("/")) continue
            val referer = MangaHttpClient.refererForImageUrl(url)
            val req = ImageRequest.Builder(context)
                .data(url)
                .setParameter("retryKey", 0)
                .setHeader("User-Agent", MangaHttpClient.userAgentForImageUrl(url))
                .setHeader("Accept", "image/avif,image/webp,image/apng,image/svg+xml,image/*,*/*;q=0.8")
                .apply { if (referer != null) setHeader("Referer", referer) }
                .build()
            loader.enqueue(req)
        }
    }

    DisposableEffect(state.controlsVisible, state.settings.fullscreen) {
        activity?.let { act ->
            val window = act.window
            val insetsController = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
            insetsController.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (state.settings.fullscreen && !state.controlsVisible) {
                insetsController.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            } else {
                insetsController.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose { }
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.saveNow()
            activity?.let { act ->
                val window = act.window
                window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                val insetsController = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
                insetsController.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            }
        }
    }
    val shouldKeepScreenOn = state.autoScrollEnabled || state.settings.keepScreenOn
    DisposableEffect(shouldKeepScreenOn) {
        activity?.window?.let { window ->
            if (shouldKeepScreenOn) {
                window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
        onDispose { }
    }
    BackHandler {
        when {
            showChapterPicker -> showChapterPicker = false
            showSettings -> showSettings = false
            else -> {
                viewModel.saveNow()
                onBack()
            }
        }
    }

    val autoScrollActive = state.autoScrollEnabled &&
        !showSettings &&
        !showChapterPicker &&
        !state.isLoading &&
        state.error == null &&
        state.pages.isNotEmpty()

    val readerContentModifier = if (!state.settings.fullscreen) {
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(
                WindowInsets.statusBarsIgnoringVisibility
                    .union(WindowInsets.navigationBarsIgnoringVisibility)
                    .union(WindowInsets.displayCutout)
            )
    } else {
        Modifier.fillMaxSize()
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        Box(modifier = readerContentModifier) {
            when {
                state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    RunningSpriteLoader(
                        size = 84.dp,
                        label = "Loading chapter..."
                    )
                }
                state.error != null -> MangaErrorState(state.error.orEmpty(), onRetry = viewModel::load)
                else -> {
                    if (state.settings.readingMode == MangaReadingMode.VERTICAL) {
                        VerticalReader(
                            pages = state.pages,
                            initialPage = state.currentPage,
                            seekRequest = seekRequest,
                            scaleMode = state.settings.imageScale,
                            autoScrollActive = autoScrollActive,
                            autoScrollIntervalSec = state.settings.autoScrollIntervalSec,
                            onAutoScrollFinished = { viewModel.setAutoScrollEnabled(false) },
                            onPageVisible = viewModel::onPageChanged,
                            onToggleControls = viewModel::toggleControls,
                            adjacentChapter = viewModel::adjacentChapter,
                            onOpenAdjacentChapter = { chapter ->
                                viewModel.saveNow()
                                onOpenChapter(
                                    argsEncoded.copy(
                                        chapterUrl = chapter.url,
                                        chapterName = chapter.name,
                                        chapterId = chapter.id,
                                        chapterNumber = chapter.number
                                    )
                                )
                            }
                        )
                    } else {
                        HorizontalReader(
                            pages = state.pages,
                            initialPage = state.currentPage,
                            seekRequest = seekRequest,
                            rtl = state.settings.readingDirection == MangaReadingDirection.RTL,
                            scaleMode = state.settings.imageScale,
                            autoScrollActive = autoScrollActive,
                            autoScrollIntervalSec = state.settings.autoScrollIntervalSec,
                            onAutoScrollFinished = { viewModel.setAutoScrollEnabled(false) },
                            onPageChanged = viewModel::onPageChanged,
                            onToggleControls = viewModel::toggleControls
                        )
                    }
                }
            }
        }

        if (state.settings.dimmerAlpha > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = state.settings.dimmerAlpha.coerceIn(0f, 0.6f)))
            )
        }

        AnimatedVisibility(
            visible = state.controlsVisible,
            enter = fadeIn(tween(220)) + slideInVertically(tween(240)) { -it / 2 },
            exit = fadeOut(tween(180)) + slideOutVertically(tween(200)) { -it / 2 },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.78f))
                    .windowInsetsPadding(
                        WindowInsets.statusBarsIgnoringVisibility
                            .union(WindowInsets.displayCutout)
                            .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                    )
                    .padding(horizontal = 8.dp, vertical = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        viewModel.saveNow()
                        onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = ErumiPrimaryText)
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = argsEncoded.title,
                            color = ErumiPrimaryText,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = argsEncoded.chapterName,
                            color = ErumiSecondaryText,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        color = if (state.autoScrollEnabled) ErumiPrimary.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .border(
                                1.dp,
                                if (state.autoScrollEnabled) ErumiPrimary else Color.White.copy(alpha = 0.2f),
                                RoundedCornerShape(50)
                            )
                            .clip(RoundedCornerShape(50))
                            .clickable { viewModel.toggleAutoScroll() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (state.autoScrollEnabled) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (state.autoScrollEnabled) "Pause auto-scroll" else "Start auto-scroll",
                                tint = if (state.autoScrollEnabled) ErumiPrimary else ErumiPrimaryText,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "${state.settings.autoScrollIntervalSec}s",
                                color = if (state.autoScrollEnabled) ErumiPrimary else ErumiPrimaryText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    IconButton(onClick = {
                        showChapterPicker = false
                        showSettings = !showSettings
                    }) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings", tint = ErumiPrimaryText)
                    }
                }
                if (state.pages.isNotEmpty()) {
                    Text(
                        text = "Page ${state.currentPage + 1} / ${state.pages.size}",
                        color = ErumiSecondaryText,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
            }
        }

        // Prev / Next bottom bar is only shown in Horizontal mode when user reaches the end of
        // the chapter. In Vertical mode the VerticalReader already renders its own inline
        // end-of-chapter navigation row, so showing this overlay too would duplicate the buttons.
        val isEndOfChapter = state.pages.isNotEmpty() &&
                state.currentPage >= state.pages.lastIndex &&
                state.settings.readingMode != MangaReadingMode.VERTICAL &&
                !state.controlsVisible
        if (isEndOfChapter) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.78f))
                    .windowInsetsPadding(
                        WindowInsets.navigationBarsIgnoringVisibility
                            .union(WindowInsets.displayCutout)
                            .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                    )
                    .padding(12.dp)
                    .align(Alignment.BottomCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val prev = viewModel.adjacentChapter(false)
                TextButton(
                    onClick = {
                        prev?.let { chapter ->
                            viewModel.saveNow()
                            onOpenChapter(
                                argsEncoded.copy(
                                    chapterUrl = chapter.url,
                                    chapterName = chapter.name,
                                    chapterId = chapter.id,
                                    chapterNumber = chapter.number
                                )
                            )
                        }
                    },
                    enabled = prev != null
                ) {
                    Icon(Icons.AutoMirrored.Filled.NavigateBefore, contentDescription = null, tint = if (prev != null) ErumiPrimaryText else ErumiSecondaryText)
                    Text(
                        text = formatChapterButtonLabel(prev, "Prev"),
                        color = if (prev != null) ErumiPrimaryText else ErumiSecondaryText,
                        maxLines = 1
                    )
                }
                val next = viewModel.adjacentChapter(true)
                if (next != null) {
                    Button(
                        onClick = {
                            viewModel.saveNow()
                            onOpenChapter(
                                argsEncoded.copy(
                                    chapterUrl = next.url,
                                    chapterName = next.name,
                                    chapterId = next.id,
                                    chapterNumber = next.number
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ErumiPrimary)
                    ) {
                        Text(formatChapterButtonLabel(next, "Next"), maxLines = 1)
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.AutoMirrored.Filled.NavigateNext, contentDescription = null)
                    }
                } else {
                    Text("No next chapter", color = ErumiSecondaryText, fontSize = 12.sp)
                }
            }
        }

        if (state.autoScrollEnabled && !state.isLoading && state.error == null && !showSettings && !showChapterPicker && !state.controlsVisible) {
            Surface(
                color = Color.Black.copy(alpha = 0.78f),
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(
                        WindowInsets.navigationBarsIgnoringVisibility
                            .union(WindowInsets.displayCutout)
                            .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                    )
                    .padding(end = 16.dp, bottom = if (isEndOfChapter) 76.dp else 18.dp)
                    .border(1.dp, ErumiPrimary.copy(alpha = 0.55f), RoundedCornerShape(50))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showSettings = true }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Timer,
                            contentDescription = "Adjust auto-scroll interval",
                            tint = ErumiPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Auto ${state.settings.autoScrollIntervalSec}s",
                            color = ErumiPrimaryText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ErumiPrimary.copy(alpha = 0.18f))
                            .clickable { viewModel.setAutoScrollEnabled(false) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Pause,
                            contentDescription = "Pause auto-scroll",
                            tint = ErumiPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }

        val showBottomHud = state.controlsVisible && state.pages.isNotEmpty() && !showSettings && !showChapterPicker
        val prevChapter = remember(state.chapters, argsEncoded.chapterUrl) { viewModel.adjacentChapter(false) }
        val nextChapter = remember(state.chapters, argsEncoded.chapterUrl) { viewModel.adjacentChapter(true) }
        val maxPageIdx = state.pages.lastIndex.coerceAtLeast(0)
        val displayPage = (sliderDragPage?.let { kotlin.math.round(it).toInt() } ?: state.currentPage).coerceIn(0, maxPageIdx)
        val currentChapterBadge = remember(argsEncoded.chapterNumber, argsEncoded.chapterName) {
            argsEncoded.chapterNumber?.let { n ->
                val formatted = if (n % 1f == 0f) n.toInt().toString() else n.toString()
                "Ch. $formatted"
            } ?: argsEncoded.chapterName.ifBlank { "Chapters" }
        }

        AnimatedVisibility(
            visible = showBottomHud,
            enter = fadeIn(tween(220)) + slideInVertically(tween(240)) { it / 2 },
            exit = fadeOut(tween(180)) + slideOutVertically(tween(200)) { it / 2 },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.86f),
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 0.5.dp,
                        color = Color.White.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(
                            WindowInsets.navigationBarsIgnoringVisibility
                                .union(WindowInsets.displayCutout)
                                .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Row 1: Clean full-width page scrubber
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "${displayPage + 1}",
                            color = ErumiPrimaryText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.width(28.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                        Slider(
                            value = displayPage.toFloat(),
                            onValueChange = { sliderDragPage = it },
                            onValueChangeFinished = {
                                val target = (sliderDragPage?.let { kotlin.math.round(it).toInt() } ?: state.currentPage)
                                    .coerceIn(0, maxPageIdx)
                                sliderDragPage = null
                                val nextSeq = (seekRequest?.second ?: 0) + 1
                                seekRequest = target to nextSeq
                                viewModel.onPageChanged(target)
                            },
                            valueRange = 0f..maxPageIdx.toFloat().coerceAtLeast(1f),
                            enabled = maxPageIdx > 0,
                            colors = SliderDefaults.colors(
                                thumbColor = ErumiPrimary,
                                activeTrackColor = ErumiPrimary,
                                inactiveTrackColor = ErumiSecondaryText.copy(alpha = 0.3f)
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${state.pages.size}",
                            color = ErumiSecondaryText,
                            fontSize = 12.sp,
                            modifier = Modifier.width(28.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }

                    // Row 2: Previous / Chapter Selector / Next
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = Color.White.copy(alpha = if (prevChapter != null) 0.08f else 0.03f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = prevChapter != null) {
                                    prevChapter?.let { ch ->
                                        viewModel.saveNow()
                                        onOpenChapter(
                                            argsEncoded.copy(
                                                chapterUrl = ch.url,
                                                chapterName = ch.name,
                                                chapterId = ch.id,
                                                chapterNumber = ch.number
                                            )
                                        )
                                    }
                                }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.NavigateBefore,
                                    contentDescription = "Previous chapter",
                                    tint = if (prevChapter != null) ErumiPrimaryText else ErumiSecondaryText.copy(alpha = 0.35f),
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Prev",
                                    color = if (prevChapter != null) ErumiPrimaryText else ErumiSecondaryText.copy(alpha = 0.35f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }

                        Surface(
                            color = ErumiPrimary.copy(alpha = if (state.chapters.isNotEmpty()) 0.18f else 0.08f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.6f)
                                .height(42.dp)
                                .border(
                                    width = 0.75.dp,
                                    color = ErumiPrimary.copy(alpha = if (state.chapters.isNotEmpty()) 0.45f else 0.2f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = state.chapters.isNotEmpty()) {
                                    showSettings = false
                                    showChapterPicker = true
                                }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 10.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.List,
                                    contentDescription = "Select chapter",
                                    tint = ErumiPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = currentChapterBadge,
                                    color = ErumiPrimaryText,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                            }
                        }

                        Surface(
                            color = Color.White.copy(alpha = if (nextChapter != null) 0.08f else 0.03f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = nextChapter != null) {
                                    nextChapter?.let { ch ->
                                        viewModel.saveNow()
                                        onOpenChapter(
                                            argsEncoded.copy(
                                                chapterUrl = ch.url,
                                                chapterName = ch.name,
                                                chapterId = ch.id,
                                                chapterNumber = ch.number
                                            )
                                        )
                                    }
                                }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            ) {
                                Text(
                                    text = "Next",
                                    color = if (nextChapter != null) ErumiPrimaryText else ErumiSecondaryText.copy(alpha = 0.35f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                                Icon(
                                    Icons.AutoMirrored.Filled.NavigateNext,
                                    contentDescription = "Next chapter",
                                    tint = if (nextChapter != null) ErumiPrimaryText else ErumiSecondaryText.copy(alpha = 0.35f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showChapterPicker) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.6f))
                    .clickable(onClick = { showChapterPicker = false })
            )
            ReaderChapterPickerPanel(
                chapters = state.chapters,
                currentChapterId = argsEncoded.chapterId,
                currentChapterUrl = argsEncoded.chapterUrl,
                onSelectChapter = { chapter ->
                    showChapterPicker = false
                    val isSame = chapter.id == argsEncoded.chapterId ||
                        chapter.url.trimEnd('/') == argsEncoded.chapterUrl.trimEnd('/')
                    if (!isSame) {
                        viewModel.saveNow()
                        onOpenChapter(
                            argsEncoded.copy(
                                chapterUrl = chapter.url,
                                chapterName = chapter.name,
                                chapterId = chapter.id,
                                chapterNumber = chapter.number
                            )
                        )
                    }
                },
                onClose = { showChapterPicker = false },
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 20.dp, vertical = 48.dp)
            )
        }

        if (showSettings) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable(onClick = { showSettings = false })
            )
            ReaderSettingsPanel(
                settings = state.settings,
                autoScrollEnabled = state.autoScrollEnabled,
                onToggleAutoScroll = viewModel::setAutoScrollEnabled,
                onIntervalChange = viewModel::updateAutoScrollInterval,
                onChange = viewModel::updateSettings,
                onClose = { showSettings = false },
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}

private fun formatChapterButtonLabel(chapter: MangaChapter?, fallback: String): String {
    if (chapter == null) return fallback
    val num = chapter.number
    return if (num != null) {
        val formatted = if (num % 1f == 0f) num.toInt().toString() else num.toString()
        "Chapter $formatted"
    } else {
        chapter.name.ifBlank { fallback }
    }
}

@Composable
private fun ReaderChapterPickerPanel(
    chapters: List<MangaChapter>,
    currentChapterId: String,
    currentChapterUrl: String,
    onSelectChapter: (MangaChapter) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var newestFirst by remember { mutableStateOf(true) }
    val normalizedCurrentUrl = remember(currentChapterUrl) { currentChapterUrl.trimEnd('/') }

    val orderedChapters = remember(chapters, searchQuery, newestFirst) {
        val query = searchQuery.trim()
        val sorted = if (newestFirst) {
            chapters.sortedWith(
                compareByDescending<MangaChapter> { it.number ?: -Float.MAX_VALUE }
                    .thenByDescending { it.name }
            )
        } else {
            chapters.sortedWith(
                compareBy<MangaChapter> { it.number ?: Float.MAX_VALUE }
                    .thenBy { it.name }
            )
        }
        if (query.isBlank()) sorted else sorted.filter { ch ->
            ch.name.contains(query, ignoreCase = true) ||
                ch.number?.let { n ->
                    val numStr = if (n % 1f == 0f) n.toInt().toString() else n.toString()
                    numStr.contains(query, ignoreCase = true)
                } == true
        }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(chapters, currentChapterId, normalizedCurrentUrl) {
        if (searchQuery.isBlank() && orderedChapters.isNotEmpty()) {
            val currentIdx = orderedChapters.indexOfFirst {
                it.id == currentChapterId || it.url.trimEnd('/') == normalizedCurrentUrl
            }
            if (currentIdx >= 0) {
                listState.scrollToItem((currentIdx - 2).coerceAtLeast(0))
            }
        }
    }

    Surface(
        color = ErumiElevatedSurface,
        shape = RoundedCornerShape(18.dp),
        tonalElevation = 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, ErumiBorder, RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Select Chapter",
                        color = ErumiPrimaryText,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = "${chapters.size} ${if (chapters.size == 1) "chapter" else "chapters"} available",
                        color = ErumiSecondaryText,
                        fontSize = 12.sp
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { newestFirst = !newestFirst }) {
                        Icon(
                            imageVector = Icons.Default.SwapVert,
                            contentDescription = "Sort order",
                            tint = ErumiPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (newestFirst) "Newest" else "Oldest",
                            color = ErumiPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = ErumiSecondaryText)
                    }
                }
            }

            if (chapters.size > 8) {
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Filter chapters...", color = ErumiSecondaryText, fontSize = 13.sp) },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = null,
                            tint = ErumiSecondaryText,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(32.dp)) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Clear filter",
                                    tint = ErumiSecondaryText,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ErumiPrimary,
                        unfocusedBorderColor = ErumiBorder,
                        focusedTextColor = ErumiPrimaryText,
                        unfocusedTextColor = ErumiPrimaryText,
                        cursorColor = ErumiPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = ErumiBorder, thickness = 1.dp)
            Spacer(Modifier.height(6.dp))

            if (orderedChapters.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No chapters match \"$searchQuery\"", color = ErumiSecondaryText, fontSize = 13.sp)
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp)
                ) {
                    itemsIndexed(
                        items = orderedChapters,
                        key = { index, ch -> "${ch.id}_$index" }
                    ) { _, chapter ->
                        val isCurrent = chapter.id == currentChapterId ||
                            chapter.url.trimEnd('/') == normalizedCurrentUrl
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isCurrent) ErumiPrimary.copy(alpha = 0.16f) else Color.Transparent
                                )
                                .clickable { onSelectChapter(chapter) }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = chapter.name,
                                color = when {
                                    isCurrent -> ErumiPrimary
                                    chapter.isRead -> ErumiSecondaryText.copy(alpha = 0.65f)
                                    else -> ErumiPrimaryText
                                },
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (chapter.isDownloaded) {
                                Icon(
                                    imageVector = Icons.Default.DownloadDone,
                                    contentDescription = "Downloaded",
                                    tint = ErumiPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            if (isCurrent) {
                                Text(
                                    text = "Current",
                                    color = ErumiPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            } else if (chapter.isRead) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Read",
                                    tint = ErumiSecondaryText.copy(alpha = 0.6f),
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VerticalReader(
    pages: List<MangaPage>,
    initialPage: Int,
    seekRequest: Pair<Int, Int>?,
    scaleMode: MangaImageScale,
    autoScrollActive: Boolean,
    autoScrollIntervalSec: Int,
    onAutoScrollFinished: () -> Unit,
    onPageVisible: (Int) -> Unit,
    onToggleControls: () -> Unit,
    adjacentChapter: (Boolean) -> MangaChapter?,
    onOpenAdjacentChapter: (MangaChapter) -> Unit
) {
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialPage.coerceAtMost(pages.lastIndex.coerceAtLeast(0)))
    LaunchedEffect(seekRequest) {
        val target = seekRequest?.first ?: return@LaunchedEffect
        if (pages.isNotEmpty()) {
            listState.scrollToItem(target.coerceIn(0, pages.lastIndex))
        }
    }
    LaunchedEffect(listState, pages.size) {
        snapshotFlow {
            listState.firstVisibleItemIndex.coerceIn(0, pages.lastIndex.coerceAtLeast(0))
        }.collect(onPageVisible)
    }
    LaunchedEffect(autoScrollActive, autoScrollIntervalSec, pages.size) {
        if (!autoScrollActive || pages.isEmpty()) return@LaunchedEffect
        val humanEase = CubicBezierEasing(0.28f, 0.0f, 0.20f, 1.0f)
        while (isActive) {
            if (listState.isScrollInProgress) {
                snapshotFlow { listState.isScrollInProgress }.first { !it }
            }
            delay(autoScrollIntervalSec * 1000L)
            if (!isActive) break
            if (listState.isScrollInProgress) continue

            if (!listState.canScrollForward) {
                onAutoScrollFinished()
                break
            }

            // Advance by ~76% of the visible screen height with a gentle easing curve
            // so tall webtoon/manhua strips are never skipped and reading feels human-paced.
            val viewportHeight = listState.layoutInfo.viewportSize.height.toFloat().coerceAtLeast(400f)
            val stepPx = viewportHeight * 0.76f
            val durationMs = (stepPx / viewportHeight * 1350f).roundToInt().coerceIn(950, 1600)
            val consumed = try {
                listState.animateScrollBy(
                    value = stepPx,
                    animationSpec = tween(durationMillis = durationMs, easing = humanEase)
                )
            } catch (e: CancellationException) {
                if (!currentCoroutineContext().isActive) throw e
                // Interrupted by manual user drag; wait for drag to finish then resume dwell timer.
                continue
            }
            if (consumed < 4f && !listState.canScrollForward) {
                onAutoScrollFinished()
                break
            }
        }
    }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize()
    ) {
        itemsIndexed(pages, key = { index, page -> "${page.index}-$index" }) { _, page ->
            ReaderPage(
                url = page.imageUrl,
                scaleMode = scaleMode,
                fillWidth = true,
                onTapCenter = onToggleControls,
                onTapLeft = {
                    scope.launch {
                        val step = (listState.layoutInfo.viewportSize.height * 0.75f).coerceAtLeast(300f)
                        listState.animateScrollBy(-step, tween(260))
                    }
                },
                onTapRight = {
                    scope.launch {
                        val step = (listState.layoutInfo.viewportSize.height * 0.75f).coerceAtLeast(300f)
                        listState.animateScrollBy(step, tween(260))
                    }
                }
            )
        }
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "End of Chapter",
                    color = ErumiSecondaryText,
                    fontSize = 14.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val prev = adjacentChapter(false)
                    if (prev != null) {
                        TextButton(
                            onClick = { onOpenAdjacentChapter(prev) }
                        ) {
                            Icon(Icons.AutoMirrored.Filled.NavigateBefore, contentDescription = null, tint = ErumiPrimaryText)
                            Text(formatChapterButtonLabel(prev, "Prev"), color = ErumiPrimaryText, maxLines = 1)
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }

                    val next = adjacentChapter(true)
                    if (next != null) {
                        Button(
                            onClick = { onOpenAdjacentChapter(next) },
                            colors = ButtonDefaults.buttonColors(containerColor = ErumiPrimary)
                        ) {
                            Text(formatChapterButtonLabel(next, "Next"), maxLines = 1)
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.AutoMirrored.Filled.NavigateNext, contentDescription = null)
                        }
                    } else {
                        Text("No Next Chapter", color = ErumiSecondaryText, fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(60.dp))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HorizontalReader(
    pages: List<MangaPage>,
    initialPage: Int,
    seekRequest: Pair<Int, Int>?,
    rtl: Boolean,
    scaleMode: MangaImageScale,
    autoScrollActive: Boolean,
    autoScrollIntervalSec: Int,
    onAutoScrollFinished: () -> Unit,
    onPageChanged: (Int) -> Unit,
    onToggleControls: () -> Unit
) {
    val pagerState = rememberPagerState(
        initialPage = initialPage.coerceAtMost(pages.lastIndex.coerceAtLeast(0)),
        pageCount = { pages.size }
    )
    LaunchedEffect(seekRequest) {
        val target = seekRequest?.first ?: return@LaunchedEffect
        if (pages.isNotEmpty()) {
            pagerState.scrollToPage(target.coerceIn(0, pages.lastIndex))
        }
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.collect(onPageChanged)
    }
    LaunchedEffect(autoScrollActive, autoScrollIntervalSec, pages.size) {
        if (!autoScrollActive || pages.isEmpty()) return@LaunchedEffect
        val humanEase = CubicBezierEasing(0.28f, 0.0f, 0.20f, 1.0f)
        while (isActive) {
            if (pagerState.isScrollInProgress) {
                snapshotFlow { pagerState.isScrollInProgress }.first { !it }
            }
            delay(autoScrollIntervalSec * 1000L)
            if (!isActive) break
            if (pagerState.isScrollInProgress) continue

            val currentPage = pagerState.currentPage
            if (currentPage < pages.lastIndex) {
                try {
                    pagerState.animateScrollToPage(
                        page = currentPage + 1,
                        animationSpec = tween(durationMillis = 750, easing = humanEase)
                    )
                } catch (e: CancellationException) {
                    if (!currentCoroutineContext().isActive) throw e
                    continue
                }
            } else {
                onAutoScrollFinished()
                break
            }
        }
    }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    HorizontalPager(
        state = pagerState,
        reverseLayout = rtl,
        modifier = Modifier.fillMaxSize()
    ) { page ->
        val stepPrev: () -> Unit = {
            scope.launch {
                val target = (pagerState.currentPage - 1).coerceAtLeast(0)
                if (target != pagerState.currentPage) pagerState.animateScrollToPage(target)
            }
        }
        val stepNext: () -> Unit = {
            scope.launch {
                val target = (pagerState.currentPage + 1).coerceAtMost(pages.lastIndex.coerceAtLeast(0))
                if (target != pagerState.currentPage) pagerState.animateScrollToPage(target)
            }
        }
        ReaderPage(
            url = pages[page].imageUrl,
            scaleMode = scaleMode,
            fillWidth = false,
            onTapCenter = onToggleControls,
            onTapLeft = if (rtl) stepNext else stepPrev,
            onTapRight = if (rtl) stepPrev else stepNext
        )
    }
}

@Composable
private fun ReaderPage(
    url: String,
    scaleMode: MangaImageScale,
    fillWidth: Boolean,
    onTapCenter: () -> Unit = {},
    onTapLeft: () -> Unit = {},
    onTapRight: () -> Unit = {}
) {
    val contentScale = when (scaleMode) {
        MangaImageScale.FIT_WIDTH -> ContentScale.FillWidth
        MangaImageScale.FIT_HEIGHT -> ContentScale.Fit
        MangaImageScale.ORIGINAL -> ContentScale.None
    }

    var scale by remember(url) { androidx.compose.runtime.mutableFloatStateOf(1f) }
    var offsetX by remember(url) { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var offsetY by remember(url) { androidx.compose.runtime.mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (fillWidth) Modifier else Modifier.fillMaxSize())
            .pointerInput(url) {
                detectTapGestures(
                    onTap = { offset ->
                        if (scale > 1.05f) {
                            onTapCenter()
                        } else {
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            when {
                                offset.x < w * 0.25f -> onTapLeft()
                                offset.x > w * 0.75f -> onTapRight()
                                else -> onTapCenter()
                            }
                        }
                    }
                )
            }
            .pointerInput(url) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.size >= 2 || scale > 1.05f) {
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            if (zoomChange != 1f || (scale > 1.05f && (panChange.x != 0f || panChange.y != 0f))) {
                                val nextScale = (scale * zoomChange).coerceIn(1f, 3.5f)
                                if (nextScale <= 1.02f) {
                                    scale = 1f
                                    offsetX = 0f
                                    offsetY = 0f
                                } else {
                                    val maxX = (size.width * (nextScale - 1f)) / 2f
                                    val maxY = (size.height * (nextScale - 1f)) / 2f
                                    scale = nextScale
                                    offsetX = (offsetX + panChange.x).coerceIn(-maxX, maxX)
                                    offsetY = (offsetY + panChange.y).coerceIn(-maxY, maxY)
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        }
                    }
                }
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offsetX
                translationY = offsetY
                clip = true
            },
        contentAlignment = Alignment.Center
    ) {
        val context = LocalContext.current
        var retryKey by remember(url) { androidx.compose.runtime.mutableIntStateOf(0) }
        val imageRequest = remember(url, retryKey) {
            val referer = MangaHttpClient.refererForImageUrl(url)
            ImageRequest.Builder(context)
                .data(url)
                .crossfade(true)
                .setParameter("retryKey", retryKey)
                .setHeader("User-Agent", MangaHttpClient.userAgentForImageUrl(url))
                .setHeader("Accept", "image/avif,image/webp,image/apng,image/svg+xml,image/*,*/*;q=0.8")
                .apply {
                    if (referer != null) {
                        setHeader("Referer", referer)
                    }
                }
                .build()
        }

        val imageModifier = when {
            fillWidth && scaleMode == MangaImageScale.ORIGINAL -> Modifier
            fillWidth -> Modifier.fillMaxWidth()
            scaleMode == MangaImageScale.FIT_HEIGHT -> Modifier.fillMaxSize()
            else -> Modifier.fillMaxWidth()
        }

        SubcomposeAsyncImage(
            model = imageRequest,
            contentDescription = null,
            contentScale = contentScale,
            modifier = imageModifier,
            loading = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                        .background(rememberShimmerBrush())
                )
            },
            error = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .background(Color.Black),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.BrokenImage,
                        contentDescription = null,
                        tint = ErumiSecondaryText,
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("Image failed to load", color = ErumiSecondaryText, fontSize = 13.sp)
                    Spacer(Modifier.height(10.dp))
                    TextButton(onClick = { retryKey++ }) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            tint = ErumiPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Retry", color = ErumiPrimary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        )
    }
}

@Composable
private fun ReaderSettingsPanel(
    settings: MangaReaderSettings,
    autoScrollEnabled: Boolean,
    onToggleAutoScroll: (Boolean) -> Unit,
    onIntervalChange: (Int) -> Unit,
    onChange: (MangaReaderSettings) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ErumiElevatedSurface.copy(alpha = 0.97f),
        modifier = modifier
            .padding(24.dp)
            .width(300.dp)
            .border(1.dp, ErumiBorder, RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = "Reader Settings",
                color = ErumiPrimaryText,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Auto-Scroll Pages", color = ErumiPrimaryText, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text("Scroll page by page automatically", color = ErumiSecondaryText, fontSize = 11.sp)
                }
                Switch(
                    checked = autoScrollEnabled,
                    onCheckedChange = onToggleAutoScroll,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = com.erumi.nativeapp.ui.theme.ErumiOnPrimary,
                        checkedTrackColor = ErumiPrimary,
                        uncheckedTrackColor = ErumiBackground
                    )
                )
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Stop Delay: ${settings.autoScrollIntervalSec}s / page",
                    color = ErumiPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = { onIntervalChange(settings.autoScrollIntervalSec - 1) },
                        enabled = settings.autoScrollIntervalSec > MIN_AUTO_SCROLL_SECONDS,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "Decrease delay", tint = ErumiPrimaryText, modifier = Modifier.size(16.dp))
                    }
                    IconButton(
                        onClick = { onIntervalChange(settings.autoScrollIntervalSec + 1) },
                        enabled = settings.autoScrollIntervalSec < MAX_AUTO_SCROLL_SECONDS,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Increase delay", tint = ErumiPrimaryText, modifier = Modifier.size(16.dp))
                    }
                }
            }
            Slider(
                value = settings.autoScrollIntervalSec.toFloat(),
                onValueChange = { onIntervalChange(it.roundToInt()) },
                valueRange = MIN_AUTO_SCROLL_SECONDS.toFloat()..MAX_AUTO_SCROLL_SECONDS.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = ErumiPrimary,
                    activeTrackColor = ErumiPrimary
                )
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf(5, 10, 15, 30).forEach { preset ->
                    val selected = settings.autoScrollIntervalSec == preset
                    Surface(
                        color = if (selected) ErumiPrimary.copy(alpha = 0.2f) else ErumiBackground.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .border(
                                1.dp,
                                if (selected) ErumiPrimary else ErumiBorder,
                                RoundedCornerShape(8.dp)
                            )
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onIntervalChange(preset) }
                    ) {
                        Text(
                            text = "${preset}s",
                            color = if (selected) ErumiPrimary else ErumiSecondaryText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 12.dp),
                color = ErumiBorder
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Keep Screen On", color = ErumiPrimaryText, fontSize = 14.sp)
                Switch(
                    checked = settings.keepScreenOn,
                    onCheckedChange = { onChange(settings.copy(keepScreenOn = it)) },
                    colors = SwitchDefaults.colors(checkedTrackColor = ErumiPrimary)
                )
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Dimmer", color = ErumiPrimaryText, fontSize = 14.sp)
                Text("${(settings.dimmerAlpha * 100).roundToInt()}%", color = ErumiSecondaryText, fontSize = 12.sp)
            }
            Slider(
                value = settings.dimmerAlpha.coerceIn(0f, 0.6f),
                onValueChange = { onChange(settings.copy(dimmerAlpha = it.coerceIn(0f, 0.6f))) },
                valueRange = 0f..0.6f,
                colors = SliderDefaults.colors(
                    thumbColor = ErumiPrimary,
                    activeTrackColor = ErumiPrimary
                )
            )

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 12.dp),
                color = ErumiBorder
            )

            TextButton(onClick = {
                onChange(
                    settings.copy(
                        readingMode = if (settings.readingMode == MangaReadingMode.VERTICAL)
                            MangaReadingMode.HORIZONTAL else MangaReadingMode.VERTICAL
                    )
                )
            }) { Text("Mode: ${settings.readingMode.name}", color = ErumiPrimaryText) }
            TextButton(onClick = {
                onChange(
                    settings.copy(
                        readingDirection = if (settings.readingDirection == MangaReadingDirection.LTR)
                            MangaReadingDirection.RTL else MangaReadingDirection.LTR
                    )
                )
            }) { Text("Direction: ${settings.readingDirection.name}", color = ErumiPrimaryText) }
            TextButton(onClick = {
                val next = when (settings.imageScale) {
                    MangaImageScale.FIT_WIDTH -> MangaImageScale.FIT_HEIGHT
                    MangaImageScale.FIT_HEIGHT -> MangaImageScale.ORIGINAL
                    MangaImageScale.ORIGINAL -> MangaImageScale.FIT_WIDTH
                }
                onChange(settings.copy(imageScale = next))
            }) { Text("Scale: ${settings.imageScale.name}", color = ErumiPrimaryText) }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onClose) { Text("Close", color = ErumiPrimary, fontWeight = FontWeight.Bold) }
            }
        }
    }
}
