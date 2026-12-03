package com.erumi.nativeapp.data.repository

import android.content.Context
import com.erumi.nativeapp.core.common.Resource
import com.erumi.nativeapp.domain.model.Anime
import com.erumi.nativeapp.domain.model.Episode
import com.erumi.nativeapp.domain.model.StreamSource
import com.erumi.nativeapp.engine.resolver.EpisodeResolver
import com.erumi.nativeapp.engine.sources.AllAnimeSource
import com.erumi.nativeapp.engine.sources.AniListSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

class AnimeRepository(
    private val context: Context,
    private val allAnimeSource: AllAnimeSource = AllAnimeSource(),
    private val aniListSource: AniListSource = AniListSource(),
    private val episodeResolver: EpisodeResolver = EpisodeResolver()
) {
    private companion object {
        const val HOME_CACHE_TTL_MS = 5 * 60 * 1000L
    }

    private data class CachedList(val items: List<Anime>, val fetchedAt: Long)

    @Volatile private var cachedTrending: CachedList? = null
    @Volatile private var cachedLatest: CachedList? = null
    @Volatile private var cachedPopular: CachedList? = null

    fun getTrendingFlow(limit: Int = 18): Flow<Resource<List<Anime>>> = flow {
        val snap = cachedTrending
        if (snap != null && snap.items.isNotEmpty() && System.currentTimeMillis() - snap.fetchedAt < HOME_CACHE_TTL_MS) {
            emit(Resource.Success(snap.items.take(limit)))
            return@flow
        }
        emit(Resource.Loading(snap?.items?.take(limit)))
        try {
            var res = allAnimeSource.getPopular(limit)
            if (res.isEmpty()) {
                res = aniListSource.getLatest(limit)
            }
            if (res.isNotEmpty()) {
                cachedTrending = CachedList(res, System.currentTimeMillis())
                emit(Resource.Success(res))
            } else if (snap != null && snap.items.isNotEmpty()) {
                emit(Resource.Success(snap.items.take(limit)))
            } else {
                emit(Resource.Error("Could not fetch trending anime."))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emit(Resource.Error(e.message ?: "Failed to load trending anime.", snap?.items))
        }
    }.flowOn(Dispatchers.IO)

    fun getLatestFlow(limit: Int = 20): Flow<Resource<List<Anime>>> = flow {
        val snap = cachedLatest
        if (snap != null && snap.items.isNotEmpty() && System.currentTimeMillis() - snap.fetchedAt < HOME_CACHE_TTL_MS) {
            emit(Resource.Success(snap.items.take(limit)))
            return@flow
        }
        emit(Resource.Loading(snap?.items?.take(limit)))
        try {
            var res = allAnimeSource.getLatest(limit)
            if (res.isEmpty()) {
                res = aniListSource.getLatest(limit)
            }
            if (res.isNotEmpty()) {
                cachedLatest = CachedList(res, System.currentTimeMillis())
                emit(Resource.Success(res))
            } else if (snap != null && snap.items.isNotEmpty()) {
                emit(Resource.Success(snap.items.take(limit)))
            } else {
                emit(Resource.Error("Could not fetch latest releases."))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emit(Resource.Error(e.message ?: "Failed to load latest anime.", snap?.items))
        }
    }.flowOn(Dispatchers.IO)

    fun getPopularFlow(limit: Int = 40): Flow<Resource<List<Anime>>> = flow {
        val snap = cachedPopular
        if (snap != null && snap.items.isNotEmpty() && System.currentTimeMillis() - snap.fetchedAt < HOME_CACHE_TTL_MS) {
            emit(Resource.Success(snap.items.take(limit)))
            return@flow
        }
        emit(Resource.Loading(snap?.items?.take(limit)))
        try {
            var res = aniListSource.getPopular(limit)
            if (res.isEmpty()) {
                res = allAnimeSource.getPopular(limit)
            }
            if (res.isNotEmpty()) {
                cachedPopular = CachedList(res, System.currentTimeMillis())
                emit(Resource.Success(res))
            } else if (snap != null && snap.items.isNotEmpty()) {
                emit(Resource.Success(snap.items.take(limit)))
            } else {
                emit(Resource.Error("Could not fetch popular anime."))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emit(Resource.Error(e.message ?: "Failed to load popular anime.", snap?.items))
        }
    }.flowOn(Dispatchers.IO)

    fun invalidateHomeCaches() {
        cachedTrending = null
        cachedLatest = null
        cachedPopular = null
    }

    fun browseFlow(genre: String? = null, page: Int = 1, limit: Int = 30): Flow<Resource<List<Anime>>> = flow {
        emit(Resource.Loading())
        try {
            var res = allAnimeSource.browse(genre = genre, page = page, limit = limit)
            if (res.isEmpty()) {
                res = aniListSource.browse(genre = genre, page = page, limit = limit)
            }
            emit(Resource.Success(res))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emit(Resource.Error(e.message ?: "Failed to browse anime."))
        }
    }.flowOn(Dispatchers.IO)

    suspend fun browseFiltered(
        genre: String? = null,
        sortBy: String = "TRENDING_DESC",
        format: String? = null,
        status: String? = null,
        page: Int = 1,
        limit: Int = 30
    ): Result<List<Anime>> = withContext(Dispatchers.IO) {
        try {
            val g = genre?.takeUnless { it.equals("All", ignoreCase = true) || it.isBlank() }
            val f = format?.takeUnless { it.equals("All", ignoreCase = true) || it.isBlank() }
            val s = status?.takeUnless { it.equals("All", ignoreCase = true) || it.isBlank() }
            var res = aniListSource.fetchCatalog(
                sortBy = sortBy,
                limit = limit,
                page = page,
                genre = g,
                format = f,
                status = s
            )
            if (res.isEmpty() && f == null && s == null && sortBy == "TRENDING_DESC") {
                res = allAnimeSource.browse(genre = g, page = page, limit = limit)
            }
            Result.success(res)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun searchFlow(query: String): Flow<Resource<List<Anime>>> = flow {
        emit(Resource.Loading())
        try {
            var res = allAnimeSource.search(query)
            if (res.isEmpty()) {
                res = aniListSource.search(query)
            }
            emit(Resource.Success(res))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emit(Resource.Error(e.message ?: "Search failed for \"$query\"."))
        }
    }.flowOn(Dispatchers.IO)

    suspend fun getAnimeDetails(title: String, year: Int? = null): Anime? = withContext(Dispatchers.IO) {
        aniListSource.fetchDetailedMetadata(title, year)
    }

    suspend fun getEpisodes(animeTitle: String, totalEpisodes: Int? = null): List<Episode> = withContext(Dispatchers.IO) {
        episodeResolver.getEpisodes(animeTitle, totalEpisodes)
    }

    suspend fun resolveStream(
        animeTitle: String,
        episodeNumber: Int,
        audio: String = "sub"
    ): StreamSource? = withContext(Dispatchers.IO) {
        episodeResolver.resolveStream(animeTitle, episodeNumber, audio)
    }

    fun invalidateStreamCache(animeTitle: String, episodeNumber: Int, audio: String) {
        episodeResolver.invalidateStream(animeTitle, episodeNumber, audio)
    }
}
