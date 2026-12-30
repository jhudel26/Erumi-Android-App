package com.erumi.nativeapp.features.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.erumi.nativeapp.R
import com.erumi.nativeapp.domain.model.Anime
import com.erumi.nativeapp.domain.model.WatchProgress
import com.erumi.nativeapp.manga.domain.models.Manga
import com.erumi.nativeapp.manga.domain.models.MangaLibraryItem
import com.erumi.nativeapp.manga.domain.models.MangaReadingProgress
import com.erumi.nativeapp.manga.presentation.components.MangaCoverImage
import com.erumi.nativeapp.manga.presentation.home.MangaHomeViewModel
import com.erumi.nativeapp.shared.ui.components.ContinueMediaCard
import com.erumi.nativeapp.shared.ui.components.ErumiPullToRefreshBox
import com.erumi.nativeapp.shared.ui.components.HeroMediaItem
import com.erumi.nativeapp.shared.ui.components.MediaPosterCard
import com.erumi.nativeapp.shared.ui.components.OfflineHomeView
import com.erumi.nativeapp.shared.ui.components.SectionHeader
import com.erumi.nativeapp.shared.ui.components.ShimmerLoader
import com.erumi.nativeapp.shared.ui.components.ShimmerType
import com.erumi.nativeapp.shared.ui.components.UnifiedHeroCarousel
import com.erumi.nativeapp.shared.ui.tour.TourTargetKey
import com.erumi.nativeapp.shared.ui.tour.tourHighlight
import com.erumi.nativeapp.ui.components.ErrorView
import com.erumi.nativeapp.ui.components.PressScale
import com.erumi.nativeapp.ui.theme.ErumiBackground
import com.erumi.nativeapp.ui.theme.ErumiPrimary
import com.erumi.nativeapp.ui.theme.ErumiPrimaryText

private sealed interface UnifiedContinueEntry {
    val sortTime: Long

    data class AnimeEntry(val progress: WatchProgress) : UnifiedContinueEntry {
        override val sortTime: Long get() = progress.updatedAt
    }

    data class MangaEntry(val progress: MangaReadingProgress) : UnifiedContinueEntry {
        override val sortTime: Long get() = progress.updatedAt
    }
}

