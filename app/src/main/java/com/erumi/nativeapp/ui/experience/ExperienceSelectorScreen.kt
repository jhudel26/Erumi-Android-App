package com.erumi.nativeapp.ui.experience

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.erumi.nativeapp.R
import com.erumi.nativeapp.manga.data.local.ErumiExperience
import com.erumi.nativeapp.ui.theme.ErumiBackground
import com.erumi.nativeapp.ui.theme.ErumiBorder
import com.erumi.nativeapp.ui.theme.ErumiCardBg
import com.erumi.nativeapp.ui.theme.ErumiElevatedSurface
import com.erumi.nativeapp.ui.theme.ErumiPrimary
import com.erumi.nativeapp.ui.theme.ErumiPrimaryText
import com.erumi.nativeapp.ui.theme.ErumiSecondaryText
import com.erumi.nativeapp.ui.theme.ErumiSurface
import kotlinx.coroutines.delay

@Composable
fun ExperienceSelectorScreen(
    onExperienceSelected: (ErumiExperience) -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    var selectedExperience by remember { mutableStateOf<ErumiExperience?>(null) }
    val configuration = LocalConfiguration.current
    val screenWidth = configuration.screenWidthDp.dp
    val isSmallScreen = screenWidth < 360.dp
    val isLargeScreen = screenWidth > 411.dp

    LaunchedEffect(Unit) {
        delay(100)
        visible = true
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ErumiBackground)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
        ) {
            HeroSection(
                visible = visible,
                isSmallScreen = isSmallScreen
            )

            Spacer(modifier = Modifier.height(if (isSmallScreen) 8.dp else 12.dp))

            // Category Selection Cards with 3D Flip Animation
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isSmallScreen) 12.dp else 16.dp),
                verticalArrangement = Arrangement.spacedBy(if (isSmallScreen) 10.dp else 14.dp)
            ) {
                AnimatedVisibility(
                    visible = visible,
                    enter = fadeIn(
                        animationSpec = tween(durationMillis = 600, delayMillis = 200)
                    ) + slideInVertically(
                        initialOffsetY = { it / 3 },
                        animationSpec = tween(durationMillis = 600, delayMillis = 200)
                    )
                ) {
                    FlipSelectionCard(
                        title = "Anime",
                        description = "Stream HD series, movies, and track your watchlist.",
                        icon = Icons.Filled.PlayArrow,
                        backgroundImageRes = R.drawable.anime,
                        isSelected = selectedExperience == ErumiExperience.ANIME,
                        isTargetCard = selectedExperience == ErumiExperience.ANIME,
                        experience = ErumiExperience.ANIME,
                        onClick = { selectedExperience = ErumiExperience.ANIME },
                        onContinue = { onExperienceSelected(ErumiExperience.ANIME) },
                        screenWidth = screenWidth,
                        isSmallScreen = isSmallScreen,
                        isLargeScreen = isLargeScreen
                    )
                }

                AnimatedVisibility(
                    visible = visible,
                    enter = fadeIn(
                        animationSpec = tween(durationMillis = 600, delayMillis = 300)
                    ) + slideInVertically(
                        initialOffsetY = { it / 3 },
                        animationSpec = tween(durationMillis = 600, delayMillis = 300)
                    )
                ) {
                    FlipSelectionCard(
                        title = "Manhua",
                        description = "Read manhua, manhwa, and manga across multiple sources.",
                        icon = Icons.AutoMirrored.Filled.MenuBook,
                        backgroundImageRes = R.drawable.manhua,
                        isSelected = selectedExperience == ErumiExperience.MANGA,
                        isTargetCard = selectedExperience == ErumiExperience.MANGA,
                        experience = ErumiExperience.MANGA,
                        onClick = { selectedExperience = ErumiExperience.MANGA },
                        onContinue = { onExperienceSelected(ErumiExperience.MANGA) },
                        screenWidth = screenWidth,
                        isSmallScreen = isSmallScreen,
                        isLargeScreen = isLargeScreen
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun FlipSelectionCard(
    title: String,
    description: String,
    icon: ImageVector,
    backgroundImageRes: Int,
    isSelected: Boolean,
    isTargetCard: Boolean,
    experience: ErumiExperience,
    onClick: () -> Unit,
    onContinue: () -> Unit,
    screenWidth: Dp,
    isSmallScreen: Boolean,
    isLargeScreen: Boolean
) {
    val density = LocalDensity.current.density
    val rotation by animateFloatAsState(
        targetValue = if (isTargetCard) 180f else 0f,
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "flip_rotation"
    )

    val scale by animateFloatAsState(
        targetValue = if (isSelected) 1.02f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "card_scale"
    )

    val cardHeight = when {
        isSmallScreen -> 190.dp
        isLargeScreen -> 230.dp
        else -> 210.dp
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(cardHeight)
            .scale(scale)
            .clip(RoundedCornerShape(24.dp))
            .clipToBounds()
    ) {
        // Front side (Category Card)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    rotationY = rotation
                    cameraDistance = 12f * density
                }
        ) {
            if (rotation < 90f) {
                CategoryCardFront(
                    title = title,
                    description = description,
                    icon = icon,
                    backgroundImageRes = backgroundImageRes,
                    isSelected = isSelected,
                    onClick = onClick,
                    isSmallScreen = isSmallScreen,
                    isLargeScreen = isLargeScreen
                )
            }
        }

        // Back side (Continue Button)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    rotationY = rotation - 180f
                    cameraDistance = 12f * density
                }
        ) {
            if (rotation >= 90f) {
                CategoryCardBack(
                    experience = experience,
                    onClick = onContinue,
                    screenWidth = screenWidth,
                    isSmallScreen = isSmallScreen,
                    isLargeScreen = isLargeScreen
                )
            }
        }
    }
}

