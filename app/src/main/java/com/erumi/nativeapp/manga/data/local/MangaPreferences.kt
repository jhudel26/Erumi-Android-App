package com.erumi.nativeapp.manga.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.erumi.nativeapp.manga.domain.models.DEFAULT_AUTO_SCROLL_SECONDS
import com.erumi.nativeapp.manga.domain.models.MAX_AUTO_SCROLL_SECONDS
import com.erumi.nativeapp.manga.domain.models.MIN_AUTO_SCROLL_SECONDS
import com.erumi.nativeapp.manga.domain.models.MangaDownloadSettings
import com.erumi.nativeapp.manga.domain.models.MangaImageScale
import com.erumi.nativeapp.manga.domain.models.MangaReadingDirection
import com.erumi.nativeapp.manga.domain.models.MangaReadingMode
import com.erumi.nativeapp.manga.domain.models.MangaReaderSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.mangaDataStore: DataStore<Preferences> by preferencesDataStore(name = "erumi_manga_preferences")
private val Context.experienceDataStore: DataStore<Preferences> by preferencesDataStore(name = "erumi_experience_prefs")

enum class ErumiExperience {
    SELECTOR,
    ANIME,
    MANGA
}

class ExperiencePreferences(private val context: Context) {
    private object Keys {
        val LAST_EXPERIENCE = stringPreferencesKey("last_experience")
        val SKIP_SELECTOR = booleanPreferencesKey("skip_selector_on_launch")
        val ANIME_TUTORIAL_COMPLETED = booleanPreferencesKey("anime_tutorial_completed")
        val MANGA_TUTORIAL_COMPLETED = booleanPreferencesKey("manga_tutorial_completed")
    }

    val lastExperience: Flow<ErumiExperience> = context.experienceDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs ->
            when (prefs[Keys.LAST_EXPERIENCE]) {
                ErumiExperience.ANIME.name -> ErumiExperience.ANIME
                ErumiExperience.MANGA.name -> ErumiExperience.MANGA
                else -> ErumiExperience.SELECTOR
            }
        }

    val skipSelectorOnLaunch: Flow<Boolean> = context.experienceDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[Keys.SKIP_SELECTOR] ?: false }

    val animeTutorialCompleted: Flow<Boolean> = context.experienceDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[Keys.ANIME_TUTORIAL_COMPLETED] ?: false }

    val mangaTutorialCompleted: Flow<Boolean> = context.experienceDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[Keys.MANGA_TUTORIAL_COMPLETED] ?: false }

    suspend fun setLastExperience(experience: ErumiExperience) {
        context.experienceDataStore.edit {
            it[Keys.LAST_EXPERIENCE] = experience.name
        }
    }

    suspend fun setSkipSelectorOnLaunch(skip: Boolean) {
        context.experienceDataStore.edit {
            it[Keys.SKIP_SELECTOR] = skip
        }
    }

    suspend fun setAnimeTutorialCompleted(completed: Boolean) {
        context.experienceDataStore.edit {
            it[Keys.ANIME_TUTORIAL_COMPLETED] = completed
        }
    }

    suspend fun setMangaTutorialCompleted(completed: Boolean) {
        context.experienceDataStore.edit {
            it[Keys.MANGA_TUTORIAL_COMPLETED] = completed
        }
    }
}

class MangaPreferencesDataStore(private val context: Context) {
    private object Keys {
        val ACTIVE_SOURCE = stringPreferencesKey("active_source")
        val READING_MODE = stringPreferencesKey("reading_mode")
        val READING_DIRECTION = stringPreferencesKey("reading_direction")
        val IMAGE_SCALE = stringPreferencesKey("image_scale")
        val FULLSCREEN = booleanPreferencesKey("fullscreen_reader")
        val AUTO_SAVE = booleanPreferencesKey("auto_save_progress")
        val AUTO_SCROLL_INTERVAL_SEC = intPreferencesKey("auto_scroll_interval_sec")
        val KEEP_SCREEN_ON = booleanPreferencesKey("reader_keep_screen_on")
        val DIMMER_ALPHA = androidx.datastore.preferences.core.floatPreferencesKey("reader_dimmer_alpha")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only_downloads")
        val DOWNLOAD_LOCATION = stringPreferencesKey("download_location")
    }

    val activeSourceId: Flow<String> = context.mangaDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs ->
            prefs[Keys.ACTIVE_SOURCE] ?: com.erumi.nativeapp.manga.data.sources.MangaSourceManager.AUTO_SOURCE_ID
        }

    val readerSettings: Flow<MangaReaderSettings> = context.mangaDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs ->
            MangaReaderSettings(
                readingMode = prefs[Keys.READING_MODE]?.let {
                    runCatching { MangaReadingMode.valueOf(it) }.getOrDefault(MangaReadingMode.VERTICAL)
                } ?: MangaReadingMode.VERTICAL,
                readingDirection = prefs[Keys.READING_DIRECTION]?.let {
                    runCatching { MangaReadingDirection.valueOf(it) }.getOrDefault(MangaReadingDirection.LTR)
                } ?: MangaReadingDirection.LTR,
                imageScale = prefs[Keys.IMAGE_SCALE]?.let {
                    runCatching { MangaImageScale.valueOf(it) }.getOrDefault(MangaImageScale.FIT_WIDTH)
                } ?: MangaImageScale.FIT_WIDTH,
                fullscreen = prefs[Keys.FULLSCREEN] ?: true,
                autoSaveProgress = prefs[Keys.AUTO_SAVE] ?: true,
                autoScrollIntervalSec = (prefs[Keys.AUTO_SCROLL_INTERVAL_SEC] ?: DEFAULT_AUTO_SCROLL_SECONDS)
                    .coerceIn(MIN_AUTO_SCROLL_SECONDS, MAX_AUTO_SCROLL_SECONDS),
                keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: false,
                dimmerAlpha = (prefs[Keys.DIMMER_ALPHA] ?: 0f).coerceIn(0f, 0.6f)
            )
        }

    val downloadSettings: Flow<MangaDownloadSettings> = context.mangaDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs ->
            MangaDownloadSettings(
                wifiOnly = prefs[Keys.WIFI_ONLY] ?: true,
                downloadLocation = prefs[Keys.DOWNLOAD_LOCATION] ?: "manga_downloads"
            )
        }

    suspend fun setActiveSource(sourceId: String) {
        context.mangaDataStore.edit { it[Keys.ACTIVE_SOURCE] = sourceId }
    }

    suspend fun updateReaderSettings(settings: MangaReaderSettings) {
        context.mangaDataStore.edit {
            it[Keys.READING_MODE] = settings.readingMode.name
            it[Keys.READING_DIRECTION] = settings.readingDirection.name
            it[Keys.IMAGE_SCALE] = settings.imageScale.name
            it[Keys.FULLSCREEN] = settings.fullscreen
            it[Keys.AUTO_SAVE] = settings.autoSaveProgress
            it[Keys.AUTO_SCROLL_INTERVAL_SEC] = settings.autoScrollIntervalSec
                .coerceIn(MIN_AUTO_SCROLL_SECONDS, MAX_AUTO_SCROLL_SECONDS)
            it[Keys.KEEP_SCREEN_ON] = settings.keepScreenOn
            it[Keys.DIMMER_ALPHA] = settings.dimmerAlpha.coerceIn(0f, 0.6f)
        }
    }

    suspend fun updateDownloadSettings(settings: MangaDownloadSettings) {
        context.mangaDataStore.edit {
            it[Keys.WIFI_ONLY] = settings.wifiOnly
            it[Keys.DOWNLOAD_LOCATION] = settings.downloadLocation
        }
    }
}
