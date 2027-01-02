package com.erumi.nativeapp.shared.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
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
import com.erumi.nativeapp.domain.model.Anime
import com.erumi.nativeapp.manga.data.sources.MangaHttpClient
import com.erumi.nativeapp.manga.domain.models.Manga
import com.erumi.nativeapp.ui.components.ErumiImagePlaceholder
import com.erumi.nativeapp.ui.theme.BgCard
import com.erumi.nativeapp.ui.theme.BorderSubtle
import com.erumi.nativeapp.ui.theme.ErumiBackground
import com.erumi.nativeapp.ui.theme.ErumiHairline
import com.erumi.nativeapp.ui.theme.ErumiOnPrimary
import com.erumi.nativeapp.ui.theme.ErumiOnSecondary
import com.erumi.nativeapp.ui.theme.ErumiPrimary
import com.erumi.nativeapp.ui.theme.ErumiSecondary
import com.erumi.nativeapp.ui.theme.ErumiSecondaryText
import com.erumi.nativeapp.ui.theme.TextPrimary
import com.erumi.nativeapp.ui.theme.WarningAmber
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.Locale

sealed interface HeroMediaItem {
    val stableKey: String
    val displayTitle: String

    data class AnimeHero(val anime: Anime) : HeroMediaItem {
        override val stableKey: String get() = "anime_${anime.id.ifBlank { anime.title }}"
        override val displayTitle: String get() = anime.englishName ?: anime.title
    }

    data class MangaHero(val manga: Manga) : HeroMediaItem {
        override val stableKey: String get() = "manga_${manga.id.ifBlank { manga.url }}"
        override val displayTitle: String get() = manga.title
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun UnifiedHeroCarousel(
    items: List<HeroMediaItem>,
    onAnimeClick: (Anime) -> Unit,
    onMangaClick: (Manga) -> Unit,
    onReadMangaClick: (Manga) -> Unit = onMangaClick,
    modifier: Modifier = Modifier,
    edgeToEdge: Boolean = true
) {
    if (items.isEmpty()) return

    val context = LocalContext.current
    val imageResolver = remember { ImageResolver.getInstance(context) }
    val pagerState = rememberPagerState(
        initialPage = 0,
        pageCount = { items.size }
    )
    val coroutineScope = rememberCoroutineScope()

    val resolvedImages = remember { mutableStateMapOf<String, String?>() }
    val loadingStates = remember { mutableStateMapOf<String, Boolean>() }

    LaunchedEffect(items) {
        items.forEach { item ->
            val key = item.stableKey
            val initialUrl = when (item) {
                is HeroMediaItem.AnimeHero -> item.anime.banner ?: item.anime.poster
                is HeroMediaItem.MangaHero -> item.manga.coverUrl
            }
            if (resolvedImages[key].isNullOrBlank() && !initialUrl.isNullOrBlank()) {
                resolvedImages[key] = initialUrl
            }
            loadingStates[key] = initialUrl.isNullOrBlank() && resolvedImages[key].isNullOrBlank()
            launch {
                val resolved = when (item) {
                    is HeroMediaItem.AnimeHero -> imageResolver.resolveBannerUrl(item.anime)
                        ?: imageResolver.resolvePosterUrl(item.anime)
                    is HeroMediaItem.MangaHero -> imageResolver.resolvePosterUrl(item.manga)
                }
                if (!resolved.isNullOrBlank()) {
                    resolvedImages[key] = resolved
                }
                loadingStates[key] = false
            }
        }
    }

    LaunchedEffect(items.size) {
        if (items.size > 1) {
            snapshotFlow { pagerState.settledPage }.collectLatest { page ->
                delay(5000L)
                if (!pagerState.isScrollInProgress && items.isNotEmpty()) {
                    val next = (page + 1) % items.size
                    try {
                        pagerState.animateScrollToPage(
                            page = next,
                            animationSpec = tween(
                                durationMillis = 650,
                                easing = FastOutSlowInEasing
                            )
                        )
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    val shape = if (edgeToEdge) RoundedCornerShape(0.dp) else RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(if (edgeToEdge) 402.dp else 330.dp)
            .clip(shape)
            .background(BgCard)
            .then(
                if (edgeToEdge) Modifier
                else Modifier.border(0.5.dp, ErumiHairline, shape)
            )
    ) {
        HorizontalPager(
            state = pagerState,
            key = { index -> items.getOrNull(index)?.stableKey ?: index },
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val item = items.getOrNull(page) ?: return@HorizontalPager
            val imageUrl = resolvedImages[item.stableKey] ?: when (item) {
                is HeroMediaItem.AnimeHero -> item.anime.banner ?: item.anime.poster
                is HeroMediaItem.MangaHero -> item.manga.coverUrl
            }
            val isLoading = loadingStates[item.stableKey] ?: false

            val imageRequest = remember(imageUrl, context) {
                val referer = imageUrl?.let { MangaHttpClient.refererForImageUrl(it) }
                ImageRequest.Builder(context)
                    .data(imageUrl)
                    .crossfade(true)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .apply {
                        if (referer != null) {
                            setHeader("User-Agent", MangaHttpClient.userAgentForImageUrl(imageUrl))
                            setHeader("Referer", referer)
                        }
                    }
                    .build()
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable {
                        when (item) {
                            is HeroMediaItem.AnimeHero -> onAnimeClick(item.anime)
                            is HeroMediaItem.MangaHero -> onMangaClick(item.manga)
                        }
                    }
            ) {
                if (isLoading) {
                    ErumiImagePlaceholder(modifier = Modifier.fillMaxSize(), title = item.displayTitle)
                } else {
                    SubcomposeAsyncImage(
                        model = imageRequest,
                        contentDescription = item.displayTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        loading = {
                            ErumiImagePlaceholder(modifier = Modifier.fillMaxSize(), title = item.displayTitle)
                        },
                        error = {
                            ErumiImagePlaceholder(modifier = Modifier.fillMaxSize(), title = item.displayTitle)
                        }
                    )
                }

                // Top dark gradient for floating status icons
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (edgeToEdge) 110.dp else 60.dp)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    ErumiBackground.copy(alpha = if (edgeToEdge) 0.74f else 0.5f),
                                    Color.Transparent
                                )
                            )
                        )
                )

                // Smooth bottom dissolve into canvas
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.36f to ErumiBackground.copy(alpha = 0.42f),
                                0.78f to ErumiBackground.copy(alpha = 0.92f),
                                1f to ErumiBackground
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 16.dp, end = 16.dp, bottom = 30.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val isAnime = item is HeroMediaItem.AnimeHero
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (isAnime) ErumiPrimary else ErumiSecondary)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            val badgeLabel = when (item) {
                                is HeroMediaItem.AnimeHero -> "NEW ANIME"
                                is HeroMediaItem.MangaHero -> when (item.manga.contentType.name) {
                                    "MANGA" -> "NEW MANGA"
                                    "MANHWA" -> "NEW MANHWA"
                                    else -> "NEW MANHUA"
                                }
                            }
                            Text(
                                text = badgeLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.8.sp
                                ),
                                color = if (isAnime) ErumiOnPrimary else ErumiOnSecondary
                            )
                        }

