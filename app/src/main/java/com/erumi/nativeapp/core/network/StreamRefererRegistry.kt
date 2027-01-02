package com.erumi.nativeapp.core.network

import java.net.URI
import java.util.Collections
import java.util.LinkedHashMap
import java.util.Locale

object StreamRefererRegistry {
    private const val MAX_ENTRIES = 500
    private val sharedDomainSuffixes = setOf(
        "co.uk", "org.uk", "ac.uk", "gov.uk", "me.uk",
        "com.au", "net.au", "org.au",
        "co.jp", "ne.jp", "or.jp",
        "co.in", "net.in", "org.in",
        "com.mx", "co.za", "net.br", "com.br",
        "co.nz", "co.kr", "com.cn", "com.tw", "com.sg", "com.ph",
        "r2.dev", "workers.dev", "pages.dev",
        "b-cdn.net", "bunny.net", "amazonaws.com",
        "cloudfront.net", "akamaihd.net", "fastly.net", "azureedge.net",
        "googleapis.com", "googleusercontent.com", "github.io", "vercel.app", "netlify.app",
        "cloudflarestorage.com", "digitaloceanspaces.com"
    )
    private val referers: MutableMap<String, String> = Collections.synchronizedMap(
        object : LinkedHashMap<String, String>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>) = size > MAX_ENTRIES
        }
    )

    private fun extractRootDomain(host: String): String? {
        val parts = host.split(".")
        if (parts.size < 2) return null
        val lastTwo = parts.takeLast(2).joinToString(".")
        return if (lastTwo in sharedDomainSuffixes || parts.last().length == 2 && parts[parts.size - 2].length <= 3) {
            null
        } else {
            lastTwo
        }
    }

    fun register(keyOrUrl: String, referer: String) {
        if (referer.isBlank() || keyOrUrl.isBlank()) return
        referers[keyOrUrl] = referer
        try {
            val u = URI(keyOrUrl)
            val host = u.host?.lowercase(Locale.US)
            if (!host.isNullOrBlank()) {
                referers[host] = referer
                extractRootDomain(host)?.let { rootDomain ->
                    referers[rootDomain] = referer
                }
            }
            if (!u.scheme.isNullOrBlank() && !host.isNullOrBlank()) {
                val cleanUrl = "${u.scheme.lowercase(Locale.US)}://$host${u.path.orEmpty()}"
                referers[cleanUrl] = referer
            }
        } catch (_: Exception) {
            // Non-URI keys (like downloadId) only map directly
        }
    }

    fun getReferer(url: String, customCacheKey: String? = null): String? {
        if (!customCacheKey.isNullOrBlank()) {
            referers[customCacheKey]?.let { return it }
        }
        referers[url]?.let { return it }
        try {
            val u = URI(url)
            val host = u.host?.lowercase(Locale.US)
            if (!u.scheme.isNullOrBlank() && !host.isNullOrBlank()) {
                val cleanUrl = "${u.scheme.lowercase(Locale.US)}://$host${u.path.orEmpty()}"
                referers[cleanUrl]?.let { return it }
            }
            if (!host.isNullOrBlank()) {
                referers[host]?.let { return it }
                extractRootDomain(host)?.let { rootDomain ->
                    referers[rootDomain]?.let { return it }
                }
            }
        } catch (_: Exception) {
            // Ignored
        }
        return null
    }

    fun unregister(keyOrUrl: String) {
        if (keyOrUrl.isBlank()) return
        referers.remove(keyOrUrl)
    }
}
