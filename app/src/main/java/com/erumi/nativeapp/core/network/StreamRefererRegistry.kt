package com.erumi.nativeapp.core.network

import java.net.URI
import java.util.Collections
import java.util.LinkedHashMap

object StreamRefererRegistry {
    private const val MAX_ENTRIES = 500
    private val referers: MutableMap<String, String> = Collections.synchronizedMap(
        object : LinkedHashMap<String, String>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>) = size > MAX_ENTRIES
        }
    )

    fun register(keyOrUrl: String, referer: String) {
        if (referer.isBlank() || keyOrUrl.isBlank()) return
        referers[keyOrUrl] = referer
        try {
            val u = URI(keyOrUrl)
            val host = u.host
            if (!host.isNullOrBlank()) {
                referers[host] = referer
                val parts = host.split(".")
                if (parts.size >= 2) {
                    val rootDomain = parts.takeLast(2).joinToString(".")
                    referers[rootDomain] = referer
                }
            }
            if (!u.scheme.isNullOrBlank() && !host.isNullOrBlank()) {
                val cleanUrl = "${u.scheme}://$host${u.path.orEmpty()}"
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
            val host = u.host
            if (!u.scheme.isNullOrBlank() && !host.isNullOrBlank()) {
                val cleanUrl = "${u.scheme}://$host${u.path.orEmpty()}"
                referers[cleanUrl]?.let { return it }
            }
            if (!host.isNullOrBlank()) {
                referers[host]?.let { return it }
                val parts = host.split(".")
                if (parts.size >= 2) {
                    val rootDomain = parts.takeLast(2).joinToString(".")
                    referers[rootDomain]?.let { return it }
                }
            }
        } catch (_: Exception) {
            // Ignored
        }
        return null
    }
}
