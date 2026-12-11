package com.erumi.nativeapp.core.image

import android.content.Context
import android.util.Log
import com.erumi.nativeapp.core.database.AppDatabase
import com.erumi.nativeapp.core.database.entity.ImageCacheEntity
import com.erumi.nativeapp.core.image.providers.JikanArtworkProvider
import com.erumi.nativeapp.core.image.providers.KitsuArtworkProvider
import com.erumi.nativeapp.domain.model.Anime
import com.erumi.nativeapp.engine.sources.AniListSource
import com.erumi.nativeapp.manga.domain.models.Manga
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Collections
import java.util.LinkedHashMap
import java.util.concurrent.ConcurrentHashMap

/**
 * Centralized image resolver for Erumi anime posters and banners.
 * Uses single-flight CompletableDeferred deduplication so concurrent callers
 * share one resolution without overwriting cached poster/banner fields.
 */
class ImageResolver(private val context: Context) {

    private val TAG = "ERUMI_IMAGE"
    private val database = AppDatabase.getInstance(context)
    private val aniListSource = AniListSource()
    private val jikanProvider = JikanArtworkProvider()
    private val kitsuProvider = KitsuArtworkProvider()

    private val ongoingResolutions: MutableMap<String, String> = Collections.synchronizedMap(
        object : LinkedHashMap<String, String>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>) = size > 500
        }
    )
    private val inProgressPoster = ConcurrentHashMap<String, CompletableDeferred<String?>>()
    private val inProgressBanner = ConcurrentHashMap<String, CompletableDeferred<String?>>()

    private val CACHE_EXPIRY_MS = 7 * 24 * 60 * 60 * 1000L

    suspend fun resolvePosterUrl(anime: Anime): String? = withContext(Dispatchers.IO) {
        val animeId = anime.id
        ongoingResolutions[animeId]?.let { return@withContext it }

        inProgressPoster[animeId]?.let { existing ->
            return@withContext existing.await()
        }

        val deferred = CompletableDeferred<String?>()
        val raced = inProgressPoster.putIfAbsent(animeId, deferred)
        if (raced != null) {
            return@withContext raced.await()
        }

        try {
            val result = resolvePosterInternal(anime)
            deferred.complete(result)
            result
        } catch (e: CancellationException) {
            deferred.cancel(e)
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error resolving poster for ${anime.title}: ${e.message}", e)
            deferred.complete(null)
            null
        } finally {
            inProgressPoster.remove(animeId, deferred)
        }
    }

    private suspend fun resolvePosterInternal(anime: Anime): String? {
        val animeId = anime.id
        val title = anime.title

        val cachedImage = database.imageCacheDao().getImageCacheById(animeId)
        if (cachedImage != null && !isCacheExpired(cachedImage.resolvedAt)) {
            cachedImage.resolvedPosterUrl?.let { poster ->
                ongoingResolutions[animeId] = poster
                return poster
            }
        }

        val normalizedPoster = normalizeImageUrl(anime.poster)
        if (isValidImageUrl(normalizedPoster)) {
            cacheImage(animeId, normalizedPoster, anime.banner, "allanime")
            ongoingResolutions[animeId] = normalizedPoster!!
            return normalizedPoster
        }

        val anilistPoster = fetchAniListPoster(anime)
        if (isValidImageUrl(anilistPoster)) {
            cacheImage(animeId, anilistPoster, anime.banner, "anilist")
            ongoingResolutions[animeId] = anilistPoster!!
            return anilistPoster
        }

        val jikanPoster = fetchJikanPoster(anime)
        if (isValidImageUrl(jikanPoster)) {
            cacheImage(animeId, jikanPoster, anime.banner, "jikan")
            ongoingResolutions[animeId] = jikanPoster!!
            return jikanPoster
        }

        val kitsuPoster = fetchKitsuPoster(anime)
        if (isValidImageUrl(kitsuPoster)) {
            cacheImage(animeId, kitsuPoster, anime.banner, "kitsu")
            ongoingResolutions[animeId] = kitsuPoster!!
            return kitsuPoster
        }

        Log.d(TAG, "All image sources failed for: $title")
        return null
    }

    suspend fun resolveBannerUrl(anime: Anime): String? = withContext(Dispatchers.IO) {
        val animeId = anime.id
        inProgressBanner[animeId]?.let { existing ->
            return@withContext existing.await()
        }

        val deferred = CompletableDeferred<String?>()
        val raced = inProgressBanner.putIfAbsent(animeId, deferred)
        if (raced != null) {
            return@withContext raced.await()
        }

        try {
            val cachedImage = database.imageCacheDao().getImageCacheById(animeId)
            if (cachedImage != null && !isCacheExpired(cachedImage.resolvedAt)) {
                cachedImage.resolvedBannerUrl?.let { banner ->
                    deferred.complete(banner)
                    return@withContext banner
                }
            }

            val normalizedBanner = normalizeImageUrl(anime.banner)
            if (isValidImageUrl(normalizedBanner)) {
                cacheImage(animeId, anime.poster, normalizedBanner, "allanime")
                deferred.complete(normalizedBanner)
                return@withContext normalizedBanner
            }

            deferred.complete(null)
            null
        } catch (e: CancellationException) {
            deferred.cancel(e)
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error resolving banner for ${anime.title}: ${e.message}", e)
            deferred.complete(null)
            null
        } finally {
            inProgressBanner.remove(animeId, deferred)
        }
    }

    private fun normalizeImageUrl(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val trimmed = url.trim()
        return when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) ->
                trimmed.replaceFirst("http://", "https://", ignoreCase = true)
            trimmed.startsWith("//") -> "https:$trimmed"
            else -> null
        }
    }

    private fun isValidImageUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        if (!url.startsWith("https://", ignoreCase = true)) return false

        val cleanPath = url.substringBefore('?').substringBefore('#').lowercase()
        val validExtensions = listOf(".jpg", ".jpeg", ".png", ".webp", ".gif", ".avif")
        val hasValidExtension = validExtensions.any { cleanPath.endsWith(it) }
        val lowerUrl = url.lowercase()
        val isKnownCdn = "cdn" in lowerUrl || "imgur" in lowerUrl || "anilist" in lowerUrl ||
            "myanimelist" in lowerUrl || "kitsu" in lowerUrl

        return hasValidExtension || isKnownCdn
    }

    private suspend fun fetchAniListPoster(anime: Anime): String? = withContext(Dispatchers.IO) {
        try {
            val anilistAnime = aniListSource.fetchDetailedMetadata(
                title = anime.title,
                year = anime.releaseYear
            )
            val poster = normalizeImageUrl(anilistAnime?.poster)
            if (isValidImageUrl(poster)) poster else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching AniList fallback for ${anime.title}: ${e.message}")
            null
        }
    }

    private suspend fun fetchJikanPoster(anime: Anime): String? = withContext(Dispatchers.IO) {
        try {
            val jikanAnime = jikanProvider.searchAnime(anime.title) ?: return@withContext null
            val yearMatch = anime.releaseYear == null || jikanAnime.year == null ||
                kotlin.math.abs(anime.releaseYear - jikanAnime.year) <= 1
            val typeMatch = anime.format == null || jikanAnime.type == null ||
                anime.format.equals(jikanAnime.type, ignoreCase = true)
            if (yearMatch && typeMatch) {
                val poster = normalizeImageUrl(jikanAnime.webpUrl ?: jikanAnime.imageUrl)
                if (isValidImageUrl(poster)) poster else null
            } else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching Jikan fallback for ${anime.title}: ${e.message}")
            null
        }
    }

    private suspend fun fetchKitsuPoster(anime: Anime): String? = withContext(Dispatchers.IO) {
        try {
            val kitsuAnime = kitsuProvider.searchAnime(anime.title) ?: return@withContext null
            val kitsuYear = kitsuAnime.startDate?.take(4)?.toIntOrNull()
            val yearMatch = anime.releaseYear == null || kitsuYear == null ||
                kotlin.math.abs(anime.releaseYear - kitsuYear) <= 1
            val typeMatch = anime.format == null || kitsuAnime.subtype == null ||
                anime.format.equals(kitsuAnime.subtype, ignoreCase = true)
            if (yearMatch && typeMatch) {
                val poster = normalizeImageUrl(kitsuAnime.posterUrl ?: kitsuAnime.coverUrl)
                if (isValidImageUrl(poster)) poster else null
            } else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching Kitsu fallback for ${anime.title}: ${e.message}")
            null
        }
    }

    private suspend fun cacheImage(
        animeId: String,
        posterUrl: String?,
        bannerUrl: String?,
        source: String
    ) {
        try {
            val existing = database.imageCacheDao().getImageCacheById(animeId)
            val cacheEntity = ImageCacheEntity(
                animeId = animeId,
                resolvedPosterUrl = posterUrl ?: existing?.resolvedPosterUrl,
                resolvedBannerUrl = bannerUrl ?: existing?.resolvedBannerUrl,
                source = source
            )
            database.imageCacheDao().upsertImageCache(cacheEntity)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error caching image for animeId $animeId: ${e.message}")
        }
    }

    private fun isCacheExpired(resolvedAt: Long): Boolean {
        return System.currentTimeMillis() - resolvedAt > CACHE_EXPIRY_MS
    }

    suspend fun clearExpiredCache() = withContext(Dispatchers.IO) {
        try {
            val expiryTime = System.currentTimeMillis() - CACHE_EXPIRY_MS
            database.imageCacheDao().deleteExpiredCache(expiryTime)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error clearing expired cache: ${e.message}")
        }
    }

    suspend fun clearCacheForAnime(animeId: String) = withContext(Dispatchers.IO) {
        try {
            database.imageCacheDao().deleteCache(animeId)
            ongoingResolutions.remove(animeId)
            inProgressPoster.remove(animeId)
            inProgressBanner.remove(animeId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error clearing cache for animeId $animeId: ${e.message}")
        }
    }

    suspend fun resolvePosterUrl(manga: Manga): String? = withContext(Dispatchers.IO) {
        val mangaId = manga.id
        ongoingResolutions[mangaId]?.let { return@withContext it }

        inProgressPoster[mangaId]?.let { existing ->
            return@withContext existing.await()
        }

        val deferred = CompletableDeferred<String?>()
        val raced = inProgressPoster.putIfAbsent(mangaId, deferred)
        if (raced != null) {
            return@withContext raced.await()
        }

        try {
            val cachedImage = database.imageCacheDao().getImageCacheById(mangaId)
            if (cachedImage != null && !isCacheExpired(cachedImage.resolvedAt)) {
                cachedImage.resolvedPosterUrl?.let { poster ->
                    ongoingResolutions[mangaId] = poster
                    deferred.complete(poster)
                    return@withContext poster
                }
            }

            val normalizedCover = normalizeImageUrl(manga.coverUrl)
            if (isValidImageUrl(normalizedCover)) {
                cacheImage(mangaId, normalizedCover, null, "manga_source")
                ongoingResolutions[mangaId] = normalizedCover!!
                deferred.complete(normalizedCover)
                return@withContext normalizedCover
            }

            deferred.complete(null)
            null
        } catch (e: CancellationException) {
            deferred.cancel(e)
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error resolving manga cover for ${manga.title}: ${e.message}", e)
            deferred.complete(null)
            null
        } finally {
            inProgressPoster.remove(mangaId, deferred)
        }
    }

    suspend fun resolveBannerUrl(_manga: Manga): String? = withContext(Dispatchers.IO) {
        null
    }

    companion object {
        @Volatile
        private var instance: ImageResolver? = null

        fun getInstance(context: Context): ImageResolver {
            return instance ?: synchronized(this) {
                instance ?: ImageResolver(context.applicationContext).also { instance = it }
            }
        }
    }
}
