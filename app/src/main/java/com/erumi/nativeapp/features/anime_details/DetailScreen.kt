package com.erumi.nativeapp.features.anime_details

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.core.text.HtmlCompat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.erumi.nativeapp.core.image.ImageResolver
import com.erumi.nativeapp.domain.model.DownloadStatus
import com.erumi.nativeapp.shared.ui.components.DownloadStatusBadge
import com.erumi.nativeapp.shared.ui.components.ErumiPullToRefreshBox
import com.erumi.nativeapp.shared.ui.components.ShimmerLoader
import com.erumi.nativeapp.shared.ui.components.ShimmerType
import com.erumi.nativeapp.ui.components.ErrorView
import com.erumi.nativeapp.ui.components.ErumiImagePlaceholder
import com.erumi.nativeapp.ui.theme.ErumiBackground
import com.erumi.nativeapp.ui.theme.ErumiBorder
import com.erumi.nativeapp.ui.theme.ErumiElevatedSurface
import com.erumi.nativeapp.ui.theme.ErumiError
import com.erumi.nativeapp.ui.theme.ErumiGold
import com.erumi.nativeapp.ui.theme.ErumiHairline
import com.erumi.nativeapp.ui.theme.ErumiMuted
import com.erumi.nativeapp.ui.theme.ErumiPrimary
import com.erumi.nativeapp.ui.theme.ErumiPrimaryText
import com.erumi.nativeapp.ui.theme.ErumiSecondary
import com.erumi.nativeapp.ui.theme.ErumiSecondaryText
import com.erumi.nativeapp.ui.theme.ErumiSurface