                        when (item) {
                            is HeroMediaItem.AnimeHero -> {
                                item.anime.releaseYear?.let { year ->
                                    Text("$year", style = MaterialTheme.typography.labelSmall, color = ErumiSecondaryText)
                                }
                                if (item.anime.episodes > 0) {
                                    Text("${item.anime.episodes} Ep", style = MaterialTheme.typography.labelSmall, color = ErumiSecondaryText)
                                }
                                item.anime.score?.takeIf { it > 0.0 }?.let { score ->
                                    Text(
                                        text = "\u2605 ${String.format(Locale.US, "%.1f", score)}",
                                        style = MaterialTheme.typography.labelSmall.copy(color = WarningAmber, fontWeight = FontWeight.Bold)
                                    )
                                }
                            }
                            is HeroMediaItem.MangaHero -> {
                                item.manga.latestChapter?.takeIf { it.isNotBlank() }?.let { ch ->
                                    Text(
                                        text = ch,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ErumiSecondaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                item.manga.rating?.takeIf { it > 0.0 }?.let { rating ->
                                    Text(
                                        text = "\u2605 ${String.format(Locale.US, "%.1f", rating)}",
                                        style = MaterialTheme.typography.labelSmall.copy(color = WarningAmber, fontWeight = FontWeight.Bold)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = item.displayTitle,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                when (item) {
                                    is HeroMediaItem.AnimeHero -> onAnimeClick(item.anime)
                                    is HeroMediaItem.MangaHero -> onReadMangaClick(item.manga)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ErumiPrimary),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = if (item is HeroMediaItem.AnimeHero) Icons.Rounded.PlayArrow else Icons.AutoMirrored.Rounded.MenuBook,
                                contentDescription = null,
                                tint = ErumiOnPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (item is HeroMediaItem.AnimeHero) "Watch Now" else "Read Now",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = ErumiOnPrimary
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                when (item) {
                                    is HeroMediaItem.AnimeHero -> onAnimeClick(item.anime)
                                    is HeroMediaItem.MangaHero -> onMangaClick(item.manga)
                                }
                            },
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, BorderSubtle),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "Details",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                            )
                        }
                    }
                }
            }
        }

        // Slide Indicators + Counter at bottom
        if (items.size > 1) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items.indices.forEach { index ->
                        val isSelected = index == pagerState.currentPage
                        val width by animateDpAsState(
                            targetValue = if (isSelected) 18.dp else 5.dp,
                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                            label = "unifiedHeroDotWidth"
                        )
                        Box(
                            modifier = Modifier
                                .width(width)
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(
                                    if (isSelected) ErumiPrimary else ErumiSecondaryText.copy(alpha = 0.35f)
                                )
                                .clickable {
                                    coroutineScope.launch {
                                        pagerState.animateScrollToPage(index)
                                    }
                                }
                        )
                    }
                }
                Text(
                    text = "${pagerState.currentPage + 1}/${items.size}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = ErumiSecondaryText
                )
            }
        }
    }
}
