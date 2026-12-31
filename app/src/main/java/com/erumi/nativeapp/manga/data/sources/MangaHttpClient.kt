package com.erumi.nativeapp.manga.data.sources

import com.erumi.nativeapp.BuildConfig
import com.erumi.nativeapp.core.network.SharedHttpPool
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import java.net.URI
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Dedicated HTTP client for Manga sources.
 * Intentionally separate from Anime [com.erumi.nativeapp.core.network.ApiClient]
 * so stream referer interceptors never affect Manga traffic.
 */
object MangaHttpClient {
    const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.6367.179 Mobile Safari/537.36"

    /**
     * Resolves the required `Referer` header for manga CDN/image URLs so Coil and
     * offline chapter downloads share one source of truth.
     */
    fun refererForImageUrl(url: String): String? {
        val host = runCatching { URI(url).host?.lowercase(Locale.US) }.getOrNull()
        if (host.isNullOrBlank()) return null
        return when {
            "2xstorage" in host || "manganato" in host || "manganelo" in host ||
                "readmanganato" in host || "natomanga" in host || "nelomanga" in host -> "https://www.manganato.gg/"
            "manhuaplus" in host -> "https://manhuaplus.org/"
            "asurascans" in host -> "https://asurascans.com/"
            host == "asura.gg" || host.endsWith(".asura.gg") || "asuracomic" in host -> "https://asuracomic.net/"
            "flamecomics" in host || "flamescans" in host -> "https://flamecomics.xyz/"
            host == "manhuascan.us" || host.endsWith(".manhuascan.us") -> "https://manhuascan.us/"
            "manhuascan" in host || "manhuaus" in host -> "https://manhuascan.io/"
            "elftoon" in host -> "https://elftoon.net/"
            "mangadex" in host -> "https://mangadex.org/"
            else -> null
        }
    }

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dispatcher(SharedHttpPool.dispatcher)
            .connectionPool(SharedHttpPool.connectionPool)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor { chain ->
                val original = chain.request()
                val reqBuilder = original.newBuilder()
                if (original.header("User-Agent").isNullOrBlank()) {
                    reqBuilder.header("User-Agent", USER_AGENT)
                }
                if (original.header("Accept").isNullOrBlank()) {
                    reqBuilder.header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,image/apng,*/*;q=0.8,application/json")
                }
                if (original.header("Accept-Language").isNullOrBlank()) {
                    reqBuilder.header("Accept-Language", "en-US,en;q=0.9")
                }
                chain.proceed(reqBuilder.build())
            }
            .apply {
                if (BuildConfig.DEBUG) {
                    addInterceptor(
                        HttpLoggingInterceptor().apply {
                            level = HttpLoggingInterceptor.Level.BASIC
                        }
                    )
                }
            }
            .build()
    }
}