@Composable
private fun CategoryCardFront(
    title: String,
    description: String,
    icon: ImageVector,
    backgroundImageRes: Int,
    isSelected: Boolean,
    onClick: () -> Unit,
    isSmallScreen: Boolean,
    isLargeScreen: Boolean
) {
    val padding = when {
        isSmallScreen -> 14.dp
        isLargeScreen -> 20.dp
        else -> 16.dp
    }

    val iconSize = when {
        isSmallScreen -> 24.dp
        isLargeScreen -> 32.dp
        else -> 28.dp
    }

    val titleFontSize = when {
        isSmallScreen -> 18.sp
        isLargeScreen -> 24.sp
        else -> 22.sp
    }

    val descriptionFontSize = when {
        isSmallScreen -> 12.sp
        isLargeScreen -> 14.sp
        else -> 13.sp
    }

    val ctaFontSize = when {
        isSmallScreen -> 12.sp
        isLargeScreen -> 14.sp
        else -> 13.sp
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .clickable(onClick = onClick),
        color = Color.Transparent,
        shape = RoundedCornerShape(24.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Image(
                painter = painterResource(backgroundImageRes),
                contentDescription = "$title Background",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                ErumiSurface.copy(alpha = 0.3f),
                                ErumiElevatedSurface.copy(alpha = 0.55f),
                                ErumiBackground.copy(alpha = 0.88f)
                            )
                        )
                    )
            )

            if (isSelected) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    ErumiPrimary.copy(alpha = 0.3f),
                                    ErumiPrimary.copy(alpha = 0.1f),
                                    Color.Transparent
                                )
                            )
                        )
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                verticalArrangement = Arrangement.Bottom
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isSmallScreen) 8.dp else 12.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = ErumiPrimary,
                        modifier = Modifier.size(iconSize)
                    )
                    Text(
                        text = title,
                        color = ErumiPrimaryText,
                        fontSize = titleFontSize,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(if (isSmallScreen) 4.dp else 6.dp))

                Text(
                    text = description,
                    color = ErumiSecondaryText,
                    fontSize = descriptionFontSize,
                    lineHeight = (descriptionFontSize.value + 4).sp
                )

                Spacer(modifier = Modifier.height(if (isSmallScreen) 8.dp else 12.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isSmallScreen) 6.dp else 8.dp)
                ) {
                    Text(
                        text = "Explore $title",
                        color = ErumiPrimary,
                        fontSize = ctaFontSize,
                        fontWeight = FontWeight.Bold
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = ErumiPrimary,
                        modifier = Modifier.size(if (isSmallScreen) 16.dp else 18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryCardBack(
    experience: ErumiExperience,
    onClick: () -> Unit,
    screenWidth: Dp,
    isSmallScreen: Boolean,
    isLargeScreen: Boolean
) {
    val isAnime = experience == ErumiExperience.ANIME
    val titleText = if (isAnime) "Enter Anime Mode" else "Enter Manhua Mode"
    val descriptionText = if (isAnime) {
        "Watch your favorite anime\nor explore new stories"
    } else {
        "Read your favorite manhua\nor explore new stories"
    }

    val padding = when {
        isSmallScreen -> 14.dp
        isLargeScreen -> 20.dp
        else -> 16.dp
    }

    val brandingSize = when {
        isSmallScreen -> screenWidth * 0.28f
        isLargeScreen -> screenWidth * 0.36f
        else -> screenWidth * 0.32f
    }

    val spacing = when {
        isSmallScreen -> 8.dp
        isLargeScreen -> 16.dp
        else -> 12.dp
    }

    val titleFontSize = when {
        isSmallScreen -> 14.sp
        isLargeScreen -> 17.sp
        else -> 15.sp
    }

    val descriptionFontSize = when {
        isSmallScreen -> 11.sp
        isLargeScreen -> 13.sp
        else -> 12.sp
    }

    val iconSize = when {
        isSmallScreen -> 18.dp
        isLargeScreen -> 24.dp
        else -> 20.dp
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .border(1.5.dp, ErumiPrimary.copy(alpha = 0.6f), RoundedCornerShape(24.dp))
            .clickable(onClick = onClick),
        color = ErumiCardBg,
        shape = RoundedCornerShape(24.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            ErumiSurface,
                            ErumiElevatedSurface,
                            ErumiBackground
                        )
                    )
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Image(
                    painter = painterResource(R.drawable.fullbodybranding),
                    contentDescription = "Erumi Branding",
                    modifier = Modifier
                        .size(brandingSize)
                        .clip(RoundedCornerShape(12.dp)),
                    contentScale = ContentScale.Fit
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = spacing),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = titleText,
                        color = ErumiPrimary,
                        fontSize = titleFontSize,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(if (isSmallScreen) 4.dp else 6.dp))
                    Text(
                        text = descriptionText,
                        color = ErumiSecondaryText,
                        fontSize = descriptionFontSize,
                        lineHeight = (descriptionFontSize.value + 4).sp,
                        textAlign = TextAlign.End
                    )
                    Spacer(modifier = Modifier.height(if (isSmallScreen) 8.dp else 10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(ErumiPrimary)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "Tap to Continue",
                            color = ErumiBackground,
                            fontSize = descriptionFontSize,
                            fontWeight = FontWeight.Bold
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = ErumiBackground,
                            modifier = Modifier.size(iconSize)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroSection(
    visible: Boolean,
    isSmallScreen: Boolean
) {
    val heroHeight = if (isSmallScreen) 210.dp else 260.dp
    val padding = if (isSmallScreen) 16.dp else 24.dp
    val verticalPadding = if (isSmallScreen) 12.dp else 16.dp
    val welcomeFontSize = if (isSmallScreen) 11.sp else 12.sp
    val titleFontSize = if (isSmallScreen) 21.sp else 24.sp
    val descriptionFontSize = if (isSmallScreen) 12.sp else 13.sp

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(
            animationSpec = tween(durationMillis = 800)
        ) + slideInVertically(
            initialOffsetY = { -it / 4 },
            animationSpec = tween(durationMillis = 800)
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(heroHeight)
        ) {
            Image(
                painter = painterResource(R.drawable.erumi_splash),
                contentDescription = "Hero Background",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                ErumiSurface.copy(alpha = 0.5f),
                                ErumiElevatedSurface.copy(alpha = 0.72f),
                                ErumiBackground
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = padding, vertical = verticalPadding)
                    .statusBarsPadding(),
                verticalArrangement = Arrangement.Bottom
            ) {
                Text(
                    text = "WELCOME TO ERUMI",
                    color = ErumiPrimary,
                    fontSize = welcomeFontSize,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp
                )
                Spacer(modifier = Modifier.height(if (isSmallScreen) 4.dp else 6.dp))
                Text(
                    text = "What Would You Like to",
                    color = ErumiPrimaryText,
                    fontSize = titleFontSize,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Explore?",
                    color = ErumiPrimary,
                    fontSize = titleFontSize,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(if (isSmallScreen) 4.dp else 6.dp))
                Text(
                    text = "Choose your favorite category and start discovering something exciting!",
                    color = ErumiSecondaryText,
                    fontSize = descriptionFontSize,
                    lineHeight = (descriptionFontSize.value + 4).sp
                )
            }
        }
    }
}
