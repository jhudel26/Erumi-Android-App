package com.erumi.nativeapp.manga.data.sources

import com.erumi.nativeapp.manga.domain.models.MangaSourceInfo
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class MangaSourceManager(
    initialSources: List<MangaSource> = listOf(
        ManhuaPlusSource(),
        ManganatoSource(),
        AsuraScansSource(),
        FlameComicsSource(),
        MangaDexSource(),
        ManhuaScanSource(),
        ElfToonSource()
    )
) {
    private val sourcesLock = Any()
    private val sources = LinkedHashMap<String, MangaSource>()
    private val sourcesSnapshot = ConcurrentHashMap<String, MangaSource>()

    @Volatile
    private var activeSourceId: String = AUTO_SOURCE_ID

    init {
        initialSources.forEach { register(it) }
    }

    fun register(source: MangaSource) = synchronized(sourcesLock) {
        if (!sources.containsKey(source.info.id)) {
            sources[source.info.id] = source
            sourcesSnapshot[source.info.id] = source
        }
    }

    fun getAll(): List<MangaSourceInfo> = synchronized(sourcesLock) { sources.values.map { it.info } }

    fun getAllSources(): List<MangaSource> = synchronized(sourcesLock) { sources.values.toList() }

    fun get(sourceId: String): MangaSource? = sourcesSnapshot[sourceId]

    fun require(sourceId: String): MangaSource = synchronized(sourcesLock) {
        if (sourceId == AUTO_SOURCE_ID) {
            sources.values.firstOrNull() ?: error("No manga sources registered")
        } else {
            sources[sourceId] ?: sources.values.firstOrNull() ?: error("No manga sources registered")
        }
    }

    fun getActive(): MangaSource = require(activeSourceId)

    fun setActive(sourceId: String) {
        if (sourceId != AUTO_SOURCE_ID && !isRegistered(sourceId)) {
            activeSourceId = AUTO_SOURCE_ID
            return
        }
        activeSourceId = sourceId
    }

    fun sourcePriority(sourceId: String): Int = when (sourceId) {
        ElfToonSource.ID -> 6
        AsuraScansSource.ID -> 5
        FlameComicsSource.ID -> 5  // High priority: dedicated high-quality cultivation/martial arts source
        ManhuaPlusSource.ID -> 4
        MangaDexSource.ID -> 4
        ManganatoSource.ID -> 3
        ManhuaScanSource.ID -> 2
        else -> 0
    }

    fun isRegistered(sourceId: String): Boolean = sourcesSnapshot.containsKey(sourceId)

    fun findSourceForUrl(url: String): MangaSource? {
        val host = url.toHttpUrlOrNull()?.host?.lowercase(Locale.US)
            ?: url.lowercase(Locale.US)
                .removePrefix("https://")
                .removePrefix("http://")
                .substringBefore('/')
                .substringBefore('?')
                .substringBefore('#')
                .substringBefore(':')
        return synchronized(sourcesLock) {
            sources.values.firstOrNull { source ->
                val baseHost = source.info.baseUrl.toHttpUrlOrNull()?.host?.lowercase(Locale.US)
                    ?: source.info.baseUrl.lowercase(Locale.US).removePrefix("https://").removePrefix("http://").trimEnd('/')
                host == baseHost || host.endsWith(".$baseHost") || when (source.info.id) {
                    ManganatoSource.ID -> "manganato" in host || "manganelo" in host || "natomanga" in host || "manganami" in host || "nelomanga" in host
                    AsuraScansSource.ID -> "asurascans" in host || "asuracomic" in host || host == "asura.gg" || host.endsWith(".asura.gg")
                    FlameComicsSource.ID -> "flamecomics" in host || "flamescans" in host
                    ManhuaScanSource.ID -> "manhuascan" in host || "manhuaus" in host
                    ManhuaPlusSource.ID -> "manhuaplus" in host
                    MangaDexSource.ID -> "mangadex" in host
                    ElfToonSource.ID -> "elftoon" in host
                    else -> false
                }
            }
        }
    }

    fun findSourceForMangaId(mangaId: String): MangaSource? {
        val prefix = mangaId.substringBefore(':')
        return sourcesSnapshot[prefix]
    }

    companion object {
        const val AUTO_SOURCE_ID = "auto"
    }
}