private const val EPISODE_CHUNK_SIZE = 50

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DetailScreen(
    animeTitle: String,
    onBackClick: () -> Unit,
    onPlayEpisode: (String, Int, Long, String?, String?) -> Unit,
    onRelationClick: (String) -> Unit,
    viewModel: DetailViewModel
) {
    val context = LocalContext.current
    val imageResolver = remember { ImageResolver.getInstance(context) }

    val state by viewModel.uiState.collectAsState()
    var isExpandedSynopsis by remember { mutableStateOf(false) }
    var isGridMode by remember { mutableStateOf(false) }
    var pendingDeleteEpisode by remember { mutableStateOf<Int?>(null) }
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedEpisodes by remember { mutableStateOf<Set<Int>>(emptySet()) }

    val listState = rememberLazyListState()
    val showStickyTopBar by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 280
        }
    }
    val topBarContainerColor by animateColorAsState(
        targetValue = if (showStickyTopBar) ErumiBackground.copy(alpha = 0.95f) else Color.Transparent,
        label = "detailTopBarBg"
    )

    BackHandler(enabled = isSelectionMode) {
        isSelectionMode = false
        selectedEpisodes = emptySet()
    }

    // Chunk episodes for sticky headers
    val episodeChunks = remember(state.episodes) {
        if (state.episodes.isEmpty()) emptyList()
        else state.episodes.chunked(EPISODE_CHUNK_SIZE)
    }
    val visibleEpisodes = remember(episodeChunks, state.selectedChunk) {
        episodeChunks.getOrNull(state.selectedChunk).orEmpty().distinctBy { it.episodeNumber }
    }
    val gridChunked = remember(visibleEpisodes) { visibleEpisodes.chunked(5) }

    // Resolve images for the anime without flashing placeholders if poster/banner already exist
    var resolvedBanner by remember(state.anime?.id) { mutableStateOf<String?>(null) }
    var resolvedPoster by remember(state.anime?.id) { mutableStateOf<String?>(null) }
    var isLoadingImages by remember(state.anime?.id) { mutableStateOf(false) }

    LaunchedEffect(state.anime?.id) {
        state.anime?.let { anime ->
            resolvedBanner = anime.banner?.takeIf { it.isNotBlank() }
            resolvedPoster = anime.poster?.takeIf { it.isNotBlank() }
            val needsResolution = resolvedBanner == null || resolvedPoster == null
            if (needsResolution) {
                isLoadingImages = resolvedPoster == null && resolvedBanner == null
                resolvedBanner = imageResolver.resolveBannerUrl(anime) ?: resolvedBanner
                resolvedPoster = imageResolver.resolvePosterUrl(anime) ?: resolvedPoster
                isLoadingImages = false
            }
        }
    }

    Scaffold(
        containerColor = ErumiBackground,
        topBar = {
            TopAppBar(
                title = {
                    AnimatedVisibility(
                        visible = state.anime == null || showStickyTopBar,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        Text(
                            text = state.anime?.title ?: animeTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = ErumiPrimaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBackClick,
                        modifier = Modifier
                            .padding(8.dp)
                            .clip(CircleShape)
                            .background(if (showStickyTopBar) ErumiElevatedSurface else Color.Black.copy(alpha = 0.6f))
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = if (showStickyTopBar) ErumiPrimaryText else Color.White
                        )
                    }
                },
                actions = {
                    if (showStickyTopBar && state.episodes.isNotEmpty() && state.anime != null) {
                        val quickEp = state.lastWatchedEpisode ?: state.episodes.first().episodeNumber
                        val quickResume = if (state.lastWatchedEpisode != null) state.lastWatchedPositionMs else 0L
                        IconButton(
                            onClick = {
                                onPlayEpisode(animeTitle, quickEp, quickResume, state.anime?.id, resolvedPoster)
                            },
                            modifier = Modifier
                                .padding(vertical = 8.dp)
                                .clip(CircleShape)
                                .background(ErumiPrimary)
                        ) {
                            Icon(imageVector = Icons.Default.PlayArrow, contentDescription = "Quick Play", tint = com.erumi.nativeapp.ui.theme.ErumiOnPrimary)
                        }
                    }
                    IconButton(
                        onClick = { viewModel.toggleWatchlist() },
                        modifier = Modifier
                            .padding(8.dp)
                            .clip(CircleShape)
                            .background(if (showStickyTopBar) ErumiElevatedSurface else Color.Black.copy(alpha = 0.6f))
                    ) {
                        Icon(
                            imageVector = if (state.isInWatchlist) Icons.Default.BookmarkAdded else Icons.Default.BookmarkBorder,
                            contentDescription = "Watchlist",
                            tint = if (state.isInWatchlist) ErumiPrimary else if (showStickyTopBar) ErumiPrimaryText else Color.White
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = topBarContainerColor)
            )
        }
    ) { innerPadding ->
        val anime = state.anime

        if (anime == null && state.isLoading) {
            ShimmerLoader(type = ShimmerType.DETAILS, modifier = Modifier.fillMaxSize())
        } else if (anime == null && state.error != null) {
            ErrorView(message = state.error ?: "Failed to load anime details", onRetry = { viewModel.loadDetails() })
        } else if (anime != null) {
            Box(modifier = Modifier.fillMaxSize()) {
                ErumiPullToRefreshBox(
                    isRefreshing = state.isRefreshing,
                    onRefresh = { viewModel.refresh() },
                    modifier = Modifier.fillMaxSize()
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding(),
                        contentPadding = PaddingValues(
                            bottom = maxOf(
                                if (isSelectionMode) 96.dp else 24.dp,
                                innerPadding.calculateBottomPadding()
                            )
                        )
                    ) {
                // 1. Header Banner + Overlapping Poster & Title
                item {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(248.dp)
                        ) {
                            if (isLoadingImages && resolvedBanner == null && resolvedPoster == null) {
                                ErumiImagePlaceholder(
                                    modifier = Modifier.fillMaxSize(),
                                    title = anime.title
                                )
                            } else {
                                SubcomposeAsyncImage(
                                    model = ImageRequest.Builder(LocalContext.current)
                                        .data(resolvedBanner ?: resolvedPoster)
                                        .crossfade(true)
                                        .memoryCachePolicy(CachePolicy.ENABLED)
                                        .diskCachePolicy(CachePolicy.ENABLED)
                                        .build(),
                                    contentDescription = anime.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                    loading = {
                                        ErumiImagePlaceholder(
                                            modifier = Modifier.fillMaxSize(),
                                            title = anime.title
                                        )
                                    },
                                    error = {
                                        ErumiImagePlaceholder(
                                            modifier = Modifier.fillMaxSize(),
                                            title = anime.title
                                        )
                                    }
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                Color.Black.copy(alpha = 0.45f),
                                                Color.Transparent,
                                                ErumiBackground
                                            )
                                        )
                                    )
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 176.dp, start = 16.dp, end = 16.dp)
                        ) {
                            // Poster
                            Box(
                                modifier = Modifier
                                    .width(115.dp)
                                    .height(165.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(ErumiElevatedSurface)
                                    .border(1.5.dp, ErumiBorder, RoundedCornerShape(12.dp))
                            ) {
                                if (isLoadingImages && resolvedPoster == null) {
                                    ErumiImagePlaceholder(
                                        modifier = Modifier.fillMaxSize(),
                                        title = anime.title
                                    )
                                } else {
                                    SubcomposeAsyncImage(
                                        model = ImageRequest.Builder(LocalContext.current)
                                            .data(resolvedPoster)
                                            .crossfade(true)
                                            .memoryCachePolicy(CachePolicy.ENABLED)
                                            .diskCachePolicy(CachePolicy.ENABLED)
                                            .build(),
                                        contentDescription = anime.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                        loading = {
                                            ErumiImagePlaceholder(
                                                modifier = Modifier.fillMaxSize(),
                                                title = anime.title
                                            )
                                        },
                                        error = {
                                            ErumiImagePlaceholder(
                                                modifier = Modifier.fillMaxSize(),
                                                title = anime.title
                                            )
                                        }
                                    )
                                }
                            }

                            // Details Text
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(top = 56.dp)
                            ) {
                                Text(
                                    text = anime.englishName ?: anime.title,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 19.sp
                                    ),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                anime.romajiName?.let {
                                    Text(
                                        text = it,
                                        style = MaterialTheme.typography.bodySmall.copy(color = ErumiSecondaryText),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (anime.score != null) {
                                        Surface(color = ErumiGold.copy(alpha = 0.2f), shape = RoundedCornerShape(4.dp)) {
                                            Text(
                                                text = "\u2605 ${String.format(java.util.Locale.US, "%.1f", anime.score)}",
                                                style = MaterialTheme.typography.labelSmall.copy(color = ErumiGold, fontWeight = FontWeight.Bold),
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    anime.releaseYear?.let {
                                        Surface(color = ErumiElevatedSurface, shape = RoundedCornerShape(4.dp)) {
                                            Text(
                                                text = it.toString(),
                                                style = MaterialTheme.typography.labelSmall.copy(color = ErumiSecondaryText),
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Surface(color = ErumiElevatedSurface, shape = RoundedCornerShape(4.dp)) {
                                        val friendlyStatus = when ((anime.status ?: "RELEASING").uppercase()) {
                                            "RELEASING" -> "Airing"
                                            "FINISHED" -> "Completed"
                                            "NOT_YET_RELEASED", "UPCOMING" -> "Upcoming"
                                            "CANCELLED" -> "Cancelled"
                                            "HIATUS" -> "On Hiatus"
                                            else -> (anime.status ?: "Airing")
                                                .replace('_', ' ')
                                                .lowercase()
                                                .replaceFirstChar { it.titlecase() }
                                        }
                                        Text(
                                            text = friendlyStatus,
                                            style = MaterialTheme.typography.labelSmall.copy(color = ErumiSecondary),
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }

                // 2. Main Info & Actions
                item {
                    Column(modifier = Modifier.padding(horizontal = 16.dp)) {

                        // Play Action Button
                        val firstAvailableEp = state.episodes.minOfOrNull { it.episodeNumber } ?: 1
                        val targetEp = state.lastWatchedEpisode ?: firstAvailableEp
                        val resumeMs = state.lastWatchedPositionMs
                        val buttonText = if (state.lastWatchedEpisode != null) "Resume Ep $targetEp" else "Play Episode $firstAvailableEp"

                        Button(
                            // Always play with the user-selected title (nav param), never a
                            // swapped AniList hit — mirrors Erumi streaming android.
                            onClick = { onPlayEpisode(animeTitle, targetEp, resumeMs, anime.id, resolvedPoster) },
                            colors = ButtonDefaults.buttonColors(containerColor = ErumiPrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null, tint = com.erumi.nativeapp.ui.theme.ErumiOnPrimary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = buttonText,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = com.erumi.nativeapp.ui.theme.ErumiOnPrimary
                                )
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Genres
                        if (anime.genres.isNotEmpty()) {
                            val uniqueGenres = remember(anime.genres) { anime.genres.distinct() }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(uniqueGenres, key = { it }) { g ->
                                    Surface(
                                        color = ErumiElevatedSurface,
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text(
                                            text = g,
                                            style = MaterialTheme.typography.labelSmall.copy(color = ErumiSecondaryText),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                        }

                        // Synopsis
                        anime.description?.takeIf { it.isNotBlank() }?.let { desc ->
                            val cleanDesc = remember(desc) {
                                HtmlCompat.fromHtml(desc, HtmlCompat.FROM_HTML_MODE_LEGACY)
                                    .toString()
                                    .trim()
                            }
                            Text(
                                text = "Synopsis",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = cleanDesc,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = ErumiSecondaryText,
                                    lineHeight = 20.sp
                                ),
                                maxLines = if (isExpandedSynopsis) Int.MAX_VALUE else 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (cleanDesc.length > 150) {
                                Text(
                                    text = if (isExpandedSynopsis) "Show Less" else "Read More",
                                    color = ErumiPrimary,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    modifier = Modifier
                                        .clickable { isExpandedSynopsis = !isExpandedSynopsis }
                                        .padding(vertical = 4.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                        }

                        // Franchise Relations (Sequels / Prequels)
                        if (anime.relations.isNotEmpty()) {
                            Text(
                                text = "Franchise & Seasons",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            val uniqueRelations = remember(anime.relations) {
                                anime.relations.distinctBy { "${it.id}_${it.relationType}_${it.title}" }
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(
                                    items = uniqueRelations,
                                    key = { "${it.id}_${it.relationType}_${it.title}" }
                                ) { rel ->
                                    Surface(
                                        color = ErumiElevatedSurface,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.clickable { onRelationClick(rel.title) }
                                    ) {
                                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                            Text(
                                                text = rel.relationType.replace("_", " "),
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    color = ErumiSecondary,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            )
                                            Text(
                                                text = rel.title,
                                                style = MaterialTheme.typography.bodySmall.copy(color = ErumiPrimaryText),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                        }

                        // Episode List Header with Batch Actions + Toggle
                        val next5Episodes = remember(state.episodes, state.lastWatchedEpisode, state.downloadsMap) {
                            val startAfter = state.lastWatchedEpisode ?: 0
                            state.episodes
                                .asSequence()
                                .filter { it.episodeNumber > startAfter }
                                .filter {
                                    val st = state.downloadsMap[it.episodeNumber]?.status
                                    st != DownloadStatus.COMPLETED &&
                                        st != DownloadStatus.DOWNLOADING &&
                                        st != DownloadStatus.QUEUED &&
                                        st != DownloadStatus.PENDING
                                }
                                .take(5)
                                .map { it.episodeNumber }
                                .toList()
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Episodes",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = "${state.episodes.size} Episodes",
                                    style = MaterialTheme.typography.labelSmall.copy(color = ErumiMuted)
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (next5Episodes.isNotEmpty() && !isSelectionMode) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = ErumiPrimary.copy(alpha = 0.14f),
                                        modifier = Modifier
                                            .border(0.5.dp, ErumiPrimary.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { viewModel.downloadEpisodes(next5Episodes) }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Download,
                                                contentDescription = null,
                                                tint = ErumiPrimary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = "Next ${next5Episodes.size}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = ErumiPrimary
                                            )
                                        }
                                    }
                                }
                                if (state.episodes.isNotEmpty()) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (isSelectionMode) ErumiPrimary else ErumiElevatedSurface,
                                        modifier = Modifier
                                            .border(0.5.dp, if (isSelectionMode) ErumiPrimary else ErumiHairline, RoundedCornerShape(8.dp))
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                isSelectionMode = !isSelectionMode
                                                if (!isSelectionMode) selectedEpisodes = emptySet()
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Checklist,
                                                contentDescription = "Batch select",
                                                tint = if (isSelectionMode) com.erumi.nativeapp.ui.theme.ErumiOnPrimary else ErumiSecondaryText,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = if (isSelectionMode) "Done" else "Select",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = if (isSelectionMode) com.erumi.nativeapp.ui.theme.ErumiOnPrimary else ErumiSecondaryText
                                            )
                                        }
                                    }
                                }
                                IconButton(
                                    onClick = { isGridMode = !isGridMode },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isGridMode) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
                                        contentDescription = if (isGridMode) "List View" else "Grid View",
                                        tint = ErumiPrimary
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }

                // Sticky Episode Chunk Headers
                if (episodeChunks.size > 1) {
                    stickyHeader {
                        Surface(
                            color = ErumiBackground.copy(alpha = 0.96f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                episodeChunks.forEachIndexed { index, chunk ->
                                    val start = chunk.first().episodeNumber
                                    val end = chunk.last().episodeNumber
                                    FilterChip(
                                        selected = state.selectedChunk == index,
                                        onClick = { viewModel.selectChunk(index) },
                                        label = { Text("$start–$end") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ErumiPrimary,
                                            selectedLabelColor = com.erumi.nativeapp.ui.theme.ErumiOnPrimary
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Episodes Grid / List
                if (state.episodes.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (state.isLoading) {
                                CircularProgressIndicator(color = ErumiPrimary)
                            } else {
                                Text(
                                    text = "No episodes available yet.",
                                    color = ErumiSecondaryText,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                } else if (isGridMode) {
                    // Grid Mode: 5 episodes per row
                    items(
                        count = gridChunked.size,
                        key = { rowIndex -> "grid_${gridChunked[rowIndex].first().episodeNumber}" }
                    ) { rowIndex ->
                        val rowEps = gridChunked[rowIndex]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowEps.forEach { ep ->
                                val isCurrent = state.lastWatchedEpisode == ep.episodeNumber
                                val isSelected = ep.episodeNumber in selectedEpisodes
                                val isWatched = ep.episodeNumber in state.watchedEpisodes
                                val downloadItem = state.downloadsMap[ep.episodeNumber]
                                EpisodeGridItem(
                                    ep = ep,
                                    isCurrent = isCurrent,
                                    isSelected = isSelected,
                                    isWatched = isWatched,
                                    download = downloadItem,
                                    onClick = {
                                        if (isSelectionMode) {
                                            selectedEpisodes = if (isSelected) selectedEpisodes - ep.episodeNumber else selectedEpisodes + ep.episodeNumber
                                        } else {
                                            val resume = if (isCurrent) state.lastWatchedPositionMs else 0L
                                            onPlayEpisode(animeTitle, ep.episodeNumber, resume, anime.id, resolvedPoster)
                                        }
                                    },
                                    onLongClick = {
                                        isSelectionMode = true
                                        selectedEpisodes = selectedEpisodes + ep.episodeNumber
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            repeat(5 - rowEps.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                } else {
                    // List Mode
                    items(visibleEpisodes, key = { it.episodeNumber }) { ep ->
                        val isCurrent = state.lastWatchedEpisode == ep.episodeNumber
                        val isSelected = ep.episodeNumber in selectedEpisodes
                        val isWatched = ep.episodeNumber in state.watchedEpisodes
                        val downloadItem = state.downloadsMap[ep.episodeNumber]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 5.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    when {
                                        isSelected -> ErumiPrimary.copy(alpha = 0.14f)
                                        isCurrent -> ErumiElevatedSurface
                                        else -> ErumiSurface
                                    }
                                )
                                .border(
                                    0.75.dp,
                                    when {
                                        isSelected || isCurrent -> ErumiPrimary
                                        else -> ErumiHairline
                                    },
                                    RoundedCornerShape(10.dp)
                                )
                                .combinedClickable(
                                    onClick = {
                                        if (isSelectionMode) {
                                            selectedEpisodes = if (isSelected) selectedEpisodes - ep.episodeNumber else selectedEpisodes + ep.episodeNumber
                                        } else {
                                            val resume = if (isCurrent) state.lastWatchedPositionMs else 0L
                                            onPlayEpisode(animeTitle, ep.episodeNumber, resume, anime.id, resolvedPoster)
                                        }
                                    },
                                    onLongClick = {
                                        isSelectionMode = true
                                        selectedEpisodes = selectedEpisodes + ep.episodeNumber
                                    }
                                )
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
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
                                    Spacer(modifier = Modifier.width(10.dp))
                                }
                                Surface(
                                    color = if (isCurrent) ErumiPrimary else ErumiElevatedSurface,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = ep.episodeNumber.toString(),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = if (isCurrent) com.erumi.nativeapp.ui.theme.ErumiOnPrimary else ErumiPrimaryText
                                        ),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ep.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                            color = when {
                                                isCurrent -> ErumiPrimary
                                                isWatched -> ErumiMuted
                                                else -> ErumiPrimaryText
                                            }
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    DownloadStatusBadge(
                                        status = downloadItem?.status,
                                        progress = downloadItem?.progress ?: 0,
                                        downloadedBytes = downloadItem?.downloadedBytes ?: 0L,
                                        fallbackText = if (isWatched) "Watched" else "Sub / Dub Available"
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                // Download Action Button
                                when (downloadItem?.status) {
                                    DownloadStatus.COMPLETED -> {
                                        IconButton(
                                            onClick = { pendingDeleteEpisode = ep.episodeNumber },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = "Downloaded (tap to remove)",
                                                tint = ErumiPrimary,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                    DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED, DownloadStatus.PENDING -> {
                                        Box(
                                            modifier = Modifier.size(36.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (downloadItem.progress > 0) {
                                                CircularProgressIndicator(
                                                    progress = { (downloadItem.progress.toFloat() / 100f).coerceIn(0f, 1f) },
                                                    color = ErumiPrimary,
                                                    strokeWidth = 2.5.dp,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            } else {
                                                CircularProgressIndicator(
                                                    color = ErumiPrimary,
                                                    strokeWidth = 2.5.dp,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                    DownloadStatus.FAILED -> {
                                        IconButton(
                                            onClick = { viewModel.downloadEpisode(ep.episodeNumber) },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Refresh,
                                                contentDescription = "Retry Download",
                                                tint = ErumiError,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                    else -> {
                                        IconButton(
                                            onClick = { viewModel.downloadEpisode(ep.episodeNumber) },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Download,
                                                contentDescription = "Download Episode",
                                                tint = ErumiSecondaryText,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.width(4.dp))

                                // Play Button
                                IconButton(
                                    onClick = {
                                        val resume = if (isCurrent) state.lastWatchedPositionMs else 0L
                                        onPlayEpisode(animeTitle, ep.episodeNumber, resume, anime.id, resolvedPoster)
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayCircle,
                                        contentDescription = "Play",
                                        tint = if (isCurrent) ErumiPrimary else ErumiSecondaryText,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
                }

                // Multi-Select Batch Action Bar
                AnimatedVisibility(
                    visible = isSelectionMode,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    val allChunkNumbers = remember(visibleEpisodes) { visibleEpisodes.map { it.episodeNumber }.toSet() }
                    val allSelected = allChunkNumbers.isNotEmpty() && allChunkNumbers.all { it in selectedEpisodes }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ErumiElevatedSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(0.75.dp, ErumiPrimary.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${selectedEpisodes.size} selected",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = ErumiPrimaryText
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(onClick = {
                                    selectedEpisodes = if (allSelected) emptySet() else allChunkNumbers
                                }) {
                                    Text(if (allSelected) "None" else "All", color = ErumiSecondaryText)
                                }
                                TextButton(
                                    enabled = selectedEpisodes.isNotEmpty(),
                                    onClick = {
                                        viewModel.downloadEpisodes(selectedEpisodes.sorted())
                                        isSelectionMode = false
                                        selectedEpisodes = emptySet()
                                    }
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp), tint = ErumiPrimary)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Download", color = ErumiPrimary, fontWeight = FontWeight.SemiBold)
                                }
                                TextButton(
                                    enabled = selectedEpisodes.isNotEmpty(),
                                    onClick = {
                                        viewModel.markEpisodesWatched(selectedEpisodes.sorted())
                                        isSelectionMode = false
                                        selectedEpisodes = emptySet()
                                    }
                                ) {
                                    Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp), tint = ErumiPrimaryText)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Watched", color = ErumiPrimaryText)
                                }
                            }
                        }
                    }
                }
            }
        }

        pendingDeleteEpisode?.let { epNum ->
            AlertDialog(
                onDismissRequest = { pendingDeleteEpisode = null },
                containerColor = ErumiElevatedSurface,
                title = { Text("Remove Download?", color = ErumiPrimaryText) },
                text = { Text("Delete downloaded Episode $epNum from offline storage?", color = ErumiSecondaryText) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            viewModel.deleteDownload(epNum)
                            pendingDeleteEpisode = null
                        }
                    ) {
                        Text("Delete", color = ErumiError)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingDeleteEpisode = null }) {
                        Text("Cancel", color = ErumiSecondaryText)
                    }
                }
            )
        }
    }
}

// Grid episode item component
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EpisodeGridItem(
    ep: com.erumi.nativeapp.domain.model.Episode,
    isCurrent: Boolean,
    isSelected: Boolean = false,
    isWatched: Boolean = false,
    download: com.erumi.nativeapp.domain.model.DownloadItem?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(8.dp))
            .background(
                when {
                    isSelected -> ErumiPrimary.copy(alpha = 0.18f)
                    isCurrent -> ErumiElevatedSurface
                    else -> ErumiSurface
                }
            )
            .border(
                1.dp,
                when {
                    isSelected || isCurrent -> ErumiPrimary
                    else -> ErumiBorder
                },
                RoundedCornerShape(8.dp)
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                color = if (isCurrent) ErumiPrimary else ErumiElevatedSurface,
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = ep.episodeNumber.toString(),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = when {
                            isCurrent -> com.erumi.nativeapp.ui.theme.ErumiOnPrimary
                            isWatched -> ErumiMuted
                            else -> ErumiPrimaryText
                        }
                    ),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }
            
            // Download indicator
            when (download?.status) {
                com.erumi.nativeapp.domain.model.DownloadStatus.COMPLETED -> {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = ErumiPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
                com.erumi.nativeapp.domain.model.DownloadStatus.DOWNLOADING,
                com.erumi.nativeapp.domain.model.DownloadStatus.QUEUED,
                com.erumi.nativeapp.domain.model.DownloadStatus.PENDING -> {
                    CircularProgressIndicator(
                        progress = { (download.progress.toFloat() / 100f).coerceIn(0f, 1f) },
                        color = ErumiPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(14.dp)
                    )
                }
                else -> {}
            }
        }
    }
}
