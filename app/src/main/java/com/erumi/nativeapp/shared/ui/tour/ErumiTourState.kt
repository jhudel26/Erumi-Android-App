package com.erumi.nativeapp.shared.ui.tour

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.navigation.NavController
import com.erumi.nativeapp.manga.data.local.ErumiExperience
import com.erumi.nativeapp.manga.navigation.MangaScreen
import com.erumi.nativeapp.navigation.Screen

enum class TourTargetKey {
    HOME_SEARCH,
    HOME_SWITCH,
    // Anime Settings
    ANIME_SETTINGS_PLAYBACK,
    ANIME_SETTINGS_DOWNLOADS,
    ANIME_SETTINGS_EXPERIENCE,
    ANIME_SETTINGS_STORAGE,
    // Manga Settings
    MANGA_SETTINGS_READER,
    MANGA_SETTINGS_SOURCE,
    MANGA_SETTINGS_DOWNLOADS,
    MANGA_SETTINGS_EXPERIENCE,
    MANGA_SETTINGS_STORAGE
}

enum class ErumiTourStep(
    val experience: ErumiExperience,
    val stepIndex: Int,
    val totalSteps: Int,
    val section: String,
    val title: String,
    val description: String,
    val targetKey: TourTargetKey?
) {
    // --- UNIFIED TOUR ---
    ANIME_WELCOME(
        experience = ErumiExperience.ANIME,
        stepIndex = 0,
        totalSteps = 7,
        section = "Welcome",
        title = "Welcome to Erumi 2.0",
        description = "Stream HD anime and read manhua, manhwa, and manga in one unified app — with Dark Cinema & Pure OLED themes, offline downloads, and smart resume.",
        targetKey = null
    ),
    ANIME_HOME_SEARCH(
        experience = ErumiExperience.ANIME,
        stepIndex = 1,
        totalSteps = 7,
        section = "Home",
        title = "Unified Search",
        description = "Search both anime and manhua in one bar with instant filtering, pagination, and recent search history.",
        targetKey = TourTargetKey.HOME_SEARCH
    ),
    ANIME_HOME_SWITCH(
        experience = ErumiExperience.ANIME,
        stepIndex = 2,
        totalSteps = 7,
        section = "Navigation",
        title = "Floating Navigation Bar",
        description = "Switch effortlessly between your unified Home feed, Anime catalog, Manhua catalog, Library, and Settings.",
        targetKey = TourTargetKey.HOME_SWITCH
    ),
    ANIME_SETTINGS_EXPERIENCE(
        experience = ErumiExperience.ANIME,
        stepIndex = 3,
        totalSteps = 7,
        section = "Settings",
        title = "Dark Cinema & OLED Black",
        description = "Switch live anytime between Deep Obsidian Dark Cinema and True #000000 OLED Black color surfaces.",
        targetKey = TourTargetKey.ANIME_SETTINGS_EXPERIENCE
    ),
    ANIME_SETTINGS_PLAYBACK(
        experience = ErumiExperience.ANIME,
        stepIndex = 4,
        totalSteps = 7,
        section = "Settings",
        title = "Anime Playback Controls",
        description = "Choose default resolution, Sub or Dub audio, subtitle language, auto-play next episode, and skip-intro timing.",
        targetKey = TourTargetKey.ANIME_SETTINGS_PLAYBACK
    ),
    ANIME_SETTINGS_READER(
        experience = ErumiExperience.ANIME,
        stepIndex = 5,
        totalSteps = 7,
        section = "Settings",
        title = "Manhua Catalog & Reader",
        description = "Pick your manhua catalog source, switch vertical webtoon or horizontal paging, and tune image scaling & auto-save.",
        targetKey = TourTargetKey.MANGA_SETTINGS_READER
    ),
    ANIME_SETTINGS_DOWNLOADS(
        experience = ErumiExperience.ANIME,
        stepIndex = 6,
        totalSteps = 7,
        section = "Settings",
        title = "Offline Downloads",
        description = "Enable Wi-Fi only downloads and allow unrestricted background activity so episodes and chapters finish reliably.",
        targetKey = TourTargetKey.ANIME_SETTINGS_DOWNLOADS
    ),
    ANIME_SETTINGS_STORAGE(
        experience = ErumiExperience.ANIME,
        stepIndex = 7,
        totalSteps = 7,
        section = "Settings",
        title = "Storage & Tour Replay",
        description = "Clear cached artwork or reading history anytime, check for newer app releases, or replay this walkthrough.",
        targetKey = TourTargetKey.ANIME_SETTINGS_STORAGE
    ),

    // --- MANGA TOUR ---
    MANGA_WELCOME(
        experience = ErumiExperience.MANGA,
        stepIndex = 0,
        totalSteps = 6,
        section = "Welcome",
        title = "Welcome to Erumi Manhua",
        description = "Read thousands of chapters across top webtoon & manga sources, customize your vertical/horizontal reader, and download chapters for offline reading.\n\nTake a quick guided tour to explore search, experience switching, and reader settings!",
        targetKey = null
    ),
    MANGA_HOME_SEARCH(
        experience = ErumiExperience.MANGA,
        stepIndex = 1,
        totalSteps = 6,
        section = "Home",
        title = "Search Manga & Manhua",
        description = "Search across integrated catalogs for webtoons, manhua, and manga titles, or browse popular and trending series.",
        targetKey = TourTargetKey.HOME_SEARCH
    ),
    MANGA_HOME_SWITCH(
        experience = ErumiExperience.MANGA,
        stepIndex = 2,
        totalSteps = 6,
        section = "Home",
        title = "Switch Experience",
        description = "Tap this switch icon at the top of the screen anytime to instantly switch back to Anime streaming!",
        targetKey = TourTargetKey.HOME_SWITCH
    ),
    MANGA_SETTINGS_READER(
        experience = ErumiExperience.MANGA,
        stepIndex = 3,
        totalSteps = 6,
        section = "Settings",
        title = "Reader Settings",
        description = "Configure your reader: choose Vertical Webtoon scrolling or Horizontal pager, reading direction (LTR or RTL Manga), and double-tap gestures to toggle controls.",
        targetKey = TourTargetKey.MANGA_SETTINGS_READER
    ),
    MANGA_SETTINGS_DOWNLOADS(
        experience = ErumiExperience.MANGA,
        stepIndex = 4,
        totalSteps = 6,
        section = "Settings",
        title = "Offline Downloads",
        description = "Download manga and manhua chapters for offline reading on the go, with Wi-Fi only protection to save your mobile data.",
        targetKey = TourTargetKey.MANGA_SETTINGS_DOWNLOADS
    ),
    MANGA_SETTINGS_EXPERIENCE(
        experience = ErumiExperience.MANGA,
        stepIndex = 5,
        totalSteps = 6,
        section = "Settings",
        title = "Switch to Anime in Settings",
        description = "You can also switch over to Anime streaming right here inside Settings whenever you want to watch anime!",
        targetKey = TourTargetKey.MANGA_SETTINGS_EXPERIENCE
    ),
    MANGA_SETTINGS_STORAGE(
        experience = ErumiExperience.MANGA,
        stepIndex = 6,
        totalSteps = 6,
        section = "Settings",
        title = "Storage & Tour Replay",
        description = "Clear reading history anytime to free up storage space. You can also replay this guided tour whenever you need from Help & Tutorial!",
        targetKey = TourTargetKey.MANGA_SETTINGS_STORAGE
    )
}

