package com.erumi.nativeapp

import com.erumi.nativeapp.core.notifications.InAppNotificationStore
import com.erumi.nativeapp.core.notifications.LibraryUpdateEvaluator
import com.erumi.nativeapp.core.notifications.LibraryUpdateItem
import com.erumi.nativeapp.features.stats.StatsCalculator
import com.erumi.nativeapp.features.stats.StatsMangaHistoryInput
import com.erumi.nativeapp.features.stats.StatsMangaLibraryInput
import com.erumi.nativeapp.features.stats.StatsWatchInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class StatsAndLibraryUpdatesTest {

    @Test
    fun `LibraryUpdateEvaluator detects episode and chapter increases without spamming initial baseline`() {
        assertFalse(LibraryUpdateEvaluator.shouldNotifyEpisodeUpdate(null, 12))
        assertFalse(LibraryUpdateEvaluator.shouldNotifyEpisodeUpdate(12, 12))
        assertFalse(LibraryUpdateEvaluator.shouldNotifyEpisodeUpdate(12, 11))
        assertTrue(LibraryUpdateEvaluator.shouldNotifyEpisodeUpdate(12, 13))

        assertFalse(LibraryUpdateEvaluator.shouldNotifyChapterUpdate(null, 100f))
        assertFalse(LibraryUpdateEvaluator.shouldNotifyChapterUpdate(100f, 100f))
        assertTrue(LibraryUpdateEvaluator.shouldNotifyChapterUpdate(100f, 100.5f))

        assertEquals(12.5f, LibraryUpdateEvaluator.parseChapterBaseline("Chapter 12.5 - Bonus"))
        assertTrue(LibraryUpdateEvaluator.isCheckableAnimeStatus("RELEASING"))
        assertFalse(LibraryUpdateEvaluator.isCheckableAnimeStatus("FINISHED"))
        assertFalse(LibraryUpdateEvaluator.isCheckableAnimeStatus("COMPLETED"))
    }

    @Test
    fun `StatsCalculator aggregates watch time, completion, streaks, genres, and sources`() {
        val tz = TimeZone.getTimeZone("UTC")
        val dayMs = 86_400_000L
        val now = 100L * dayMs + 3_600_000L // Day 100

        val stats = StatsCalculator.compute(
            watchInputs = listOf(
                StatsWatchInput(
                    animeId = "a1",
                    animeTitle = "Frieren",
                    positionMs = 1_300_000L, // ~21m
                    durationMs = 1_400_000L, // >= 85%
                    watchedAtMs = now,
                    genres = listOf("Fantasy", "Adventure")
                ),
                StatsWatchInput(
                    animeId = "a1",
                    animeTitle = "Frieren",
                    positionMs = 500_000L,
                    durationMs = 1_400_000L, // < 85%
                    watchedAtMs = now - dayMs,
                    genres = listOf("Fantasy", "Adventure")
                ),
                StatsWatchInput(
                    animeId = "a2",
                    animeTitle = "Bleach",
                    positionMs = 1_200_000L,
                    durationMs = 1_400_000L,
                    watchedAtMs = now - 5 * dayMs,
                    genres = listOf("Action")
                )
            ),
            animeWatchlistCount = 4,
            readChaptersCount = 42,
            readChapterMangaIds = setOf("m1", "m2"),
            mangaLibrary = listOf(
                StatsMangaLibraryInput("m1", "asurascans", "READING", "MANHWA", listOf("Action", "Fantasy")),
                StatsMangaLibraryInput("m2", "mangadex", "COMPLETED", "MANGA", listOf("Romance")),
                StatsMangaLibraryInput("m3", "asurascans", "READING", "MANHUA", listOf("Action"))
            ),
            mangaHistory = listOf(
                StatsMangaHistoryInput("m1", "asurascans", now - 2 * dayMs)
            ),
            nowMs = now,
            timeZone = tz
        )

        assertEquals(3_000_000L, stats.totalWatchTimeMs)
        assertEquals(3, stats.episodesStarted)
        assertEquals(2, stats.episodesCompleted)
        assertEquals(2, stats.uniqueAnimeWatched)
        assertEquals(4, stats.animeWatchlistCount)
        assertEquals(42, stats.totalChaptersRead)
        assertEquals(2, stats.uniqueMangaRead)
        assertEquals(3, stats.mangaLibraryCount)
        assertEquals(3, stats.currentStreakDays) // Days 98, 99, 100
        assertEquals(3, stats.longestStreakDays)
        assertEquals("Action", stats.topGenres.first().label)
        assertEquals(3, stats.topGenres.first().count)
        assertEquals("AsuraScans", stats.topSources.first().label)
        assertEquals(14, stats.last14Days.size)
        assertEquals(28, stats.heatmap28Days.size)
        assertEquals("50m", StatsCalculator.formatDuration(3_000_000L))
    }

    @Test
    fun `InAppNotificationStore merges, deduplicates, caps, marks read, and formats relative times`() {
        val baseTime = 1_700_000_000_000L
        val firstBatch = listOf(
            LibraryUpdateItem("anime", "anime:1", "Frieren", "Episode 13 available", "Frieren"),
            LibraryUpdateItem("manga", "manga:m1", "Solo Leveling", "Chapter 200 available", "https://example.com/m1")
        )
        val initial = InAppNotificationStore.mergeNewItems(emptyList(), firstBatch, baseTime)
        assertEquals(2, initial.size)
        assertEquals(2, InAppNotificationStore.countUnread(initial))
        // Newest timestamp is first
        assertEquals("Solo Leveling", initial.first().title)

        // Duplicate key+subtitle replaces old entry instead of creating duplicate
        val duplicate = InAppNotificationStore.mergeNewItems(
            existing = initial,
            updates = listOf(LibraryUpdateItem("anime", "anime:1", "Frieren", "Episode 13 available", "Frieren")),
            nowMs = baseTime + 120_000L
        )
        assertEquals(2, duplicate.size)
        assertEquals("Frieren", duplicate.first().title)
        assertEquals(2, InAppNotificationStore.countUnread(duplicate))

        // Mark single item read
        val oneRead = InAppNotificationStore.markRead(duplicate, duplicate.first().id)
        assertEquals(1, InAppNotificationStore.countUnread(oneRead))
        assertTrue(oneRead.first().isRead)

        // Mark all read
        val allRead = InAppNotificationStore.markAllRead(oneRead)
        assertEquals(0, InAppNotificationStore.countUnread(allRead))

        // Bounded cap
        val many = (1..12).map { idx ->
            LibraryUpdateItem("anime", "anime:$idx", "Show $idx", "Episode $idx available", "Show $idx")
        }
        val capped = InAppNotificationStore.mergeNewItems(emptyList(), many, baseTime, maxItems = 5)
        assertEquals(5, capped.size)
        assertEquals("Show 12", capped.first().title)

        // Relative time labels
        assertEquals("Just now", InAppNotificationStore.formatRelativeTime(baseTime, baseTime + 20_000L))
        assertEquals("5m ago", InAppNotificationStore.formatRelativeTime(baseTime, baseTime + 5 * 60_000L))
        assertEquals("3h ago", InAppNotificationStore.formatRelativeTime(baseTime, baseTime + 3 * 3_600_000L))
        assertEquals("2d ago", InAppNotificationStore.formatRelativeTime(baseTime, baseTime + 2 * 86_400_000L))
    }
}
