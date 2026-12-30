package com.erumi.nativeapp.manga.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import com.erumi.nativeapp.shared.navigation.BaseScreen
import com.erumi.nativeapp.shared.navigation.NavArgCodec

sealed class MangaScreen(
    override val route: String,
    override val title: String,
    override val icon: ImageVector? = null
) : BaseScreen(route, title, icon) {
    data object Home : MangaScreen("manga_home", "Home", Icons.Default.Home)
    data object Discover : MangaScreen("manga_discover", "Discover", Icons.Default.Explore)
    data object Search : MangaScreen("manga_search", "Search", Icons.Default.Search)
    data object Library : MangaScreen("manga_library", "Library",
        Icons.AutoMirrored.Filled.LibraryBooks
    )
    data object History : MangaScreen("manga_history", "History", Icons.Default.History)
    data object Downloads : MangaScreen("manga_downloads", "Downloads", Icons.Default.Download)
    data object Settings : MangaScreen("manga_settings", "Settings", Icons.Default.Settings)

    data object Details : MangaScreen("manga_details/{mangaUrl}", "Details") {
        fun createRoute(mangaUrl: String): String {
            return "manga_details/${NavArgCodec.encode(mangaUrl)}"
        }
    }

    data object DownloadedDetail : MangaScreen("downloaded_manga_detail/{mangaKey}", "Downloaded Manhua") {
        fun createRoute(mangaKey: String): String {
            return "downloaded_manga_detail/${NavArgCodec.encode(mangaKey)}"
        }
    }

    data object Reader : MangaScreen(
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
        val bottomNavItems = listOf(Home, Discover, Library, Downloads, Settings)
    }
}
