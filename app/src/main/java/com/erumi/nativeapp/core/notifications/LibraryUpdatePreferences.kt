package com.erumi.nativeapp.core.notifications

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.libraryUpdateDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "erumi_library_updates_prefs"
)

class LibraryUpdatePreferences(
    private val context: Context,
    private val gson: Gson = Gson()
) {
    private object Keys {
        val ENABLED = booleanPreferencesKey("enabled")
        val INTERVAL_HOURS = intPreferencesKey("interval_hours")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only")
        val LAST_CHECKED_AT_MS = longPreferencesKey("last_checked_at_ms")
        val KNOWN_STATE_JSON = stringPreferencesKey("known_state_json")
        val NOTIFICATIONS_JSON = stringPreferencesKey("in_app_notifications_json")
    }

    private val mapType = object : TypeToken<Map<String, Double>>() {}.type
    private val notificationListType = object : TypeToken<List<InAppNotification>>() {}.type

    val notificationsFlow: Flow<List<InAppNotification>> = context.libraryUpdateDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs -> parseNotifications(prefs[Keys.NOTIFICATIONS_JSON]) }

    val unreadCountFlow: Flow<Int> = notificationsFlow.map { InAppNotificationStore.countUnread(it) }

    val settingsFlow: Flow<LibraryUpdateSettings> = context.libraryUpdateDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs ->
            val rawInterval = prefs[Keys.INTERVAL_HOURS] ?: LibraryUpdateSettings.DEFAULT_INTERVAL_HOURS
            val safeInterval = if (rawInterval in LibraryUpdateSettings.ALLOWED_INTERVALS) {
                rawInterval
            } else {
                LibraryUpdateSettings.DEFAULT_INTERVAL_HOURS
            }
            LibraryUpdateSettings(
                enabled = prefs[Keys.ENABLED] ?: false,
                intervalHours = safeInterval,
                wifiOnly = prefs[Keys.WIFI_ONLY] ?: true,
                lastCheckedAtMs = prefs[Keys.LAST_CHECKED_AT_MS] ?: 0L
            )
        }

    suspend fun getSettings(): LibraryUpdateSettings = settingsFlow.first()

    suspend fun setEnabled(enabled: Boolean) {
        context.libraryUpdateDataStore.edit { it[Keys.ENABLED] = enabled }
    }

    suspend fun setIntervalHours(hours: Int) {
        val safe = if (hours in LibraryUpdateSettings.ALLOWED_INTERVALS) {
            hours
        } else {
            LibraryUpdateSettings.DEFAULT_INTERVAL_HOURS
        }
        context.libraryUpdateDataStore.edit { it[Keys.INTERVAL_HOURS] = safe }
    }

    suspend fun setWifiOnly(wifiOnly: Boolean) {
        context.libraryUpdateDataStore.edit { it[Keys.WIFI_ONLY] = wifiOnly }
    }

    suspend fun recordCheckedAt(timestampMs: Long) {
        context.libraryUpdateDataStore.edit { it[Keys.LAST_CHECKED_AT_MS] = timestampMs }
    }

    suspend fun getKnownState(): MutableMap<String, Double> {
        val raw = context.libraryUpdateDataStore.data
            .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
            .first()[Keys.KNOWN_STATE_JSON]
        if (raw.isNullOrBlank()) return mutableMapOf()
        return runCatching {
            gson.fromJson<Map<String, Double>>(raw, mapType)?.toMutableMap() ?: mutableMapOf()
        }.getOrElse { mutableMapOf() }
    }

    suspend fun saveKnownState(state: Map<String, Double>) {
        val json = runCatching { gson.toJson(state) }.getOrNull() ?: return
        context.libraryUpdateDataStore.edit { it[Keys.KNOWN_STATE_JSON] = json }
    }

    suspend fun appendNotifications(
        updates: List<LibraryUpdateItem>,
        nowMs: Long = System.currentTimeMillis()
    ) {
        if (updates.isEmpty()) return
        context.libraryUpdateDataStore.edit { prefs ->
            val current = parseNotifications(prefs[Keys.NOTIFICATIONS_JSON])
            val merged = InAppNotificationStore.mergeNewItems(current, updates, nowMs)
            val json = runCatching { gson.toJson(merged) }.getOrNull()
            if (json != null) {
                prefs[Keys.NOTIFICATIONS_JSON] = json
            }
        }
    }

    suspend fun markNotificationRead(id: String) {
        context.libraryUpdateDataStore.edit { prefs ->
            val current = parseNotifications(prefs[Keys.NOTIFICATIONS_JSON])
            val updated = InAppNotificationStore.markRead(current, id)
            val json = runCatching { gson.toJson(updated) }.getOrNull()
            if (json != null) {
                prefs[Keys.NOTIFICATIONS_JSON] = json
            }
        }
    }

    suspend fun markAllNotificationsRead() {
        context.libraryUpdateDataStore.edit { prefs ->
            val current = parseNotifications(prefs[Keys.NOTIFICATIONS_JSON])
            val updated = InAppNotificationStore.markAllRead(current)
            val json = runCatching { gson.toJson(updated) }.getOrNull()
            if (json != null) {
                prefs[Keys.NOTIFICATIONS_JSON] = json
            }
        }
    }

    suspend fun clearNotifications() {
        context.libraryUpdateDataStore.edit { prefs ->
            prefs.remove(Keys.NOTIFICATIONS_JSON)
        }
    }

    private fun parseNotifications(raw: String?): List<InAppNotification> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            gson.fromJson<List<InAppNotification>>(raw, notificationListType) ?: emptyList()
        }.getOrElse { emptyList() }
    }
}
