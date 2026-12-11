package com.erumi.nativeapp.manga.data.sources

import com.erumi.nativeapp.manga.domain.models.MangaSourceInfo
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.Locale

class MangaSourceManager(
    initialSources: List<MangaSource> = listOf(
        ManhuaPlusSource(),
        ManganatoSource(),
        AsuraScansSource(),
        FlameComicsSource(),
        ManhuaScanSource(),
        ElfToonSource()
    )
) {
    private val sources = LinkedHashMap<String, MangaSource>()

    @Volatile
    private var activeSourceId: String = AUTO_SOURCE_ID

    init {
        initialSources.forEach { register(it) }
    }

    fun register(source: MangaSource) {
        sources.putIfAbsent(source.info.id, source)
    }

    fun getAll(): List<MangaSourceInfo> = sources.values.map { it.info }

    fun getAllSources(): List<MangaSource> = sources.values.toList()

    fun get(sourceId: String): MangaSource? = sources[sourceId]

    fun require(sourceId: String): MangaSource =
        if (sourceId == AUTO_SOURCE_ID) {
            sources.values.firstOrNull() ?: error("No manga sources registered")
        } else {
            sources[sourceId] ?: error("Manga source not registered: $sourceId")
        }

    fun getActive(): MangaSource = require(activeSourceId)

    fun setActive(sourceId: String) {
        if (sourceId != AUTO_SOURCE_ID) {
            require(sourceId)
        }
        activeSourceId = sourceId
    }

    fun sourcePriority(sourceId: String): Int = when (sourceId) {
        ElfToonSource.ID -> 6
        AsuraScansSource.ID -> 5
        FlameComicsSource.ID -> 5  // High priority: dedicated high-quality cultivation/martial arts source
        ManhuaPlusSource.ID -> 4
        ManganatoSource.ID -> 3
        ManhuaScanSource.ID -> 2
        else -> 0
    }

    fun isRegistered(sourceId: String): Boolean = sources.containsKey(sourceId)

    fun findSourceForUrl(url: String): MangaSource? {
        val host = url.toHttpUrlOrNull()?.host?.lowercase(Locale.US)
            ?: url.lowercase(Locale.US).removePrefix("https://").removePrefix("http://").substringBefore('/')
        return sources.values.firstOrNull { source ->
            val baseHost = source.info.baseUrl.toHttpUrlOrNull()?.host?.lowercase(Locale.US)
                ?: source.info.baseUrl.lowercase(Locale.US).removePrefix("https://").removePrefix("http://").trimEnd('/')
            host == baseHost || host.endsWith(".$baseHost") || when (source.info.id) {
                ManganatoSource.ID -> "manganato" in host || "manganelo" in host || "natomanga" in host || "manganami" in host || "nelomanga" in host
                AsuraScansSource.ID -> "asurascans" in host || "asuracomic" in host || "asura" in host
                FlameComicsSource.ID -> "flamecomics" in host || "flamescans" in host
                ManhuaScanSource.ID -> "manhuascan" in host || "manhuaus" in host
                ManhuaPlusSource.ID -> "manhuaplus" in host
                ElfToonSource.ID -> "elftoon" in host
                else -> false
            }
        }
    }

    fun findSourceForMangaId(mangaId: String): MangaSource? {
        val prefix = mangaId.substringBefore(':')
        return sources[prefix]
    }

    companion object {
        const val AUTO_SOURCE_ID = "auto"
    }
}
