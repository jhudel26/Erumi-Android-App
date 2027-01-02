package com.erumi.nativeapp.features.stats

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object StatsCalculator {
    private const val COMPLETION_THRESHOLD = 0.85f
    private const val MS_PER_DAY = 86_400_000L

    fun compute(
        watchInputs: List<StatsWatchInput>,
        animeWatchlistCount: Int,
        readChaptersCount: Int,
        readChapterMangaIds: Set<String>,
        mangaLibrary: List<StatsMangaLibraryInput>,
        mangaHistory: List<StatsMangaHistoryInput>,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): WatchReadStats {
        val totalWatchTimeMs = watchInputs.sumOf { it.positionMs.coerceAtLeast(0L) }
        val episodesStarted = watchInputs.size
        val episodesCompleted = watchInputs.count {
            it.durationMs > 0L && (it.positionMs.toFloat() / it.durationMs.toFloat()) >= COMPLETION_THRESHOLD
        }
        val uniqueAnimeWatched = watchInputs.map { it.animeId }.toSet().size

        val uniqueMangaRead = (readChapterMangaIds + mangaHistory.map { it.mangaId }).toSet().size

        // Day bucketing in local timezone
        val todayDay = localDayIndex(nowMs, timeZone)
        val animeByDay = HashMap<Long, Int>()
        val mangaByDay = HashMap<Long, Int>()
        val activeDays = HashSet<Long>()

        watchInputs.forEach { w ->
            if (w.watchedAtMs > 0L) {
                val day = localDayIndex(w.watchedAtMs, timeZone)
                animeByDay[day] = (animeByDay[day] ?: 0) + 1
                activeDays.add(day)
            }
        }
        mangaHistory.forEach { m ->
            if (m.openedAtMs > 0L) {
                val day = localDayIndex(m.openedAtMs, timeZone)
                mangaByDay[day] = (mangaByDay[day] ?: 0) + 1
                activeDays.add(day)
            }
        }

        val (currentStreak, longestStreak) = computeStreaks(activeDays, todayDay)

        val dayFormatter = SimpleDateFormat("E", Locale.US).apply { this.timeZone = timeZone }
        val last28 = (27 downTo 0).map { daysAgo ->
            val day = todayDay - daysAgo
            val approxMs = nowMs - (daysAgo * MS_PER_DAY)
            val label = dayFormatter.format(Date(approxMs)).take(1)
            StatDayPoint(
                dayEpoch = day,
                label = label,
                animeCount = animeByDay[day] ?: 0,
                mangaCount = mangaByDay[day] ?: 0
            )
        }
        val last14 = last28.takeLast(14)

        // Status breakdown (manga library)
        val statusOrder = listOf("READING", "COMPLETED", "ON_HOLD", "PLAN_TO_READ", "DROPPED")
        val statusCounts = mangaLibrary.groupingBy { it.status.uppercase(Locale.US) }.eachCount()
        val statusBreakdown = statusOrder.mapNotNull { key ->
            val count = statusCounts[key] ?: 0
            if (count > 0) StatBreakdownItem(formatStatusLabel(key), count) else null
        }

        // Content type breakdown
        val typeCounts = mangaLibrary.groupingBy { it.contentType.uppercase(Locale.US) }.eachCount()
        val contentTypeBreakdown = typeCounts.entries
            .filter { it.value > 0 }
            .sortedByDescending { it.value }
            .map { StatBreakdownItem(formatTypeLabel(it.key), it.value) }

        // Top genres (unique anime watched + manga library)
        val genreCounts = HashMap<String, Int>()
        val seenAnimeGenres = HashSet<String>()
        watchInputs.forEach { w ->
            if (seenAnimeGenres.add(w.animeId)) {
                w.genres.forEach { g ->
                    val clean = g.trim()
                    if (clean.isNotEmpty()) genreCounts[clean] = (genreCounts[clean] ?: 0) + 1
                }
            }
        }
        mangaLibrary.forEach { m ->
            m.genres.forEach { g ->
                val clean = g.trim()
                if (clean.isNotEmpty()) genreCounts[clean] = (genreCounts[clean] ?: 0) + 1
            }
        }
        val topGenres = genreCounts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(8)
            .map { StatBreakdownItem(it.key, it.value) }

        // Top manga sources
        val sourceCounts = HashMap<String, Int>()
        mangaLibrary.forEach { m ->
            val src = m.sourceId.ifBlank { "unknown" }
            sourceCounts[src] = (sourceCounts[src] ?: 0) + 1
        }
        mangaHistory.forEach { h ->
            val src = h.sourceId.ifBlank { "unknown" }
            sourceCounts[src] = (sourceCounts[src] ?: 0) + 1
        }
        val topSources = sourceCounts.entries
            .sortedByDescending { it.value }
            .take(5)
            .map { StatBreakdownItem(formatSourceName(it.key), it.value) }

        // Top watched anime
        val topAnime = watchInputs
            .groupBy { it.animeId }
            .map { (id, list) ->
                TopAnimeStat(
                    animeId = id,
                    title = list.first().animeTitle,
                    watchTimeMs = list.sumOf { it.positionMs.coerceAtLeast(0L) },
                    episodesCompleted = list.count {
                        it.durationMs > 0L && (it.positionMs.toFloat() / it.durationMs.toFloat()) >= COMPLETION_THRESHOLD
                    }
                )
            }
            .sortedByDescending { it.watchTimeMs }
            .take(5)

        return WatchReadStats(
            totalWatchTimeMs = totalWatchTimeMs,
            episodesStarted = episodesStarted,
            episodesCompleted = episodesCompleted,
            uniqueAnimeWatched = uniqueAnimeWatched,
            animeWatchlistCount = animeWatchlistCount,
            totalChaptersRead = readChaptersCount,
            uniqueMangaRead = uniqueMangaRead,
            mangaLibraryCount = mangaLibrary.size,
            currentStreakDays = currentStreak,
            longestStreakDays = longestStreak,
            statusBreakdown = statusBreakdown,
            contentTypeBreakdown = contentTypeBreakdown,
            topGenres = topGenres,
            topSources = topSources,
            topAnime = topAnime,
            last14Days = last14,
            heatmap28Days = last28
        )
    }

    internal fun computeStreaks(activeDays: Set<Long>, todayDay: Long): Pair<Int, Int> {
        if (activeDays.isEmpty()) return 0 to 0

        // Current streak allows starting from today or yesterday
        var current = 0
        var cursor = when {
            todayDay in activeDays -> todayDay
            (todayDay - 1) in activeDays -> todayDay - 1
            else -> Long.MIN_VALUE
        }
        if (cursor != Long.MIN_VALUE) {
            while (cursor in activeDays) {
                current++
                cursor--
            }
        }

        val sorted = activeDays.sorted()
        var longest = 1
        var run = 1
        for (i in 1 until sorted.size) {
            if (sorted[i] == sorted[i - 1] + 1) {
                run++
                if (run > longest) longest = run
            } else {
                run = 1
            }
        }
        return current to longest
    }

    private fun localDayIndex(timestampMs: Long, timeZone: TimeZone): Long {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = timestampMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val offsetMs = timeZone.getOffset(cal.timeInMillis)
        return (cal.timeInMillis + offsetMs) / MS_PER_DAY
    }

    fun formatDuration(ms: Long): String {
        val totalMinutes = (ms / 60_000L).coerceAtLeast(0L)
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return when {
            hours >= 24L -> "${hours / 24}d ${hours % 24}h"
            hours > 0L -> "${hours}h ${minutes}m"
            else -> "${minutes}m"
        }
    }

    private fun formatStatusLabel(raw: String): String = when (raw) {
        "READING" -> "Reading"
        "COMPLETED" -> "Completed"
        "ON_HOLD" -> "On Hold"
        "PLAN_TO_READ" -> "Plan to Read"
        "DROPPED" -> "Dropped"
        else -> raw.lowercase(Locale.US).replaceFirstChar { it.uppercaseChar() }
    }

    private fun formatTypeLabel(raw: String): String = when (raw) {
        "MANHUA" -> "Manhua"
        "MANHWA" -> "Manhwa"
        "MANGA" -> "Manga"
        else -> "Other"
    }

    private fun formatSourceName(raw: String): String = when (raw.lowercase(Locale.US)) {
        "asurascans" -> "AsuraScans"
        "flamecomics" -> "FlameComics"
        "mangadex" -> "MangaDex"
        "manhuaplus" -> "ManhuaPlus"
        "manhuascan" -> "ManhuaScan"
        "manganato" -> "Manganato"
        "elftoon" -> "ElfToon"
        else -> raw.replaceFirstChar { it.uppercaseChar() }
    }
}
