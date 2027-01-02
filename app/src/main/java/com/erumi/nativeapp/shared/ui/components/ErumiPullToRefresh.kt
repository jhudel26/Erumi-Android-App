package com.erumi.nativeapp.shared.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ErumiPullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val state = rememberPullToRefreshState()
    val currentOnRefresh by androidx.compose.runtime.rememberUpdatedState(onRefresh)

    LaunchedEffect(state.isRefreshing) {
        if (state.isRefreshing) {
            currentOnRefresh()
            kotlinx.coroutines.delay(350L)
            if (!isRefreshing) {
                state.endRefresh()
            }
        }
    }

    LaunchedEffect(isRefreshing) {
        if (isRefreshing) {
            state.startRefresh()
        } else {
            state.endRefresh()
        }
    }

    val activeRefreshing = isRefreshing || state.isRefreshing
    val rawPull = state.progress.coerceIn(0f, 1.3f)
    val showIndicator = activeRefreshing || rawPull > 0.03f

    val targetProgress = if (activeRefreshing) 1f else rawPull.coerceAtMost(1f)
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "pullRefreshProgress"
    )

    val density = LocalDensity.current
    val pullStartOffsetPx = with(density) { 180.dp.toPx() }
    val contentShiftMaxPx = with(density) { 36.dp.toPx() }

    val indicatorScale = if (activeRefreshing) {
        1f
    } else {
        (0.45f + 0.55f * animatedProgress).coerceIn(0.45f, 1.08f)
    }
    val indicatorTranslationY = -pullStartOffsetPx * (1f - animatedProgress.coerceIn(0f, 1.15f))
    val contentTranslationY = if (activeRefreshing) 0f else contentShiftMaxPx * rawPull.coerceAtMost(1f)

    Box(
        modifier = modifier
            .clipToBounds()
            .nestedScroll(state.nestedScrollConnection)
    ) {
        Box(
            modifier = Modifier.graphicsLayer {
                translationY = contentTranslationY
            }
        ) {
            content()
        }

        AnimatedVisibility(
            visible = showIndicator,
            enter = fadeIn() + scaleIn(initialScale = 0.7f),
            exit = fadeOut() + scaleOut(targetScale = 0.7f),
            modifier = Modifier.align(Alignment.Center)
        ) {
            RunningSpriteLoader(
                size = 104.dp,
                modifier = Modifier.graphicsLayer {
                    scaleX = indicatorScale
                    scaleY = indicatorScale
                    translationY = indicatorTranslationY
                    alpha = if (activeRefreshing) 1f else animatedProgress.coerceIn(0.15f, 1f)
                }
            )
        }
    }
}