@Composable
fun HomeScreen(
    onAnimeClick: (Anime) -> Unit,
    onResumeWatch: (WatchProgress) -> Unit,
    onMangaClick: (Manga) -> Unit = {},
    onContinueReading: (MangaReadingProgress) -> Unit = {},
    onLibraryClick: (MangaLibraryItem) -> Unit = {},
    onOpenMangaReader: (
        mangaUrl: String,
        chapterUrl: String,
        mangaId: String,
        title: String,
        cover: String?,
        chapterId: String,
        chapterName: String,
        chapterNumber: Float?
    ) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onSeeAllAnime: () -> Unit = {},
    onSeeAllManhua: () -> Unit = {},
    onHistoryClick: () -> Unit = {},
    onGoToDownloads: () -> Unit = {},
    onSearchClick: () -> Unit = {},
    activeDownloadsCount: Int = 0,
    viewModel: HomeViewModel = viewModel(),
    mangaViewModel: MangaHomeViewModel = viewModel()
) {
    val animeState by viewModel.uiState.collectAsState()
    val mangaState by mangaViewModel.uiState.collectAsState()

    val isRefreshing = animeState.isRefreshing || mangaState.isRefreshing
    val bothOffline = animeState.isOffline && mangaState.isOffline &&
        animeState.latestReleases.isEmpty() && mangaState.popular.isEmpty()
    val initialLoading = animeState.isLoading && animeState.latestReleases.isEmpty() &&
        mangaState.isLoading && mangaState.popular.isEmpty() && !bothOffline

    val listState = rememberLazyListState()
    val isScrolled by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 140
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ErumiBackground)
    ) {
        ErumiPullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = {
                viewModel.refresh()
                mangaViewModel.pullToRefresh()
            },
            modifier = Modifier.fillMaxSize()
        ) {
            when {
                initialLoading -> ShimmerLoader(
                    type = ShimmerType.HOME,
                    modifier = Modifier.fillMaxSize()
                )
                bothOffline -> OfflineHomeView(
                    onGoToDownloads = onGoToDownloads,
                    onRetry = {
                        viewModel.refresh()
                        mangaViewModel.refresh()
                    },
                    modifier = Modifier.fillMaxSize(),
                    description = "No internet connection detected.\nYou can still watch or read your downloaded library offline."
                )
                animeState.error != null &&
                    animeState.latestReleases.isEmpty() &&
                    animeState.popularAnime.isEmpty() &&
                    mangaState.popular.isEmpty() -> ErrorView(
                    message = animeState.error ?: "Unable to load feed",
                    onRetry = {
                        viewModel.refresh()
                        mangaViewModel.refresh()
                    },
                    modifier = Modifier.fillMaxSize()
                )
                else -> {
                    val combinedContinue = remember(animeState.continueWatching, mangaState.continueReading) {
                        (animeState.continueWatching.map { UnifiedContinueEntry.AnimeEntry(it) } +
                            mangaState.continueReading.map { UnifiedContinueEntry.MangaEntry(it) })
                            .sortedByDescending { it.sortTime }
                    }

                    val heroMediaItems = remember(
                        animeState.latestReleases,
                        animeState.spotlightAnime,
                        animeState.popularAnime,
                        mangaState.newReleases,
                        mangaState.recentlyUpdated,
                        mangaState.spotlightManga,
                        mangaState.popular
                    ) {
                        val animePool = (animeState.latestReleases + animeState.spotlightAnime + animeState.popularAnime)
                            .distinctBy { it.id.ifBlank { it.title } }
                        val mangaPool = (mangaState.newReleases + mangaState.recentlyUpdated + mangaState.spotlightManga + mangaState.popular)
                            .distinctBy { it.id.ifBlank { it.title } }
                        buildMixedNewHeroList(
                            animePool = animePool,
                            mangaPool = mangaPool,
                            targetCount = 12
                        )
                    }

                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                        contentPadding = PaddingValues(bottom = 104.dp)
                    ) {
                        // 1. Edge-to-Edge Mixed New Anime & Manhua Hero Carousel (10+ slides)
                        if (heroMediaItems.isNotEmpty()) {
                            item(key = "home_hero_mixed") {
                                UnifiedHeroCarousel(
                                    items = heroMediaItems,
                                    onAnimeClick = onAnimeClick,
                                    onMangaClick = onMangaClick,
                                    onReadMangaClick = { manga ->
                                        mangaViewModel.openReadNow(
                                            manga = manga,
                                            onOpenReader = onOpenMangaReader,
                                            onFallbackDetails = onMangaClick
                                        )
                                    },
                                    edgeToEdge = true
                                )
                            }
                        } else {
                            item(key = "home_top_spacer") {
                                Spacer(modifier = Modifier.statusBarsPadding().height(64.dp))
                            }
                        }

                        // 2. Unified Continue Watching & Reading
                        if (combinedContinue.isNotEmpty()) {
                            item(key = "home_continue") {
                                Column {
                                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                        SectionHeader(
                                            title = "Continue Watching & Reading",
                                            onSeeAllClick = onHistoryClick
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        items(
                                            items = combinedContinue,
                                            key = { entry ->
                                                when (entry) {
                                                    is UnifiedContinueEntry.AnimeEntry -> "a_${entry.progress.animeId}_${entry.progress.episodeNumber}"
                                                    is UnifiedContinueEntry.MangaEntry -> "m_${entry.progress.mangaId}"
                                                }
                                            }
                                        ) { entry ->
                                            when (entry) {
                                                is UnifiedContinueEntry.AnimeEntry -> ContinueMediaCard(
                                                    progress = entry.progress,
                                                    badge = "ANIME",
                                                    onClick = { onResumeWatch(entry.progress) }
                                                )
                                                is UnifiedContinueEntry.MangaEntry -> ContinueMediaCard(
                                                    progress = entry.progress,
                                                    badge = "MANHUA",
                                                    onClick = { onContinueReading(entry.progress) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 3. Trending Anime Shelf
                        if (animeState.popularAnime.isNotEmpty()) {
                            item(key = "home_trending_anime") {
                                Column {
                                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                        SectionHeader(
                                            title = "Trending Anime",
                                            onSeeAllClick = onSeeAllAnime
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    val uniquePopularAnime = remember(animeState.popularAnime) {
                                        animeState.popularAnime.distinctBy { it.id.ifBlank { it.title } }
                                    }
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        items(
                                            items = uniquePopularAnime,
                                            key = { "ap_${it.id.ifBlank { it.title }}" }
                                        ) { anime ->
                                            MediaPosterCard(anime = anime, onClick = { onAnimeClick(anime) })
                                        }
                                    }
                                }
                            }
                        }

                        // 4. Popular Manhua & Manhwa Shelf
                        if (mangaState.popular.isNotEmpty()) {
                            item(key = "home_popular_manhua") {
                                Column {
                                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                        SectionHeader(
                                            title = "Popular Manhua",
                                            onSeeAllClick = onSeeAllManhua
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        items(mangaState.popular.take(18), key = { "mp_${it.id}" }) { manga ->
                                            MediaPosterCard(manga = manga, onClick = { onMangaClick(manga) })
                                        }
                                    }
                                }
                            }
                        }

                        // 5. Latest Anime Releases Shelf
                        if (animeState.latestReleases.isNotEmpty()) {
                            item(key = "home_latest_anime") {
                                Column {
                                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                        SectionHeader(
                                            title = "Latest Anime Releases",
                                            onSeeAllClick = onSeeAllAnime
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    val uniqueLatestAnime = remember(animeState.latestReleases) {
                                        animeState.latestReleases.distinctBy { it.id.ifBlank { it.title } }
                                    }
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        items(
                                            items = uniqueLatestAnime,
                                            key = { "al_${it.id.ifBlank { it.title }}" }
                                        ) { anime ->
                                            MediaPosterCard(anime = anime, onClick = { onAnimeClick(anime) })
                                        }
                                    }
                                }
                            }
                        }

                        // 6. Recently Updated Manhua Shelf
                        if (mangaState.recentlyUpdated.isNotEmpty()) {
                            item(key = "home_recent_manhua") {
                                Column {
                                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                        SectionHeader(
                                            title = "Recently Updated Manhua",
                                            onSeeAllClick = onSeeAllManhua
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        items(mangaState.recentlyUpdated.take(18), key = { "mr_${it.id}" }) { manga ->
                                            MediaPosterCard(manga = manga, onClick = { onMangaClick(manga) })
                                        }
                                    }
                                }
                            }
                        }

                        // 7. Your Saved Manhua Shelf
                        if (mangaState.library.isNotEmpty()) {
                            item(key = "home_library_manhua") {
                                Column {
                                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                        SectionHeader(title = "From Your Library")
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        items(mangaState.library, key = { "ml_${it.mangaId}" }) { item ->
                                            PressScale(
                                                onClick = { onLibraryClick(item) },
                                                modifier = Modifier.width(130.dp)
                                            ) {
                                                Column(modifier = Modifier.clip(RoundedCornerShape(12.dp))) {
                                                    MangaCoverImage(
                                                        url = item.coverUrl,
                                                        contentDescription = item.title,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .aspectRatio(0.7f)
                                                    )
                                                    Spacer(Modifier.height(6.dp))
                                                    Text(
                                                        text = item.title,
                                                        style = MaterialTheme.typography.bodyMedium.copy(
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = ErumiPrimaryText
                                                        ),
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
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

        // Minimal Transparent Overlay Header (Floats over Hero, darkens cleanly on scroll)
        HomeFloatingTopBar(
            isScrolled = isScrolled,
            activeDownloadsCount = activeDownloadsCount,
            onSearchClick = onSearchClick,
            onDownloadsClick = onGoToDownloads,
            onHistoryClick = onHistoryClick,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }
}

@Composable
private fun HomeFloatingTopBar(
    isScrolled: Boolean,
    activeDownloadsCount: Int,
    onSearchClick: () -> Unit,
    onDownloadsClick: () -> Unit,
    onHistoryClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val barBg by animateColorAsState(
        targetValue = if (isScrolled) ErumiBackground.copy(alpha = 0.90f) else Color.Transparent,
        label = "homeTopBarBg"
    )
    val buttonBg = if (isScrolled) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.42f)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(barBg)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AsyncImage(
                model = R.drawable.app_icon,
                contentDescription = "Erumi Logo",
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
            )
            Text(
                text = "ERUMI",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.4.sp
                ),
                color = ErumiPrimaryText
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(contentAlignment = Alignment.TopEnd) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(buttonBg)
                        .border(0.5.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                        .clickable(onClick = onDownloadsClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "Downloads",
                        tint = ErumiPrimaryText,
                        modifier = Modifier.size(20.dp)
                    )
                }
                if (activeDownloadsCount > 0) {
                    Box(
                        modifier = Modifier
                            .offset(x = 3.dp, y = (-3).dp)
                            .clip(CircleShape)
                            .background(ErumiPrimary)
                            .padding(horizontal = 4.5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = activeDownloadsCount.toString(),
                            color = ErumiBackground,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            lineHeight = 10.sp
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(buttonBg)
                    .border(0.5.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                    .clickable(onClick = onHistoryClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = "History",
                    tint = ErumiPrimaryText,
                    modifier = Modifier.size(20.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(buttonBg)
                    .border(0.5.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                    .tourHighlight(TourTargetKey.HOME_SEARCH)
                    .clickable(onClick = onSearchClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Search",
                    tint = ErumiPrimaryText,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

private fun buildMixedNewHeroList(
    animePool: List<Anime>,
    mangaPool: List<Manga>,
    targetCount: Int = 12
): List<HeroMediaItem> {
    if (animePool.isEmpty() && mangaPool.isEmpty()) return emptyList()
    val result = ArrayList<HeroMediaItem>(targetCount)
    var animeIdx = 0
    var mangaIdx = 0
    var preferAnime = true
    while (result.size < targetCount && (animeIdx < animePool.size || mangaIdx < mangaPool.size)) {
        if (preferAnime && animeIdx < animePool.size) {
            result.add(HeroMediaItem.AnimeHero(animePool[animeIdx++]))
        } else if (!preferAnime && mangaIdx < mangaPool.size) {
            result.add(HeroMediaItem.MangaHero(mangaPool[mangaIdx++]))
        } else if (animeIdx < animePool.size) {
            result.add(HeroMediaItem.AnimeHero(animePool[animeIdx++]))
        } else if (mangaIdx < mangaPool.size) {
            result.add(HeroMediaItem.MangaHero(mangaPool[mangaIdx++]))
        }
        preferAnime = !preferAnime
    }
    return result
}
