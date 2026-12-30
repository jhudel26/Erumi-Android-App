package com.erumi.nativeapp.manga.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.erumi.nativeapp.manga.data.local.ErumiExperience
import com.erumi.nativeapp.manga.presentation.details.MangaDetailsScreen
import com.erumi.nativeapp.manga.presentation.discover.MangaDiscoverScreen
import com.erumi.nativeapp.manga.presentation.downloads.DownloadedMangaDetailScreen
import com.erumi.nativeapp.manga.presentation.downloads.MangaDownloadsScreen
import com.erumi.nativeapp.manga.presentation.history.MangaHistoryScreen
import com.erumi.nativeapp.manga.presentation.home.MangaHomeScreen
import com.erumi.nativeapp.manga.presentation.library.MangaLibraryScreen
import com.erumi.nativeapp.manga.presentation.reader.MangaReaderScreen
import com.erumi.nativeapp.manga.presentation.reader.ReaderArgs
import com.erumi.nativeapp.manga.presentation.search.MangaSearchScreen
import com.erumi.nativeapp.manga.presentation.settings.MangaSettingsScreen
import com.erumi.nativeapp.shared.navigation.BaseNavGraph
import com.erumi.nativeapp.shared.navigation.NavArgCodec
import com.erumi.nativeapp.shared.navigation.erumiEnterTransition
import com.erumi.nativeapp.shared.navigation.erumiExitTransition
import com.erumi.nativeapp.shared.navigation.erumiPopEnterTransition
import com.erumi.nativeapp.shared.navigation.erumiPopExitTransition
import com.erumi.nativeapp.shared.navigation.isRouteHidden
import com.erumi.nativeapp.shared.ui.tour.ErumiTourOverlay
import com.erumi.nativeapp.shared.ui.tour.LocalErumiTourState
import com.erumi.nativeapp.shared.ui.tour.rememberErumiTourState

