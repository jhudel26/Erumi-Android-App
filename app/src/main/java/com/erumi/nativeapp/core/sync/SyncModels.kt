package com.erumi.nativeapp.core.sync

import androidx.annotation.Keep

@Keep
data class SyncInfoResponse(
    val success: Boolean = false,
    val app: String? = null,
    val version: String? = null,
    val syncVersion: Int = 1,
    val enabled: Boolean = true,
    val requirePairingCode: Boolean = true,
    val lastSyncAt: Long = 0L,
    val lastSyncDevice: String? = null,
    val serverTime: Long = 0L,
    val error: String? = null
)

@Keep
data class SyncRequest(
    val deviceName: String,
    val animeLibrary: List<SyncAnimeLibraryItem> = emptyList(),
    val animeHistory: List<SyncAnimeHistoryItem> = emptyList(),
    val mangaLibrary: List<SyncMangaLibraryItem> = emptyList(),
    val mangaHistory: List<SyncMangaHistoryItem> = emptyList(),
    val mangaReadChapters: Map<String, List<String>> = emptyMap()
)

@Keep
data class SyncResponse(
    val success: Boolean = false,
    val syncVersion: Int = 1,
    val mergedAt: Long = 0L,
    val stats: SyncStats? = null,
    val data: SyncData? = null,
    val error: String? = null
)

@Keep
data class SyncStats(
    val animeLibraryCount: Int = 0,
    val animeHistoryCount: Int = 0,
    val mangaLibraryCount: Int = 0,
    val mangaHistoryCount: Int = 0,
    val mangaReadChaptersCount: Int = 0
)

@Keep
data class SyncData(
    val animeLibrary: List<SyncAnimeLibraryItem>? = null,
    val animeHistory: List<SyncAnimeHistoryItem>? = null,
    val mangaLibrary: List<SyncMangaLibraryItem>? = null,
    val mangaHistory: List<SyncMangaHistoryItem>? = null,
    val mangaReadChapters: Map<String, List<String>>? = null
)

@Keep
data class SyncAnimeLibraryItem(
    val animeId: String? = null,
    val title: String = "",
    val normalizedTitle: String? = null,
    val poster: String? = null,
    val banner: String? = null,
    val releaseYear: Int? = null,
    val score: Double? = null,
    val status: String? = null,
    val format: String? = null,
    val addedAt: Long = 0L
)

@Keep
data class SyncAnimeHistoryItem(
    val animeId: String? = null,
    val animeTitle: String = "",
    val normalizedTitle: String? = null,
    val poster: String? = null,
    val releaseYear: Int? = null,
    val episodeNumber: Int = 1,
    val episodeIndex: Int = 0,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val percent: Int = 0,
    val updatedAt: Long = 0L
)

@Keep
data class SyncMangaLibraryItem(
    val mangaId: String? = null,
    val sourceId: String = "",
    val sourceName: String? = null,
    val url: String = "",
    val title: String = "",
    val coverUrl: String? = null,
    val contentType: String = "MANHUA",
    val status: String = "READING",
    val latestChapter: String? = null,
    val addedAt: Long = 0L,
    val updatedAt: Long = 0L
)

@Keep
data class SyncMangaHistoryItem(
    val mangaId: String? = null,
    val sourceId: String = "",
    val sourceName: String? = null,
    val url: String = "",
    val title: String = "",
    val coverUrl: String? = null,
    val contentType: String = "MANHUA",
    val chapterId: String? = null,
    val chapterUrl: String = "",
    val chapterName: String = "",
    val chapterNumber: Float? = null,
    val pageIndex: Int = 0,
    val pageOffsetRatio: Float = 0f,
    val pageCount: Int = 0,
    val scrollRatio: Float = 0f,
    val percentage: Float = 0f,
    val readingMode: String? = null,
    val updatedAt: Long = 0L
)
