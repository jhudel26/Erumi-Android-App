package com.erumi.nativeapp.core.notifications

data class LibraryUpdateSettings(
    val enabled: Boolean = false,
    val intervalHours: Int = DEFAULT_INTERVAL_HOURS,
    val wifiOnly: Boolean = true,
    val lastCheckedAtMs: Long = 0L
) {
    companion object {
        const val DEFAULT_INTERVAL_HOURS = 12
        val ALLOWED_INTERVALS = listOf(6, 12, 24)
    }
}

data class LibraryUpdateItem(
    val mediaType: String, // "anime" or "manga"
    val key: String,
    val title: String,
    val subtitle: String,
    val navTarget: String
)

data class InAppNotification(
    val id: String,
    val mediaType: String, // "anime" or "manga"
    val key: String = "",
    val title: String,
    val subtitle: String,
    val navTarget: String,
    val createdAtMs: Long,
    val isRead: Boolean = false
)

object InAppNotificationStore {
    const val MAX_ITEMS = 100

    fun mergeNewItems(
        existing: List<InAppNotification>,
        updates: List<LibraryUpdateItem>,
        nowMs: Long,
        maxItems: Int = MAX_ITEMS
    ): List<InAppNotification> {
        if (updates.isEmpty()) return existing.take(maxItems)
        val newEntries = updates.mapIndexed { index, item ->
            val stableId = "${item.key}|${item.subtitle}".hashCode().toUInt().toString(16) +
                "-${nowMs + index}"
            InAppNotification(
                id = stableId,
                mediaType = item.mediaType,
                key = item.key,
                title = item.title,
                subtitle = item.subtitle,
                navTarget = item.navTarget,
                createdAtMs = nowMs + index,
                isRead = false
            )
        }
        val newSignatures = updates.map { it.key to it.subtitle }.toSet()
        val keptExisting = existing.filterNot { (it.key to it.subtitle) in newSignatures }
        return (newEntries.reversed() + keptExisting)
            .sortedByDescending { it.createdAtMs }
            .distinctBy { it.id }
            .take(maxItems)
    }

    fun markRead(items: List<InAppNotification>, id: String): List<InAppNotification> {
        return items.map { if (it.id == id) it.copy(isRead = true) else it }
    }

    fun markAllRead(items: List<InAppNotification>): List<InAppNotification> {
        return items.map { if (it.isRead) it else it.copy(isRead = true) }
    }

    fun countUnread(items: List<InAppNotification>): Int {
        return items.count { !it.isRead }
    }

    fun formatRelativeTime(createdAtMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        val diffMs = (nowMs - createdAtMs).coerceAtLeast(0L)
        val minutes = diffMs / 60_000L
        val hours = diffMs / 3_600_000L
        val days = diffMs / 86_400_000L
        return when {
            minutes < 1L -> "Just now"
            minutes < 60L -> "${minutes}m ago"
            hours < 24L -> "${hours}h ago"
            days < 7L -> "${days}d ago"
            else -> java.text.SimpleDateFormat("MMM d", java.util.Locale.US)
                .format(java.util.Date(createdAtMs))
        }
    }
}

object LibraryUpdateEvaluator {
    private val CHAPTER_NUM_REGEX = Regex("""(?i)(?:ch(?:apter)?\.?\s*)?([0-9]+(?:\.[0-9]+)?)""")

    fun shouldNotifyEpisodeUpdate(previousCount: Int?, currentCount: Int): Boolean {
        return previousCount != null && currentCount > previousCount
    }

    fun shouldNotifyChapterUpdate(previousLatest: Float?, currentLatest: Float?): Boolean {
        if (previousLatest == null || currentLatest == null) return false
        return currentLatest > previousLatest + 0.0001f
    }

    fun parseChapterBaseline(latestChapterText: String?): Float? {
        if (latestChapterText.isNullOrBlank()) return null
        return CHAPTER_NUM_REGEX.find(latestChapterText)?.groupValues?.getOrNull(1)?.toFloatOrNull()
    }

    fun isCheckableAnimeStatus(status: String?): Boolean {
        val norm = status?.trim()?.uppercase(java.util.Locale.US).orEmpty()
        return norm != "FINISHED" && norm != "COMPLETED" && norm != "CANCELLED"
    }
}
