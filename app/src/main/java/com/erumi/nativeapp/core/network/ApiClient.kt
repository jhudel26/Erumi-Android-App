package com.erumi.nativeapp.core.network

import com.erumi.nativeapp.core.common.Constants
import com.erumi.nativeapp.manga.data.sources.MangaHttpClient
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.io.InterruptedIOException
import java.net.URI
import java.util.concurrent.TimeUnit

internal object SharedHttpPool {
    val apiDispatcher: Dispatcher = Dispatcher()
    val mediaDispatcher: Dispatcher = Dispatcher()
    val connectionPool: ConnectionPool = ConnectionPool(10, 5, TimeUnit.MINUTES)
    // Legacy alias kept for MangaHttpClient compatibility
    val dispatcher: Dispatcher get() = apiDispatcher
}

object ApiClient {
    internal fun safeOrigin(referer: String): String? = runCatching {
        val u = URI(referer)
        val scheme = u.scheme?.takeIf { it.isNotBlank() } ?: return null
        val host = u.host?.takeIf { it.isNotBlank() } ?: return null
        val portPart = if (u.port > 0) ":${u.port}" else ""
        "$scheme://$host$portPart"
    }.getOrNull()

    /**
     * Lightweight client for ExoPlayer / HLS segment streaming.
     * Uses a dedicated dispatcher so API 429 retry backoffs never starve video playback.
     */
    val mediaOkHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dispatcher(SharedHttpPool.mediaDispatcher)
            .connectionPool(SharedHttpPool.connectionPool)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(false)
            .retryOnConnectionFailure(true)
            .build()
    }

    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dispatcher(SharedHttpPool.apiDispatcher)
            .connectionPool(SharedHttpPool.connectionPool)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(false)
            .retryOnConnectionFailure(true)
            .addInterceptor { chain ->
                val original = chain.request()
                val url = original.url.toString()
                val originalRef = original.header("Referer")
                val customRef = original.header("X-Custom-Referer")

                val mangaReferer = MangaHttpClient.refererForImageUrl(url)

                val resolvedRef = when {
                    !originalRef.isNullOrBlank() -> originalRef
                    !customRef.isNullOrBlank() -> customRef
                    mangaReferer != null -> mangaReferer
                    else -> StreamRefererRegistry.getReferer(url)
                }

                val reqBuilder = original.newBuilder()
                    .removeHeader("X-Custom-Referer")
                val isMangaDex = MangaHttpClient.isMangaDexHost(url)
                if (isMangaDex) {
                    reqBuilder.header("User-Agent", MangaHttpClient.MANGADEX_USER_AGENT)
                } else if (original.header("User-Agent").isNullOrBlank()) {
                    reqBuilder.header("User-Agent", Constants.USER_AGENT)
                }

                if (!resolvedRef.isNullOrBlank()) {
                    if (originalRef.isNullOrBlank()) {
                        reqBuilder.header("Referer", resolvedRef)
                    }
                    val refOrigin = safeOrigin(resolvedRef)
                    if (original.header("Origin").isNullOrBlank() && refOrigin != null) {
                        reqBuilder.header("Origin", refOrigin)
                    }

                    if (mangaReferer == null && original.header("Sec-Fetch-Dest").isNullOrBlank()) {
                        val reqOrigin = safeOrigin(url)
                        val fetchSite = if (refOrigin != null && refOrigin.equals(reqOrigin, ignoreCase = true)) {
                            "same-origin"
                        } else {
                            "cross-site"
                        }
                        reqBuilder
                            .header("Sec-Fetch-Dest", "empty")
                            .header("Sec-Fetch-Mode", "cors")
                            .header("Sec-Fetch-Site", fetchSite)
                    }
                }

                val builtRequest = reqBuilder.build()
                val isIdempotent = builtRequest.method.equals("GET", ignoreCase = true) ||
                    builtRequest.method.equals("HEAD", ignoreCase = true)
                var response = chain.proceed(builtRequest)
                var retryCount = 0

                while (isIdempotent && (response.code == 429 || response.code == 503) && retryCount < 2) {
                    if (chain.call().isCanceled()) break
                    retryCount++
                    val retryAfterSec = response.header("Retry-After")?.toLongOrNull()
                    response.close()
                    val backoffMs = if (retryAfterSec != null) {
                        (retryAfterSec.coerceIn(1L, 5L)) * 1000L
                    } else {
                        (1000L shl (retryCount - 1)) // 1s, 2s exponential backoff
                    }
                    try {
                        Thread.sleep(backoffMs)
                    } catch (e: InterruptedException) {
                        Thread.currentThread().interrupt()
                        throw InterruptedIOException("Request interrupted during retry backoff").apply {
                            initCause(e)
                        }
                    }
                    response = chain.proceed(builtRequest)
                }

                // Guard image CDNs (e.g. MangaDex) against caching HTML challenge redirects as images
                if (isMangaDex && response.isSuccessful) {
                    val contentType = response.header("Content-Type")?.lowercase(java.util.Locale.US).orEmpty()
                    if (contentType.startsWith("text/html")) {
                        response.close()
                        throw java.io.IOException("Unexpected HTML response from MangaDex image host")
                    }
                }

                response
            }
            .build()
    }
}
