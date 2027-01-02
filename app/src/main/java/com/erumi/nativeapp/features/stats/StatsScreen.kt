package com.erumi.nativeapp.features.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.erumi.nativeapp.ui.theme.ErumiBackground
import com.erumi.nativeapp.ui.theme.ErumiCardBg
import com.erumi.nativeapp.ui.theme.ErumiElevatedSurface
import com.erumi.nativeapp.ui.theme.ErumiHairline
import com.erumi.nativeapp.ui.theme.ErumiMuted
import com.erumi.nativeapp.ui.theme.ErumiPrimary
import com.erumi.nativeapp.ui.theme.ErumiPrimaryText
import com.erumi.nativeapp.ui.theme.ErumiSecondary
import com.erumi.nativeapp.ui.theme.ErumiSecondaryText
import com.erumi.nativeapp.ui.theme.ErumiGold
import com.erumi.nativeapp.ui.theme.ErumiSuccess

private enum class StatsFilter(val label: String) {
    ALL("All"),
    ANIME("Anime"),
    MANHUA("Manhua")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatsScreen(
    onBackClick: () -> Unit,
    viewModel: StatsViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsState()
    var filter by rememberSaveable { mutableStateOf(StatsFilter.ALL) }
    val stats = state.stats

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ErumiBackground)
            .statusBarsPadding()
    ) {
        // Header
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
                Column {
                    Text(
                        text = "Statistics",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = ErumiPrimaryText
                    )
                    Text(
                        text = "Watch & reading insights",
                        style = MaterialTheme.typography.labelSmall,
                        color = ErumiMuted
                    )
                }
            }
            IconButton(onClick = { viewModel.refresh() }) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Refresh statistics",
                    tint = ErumiPrimaryText
                )
            }
        }

        // Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatsFilter.entries.forEach { entry ->
                val selected = filter == entry
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (selected) ErumiPrimary.copy(alpha = 0.18f) else ErumiCardBg,
                    modifier = Modifier
                        .border(
                            0.75.dp,
                            if (selected) ErumiPrimary else ErumiHairline,
                            RoundedCornerShape(50)
                        )
                        .clip(RoundedCornerShape(50))
                        .clickable { filter = entry }
                ) {
                    Text(
                        text = entry.label,
                        color = if (selected) ErumiPrimary else ErumiSecondaryText,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        }

        if (state.isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = ErumiPrimary)
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // KPI Cards Grid
                item(key = "kpi_grid") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (filter != StatsFilter.MANHUA) {
                                StatKpiCard(
                                    icon = Icons.Rounded.Schedule,
                                    label = "Watch Time",
                                    value = StatsCalculator.formatDuration(stats.totalWatchTimeMs),
                                    sub = "${stats.episodesCompleted}/${stats.episodesStarted} eps finished",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (filter != StatsFilter.ANIME) {
                                StatKpiCard(
                                    icon = Icons.AutoMirrored.Rounded.MenuBook,
                                    label = "Chapters Read",
                                    value = "${stats.totalChaptersRead}",
                                    sub = "${stats.uniqueMangaRead} series opened",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StatKpiCard(
                                icon = Icons.Rounded.LocalFireDepartment,
                                label = "Active Streak",
                                value = "${stats.currentStreakDays}d",
                                sub = "Longest: ${stats.longestStreakDays} days",
                                modifier = Modifier.weight(1f)
                            )
                            StatKpiCard(
                                icon = Icons.Rounded.PlayCircle,
                                label = when (filter) {
                                    StatsFilter.ANIME -> "Watchlist"
                                    StatsFilter.MANHUA -> "Saved Titles"
                                    StatsFilter.ALL -> "Total Library"
                                },
                                value = when (filter) {
                                    StatsFilter.ANIME -> "${stats.animeWatchlistCount}"
                                    StatsFilter.MANHUA -> "${stats.mangaLibraryCount}"
                                    StatsFilter.ALL -> "${stats.animeWatchlistCount + stats.mangaLibraryCount}"
                                },
                                sub = "${stats.uniqueAnimeWatched} anime watched",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // 14-day Activity Bar Chart
                item(key = "activity_chart") {
                    StatSectionCard(title = "Last 14 Days Activity") {
                        ActivityBarChart(
                            points = stats.last14Days,
                            filter = filter
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (filter != StatsFilter.MANHUA) {
                                LegendDot(color = ErumiPrimary, label = "Anime")
                            }
                            if (filter != StatsFilter.ANIME) {
                                LegendDot(color = ErumiSecondary, label = "Manhua")
                            }
                        }
                    }
                }

                // 28-day Heatmap
                item(key = "heatmap") {
                    StatSectionCard(title = "28-Day Consistency") {
                        ActivityHeatmap(
                            points = stats.heatmap28Days,
                            filter = filter
                        )
                    }
                }

                // Content Type Donut (Manhua / All)
                if (filter != StatsFilter.ANIME && stats.contentTypeBreakdown.isNotEmpty()) {
                    item(key = "type_breakdown") {
                        StatSectionCard(title = "Library Format Split") {
                            FormatDonutChart(items = stats.contentTypeBreakdown)
                        }
                    }
                }

                // Reading Status Breakdown
                if (filter != StatsFilter.ANIME && stats.statusBreakdown.isNotEmpty()) {
                    item(key = "status_breakdown") {
                        StatSectionCard(title = "Reading Status") {
                            HorizontalBarBreakdown(items = stats.statusBreakdown, barColor = ErumiPrimary)
                        }
                    }
                }

                // Top Genres
                if (stats.topGenres.isNotEmpty()) {
                    item(key = "top_genres") {
                        StatSectionCard(title = "Favorite Genres") {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                stats.topGenres.forEach { genre ->
                                    Surface(
                                        color = ErumiElevatedSurface,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.border(0.5.dp, ErumiHairline, RoundedCornerShape(8.dp))
                                    ) {
                                        Text(
                                            text = "${genre.label} · ${genre.count}",
                                            color = ErumiPrimaryText,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Top Watched Anime
                if (filter != StatsFilter.MANHUA && stats.topAnime.isNotEmpty()) {
                    item(key = "top_anime") {
                        StatSectionCard(title = "Most Watched Anime") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                stats.topAnime.forEachIndexed { idx, item ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = "#${idx + 1}",
                                            color = ErumiPrimary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            modifier = Modifier.width(24.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.title,
                                                color = ErumiPrimaryText,
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${item.episodesCompleted} completed ep(s)",
                                                color = ErumiMuted,
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                        Text(
                                            text = StatsCalculator.formatDuration(item.watchTimeMs),
                                            color = ErumiSecondaryText,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                    }
                                    if (idx < stats.topAnime.lastIndex) {
                                        HorizontalDivider(color = ErumiHairline, thickness = 0.5.dp)
                                    }
                                }
                            }
                        }
                    }
                }

                // Top Sources
                if (filter != StatsFilter.ANIME && stats.topSources.isNotEmpty()) {
                    item(key = "top_sources") {
                        StatSectionCard(title = "Most Used Sources") {
                            HorizontalBarBreakdown(items = stats.topSources, barColor = ErumiSecondary)
                        }
                    }
                }

                item(key = "stats_bottom_spacer") {
                    Spacer(modifier = Modifier.height(18.dp))
                }
            }
        }
    }
}

@Composable
private fun StatKpiCard(
    icon: ImageVector,
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ErumiCardBg,
        modifier = modifier.border(0.5.dp, ErumiHairline, RoundedCornerShape(14.dp))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(icon, contentDescription = null, tint = ErumiPrimary, modifier = Modifier.size(16.dp))
                Text(label, color = ErumiSecondaryText, style = MaterialTheme.typography.labelSmall)
            }
            Text(
                text = value,
                color = ErumiPrimaryText,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
            )
            Text(
                text = sub,
                color = ErumiMuted,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StatSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ErumiCardBg,
        modifier = Modifier
            .fillMaxWidth()
            .border(0.5.dp, ErumiHairline, RoundedCornerShape(14.dp))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                color = ErumiPrimaryText,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
            )
            content()
        }
    }
}

@Composable
private fun ActivityBarChart(points: List<StatDayPoint>, filter: StatsFilter) {
    val primaryColor = ErumiPrimary
    val secondaryColor = ErumiSecondary
    val trackColor = ErumiElevatedSurface

    val values = points.map {
        when (filter) {
            StatsFilter.ANIME -> it.animeCount to 0
            StatsFilter.MANHUA -> 0 to it.mangaCount
            StatsFilter.ALL -> it.animeCount to it.mangaCount
        }
    }
    val maxVal = values.maxOfOrNull { it.first + it.second }?.coerceAtLeast(1) ?: 1

    Column {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
        ) {
            val count = values.size.coerceAtLeast(1)
            val gap = 6.dp.toPx()
            val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(4f)
            values.forEachIndexed { idx, (anime, manga) ->
                val x = idx * (barWidth + gap)
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(x, 0f),
                    size = Size(barWidth, size.height),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
                val animeH = (anime.toFloat() / maxVal) * size.height
                val mangaH = (manga.toFloat() / maxVal) * size.height
                if (mangaH > 0f) {
                    drawRoundRect(
                        color = secondaryColor,
                        topLeft = Offset(x, size.height - mangaH),
                        size = Size(barWidth, mangaH),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                }
                if (animeH > 0f) {
                    drawRoundRect(
                        color = primaryColor,
                        topLeft = Offset(x, size.height - mangaH - animeH),
                        size = Size(barWidth, animeH),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            points.forEach { pt ->
                Text(
                    text = pt.label,
                    color = ErumiMuted,
                    fontSize = 10.sp
                )
            }
        }
    }
}

@Composable
private fun ActivityHeatmap(points: List<StatDayPoint>, filter: StatsFilter) {
    val rows = points.chunked(7)
    val totals = points.map {
        when (filter) {
            StatsFilter.ANIME -> it.animeCount
            StatsFilter.MANHUA -> it.mangaCount
            StatsFilter.ALL -> it.total
        }
    }
    val maxVal = totals.maxOrNull()?.coerceAtLeast(1) ?: 1

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rows.forEachIndexed { rIdx, row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                row.forEachIndexed { cIdx, _ ->
                    val valCount = totals[rIdx * 7 + cIdx]
                    val intensity = if (valCount == 0) 0f else (valCount.toFloat() / maxVal).coerceIn(0.22f, 1f)
                    val cellColor = if (valCount == 0) {
                        ErumiElevatedSurface
                    } else {
                        ErumiPrimary.copy(alpha = intensity)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1.4f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(cellColor),
                        contentAlignment = Alignment.Center
                    ) {
                        if (valCount > 0) {
                            Text(
                                text = "$valCount",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (intensity > 0.55f) ErumiBackground else ErumiPrimaryText
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FormatDonutChart(items: List<StatBreakdownItem>) {
    val total = items.sumOf { it.count }.coerceAtLeast(1)
    val palette = listOf(ErumiPrimary, ErumiSecondary, ErumiGold, ErumiSuccess)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Canvas(modifier = Modifier.size(96.dp)) {
            var startAngle = -90f
            val stroke = Stroke(width = 16.dp.toPx(), cap = StrokeCap.Butt)
            items.forEachIndexed { idx, item ->
                val sweep = (item.count.toFloat() / total) * 360f
                drawArc(
                    color = palette[idx % palette.size],
                    startAngle = startAngle,
                    sweepAngle = sweep,
                    useCenter = false,
                    style = stroke
                )
                startAngle += sweep
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items.forEachIndexed { idx, item ->
                val pct = (item.count * 100) / total
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    LegendDot(color = palette[idx % palette.size], label = item.label)
                    Text(
                        text = "${item.count} ($pct%)",
                        color = ErumiSecondaryText,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}

@Composable
private fun HorizontalBarBreakdown(items: List<StatBreakdownItem>, barColor: Color) {
    val maxVal = items.maxOfOrNull { it.count }?.coerceAtLeast(1) ?: 1
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { item ->
            val fraction = (item.count.toFloat() / maxVal).coerceIn(0.04f, 1f)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(item.label, color = ErumiPrimaryText, style = MaterialTheme.typography.labelMedium)
                    Text("${item.count}", color = ErumiSecondaryText, style = MaterialTheme.typography.labelMedium)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(ErumiElevatedSurface)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(barColor)
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(color)
        )
        Text(text = label, color = ErumiSecondaryText, style = MaterialTheme.typography.labelSmall)
    }
}
