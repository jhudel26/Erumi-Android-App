package com.erumi.nativeapp.core.image

import android.content.Context
import android.util.Log
import androidx.room.withTransaction
import com.erumi.nativeapp.core.database.AppDatabase
import com.erumi.nativeapp.core.database.entity.ImageCacheEntity
import com.erumi.nativeapp.core.image.providers.JikanArtworkProvider
import com.erumi.nativeapp.core.image.providers.KitsuArtworkProvider
import com.erumi.nativeapp.core.utils.FuzzyMatcher
import com.erumi.nativeapp.domain.model.Anime
import com.erumi.nativeapp.engine.sources.AniListSource
import com.erumi.nativeapp.manga.domain.models.Manga
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URI
import java.util.Collections
import java.util.LinkedHashMap
import java.util.Locale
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
        val cacheKey = "anime:${anime.id}"
        ongoingResolutions[cacheKey]?.let { return@withContext it }

        inProgressPoster[cacheKey]?.let { existing ->
            return@withContext existing.await()
        }

        val deferred = CompletableDeferred<String?>()
        val raced = inProgressPoster.putIfAbsent(cacheKey, deferred)
        if (raced != null) {
            return@withContext raced.await()
        }

        try {
            val result = resolvePosterInternal(anime, cacheKey)
            deferred.complete(result)
            result
        } catch (e: CancellationException) {
            // Complete as null instead of cancelling unrelated waiters awaiting the same deferred.
            deferred.complete(null)
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error resolving poster for ${anime.title}: ${e.message}", e)
            deferred.complete(null)
            null
        } finally {
            inProgressPoster.remove(cacheKey, deferred)
        }
    }

    private suspend fun resolvePosterInternal(anime: Anime, cacheKey: String): String? {
        val title = anime.title
        val safeBanner = normalizeImageUrl(anime.banner)?.takeIf { isValidImageUrl(it) }

        val cachedImage = database.imageCacheDao().getImageCacheById(cacheKey)
        if (cachedImage != null && !isCacheExpired(cachedImage.resolvedAt)) {
            val cachedPoster = normalizeImageUrl(cachedImage.resolvedPosterUrl)
            if (isValidImageUrl(cachedPoster)) {
                ongoingResolutions[cacheKey] = cachedPoster!!
                return cachedPoster
            }
        }

        val normalizedPoster = normalizeImageUrl(anime.poster)
        if (isValidImageUrl(normalizedPoster)) {
            cacheImage(cacheKey, normalizedPoster, safeBanner, "allanime")
            ongoingResolutions[cacheKey] = normalizedPoster!!
            return normalizedPoster
        }

        val anilistPoster = fetchAniListPoster(anime)
        if (isValidImageUrl(anilistPoster)) {
            cacheImage(cacheKey, anilistPoster, safeBanner, "anilist")
            ongoingResolutions[cacheKey] = anilistPoster!!
            return anilistPoster
        }

        val jikanPoster = fetchJikanPoster(anime)
        if (isValidImageUrl(jikanPoster)) {
            cacheImage(cacheKey, jikanPoster, safeBanner, "jikan")
            ongoingResolutions[cacheKey] = jikanPoster!!
            return jikanPoster
        }

        val kitsuPoster = fetchKitsuPoster(anime)
        if (isValidImageUrl(kitsuPoster)) {
            cacheImage(cacheKey, kitsuPoster, safeBanner, "kitsu")
            ongoingResolutions[cacheKey] = kitsuPoster!!
            return kitsuPoster
        }

        Log.d(TAG, "All image sources failed for: $title")
        return null
    }

    suspend fun resolveBannerUrl(anime: Anime): String? = withContext(Dispatchers.IO) {
        val cacheKey = "anime:${anime.id}"
        inProgressBanner[cacheKey]?.let { existing ->
            return@withContext existing.await()
        }

        val deferred = CompletableDeferred<String?>()
        val raced = inProgressBanner.putIfAbsent(cacheKey, deferred)
        if (raced != null) {
            return@withContext raced.await()
        }

        try {
            val cachedImage = database.imageCacheDao().getImageCacheById(cacheKey)
            if (cachedImage != null && !isCacheExpired(cachedImage.resolvedAt)) {
                val cachedBanner = normalizeImageUrl(cachedImage.resolvedBannerUrl)
                if (isValidImageUrl(cachedBanner)) {
                    deferred.complete(cachedBanner)
                    return@withContext cachedBanner
                }
            }

            val normalizedBanner = normalizeImageUrl(anime.banner)
            if (isValidImageUrl(normalizedBanner)) {
                val existingPoster = normalizeImageUrl(cachedImage?.resolvedPosterUrl)?.takeIf { isValidImageUrl(it) }
                val safePoster = existingPoster ?: normalizeImageUrl(anime.poster)?.takeIf { isValidImageUrl(it) }
                val source = cachedImage?.source ?: "allanime"
                cacheImage(cacheKey, safePoster, normalizedBanner, source)
                deferred.complete(normalizedBanner)
                return@withContext normalizedBanner
            }

            deferred.complete(null)
            null
        } catch (e: CancellationException) {
            deferred.complete(null)
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error resolving banner for ${anime.title}: ${e.message}", e)
            deferred.complete(null)
            null
        } finally {
            inProgressBanner.remove(cacheKey, deferred)
        }
    }

    private fun normalizeImageUrl(url: String?): String? =
        com.erumi.nativeapp.core.utils.normalizeHttpsImageUrl(url)

    private fun isValidImageUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        if (!url.startsWith("https://", ignoreCase = true)) return false

        val cleanPath = url.substringBefore('?').substringBefore('#').lowercase(Locale.US)
        val validExtensions = listOf(".jpg", ".jpeg", ".png", ".webp", ".gif", ".avif")
        val hasValidExtension = validExtensions.any { cleanPath.endsWith(it) }
        val host = runCatching { URI(url).host?.lowercase(Locale.US) }.getOrNull().orEmpty()
        val isKnownCdn = "cdn" in host || "imgur" in host || "anilist" in host ||
            "myanimelist" in host || "kitsu" in host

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
            val titleMatch = FuzzyMatcher.isValidTitleMatch(anime.title, jikanAnime.title.orEmpty())
            val yearMatch = anime.releaseYear == null || jikanAnime.year == null ||
                kotlin.math.abs(anime.releaseYear - jikanAnime.year) <= 1
            val typeMatch = anime.format == null || jikanAnime.type == null ||
                anime.format.equals(jikanAnime.type, ignoreCase = true)
            if (titleMatch && yearMatch && typeMatch) {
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
            val kitsuTitle = kitsuAnime.canonicalTitle.orEmpty()
            val titleMatch = kitsuTitle.isBlank() || FuzzyMatcher.isValidTitleMatch(anime.title, kitsuTitle)
            val kitsuYear = kitsuAnime.startDate?.take(4)?.toIntOrNull()
            val yearMatch = anime.releaseYear == null || kitsuYear == null ||
                kotlin.math.abs(anime.releaseYear - kitsuYear) <= 1
            val typeMatch = anime.format == null || kitsuAnime.subtype == null ||
                anime.format.equals(kitsuAnime.subtype, ignoreCase = true)
            if (titleMatch && yearMatch && typeMatch) {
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
        cacheKey: String,
        posterUrl: String?,
        bannerUrl: String?,
        source: String
    ) {
        try {
            database.withTransaction {
                val existing = database.imageCacheDao().getImageCacheById(cacheKey)
                val cacheEntity = ImageCacheEntity(
                    animeId = cacheKey,
                    resolvedPosterUrl = posterUrl ?: existing?.resolvedPosterUrl,
                    resolvedBannerUrl = bannerUrl ?: existing?.resolvedBannerUrl,
                    source = source
                )
                database.imageCacheDao().upsertImageCache(cacheEntity)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error caching image for cacheKey $cacheKey: ${e.message}")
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
        val cacheKey = "anime:$animeId"
        try {
            database.imageCacheDao().deleteCache(cacheKey)
            database.imageCacheDao().deleteCache(animeId)
            ongoingResolutions.remove(cacheKey)
            inProgressPoster.remove(cacheKey)
            inProgressBanner.remove(cacheKey)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error clearing cache for animeId $animeId: ${e.message}")
        }
    }

    suspend fun resolvePosterUrl(manga: Manga): String? = withContext(Dispatchers.IO) {
        val cacheKey = "manga:${manga.id}"
        ongoingResolutions[cacheKey]?.let { return@withContext it }

        inProgressPoster[cacheKey]?.let { existing ->
            return@withContext existing.await()
        }

        val deferred = CompletableDeferred<String?>()
        val raced = inProgressPoster.putIfAbsent(cacheKey, deferred)
        if (raced != null) {
            return@withContext raced.await()
        }

        try {
            val cachedImage = database.imageCacheDao().getImageCacheById(cacheKey)
            if (cachedImage != null && !isCacheExpired(cachedImage.resolvedAt)) {
                val cachedPoster = normalizeImageUrl(cachedImage.resolvedPosterUrl)
                if (isValidImageUrl(cachedPoster)) {
                    ongoingResolutions[cacheKey] = cachedPoster!!
                    deferred.complete(cachedPoster)
                    return@withContext cachedPoster
                }
            }

            val normalizedCover = normalizeImageUrl(manga.coverUrl)
            if (isValidImageUrl(normalizedCover)) {
                cacheImage(cacheKey, normalizedCover, null, "manga_source")
                ongoingResolutions[cacheKey] = normalizedCover!!
                deferred.complete(normalizedCover)
                return@withContext normalizedCover
            }

            deferred.complete(null)
            null
        } catch (e: CancellationException) {
            deferred.complete(null)
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error resolving manga cover for ${manga.title}: ${e.message}", e)
            deferred.complete(null)
            null
        } finally {
            inProgressPoster.remove(cacheKey, deferred)
        }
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
