package com.erumi.nativeapp.features.stats

data class StatDayPoint(
    val dayEpoch: Long,
    val label: String,
    val animeCount: Int,
    val mangaCount: Int
) {
    val total: Int get() = animeCount + mangaCount
}

data class StatBreakdownItem(
    val label: String,
    val count: Int
)

data class TopAnimeStat(
    val animeId: String,
    val title: String,
    val watchTimeMs: Long,
    val episodesCompleted: Int
)

data class StatsWatchInput(
    val animeId: String,
    val animeTitle: String,
    val positionMs: Long,
    val durationMs: Long,
    val watchedAtMs: Long,
    val genres: List<String> = emptyList()
)

data class StatsMangaLibraryInput(
    val mangaId: String,
    val sourceId: String,
    val status: String,
    val contentType: String,
    val genres: List<String> = emptyList()
)

data class StatsMangaHistoryInput(
    val mangaId: String,
    val sourceId: String,
    val openedAtMs: Long
)

data class WatchReadStats(
    val totalWatchTimeMs: Long = 0L,
    val episodesStarted: Int = 0,
    val episodesCompleted: Int = 0,
    val uniqueAnimeWatched: Int = 0,
    val animeWatchlistCount: Int = 0,
    val totalChaptersRead: Int = 0,
    val uniqueMangaRead: Int = 0,
    val mangaLibraryCount: Int = 0,
    val currentStreakDays: Int = 0,
    val longestStreakDays: Int = 0,
    val statusBreakdown: List<StatBreakdownItem> = emptyList(),
    val contentTypeBreakdown: List<StatBreakdownItem> = emptyList(),
    val topGenres: List<StatBreakdownItem> = emptyList(),
    val topSources: List<StatBreakdownItem> = emptyList(),
    val topAnime: List<TopAnimeStat> = emptyList(),
    val last14Days: List<StatDayPoint> = emptyList(),
    val heatmap28Days: List<StatDayPoint> = emptyList()
)
