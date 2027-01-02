package com.erumi.nativeapp.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import com.erumi.nativeapp.shared.navigation.BaseScreen
import com.erumi.nativeapp.shared.navigation.NavArgCodec

sealed class Screen(
    override val route: String,
    override val title: String,
    override val icon: ImageVector? = null
) : BaseScreen(route, title, icon) {
    object Home : Screen("home", "Home", Icons.Rounded.Home)
    object Browse : Screen("anime", "Anime", Icons.Rounded.PlayCircle)
    object Manhua : Screen("manhua", "Manhua", Icons.AutoMirrored.Rounded.MenuBook)
    object Watchlist : Screen("watchlist", "Library", Icons.Rounded.Bookmarks)
    object Settings : Screen("settings", "Settings", Icons.Rounded.Settings)
    object Downloads : Screen("downloads", "Downloads", Icons.Rounded.Download)
    object Search : Screen("search", "Search", Icons.Rounded.Search)
    object History : Screen("history", "History", Icons.Rounded.History)
    object Stats : Screen("stats", "Statistics", Icons.Rounded.Insights)
    object Notifications : Screen("notifications", "Notifications", Icons.Rounded.Notifications)

    object Detail : Screen("detail/{animeTitle}", "Detail") {
        fun createRoute(animeTitle: String): String {
            return "detail/${NavArgCodec.encode(animeTitle)}"
        }
    }

    object DownloadedDetail : Screen("downloaded_detail/{animeTitle}", "Downloaded Detail") {
        fun createRoute(animeTitle: String): String {
            return "downloaded_detail/${NavArgCodec.encode(animeTitle)}"
        }
    }

    object Player : Screen("player/{animeTitle}/{episodeNumber}?resumeTime={resumeTime}&animeId={animeId}&poster={poster}", "Player") {
        fun createRoute(
            animeTitle: String,
            episodeNumber: Int,
            resumeTime: Long = 0L,
            animeId: String? = null,
            poster: String? = null
        ): String {
            val encodedTitle = NavArgCodec.encode(animeTitle)
            val encodedId = NavArgCodec.encode(animeId)
            val encodedPoster = NavArgCodec.encode(poster)
            return "player/$encodedTitle/$episodeNumber?resumeTime=$resumeTime&animeId=$encodedId&poster=$encodedPoster"
        }
    }

    object MangaDetails : Screen("manga_details/{mangaUrl}", "Details") {
        fun createRoute(mangaUrl: String): String {
            return "manga_details/${NavArgCodec.encode(mangaUrl)}"
        }
    }

    object DownloadedMangaDetail : Screen("downloaded_manga_detail/{mangaKey}", "Downloaded Manhua") {
        fun createRoute(mangaKey: String): String {
            return "downloaded_manga_detail/${NavArgCodec.encode(mangaKey)}"
        }
    }

    object MangaReader : Screen(
        "manga_reader/{mangaUrl}/{chapterUrl}/{mangaId}/{title}/{cover}/{chapterId}/{chapterName}/{chapterNumber}?downloadedOnly={downloadedOnly}",
        "Reader"
    ) {
        fun createRoute(
            mangaUrl: String,
            chapterUrl: String,
            mangaId: String,
            title: String,
            cover: String?,
            chapterId: String,
            chapterName: String,
            chapterNumber: Float?,
            downloadedOnly: Boolean = false
        ): String {
            return "manga_reader/${NavArgCodec.encode(mangaUrl)}/${NavArgCodec.encode(chapterUrl)}/${NavArgCodec.encode(mangaId)}/${NavArgCodec.encode(title)}/" +
                "${NavArgCodec.encode(cover)}/${NavArgCodec.encode(chapterId)}/${NavArgCodec.encode(chapterName)}/${chapterNumber ?: -1f}?downloadedOnly=$downloadedOnly"
        }
    }

    companion object {
        val bottomNavItems = listOf(Home, Browse, Manhua, Watchlist, Settings)
    }
}
