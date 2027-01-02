package com.erumi.nativeapp

import com.erumi.nativeapp.domain.model.DownloadItem
import com.erumi.nativeapp.domain.model.DownloadStatus
import com.erumi.nativeapp.features.downloads.consolidateAnimeDownloads
import com.erumi.nativeapp.manga.data.repository.deduplicateMangaChapters
import com.erumi.nativeapp.manga.data.repository.parseChapterNumberFromName
import com.erumi.nativeapp.manga.domain.models.MangaChapter
import com.erumi.nativeapp.manga.domain.models.MangaDownloadItem
import com.erumi.nativeapp.manga.domain.models.MangaDownloadStatus
import com.erumi.nativeapp.manga.navigation.MangaScreen
import com.erumi.nativeapp.manga.presentation.downloads.consolidateMangaDownloads
import com.erumi.nativeapp.navigation.Screen
import com.erumi.nativeapp.shared.navigation.NavArgCodec
import com.erumi.nativeapp.shared.navigation.isRouteHidden
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadsConsolidationTest {

    @Test
    fun `deduplicateMangaChapters collapses duplicate chapter 1 preferring downloaded`() {
        val onlineNotDownloaded = MangaChapter(
            id = "asurascans:solo/ch-1",
            mangaId = "manhuaplus:solo",
            sourceId = "asurascans",
            url = "https://asuracomic.net/series/solo/chapter/1",
            name = "Chapter 1",
            number = 1f,
            isDownloaded = false
        )
        val offlineDownloaded = MangaChapter(
            id = "manhuaplus:solo/chapter-1",
            mangaId = "manhuaplus:solo",
            sourceId = "manhuaplus",
            url = "https://manhuaplus.org/manga/solo/chapter-1",
            name = "Chapter 1: Awakening",
            number = 1f,
            isDownloaded = true
        )
        val ch1Point5 = MangaChapter(
            id = "manhuaplus:solo/chapter-1-5",
            mangaId = "manhuaplus:solo",
            sourceId = "manhuaplus",
            url = "https://manhuaplus.org/manga/solo/chapter-1.5",
            name = "Chapter 1.5",
            number = 1.5f,
            isDownloaded = false
        )
        val prologue = MangaChapter(
            id = "manhuaplus:solo/prologue",
            mangaId = "manhuaplus:solo",
            sourceId = "manhuaplus",
            url = "https://manhuaplus.org/manga/solo/prologue",
            name = "Prologue",
            number = null,
            isDownloaded = false
        )

        val result = deduplicateMangaChapters(
            chapters = listOf(onlineNotDownloaded, offlineDownloaded, ch1Point5, prologue),
            preferredSourceId = "asurascans"
        )

        assertEquals(3, result.size)
        val ch1 = result.first { it.number == 1f }
        assertTrue(ch1.isDownloaded)
        assertEquals(offlineDownloaded.id, ch1.id)
        assertTrue(result.any { it.number == 1.5f })
        assertTrue(result.any { it.name == "Prologue" })
    }

    @Test
    fun `consolidateMangaDownloads groups same title across sources, drops cancelled, and sorts chapters`() {
        val items = listOf(
            MangaDownloadItem(
                id = "dl3",
                mangaId = "asurascans:solo",
                sourceId = "asurascans",
                mangaTitle = "Solo Leveling",
                chapterId = "asura-ch-3",
                chapterUrl = "https://asuracomic.net/solo/ch-3",
                chapterName = "Chapter 3",
                coverUrl = "https://example.com/cover.jpg",
                status = MangaDownloadStatus.COMPLETED,
                progress = 100,
                localDir = null,
                error = null,
                createdAt = 300L
            ),
            MangaDownloadItem(
                id = "dl1-dup",
                mangaId = "asurascans:solo",
                sourceId = "asurascans",
                mangaTitle = "solo leveling ",
                chapterId = "asura-ch-1",
                chapterUrl = "https://asuracomic.net/solo/ch-1",
                chapterName = "Chapter 1",
                coverUrl = null,
                status = MangaDownloadStatus.FAILED,
                progress = 0,
                localDir = null,
                error = "Network",
                createdAt = 100L
            ),
            MangaDownloadItem(
                id = "dl1-ok",
                mangaId = "manhuaplus:solo",
                sourceId = "manhuaplus",
                mangaTitle = "Solo Leveling",
                chapterId = "mp-ch-1",
                chapterUrl = "https://manhuaplus.org/solo/ch-1",
                chapterName = "Chapter 1",
                coverUrl = null,
                status = MangaDownloadStatus.COMPLETED,
                progress = 100,
                localDir = null,
                error = null,
                createdAt = 200L
            ),
            MangaDownloadItem(
                id = "dl2-cancelled",
                mangaId = "manhuaplus:solo",
                sourceId = "manhuaplus",
                mangaTitle = "Solo Leveling",
                chapterId = "mp-ch-2",
                chapterUrl = "https://manhuaplus.org/solo/ch-2",
                chapterName = "Chapter 2",
                coverUrl = null,
                status = MangaDownloadStatus.CANCELLED,
                progress = 0,
                localDir = null,
                error = "Cancelled",
                createdAt = 250L
            )
        )

        val groups = consolidateMangaDownloads(items) { 1024L }

        assertEquals(1, groups.size)
        val group = groups.first()
        assertEquals("Solo Leveling", group.mangaTitle)
        assertEquals(2, group.chapters.size)
        assertEquals(2, group.completedCount)
        assertEquals(0, group.failedCount)
        assertEquals(2048L, group.totalBytes)
        assertEquals("mp-ch-1", group.chapters[0].chapterId)
        assertEquals("asura-ch-3", group.chapters[1].chapterId)
    }

    @Test
    fun `consolidateAnimeDownloads merges duplicate episode numbers preferring completed`() {
        val items = listOf(
            DownloadItem(
                id = "id1_1",
                animeId = "id1",
                animeTitle = "Frieren",
                episodeNumber = 1,
                poster = null,
                streamUrl = "https://example.com/1.m3u8",
                localFilePath = null,
                status = DownloadStatus.FAILED,
                progress = 0,
                downloadedBytes = 0L,
                totalBytes = 0L
            ),
            DownloadItem(
                id = "id2_1",
                animeId = "id2",
                animeTitle = "frieren ",
                episodeNumber = 1,
                poster = "https://example.com/poster.jpg",
                streamUrl = "https://example.com/1b.m3u8",
                localFilePath = null,
                status = DownloadStatus.COMPLETED,
                progress = 100,
                downloadedBytes = 50_000L,
                totalBytes = 50_000L
            ),
            DownloadItem(
                id = "id2_2",
                animeId = "id2",
                animeTitle = "Frieren",
                episodeNumber = 2,
                poster = "https://example.com/poster.jpg",
                streamUrl = "https://example.com/2.m3u8",
                localFilePath = null,
                status = DownloadStatus.COMPLETED,
                progress = 100,
                downloadedBytes = 60_000L,
                totalBytes = 60_000L
            )
        )

        val groups = consolidateAnimeDownloads(items)
        assertEquals(1, groups.size)
        val grp = groups.first()
        assertEquals(2, grp.episodes.size)
        assertEquals(2, grp.completedCount)
        assertEquals(110_000L, grp.totalDownloadedBytes)
        assertEquals("id2_1", grp.episodes[0].id)
        assertEquals("id2_2", grp.episodes[1].id)
    }

    @Test
    fun `downloaded manhua routes encode keys and hide bottom bar`() {
        val rawKey = "solo leveling"
        val screenRoute = Screen.DownloadedMangaDetail.createRoute(rawKey)
        val mangaScreenRoute = MangaScreen.DownloadedDetail.createRoute(rawKey)

        assertTrue(screenRoute.startsWith("downloaded_manga_detail/"))
        assertEquals(screenRoute, mangaScreenRoute)
        assertEquals(rawKey, NavArgCodec.decode(screenRoute.removePrefix("downloaded_manga_detail/")))
        assertTrue(isRouteHidden(screenRoute, listOf("downloaded_manga_detail")))
        assertFalse(isRouteHidden("downloads", listOf("downloaded_manga_detail")))
        assertEquals(12.5f, parseChapterNumberFromName("Ch. 12.5 - Fight"))
    }

    @Test
    fun `consolidateMangaDownloads handles blank title fallback and failing sizeResolver`() {
        val items = listOf(
            MangaDownloadItem(
                id = "dl_blank",
                mangaId = "src:123",
                sourceId = "src",
                mangaTitle = "   ",
                chapterId = "ch1",
                chapterUrl = "https://example.com/ch1",
                chapterName = "Chapter 1",
                coverUrl = null,
                status = MangaDownloadStatus.COMPLETED,
                progress = 100,
                localDir = "/nonexistent/dir",
                error = null,
                createdAt = 1L
            ),
            MangaDownloadItem(
                id = "dl_pending",
                mangaId = "src:123",
                sourceId = "src",
                mangaTitle = "   ",
                chapterId = "ch2",
                chapterUrl = "https://example.com/ch2",
                chapterName = "Chapter 2",
                coverUrl = null,
                status = MangaDownloadStatus.PENDING,
                progress = 0,
                localDir = null,
                error = null,
                createdAt = 2L
            )
        )
        val groups = consolidateMangaDownloads(items) { throw IllegalStateException("boom") }
        assertEquals(1, groups.size)
        val grp = groups.first()
        assertEquals("src:123", grp.groupKey)
        assertEquals(0L, grp.totalBytes)
        assertEquals(1, grp.completedCount)
        assertEquals(0, grp.overallProgress)
    }
}
