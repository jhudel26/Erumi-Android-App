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

    // MangaDex edge challenges spoofed mobile Chrome UAs on uploads.mangadex.org (HTTP 302 -> /edge/challenge),
    // while honest app User-Agents receive HTTP 200 image responses directly.
    const val MANGADEX_USER_AGENT = "ErumiNative/2.3.0 (Android; mobile)"

    fun isMangaDexHost(url: String): Boolean {
        val host = runCatching { URI(url).host?.lowercase(Locale.US) }.getOrNull() ?: return false
        return host == "mangadex.org" || host.endsWith(".mangadex.org") ||
            host == "mangadex.network" || host.endsWith(".mangadex.network")
    }

    fun userAgentForImageUrl(url: String): String =
        if (isMangaDexHost(url)) MANGADEX_USER_AGENT else USER_AGENT

    /**
     * Resolves the required `Referer` header for manga CDN/image URLs so Coil and
     * offline chapter downloads share one source of truth.
     */
    fun refererForImageUrl(url: String): String? {
        val host = runCatching { URI(url).host?.lowercase(Locale.US) }.getOrNull()
        if (host.isNullOrBlank()) return null
        return when {
            host == "2xstorage.com" || host.endsWith(".2xstorage.com") ||
                host == "manganato.gg" || host.endsWith(".manganato.gg") ||
                host == "manganato.com" || host.endsWith(".manganato.com") ||
                host == "manganelo.com" || host.endsWith(".manganelo.com") ||
                host == "readmanganato.com" || host.endsWith(".readmanganato.com") ||
                host == "natomanga.com" || host.endsWith(".natomanga.com") ||
                host == "nelomanga.net" || host.endsWith(".nelomanga.net") ||
                "2xstorage" in host || "manganato" in host || "natomanga" in host || "nelomanga" in host -> "https://www.manganato.gg/"
            host == "manhuaplus.org" || host.endsWith(".manhuaplus.org") ||
                host == "manhuaplus.com" || host.endsWith(".manhuaplus.com") -> "https://manhuaplus.org/"
            host == "asurascans.com" || host.endsWith(".asurascans.com") -> "https://asurascans.com/"
            host == "asura.gg" || host.endsWith(".asura.gg") ||
                host == "asuracomic.net" || host.endsWith(".asuracomic.net") -> "https://asuracomic.net/"
            host == "flamecomics.xyz" || host.endsWith(".flamecomics.xyz") ||
                host == "flamecomics.com" || host.endsWith(".flamecomics.com") ||
                host == "flamescans.org" || host.endsWith(".flamescans.org") -> "https://flamecomics.xyz/"
            host == "manhuascan.us" || host.endsWith(".manhuascan.us") -> "https://manhuascan.us/"
            host == "manhuascan.io" || host.endsWith(".manhuascan.io") ||
                host == "manhuaus.com" || host.endsWith(".manhuaus.com") ||
                host == "manhuaus.org" || host.endsWith(".manhuaus.org") -> "https://manhuascan.io/"
            host == "elftoon.net" || host.endsWith(".elftoon.net") ||
                host == "elftoon.com" || host.endsWith(".elftoon.com") -> "https://elftoon.net/"
            host == "mangadex.org" || host.endsWith(".mangadex.org") ||
                host == "mangadex.network" || host.endsWith(".mangadex.network") -> "https://mangadex.org/"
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
            .followSslRedirects(false)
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