class ErumiTourState(
    val experience: ErumiExperience,
    private val onCompletedCallback: () -> Unit
) {
    var currentStep by mutableStateOf<ErumiTourStep?>(null)
        private set

    val targets = mutableStateMapOf<TourTargetKey, Rect>()

    val isActive: Boolean
        get() = currentStep != null

    fun registerTarget(key: TourTargetKey, rect: Rect) {
        targets[key] = rect
    }

    fun startTour(navController: NavController? = null) {
        val homeRoute = if (experience == ErumiExperience.ANIME) Screen.Home.route else MangaScreen.Home.route
        if (navController != null && navController.currentDestination?.route != homeRoute) {
            navController.navigate(homeRoute) {
                popUpTo(homeRoute) { inclusive = false }
                launchSingleTop = true
            }
        }
        currentStep = if (experience == ErumiExperience.ANIME) ErumiTourStep.ANIME_WELCOME else ErumiTourStep.MANGA_WELCOME
    }

    fun next(navController: NavController) {
        val nextStep = when (currentStep) {
            // Unified Tour Flow
            ErumiTourStep.ANIME_WELCOME -> ErumiTourStep.ANIME_HOME_SEARCH
            ErumiTourStep.ANIME_HOME_SEARCH -> ErumiTourStep.ANIME_HOME_SWITCH
            ErumiTourStep.ANIME_HOME_SWITCH -> {
                navController.navigate(Screen.Settings.route) {
                    launchSingleTop = true
                }
                ErumiTourStep.ANIME_SETTINGS_EXPERIENCE
            }
            ErumiTourStep.ANIME_SETTINGS_EXPERIENCE -> ErumiTourStep.ANIME_SETTINGS_PLAYBACK
            ErumiTourStep.ANIME_SETTINGS_PLAYBACK -> ErumiTourStep.ANIME_SETTINGS_READER
            ErumiTourStep.ANIME_SETTINGS_READER -> ErumiTourStep.ANIME_SETTINGS_DOWNLOADS
            ErumiTourStep.ANIME_SETTINGS_DOWNLOADS -> ErumiTourStep.ANIME_SETTINGS_STORAGE
            ErumiTourStep.ANIME_SETTINGS_STORAGE -> {
                finish(navController)
                null
            }

            // Manga flow
            ErumiTourStep.MANGA_WELCOME -> ErumiTourStep.MANGA_HOME_SEARCH
            ErumiTourStep.MANGA_HOME_SEARCH -> ErumiTourStep.MANGA_HOME_SWITCH
            ErumiTourStep.MANGA_HOME_SWITCH -> {
                navController.navigate(MangaScreen.Settings.route)
                ErumiTourStep.MANGA_SETTINGS_READER
            }
            ErumiTourStep.MANGA_SETTINGS_READER -> ErumiTourStep.MANGA_SETTINGS_DOWNLOADS
            ErumiTourStep.MANGA_SETTINGS_DOWNLOADS -> ErumiTourStep.MANGA_SETTINGS_EXPERIENCE
            ErumiTourStep.MANGA_SETTINGS_EXPERIENCE -> ErumiTourStep.MANGA_SETTINGS_STORAGE
            ErumiTourStep.MANGA_SETTINGS_STORAGE -> {
                finish(navController)
                null
            }
            null -> null
        }
        currentStep = nextStep
    }

    fun previous(navController: NavController) {
        val prevStep = when (currentStep) {
            // Unified Tour Flow
            ErumiTourStep.ANIME_HOME_SWITCH -> ErumiTourStep.ANIME_HOME_SEARCH
            ErumiTourStep.ANIME_SETTINGS_EXPERIENCE -> {
                navController.popBackStack(Screen.Home.route, false)
                ErumiTourStep.ANIME_HOME_SWITCH
            }
            ErumiTourStep.ANIME_SETTINGS_PLAYBACK -> ErumiTourStep.ANIME_SETTINGS_EXPERIENCE
            ErumiTourStep.ANIME_SETTINGS_READER -> ErumiTourStep.ANIME_SETTINGS_PLAYBACK
            ErumiTourStep.ANIME_SETTINGS_DOWNLOADS -> ErumiTourStep.ANIME_SETTINGS_READER
            ErumiTourStep.ANIME_SETTINGS_STORAGE -> ErumiTourStep.ANIME_SETTINGS_DOWNLOADS

            // Manga flow
            ErumiTourStep.MANGA_HOME_SWITCH -> ErumiTourStep.MANGA_HOME_SEARCH
            ErumiTourStep.MANGA_SETTINGS_READER -> {
                navController.popBackStack(MangaScreen.Home.route, false)
                ErumiTourStep.MANGA_HOME_SWITCH
            }
            ErumiTourStep.MANGA_SETTINGS_DOWNLOADS -> ErumiTourStep.MANGA_SETTINGS_READER
            ErumiTourStep.MANGA_SETTINGS_EXPERIENCE -> ErumiTourStep.MANGA_SETTINGS_DOWNLOADS
            ErumiTourStep.MANGA_SETTINGS_STORAGE -> ErumiTourStep.MANGA_SETTINGS_EXPERIENCE

            else -> null
        }
        if (prevStep != null) {
            currentStep = prevStep
        }
    }

    fun skip(navController: NavController) {
        finish(navController)
    }

    fun finish(navController: NavController) {
        currentStep = null
        targets.clear()
        val homeRoute = if (experience == ErumiExperience.ANIME) Screen.Home.route else MangaScreen.Home.route
        if (navController.currentDestination?.route != homeRoute) {
            navController.navigate(homeRoute) {
                popUpTo(homeRoute) { inclusive = false }
                launchSingleTop = true
            }
        }
        onCompletedCallback()
    }
}

val LocalErumiTourState = compositionLocalOf<ErumiTourState?> { null }

@Composable
fun rememberErumiTourState(
    experience: ErumiExperience,
    onCompleted: () -> Unit = {}
): ErumiTourState {
    val latestOnCompleted by rememberUpdatedState(onCompleted)
    return remember(experience) { ErumiTourState(experience) { latestOnCompleted() } }
}

@Composable
fun Modifier.tourHighlight(key: TourTargetKey): Modifier {
    val tourState = LocalErumiTourState.current ?: return this
    DisposableEffect(tourState, key) {
        onDispose {
            tourState.targets.remove(key)
        }
    }
    return this.onGloballyPositioned { coordinates ->
        if (coordinates.isAttached) {
            tourState.registerTarget(key, coordinates.boundsInWindow())
        }
    }
}
