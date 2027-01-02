package com.erumi.nativeapp.navigation

import android.app.Application
import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.erumi.nativeapp.ErumiApplication
import com.erumi.nativeapp.domain.model.DownloadStatus
import com.erumi.nativeapp.features.anime_details.DetailScreen
import com.erumi.nativeapp.features.anime_details.DetailViewModel
import com.erumi.nativeapp.features.browse.BrowseScreen
import com.erumi.nativeapp.features.downloads.DownloadedDetailScreen
import com.erumi.nativeapp.features.downloads.DownloadsScreen
import com.erumi.nativeapp.features.history.HistoryScreen
import com.erumi.nativeapp.features.home.HomeScreen
import com.erumi.nativeapp.features.player.PlayerScreen
import com.erumi.nativeapp.features.player.PlayerViewModel
import com.erumi.nativeapp.features.search.SearchScreen
import com.erumi.nativeapp.features.settings.SettingsScreen
import com.erumi.nativeapp.features.settings.SettingsViewModel
import com.erumi.nativeapp.features.watchlist.WatchlistScreen
import com.erumi.nativeapp.manga.presentation.details.MangaDetailsScreen
import com.erumi.nativeapp.manga.presentation.discover.MangaDiscoverScreen
import com.erumi.nativeapp.manga.presentation.downloads.DownloadedMangaDetailScreen
import com.erumi.nativeapp.manga.presentation.reader.MangaReaderScreen
import com.erumi.nativeapp.manga.presentation.reader.ReaderArgs
import com.erumi.nativeapp.shared.navigation.BaseNavGraph
import com.erumi.nativeapp.shared.navigation.NavArgCodec
import com.erumi.nativeapp.shared.navigation.erumiEnterTransition
import com.erumi.nativeapp.shared.navigation.erumiExitTransition
import com.erumi.nativeapp.shared.navigation.erumiPopEnterTransition
import com.erumi.nativeapp.shared.navigation.erumiPopExitTransition
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun ErumiNavGraph(
    onRequestBatteryOptimization: (Intent) -> Unit = {},
    pendingNotification: Pair<String, String>? = null,
    onNotificationHandled: () -> Unit = {}
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val container = remember(context) { ErumiApplication.container(context) }

    val activeDownloadsCount by remember(container) {
        combine(
            container.userLibraryRepository.downloadsFlow,
            container.mangaDownloadManager.observeDownloads()
        ) { animeDownloads, mangaDownloads ->
            val animeActive = animeDownloads.count {
                it.status == DownloadStatus.DOWNLOADING ||
                    it.status == DownloadStatus.PENDING ||
                    it.status == DownloadStatus.QUEUED
            }
            val mangaActive = mangaDownloads.count {
                it.status == DownloadStatus.DOWNLOADING ||
                    it.status == DownloadStatus.PENDING ||
                    it.status == DownloadStatus.QUEUED
            }
            animeActive + mangaActive
        }.distinctUntilChanged()
    }.collectAsState(initial = 0)

    val unreadNotificationsCount by remember(container) {
        container.libraryUpdatePreferences.unreadCountFlow.distinctUntilChanged()
    }.collectAsState(initial = 0)

    val hiddenBottomBarRoutes = remember {
        listOf(
            "player",
            "detail",
            "downloaded_detail",
            "downloaded_manga_detail",
            "history",
            "stats",
            "notifications",
            "search",
            "downloads",
            "manga_details",
            "manga_reader"
        )
    }

    LaunchedEffect(pendingNotification) {
        val (type, target) = pendingNotification ?: return@LaunchedEffect
        if (target.isNotBlank()) {
            when (type) {
                "anime" -> navController.navigate(Screen.Detail.createRoute(target))
                "manga" -> navController.navigate(Screen.MangaDetails.createRoute(target))
            }
        }
        onNotificationHandled()
    }

    fun switchMainTab(route: String) {
        com.erumi.nativeapp.shared.navigation.navigateTopLevelTab(navController, route)
    }

    Box(modifier = Modifier.fillMaxSize()) {
            BaseNavGraph(
                bottomNavItems = Screen.bottomNavItems,
                navController = navController,
                hideBottomBarRoutes = hiddenBottomBarRoutes,
                downloadsBadgeCount = activeDownloadsCount
            ) { _, _, _ ->
                val bottomNavRoutes = remember { Screen.bottomNavItems.map { it.route }.toSet() }

                NavHost(
                    navController = navController,
                    startDestination = Screen.Home.route,
                    modifier = Modifier.fillMaxSize(),
                    enterTransition = { erumiEnterTransition(bottomNavRoutes) },
                    exitTransition = { erumiExitTransition(bottomNavRoutes) },
                    popEnterTransition = { erumiPopEnterTransition(bottomNavRoutes) },
                    popExitTransition = { erumiPopExitTransition(bottomNavRoutes) }
                ) {
                    // 1. Unified Home (Spotlight + Continue + Highlights)
                    composable(Screen.Home.route) {
                        HomeScreen(
                            onAnimeClick = { anime ->
                                navController.navigate(Screen.Detail.createRoute(anime.title))
                            },
                            onResumeWatch = { progress ->
                                navController.navigate(
                                    Screen.Player.createRoute(
                                        animeTitle = progress.animeTitle,
                                        episodeNumber = progress.episodeNumber,
                                        resumeTime = progress.positionMs,
                                        animeId = progress.animeId,
                                        poster = progress.poster
                                    )
                                )
                            },
                            onMangaClick = { manga ->
                                navController.navigate(Screen.MangaDetails.createRoute(manga.url.ifBlank { manga.id }))
                            },
                            onContinueReading = { progress ->
                                navController.navigate(
                                    Screen.MangaReader.createRoute(
                                        mangaUrl = progress.mangaId,
                                        chapterUrl = progress.chapterUrl,
                                        mangaId = progress.mangaId,
                                        title = progress.mangaTitle,
                                        cover = progress.coverUrl,
                                        chapterId = progress.chapterId,
                                        chapterName = progress.chapterName,
                                        chapterNumber = progress.chapterNumber
                                    )
                                )
                            },
                            onLibraryClick = { item ->
                                navController.navigate(Screen.MangaDetails.createRoute(item.mangaId))
                            },
                            onOpenMangaReader = { mangaUrl, chapterUrl, mangaId, title, cover, chapterId, chapterName, chapterNumber ->
                                navController.navigate(
                                    Screen.MangaReader.createRoute(
                                        mangaUrl = mangaUrl,
                                        chapterUrl = chapterUrl,
                                        mangaId = mangaId,
                                        title = title,
                                        cover = cover,
                                        chapterId = chapterId,
                                        chapterName = chapterName,
                                        chapterNumber = chapterNumber
                                    )
                                )
                            },
                            onSeeAllAnime = { switchMainTab(Screen.Browse.route) },
                            onSeeAllManhua = { switchMainTab(Screen.Manhua.route) },
                            onNotificationsClick = { navController.navigate(Screen.Notifications.route) },
                            onHistoryClick = { navController.navigate(Screen.History.route) },
                            onGoToDownloads = { navController.navigate(Screen.Downloads.route) },
                            onSearchClick = { navController.navigate(Screen.Search.route) },
                            activeDownloadsCount = activeDownloadsCount,
                            unreadNotificationsCount = unreadNotificationsCount
                        )
                    }

                    // 2. Dedicated Anime Catalog Tab
                    composable(Screen.Browse.route) {
                        BrowseScreen(
                            onAnimeClick = { anime ->
                                navController.navigate(Screen.Detail.createRoute(anime.title))
                            },
                            onSearchClick = { navController.navigate(Screen.Search.route) }
                        )
                    }

                    // 3. Dedicated Manhua Catalog Tab
                    composable(Screen.Manhua.route) {
                        MangaDiscoverScreen(
                            onMangaClick = { manga ->
                                navController.navigate(Screen.MangaDetails.createRoute(manga.url.ifBlank { manga.id }))
                            },
                            showHeader = true,
                            onSearchClick = { navController.navigate(Screen.Search.route) }
                        )
                    }

                    // Unified Search
                    composable(Screen.Search.route) {
                        SearchScreen(
                            onAnimeClick = { anime ->
                                navController.navigate(Screen.Detail.createRoute(anime.title))
                            },
                            onMangaClick = { manga ->
                                navController.navigate(Screen.MangaDetails.createRoute(manga.url.ifBlank { manga.id }))
                            },
                            onBackClick = { navController.popBackStack() }
                        )
                    }

                    // 4. Unified Library Tab (Anime Watchlist + Manhua Library)
                    composable(Screen.Watchlist.route) {
                        WatchlistScreen(
                            onAnimeClick = { anime ->
                                navController.navigate(Screen.Detail.createRoute(anime.title))
                            },
                            onMangaClick = { mangaId, _ ->
                                navController.navigate(Screen.MangaDetails.createRoute(mangaId))
                            }
                        )
                    }

                    // Unified History
                    composable(Screen.History.route) {
                        HistoryScreen(
                            onBackClick = { navController.popBackStack() },
                            onResumeWatch = { progress ->
                                navController.navigate(
                                    Screen.Player.createRoute(
                                        progress.animeTitle,
                                        progress.episodeNumber,
                                        progress.positionMs,
                                        progress.animeId,
                                        progress.poster
                                    )
                                )
                            },
                            onOpenManga = { entry ->
                                navController.navigate(Screen.MangaDetails.createRoute(entry.mangaId))
                            },
                            onOpenStats = {
                                navController.navigate(Screen.Stats.route)
                            }
                        )
                    }

                    // Watch & Read Statistics
                    composable(Screen.Stats.route) {
                        com.erumi.nativeapp.features.stats.StatsScreen(
                            onBackClick = { navController.popBackStack() }
                        )
                    }

                    // In-app Library Update Notifications Inbox
                    composable(Screen.Notifications.route) {
                        com.erumi.nativeapp.features.notifications.NotificationsScreen(
                            onBackClick = { navController.popBackStack() },
                            onOpenItem = { mediaType, navTarget ->
                                if (navTarget.isNotBlank()) {
                                    when (mediaType) {
                                        "anime" -> navController.navigate(Screen.Detail.createRoute(navTarget))
                                        "manga" -> navController.navigate(Screen.MangaDetails.createRoute(navTarget))
                                    }
                                }
                            },
                            onOpenSettings = { switchMainTab(Screen.Settings.route) }
                        )
                    }

                    // Unified Downloads
                    composable(Screen.Downloads.route) {
                        DownloadsScreen(
                            onAnimeClick = { animeTitle ->
                                navController.navigate(Screen.DownloadedDetail.createRoute(animeTitle))
                            },
                            onMangaClick = { mangaKey ->
                                navController.navigate(Screen.DownloadedMangaDetail.createRoute(mangaKey))
                            },
                            onBackClick = { navController.popBackStack() }
                        )
                    }

                    // Downloaded Manhua Detail (Offline Only Chapters)
                    composable(
                        route = Screen.DownloadedMangaDetail.route,
                        arguments = listOf(navArgument("mangaKey") { type = NavType.StringType })
                    ) { backStackEntry ->
                        val decodedKey = NavArgCodec.decode(backStackEntry.arguments?.getString("mangaKey"))

                        DownloadedMangaDetailScreen(
                            mangaKey = decodedKey,
                            onBackClick = { navController.popBackStack() },
                            onReadChapter = { mangaUrl, chapterUrl, mangaId, title, cover, chapterId, chapterName, chapterNumber ->
                                navController.navigate(
                                    Screen.MangaReader.createRoute(
                                        mangaUrl = mangaUrl,
                                        chapterUrl = chapterUrl,
                                        mangaId = mangaId,
                                        title = title,
                                        cover = cover,
                                        chapterId = chapterId,
                                        chapterName = chapterName,
                                        chapterNumber = chapterNumber,
                                        downloadedOnly = true
                                    )
                                )
                            },
                            onViewOnlineDetails = { target ->
                                navController.navigate(Screen.MangaDetails.createRoute(target))
                            }
                        )
                    }

                    // Downloaded Anime Detail (Offline Only Episodes)
                    composable(
                        route = Screen.DownloadedDetail.route,
                        arguments = listOf(navArgument("animeTitle") { type = NavType.StringType })
                    ) { backStackEntry ->
                        val encodedTitle = backStackEntry.arguments?.getString("animeTitle").orEmpty()
                        val decodedTitle = NavArgCodec.decode(encodedTitle)

                        DownloadedDetailScreen(
                            animeTitle = decodedTitle,
                            onBackClick = { navController.popBackStack() },
                            onPlayEpisode = { title, ep, resumeMs, animeId, poster ->
                                navController.navigate(Screen.Player.createRoute(title, ep, resumeMs, animeId, poster))
                            },
                            onViewOnlineDetails = { title ->
                                navController.navigate(Screen.Detail.createRoute(title))
                            }
                        )
                    }

                    // Unified Settings
                    composable(Screen.Settings.route) {
                        val settingsViewModel: SettingsViewModel = viewModel()
                        SettingsScreen(
                            viewModel = settingsViewModel,
                            onRequestBatteryOptimization = onRequestBatteryOptimization,
                            onOpenStats = {
                                navController.navigate(Screen.Stats.route)
                            }
                        )
                    }

                    // Anime Detail
                    composable(
                        route = Screen.Detail.route,
                        arguments = listOf(navArgument("animeTitle") { type = NavType.StringType })
                    ) { backStackEntry ->
                        val encodedTitle = backStackEntry.arguments?.getString("animeTitle").orEmpty()
                        val decodedTitle = NavArgCodec.decode(encodedTitle)
                        val app = context.applicationContext as Application
                        val detailViewModel: DetailViewModel = viewModel(
                            viewModelStoreOwner = backStackEntry,
                            key = "detail_$decodedTitle",
                            factory = object : ViewModelProvider.Factory {
                                @Suppress("UNCHECKED_CAST")
                                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                                    return DetailViewModel(app, decodedTitle) as T
                                }
                            }
                        )

                        DetailScreen(
                            animeTitle = decodedTitle,
                            onBackClick = { navController.popBackStack() },
                            onPlayEpisode = { title, ep, resumeMs, animeId, poster ->
                                navController.navigate(Screen.Player.createRoute(title, ep, resumeMs, animeId, poster))
                            },
                            onRelationClick = { relationTitle ->
                                navController.navigate(Screen.Detail.createRoute(relationTitle))
                            },
                            viewModel = detailViewModel
                        )
                    }

                    // Anime Video Player
                    composable(
                        route = Screen.Player.route,
                        arguments = listOf(
                            navArgument("animeTitle") { type = NavType.StringType },
                            navArgument("episodeNumber") { type = NavType.IntType },
                            navArgument("resumeTime") {
                                type = NavType.LongType
                                defaultValue = 0L
                            },
                            navArgument("animeId") {
                                type = NavType.StringType
                                defaultValue = ""
                            },
                            navArgument("poster") {
                                type = NavType.StringType
                                defaultValue = ""
                            }
                        )
                    ) { backStackEntry ->
                        val decodedTitle = NavArgCodec.decode(backStackEntry.arguments?.getString("animeTitle"))
                        val episodeNumber = backStackEntry.arguments?.getInt("episodeNumber") ?: 1
                        val resumeTime = backStackEntry.arguments?.getLong("resumeTime") ?: 0L
                        val decodedId = NavArgCodec.decode(backStackEntry.arguments?.getString("animeId"))
                            .ifBlank { null }
                        val decodedPoster = NavArgCodec.decode(backStackEntry.arguments?.getString("poster"))
                            .ifBlank { null }

                        val app = context.applicationContext as Application
                        val playerViewModel: PlayerViewModel = viewModel(
                            viewModelStoreOwner = backStackEntry,
                            key = "player_${decodedTitle}_${episodeNumber}_${decodedId.orEmpty()}",
                            factory = object : ViewModelProvider.Factory {
                                @Suppress("UNCHECKED_CAST")
                                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                                    return PlayerViewModel(app, decodedTitle, episodeNumber, resumeTime, decodedId, decodedPoster) as T
                                }
                            }
                        )

                        PlayerScreen(
                            onBackClick = { navController.popBackStack() },
                            viewModel = playerViewModel
                        )
                    }

                    // Manhua / Manga Details
                    composable(
                        route = Screen.MangaDetails.route,
                        arguments = listOf(navArgument("mangaUrl") { type = NavType.StringType })
                    ) { backStackEntry ->
                        val decodedUrl = NavArgCodec.decode(backStackEntry.arguments?.getString("mangaUrl"))
                        MangaDetailsScreen(
                            mangaUrlEncoded = decodedUrl,
                            onBack = { navController.popBackStack() },
                            onReadChapter = { resolvedMangaUrl, chapterUrl, mangaId, title, cover, chapterId, chapterName, chapterNumber ->
                                navController.navigate(
                                    Screen.MangaReader.createRoute(
                                        mangaUrl = resolvedMangaUrl.ifBlank { decodedUrl },
                                        chapterUrl = chapterUrl,
                                        mangaId = mangaId,
                                        title = title,
                                        cover = cover,
                                        chapterId = chapterId,
                                        chapterName = chapterName,
                                        chapterNumber = chapterNumber
                                    )
                                )
                            }
                        )
                    }

                    // Manhua / Manga Reader (reverted original untouched)
                    composable(
                        route = Screen.MangaReader.route,
                        arguments = listOf(
                            navArgument("mangaUrl") { type = NavType.StringType },
                            navArgument("chapterUrl") { type = NavType.StringType },
                            navArgument("mangaId") { type = NavType.StringType },
                            navArgument("title") { type = NavType.StringType },
                            navArgument("cover") { type = NavType.StringType },
                            navArgument("chapterId") { type = NavType.StringType },
                            navArgument("chapterName") { type = NavType.StringType },
                            navArgument("chapterNumber") { type = NavType.StringType },
                            navArgument("downloadedOnly") {
                                type = NavType.BoolType
                                defaultValue = false
                            }
                        )
                    ) { backStackEntry ->
                        val chapterNumber = backStackEntry.arguments?.getString("chapterNumber")
                            ?.toFloatOrNull()
                            ?.takeIf { it >= 0f }
                        val downloadedOnly = backStackEntry.arguments?.getBoolean("downloadedOnly") ?: false

                        val args = ReaderArgs(
                            mangaUrl = NavArgCodec.decode(backStackEntry.arguments?.getString("mangaUrl")),
                            chapterUrl = NavArgCodec.decode(backStackEntry.arguments?.getString("chapterUrl")),
                            mangaId = NavArgCodec.decode(backStackEntry.arguments?.getString("mangaId")),
                            title = NavArgCodec.decode(backStackEntry.arguments?.getString("title")),
                            coverUrl = NavArgCodec.decode(backStackEntry.arguments?.getString("cover")).ifBlank { null },
                            chapterId = NavArgCodec.decode(backStackEntry.arguments?.getString("chapterId")),
                            chapterName = NavArgCodec.decode(backStackEntry.arguments?.getString("chapterName")),
                            chapterNumber = chapterNumber,
                            downloadedOnly = downloadedOnly
                        )

                        MangaReaderScreen(
                            argsEncoded = args,
                            onBack = {
                                if (!navController.popBackStack()) {
                                    val targetManga = if (args.mangaUrl.isNotBlank()) args.mangaUrl else args.mangaId
                                    navController.navigate(Screen.MangaDetails.createRoute(targetManga)) {
                                        popUpTo(Screen.MangaReader.route) { inclusive = true }
                                    }
                                }
                            },
                            onOpenChapter = { newArgs ->
                                navController.navigate(
                                    Screen.MangaReader.createRoute(
                                        mangaUrl = newArgs.mangaUrl,
                                        chapterUrl = newArgs.chapterUrl,
                                        mangaId = newArgs.mangaId,
                                        title = newArgs.title,
                                        cover = newArgs.coverUrl,
                                        chapterId = newArgs.chapterId,
                                        chapterName = newArgs.chapterName,
                                        chapterNumber = newArgs.chapterNumber,
                                        downloadedOnly = newArgs.downloadedOnly
                                    )
                                ) {
                                    popUpTo(Screen.MangaReader.route) { inclusive = true }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
