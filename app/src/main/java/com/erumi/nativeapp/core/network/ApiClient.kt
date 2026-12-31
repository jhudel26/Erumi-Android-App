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
    val dispatcher: Dispatcher = Dispatcher()
    val connectionPool: ConnectionPool = ConnectionPool(10, 5, TimeUnit.MINUTES)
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
     * Shares connection pool & dispatcher without blocking Thread.sleep retry loops.
     */
    val mediaOkHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dispatcher(SharedHttpPool.dispatcher)
            .connectionPool(SharedHttpPool.connectionPool)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dispatcher(SharedHttpPool.dispatcher)
            .connectionPool(SharedHttpPool.connectionPool)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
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
                if (original.header("User-Agent").isNullOrBlank()) {
                    reqBuilder.header("User-Agent", Constants.USER_AGENT)
                }

                if (!resolvedRef.isNullOrBlank()) {
                    if (originalRef.isNullOrBlank()) {
                        reqBuilder.header("Referer", resolvedRef)
                    }
                    if (original.header("Origin").isNullOrBlank()) {
                        safeOrigin(resolvedRef)?.let { origin ->
                            reqBuilder.header("Origin", origin)
                        }
                    }

                    if (mangaReferer == null && original.header("Sec-Fetch-Dest").isNullOrBlank()) {
                        reqBuilder
                            .header("Sec-Fetch-Dest", "empty")
                            .header("Sec-Fetch-Mode", "cors")
                            .header("Sec-Fetch-Site", "cross-site")
                    }
                }

                val builtRequest = reqBuilder.build()
                val isIdempotent = builtRequest.method.equals("GET", ignoreCase = true) ||
                    builtRequest.method.equals("HEAD", ignoreCase = true)
                var response = chain.proceed(builtRequest)
                var retryCount = 0

                while (isIdempotent && (response.code == 429 || response.code == 503) && retryCount < 2) {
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

                response
            }
            .build()
    }
}
