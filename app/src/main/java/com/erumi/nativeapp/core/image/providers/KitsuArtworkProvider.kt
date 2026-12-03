package com.erumi.nativeapp.core.image.providers

import android.util.Log
import com.erumi.nativeapp.core.network.ApiClient
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder

/**
 * Kitsu artwork provider.
 * Acts as third fallback after AniList and Jikan.
 */
class KitsuArtworkProvider(
    private val client: OkHttpClient = ApiClient.okHttpClient,
    private val gson: Gson = Gson()
) {
    private val TAG = "ERUMI_IMAGE_KITSU"
    private val BASE_URL = "https://kitsu.io/api/edge"

    suspend fun searchAnime(query: String): KitsuAnime? = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext null

        try {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            val request = Request.Builder()
                .url("$BASE_URL/anime?filter[text]=$encoded&page[limit]=1")
                .header("Accept", "application/vnd.api+json")
                .header("Content-Type", "application/vnd.api+json")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "Kitsu search failed: ${response.code}")
                    return@withContext null
                }

                val body = response.body?.string() ?: return@withContext null
                val json = gson.fromJson(body, JsonObject::class.java) ?: return@withContext null
                val dataArray = json.get("data")?.takeIf { it.isJsonArray }?.asJsonArray
                    ?: return@withContext null

                dataArray.firstOrNull()?.takeIf { it.isJsonObject }?.let { elem ->
                    parseKitsuAnime(elem.asJsonObject)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error searching Kitsu: ${e.message}")
            null
        }
    }

    suspend fun getAnimeById(kitsuId: Int): KitsuAnime? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("$BASE_URL/anime/$kitsuId")
                .header("Accept", "application/vnd.api+json")
                .header("Content-Type", "application/vnd.api+json")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "Kitsu get by ID failed: ${response.code}")
                    return@withContext null
                }

                val body = response.body?.string() ?: return@withContext null
                val json = gson.fromJson(body, JsonObject::class.java) ?: return@withContext null
                val data = json.get("data")?.takeIf { it.isJsonObject }?.asJsonObject
                    ?: return@withContext null

                parseKitsuAnime(data)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error getting Kitsu by ID: ${e.message}")
            null
        }
    }

    private fun parseKitsuAnime(data: JsonObject): KitsuAnime {
        val attributes = data.get("attributes")?.takeIf { it.isJsonObject }?.asJsonObject
        val titles = attributes?.get("titles")?.takeIf { it.isJsonObject }?.asJsonObject
        val posterImage = attributes?.get("posterImage")?.takeIf { it.isJsonObject }?.asJsonObject
        val coverImage = attributes?.get("coverImage")?.takeIf { it.isJsonObject }?.asJsonObject

        return KitsuAnime(
            kitsuId = data.get("id").asStringOrNull() ?: "",
            canonicalTitle = attributes?.get("canonicalTitle").asStringOrNull() ?: "",
            titleEnglish = titles?.get("en").asStringOrNull(),
            titleJapanese = titles?.get("ja_jp").asStringOrNull() ?: titles?.get("en_jp").asStringOrNull(),
            posterUrl = posterImage?.get("original").asStringOrNull(),
            coverUrl = coverImage?.get("original").asStringOrNull(),
            startDate = attributes?.get("startDate").asStringOrNull(),
            episodeCount = attributes?.get("episodeCount").asIntOrNull(),
            subtype = attributes?.get("subtype").asStringOrNull()
        )
    }

    private fun JsonElement?.asStringOrNull(): String? =
        if (this != null && !isJsonNull && isJsonPrimitive) asString else null

    private fun JsonElement?.asIntOrNull(): Int? =
        if (this != null && !isJsonNull && isJsonPrimitive) runCatching { asInt }.getOrNull() else null
}

data class KitsuAnime(
    val kitsuId: String,
    val canonicalTitle: String,
    val titleEnglish: String?,
    val titleJapanese: String?,
    val posterUrl: String?,
    val coverUrl: String?,
    val startDate: String?,
    val episodeCount: Int?,
    val subtype: String?
)
