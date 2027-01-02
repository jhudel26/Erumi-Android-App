package com.erumi.nativeapp.core.network

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.erumi.nativeapp.core.common.Constants
import java.net.URI
import java.util.Locale

@OptIn(UnstableApi::class)
class ErumiDataSourceFactory(
    private val customReferer: String? = null,
    private val customHeaders: Map<String, String> = emptyMap()
) : DataSource.Factory {

    private val client = ApiClient.mediaOkHttpClient.newBuilder()
        .addInterceptor { chain ->
            val original = chain.request()
            val url = original.url.toString()
            val existingRef = original.header("Referer")

            val ref = when {
                !customReferer.isNullOrBlank() -> customReferer
                !existingRef.isNullOrBlank() -> existingRef
                else -> StreamRefererRegistry.getReferer(url) ?: defaultRefererFor(url)
            }

            val reqBuilder = original.newBuilder()
                .header("User-Agent", Constants.USER_AGENT)
                .header("Accept", "*/*")

            if (ref.isNotBlank()) {
                val refOrigin = ApiClient.safeOrigin(ref)
                val reqOrigin = ApiClient.safeOrigin(url)
                val fetchSite = if (refOrigin != null && refOrigin.equals(reqOrigin, ignoreCase = true)) {
                    "same-origin"
                } else {
                    "cross-site"
                }
                reqBuilder
                    .header("Referer", ref)
                    .header("Sec-Fetch-Dest", "empty")
                    .header("Sec-Fetch-Mode", "cors")
                    .header("Sec-Fetch-Site", fetchSite)
                refOrigin?.let { origin -> reqBuilder.header("Origin", origin) }
            }

            customHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }

            chain.proceed(reqBuilder.build())
        }
        .build()

    override fun createDataSource(): DataSource {
        val okHttpDataSource = OkHttpDataSource.Factory(client)
            .setUserAgent(Constants.USER_AGENT)
            .createDataSource()
        return DisguiseHeaderDataSource(okHttpDataSource)
    }

    companion object {
        fun defaultRefererFor(url: String): String {
            return try {
                val host = URI(url).host?.lowercase(Locale.US) ?: ""
                when {
                    "dramahot" in host || "drama1" in host || "zokoanime" in host -> "https://zokoanime.video/"
                    "megaplay.buzz" in host -> "https://megaplay.buzz/"
                    "rapid-cloud" in host || "rapidcloud" in host -> "https://rapid-cloud.co/"
                    "rabbitstream" in host -> "https://rabbitstream.net/"
                    "megacloud" in host -> "https://megacloud.tv/"
                    "dokicloud" in host -> "https://dokicloud.one/"
                    "sharecloud" in host -> "https://sharecloud.online/"
                    "streamtape" in host -> "https://streamtape.com/"
                    "mp4upload" in host -> "https://www.mp4upload.com/"
                    "vivibebe.site" in host || "ibyteimg.com" in host -> "https://vivibebe.site/"
                    "anidb.app" in host -> "${Constants.ANIDB_BASE_URL}/"
                    "anineko" in host -> "${Constants.ANINEKO_BASE_URL}/"
                    "allmanga" in host || "mkissa" in host -> Constants.ALLANIME_REFERER
                    "hianime" in host -> "${Constants.HIANIME_BASE_URL}/"
                    "krussdomi" in host -> "https://krussdomi.com/"
                    else -> ""
                }
            } catch (_: Exception) {
                ""
            }
        }
    }
}
