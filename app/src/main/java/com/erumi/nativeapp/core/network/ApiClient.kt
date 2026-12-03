package com.erumi.nativeapp.core.network

import com.erumi.nativeapp.core.common.Constants
import com.erumi.nativeapp.manga.data.sources.MangaHttpClient
import okhttp3.OkHttpClient
import java.net.URI
import java.util.concurrent.TimeUnit

object ApiClient {
    internal fun safeOrigin(referer: String): String? = runCatching {
        val u = URI(referer)
        val scheme = u.scheme?.takeIf { it.isNotBlank() } ?: return null
        val host = u.host?.takeIf { it.isNotBlank() } ?: return null
        val portPart = if (u.port > 0) ":${u.port}" else ""
        "$scheme://$host$portPart"
    }.getOrNull()

    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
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
                    .header("User-Agent", Constants.USER_AGENT)

                if (!resolvedRef.isNullOrBlank()) {
                    reqBuilder.header("Referer", resolvedRef)
                    safeOrigin(resolvedRef)?.let { origin ->
                        reqBuilder.header("Origin", origin)
                    }

                    if (mangaReferer == null) {
                        reqBuilder
                            .header("Sec-Fetch-Dest", "empty")
                            .header("Sec-Fetch-Mode", "cors")
                            .header("Sec-Fetch-Site", "cross-site")
                    }
                }

                var response = chain.proceed(reqBuilder.build())
                var retryCount = 0

                while ((response.code == 429 || response.code == 503) && retryCount < 2) {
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
                        break
                    }
                    response = chain.proceed(reqBuilder.build())
                }

                response
            }
            .build()
    }
}