@Composable
fun MangaNavGraph(
    onSwitchExperience: () -> Unit = {},
    startTourOnLaunch: Boolean = false,
    onTourCompleted: () -> Unit = {}
) {
    val navController = rememberNavController()
    val tourState = rememberErumiTourState(ErumiExperience.MANGA, onCompleted = onTourCompleted)
    val hiddenBottomBarRoutes = remember {
        listOf("manga_reader", "manga_details", "downloaded_manga_detail", "manga_history", "manga_search")
    }

    LaunchedEffect(startTourOnLaunch) {
        if (startTourOnLaunch && !tourState.isActive) {
            tourState.startTour(navController)
        }
    }

    CompositionLocalProvider(LocalErumiTourState provides tourState) {
        Box(modifier = Modifier.fillMaxSize()) {
            BaseNavGraph(
                bottomNavItems = MangaScreen.bottomNavItems,
                navController = navController,
                hideBottomBarRoutes = hiddenBottomBarRoutes
            ) { innerPadding, _, currentRoute ->
                val hideBottomBar = isRouteHidden(currentRoute, hiddenBottomBarRoutes)
                val mangaBottomNavRoutes = remember { MangaScreen.bottomNavItems.map { it.route }.toSet() }

                NavHost(
                    navController = navController,
                    startDestination = MangaScreen.Home.route,
                    modifier = Modifier.padding(bottom = if (hideBottomBar) 0.dp else innerPadding.calculateBottomPadding()),
                    enterTransition = { erumiEnterTransition(mangaBottomNavRoutes) },
                    exitTransition = { erumiExitTransition(mangaBottomNavRoutes) },
                    popEnterTransition = { erumiPopEnterTransition(mangaBottomNavRoutes) },
                    popExitTransition = { erumiPopExitTransition(mangaBottomNavRoutes) }
                ) {
                    // Home
                    composable(MangaScreen.Home.route) {
                        MangaHomeScreen(
                            onMangaClick = { manga ->
                                navController.navigate(MangaScreen.Details.createRoute(manga.url))
                            },
                            onContinueReading = { progress ->
                                navController.navigate(
                                    MangaScreen.Reader.createRoute(
                                        mangaUrl = "",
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
                                navController.navigate(MangaScreen.Details.createRoute(item.mangaId))
                            },
                            onSwitchExperience = onSwitchExperience,
                            onSearchClick = {
                                navController.navigate(MangaScreen.Search.route)
                            },
                            onHistoryClick = {
                                navController.navigate(MangaScreen.History.route)
                            },
                            onSeeAllContinueReading = {
                                navController.navigate(MangaScreen.History.route)
                            },
                            onGoToDownloads = {
                                navController.navigate(MangaScreen.Downloads.route)
                            },
                            onOpenReader = { mangaUrl, chapterUrl, mangaId, title, cover, chapterId, chapterName, chapterNumber ->
                                navController.navigate(
                                    MangaScreen.Reader.createRoute(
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
                            }
                        )
                    }

                    // Discover
                    composable(MangaScreen.Discover.route) {
                        MangaDiscoverScreen(
                            onMangaClick = { manga ->
                                navController.navigate(MangaScreen.Details.createRoute(manga.url))
                            }
                        )
                    }

                    // Search
                    composable(MangaScreen.Search.route) {
                        MangaSearchScreen(
                            onMangaClick = { manga ->
                                navController.navigate(MangaScreen.Details.createRoute(manga.url))
                            },
                            onBackClick = { navController.popBackStack() }
                        )
                    }

                    // Library
                    composable(MangaScreen.Library.route) {
                        MangaLibraryScreen(
                            onOpenManga = { mangaId, _ ->
                                navController.navigate(MangaScreen.Details.createRoute(mangaId))
                            }
                        )
                    }

                    // History
                    composable(MangaScreen.History.route) {
                        MangaHistoryScreen(
                            onOpenManga = { entry ->
                                navController.navigate(MangaScreen.Details.createRoute(entry.mangaId))
                            },
                            onBackClick = { navController.popBackStack() }
                        )
                    }

                    // Downloads
                    composable(MangaScreen.Downloads.route) {
                        MangaDownloadsScreen(
                            onMangaClick = { mangaKey ->
                                navController.navigate(MangaScreen.DownloadedDetail.createRoute(mangaKey))
                            }
                        )
                    }

                    // Downloaded Manhua Detail (Offline Only Chapters)
                    composable(
                        route = MangaScreen.DownloadedDetail.route,
                        arguments = listOf(navArgument("mangaKey") { type = NavType.StringType })
                    ) { backStackEntry ->
                        val decodedKey = NavArgCodec.decode(backStackEntry.arguments?.getString("mangaKey"))

                        DownloadedMangaDetailScreen(
                            mangaKey = decodedKey,
                            onBackClick = { navController.popBackStack() },
                            onReadChapter = { mangaUrl, chapterUrl, mangaId, title, cover, chapterId, chapterName, chapterNumber ->
                                navController.navigate(
                                    MangaScreen.Reader.createRoute(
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
                                navController.navigate(MangaScreen.Details.createRoute(target))
                            }
                        )
                    }

                    // Settings
                    composable(MangaScreen.Settings.route) {
                        MangaSettingsScreen(
                            onSwitchExperience = onSwitchExperience,
                            onReplayTour = {
                                tourState.startTour(navController)
                            }
                        )
                    }

                    // Details
                    composable(
                        route = MangaScreen.Details.route,
                        arguments = listOf(navArgument("mangaUrl") { type = NavType.StringType })
                    ) { backStackEntry ->
                        val decodedUrl = NavArgCodec.decode(backStackEntry.arguments?.getString("mangaUrl"))

                        MangaDetailsScreen(
                            mangaUrlEncoded = decodedUrl,
                            onBack = { navController.popBackStack() },
                            onReadChapter = { resolvedMangaUrl, chapterUrl, mangaId, title, cover, chapterId, chapterName, chapterNumber ->
                                navController.navigate(
                                    MangaScreen.Reader.createRoute(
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

                    // Reader
                    composable(
                        route = MangaScreen.Reader.route,
                        arguments = listOf(
                            navArgument("mangaUrl") { type = NavType.StringType },
                            navArgument("chapterUrl") { type = NavType.StringType },
                            navArgument("mangaId") { type = NavType.StringType },
                            navArgument("title") { type = NavType.StringType },
                            navArgument("cover") { type = NavType.StringType },
                            navArgument("chapterId") { type = NavType.StringType },
                            navArgument("chapterName") { type = NavType.StringType },
                            navArgument("chapterNumber") { type = NavType.FloatType },
                            navArgument("downloadedOnly") {
                                type = NavType.BoolType
                                defaultValue = false
                            }
                        )
                    ) { backStackEntry ->
                        val chapterNumber = backStackEntry.arguments?.getFloat("chapterNumber")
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
                                    navController.navigate(MangaScreen.Details.createRoute(targetManga)) {
                                        popUpTo(MangaScreen.Reader.route) { inclusive = true }
                                    }
                                }
                            },
                            onOpenChapter = { newArgs ->
                                navController.navigate(
                                    MangaScreen.Reader.createRoute(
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
                                    popUpTo(MangaScreen.Reader.route) { inclusive = true }
                                }
                            }
                        )
                    }
                }
            }

            // Spotlight Guided Tour Overlay
            if (tourState.isActive) {
                ErumiTourOverlay(
                    tourState = tourState,
                    navController = navController
                )
            }
        }
    }
}
