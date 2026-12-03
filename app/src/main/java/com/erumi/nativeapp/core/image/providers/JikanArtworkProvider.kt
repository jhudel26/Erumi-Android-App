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
 * Jikan (MyAnimeList API) artwork provider.
 * Acts as second fallback after AniList.
 */
class JikanArtworkProvider(
    private val client: OkHttpClient = ApiClient.okHttpClient,
    private val gson: Gson = Gson()
) {
    private val TAG = "ERUMI_IMAGE_JIKAN"
    private val BASE_URL = "https://api.jikan.moe/v4"

    suspend fun searchAnime(query: String): JikanAnime? = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext null

        try {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            val request = Request.Builder()
                .url("$BASE_URL/anime?q=$encoded&limit=1")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "Jikan search failed: ${response.code}")
                    return@withContext null
                }

                val body = response.body?.string() ?: return@withContext null
                val json = gson.fromJson(body, JsonObject::class.java) ?: return@withContext null
                val dataArray = json.get("data")?.takeIf { it.isJsonArray }?.asJsonArray
                    ?: return@withContext null

                dataArray.firstOrNull()?.takeIf { it.isJsonObject }?.let { elem ->
                    parseJikanAnime(elem.asJsonObject)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error searching Jikan: ${e.message}")
            null
        }
    }

    suspend fun getAnimeById(malId: Int): JikanAnime? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("$BASE_URL/anime/$malId/full")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "Jikan get by ID failed: ${response.code}")
                    return@withContext null
                }

                val body = response.body?.string() ?: return@withContext null
                val json = gson.fromJson(body, JsonObject::class.java) ?: return@withContext null
                val data = json.get("data")?.takeIf { it.isJsonObject }?.asJsonObject
                    ?: return@withContext null

                parseJikanAnime(data)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error getting Jikan by ID: ${e.message}")
            null
        }
    }

    private fun parseJikanAnime(data: JsonObject): JikanAnime {
        val titlesArray = data.get("titles")?.takeIf { it.isJsonArray }?.asJsonArray
        val titleEnglish = titlesArray?.firstOrNull {
            it.isJsonObject && it.asJsonObject.get("type").asStringOrNull() == "English"
        }?.asJsonObject?.get("title").asStringOrNull()
        val titleJapanese = titlesArray?.firstOrNull {
            it.isJsonObject && it.asJsonObject.get("type").asStringOrNull() == "Japanese"
        }?.asJsonObject?.get("title").asStringOrNull()

        val images = data.get("images")?.takeIf { it.isJsonObject }?.asJsonObject
        val jpg = images?.get("jpg")?.takeIf { it.isJsonObject }?.asJsonObject
        val webp = images?.get("webp")?.takeIf { it.isJsonObject }?.asJsonObject

        return JikanAnime(
            malId = data.get("mal_id").asIntOrNull() ?: 0,
            title = data.get("title").asStringOrNull() ?: "",
            titleEnglish = titleEnglish,
            titleJapanese = titleJapanese,
            imageUrl = jpg?.get("large_image_url").asStringOrNull() ?: jpg?.get("image_url").asStringOrNull(),
            webpUrl = webp?.get("large_image_url").asStringOrNull() ?: webp?.get("image_url").asStringOrNull(),
            year = data.get("year").asIntOrNull(),
            season = data.get("season").asStringOrNull(),
            type = data.get("type").asStringOrNull(),
            episodes = data.get("episodes").asIntOrNull()
        )
    }

    private fun JsonElement?.asStringOrNull(): String? =
        if (this != null && !isJsonNull && isJsonPrimitive) asString else null

    private fun JsonElement?.asIntOrNull(): Int? =
        if (this != null && !isJsonNull && isJsonPrimitive) runCatching { asInt }.getOrNull() else null
}

data class JikanAnime(
    val malId: Int,
    val title: String,
    val titleEnglish: String?,
    val titleJapanese: String?,
    val imageUrl: String?,
    val webpUrl: String?,
    val year: Int?,
    val season: String?,
    val type: String?,
    val episodes: Int?
)
