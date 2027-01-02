package com.erumi.nativeapp.features.settings

import android.app.Application
import android.content.Intent
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import coil.Coil
import coil.annotation.ExperimentalCoilApi
import com.erumi.nativeapp.ErumiApplication
import com.erumi.nativeapp.core.download.DownloadHelper
import com.erumi.nativeapp.core.download.ErumiDownloadUtil
import com.erumi.nativeapp.core.sync.SyncOutcome
import com.erumi.nativeapp.core.sync.SyncSettings
import com.erumi.nativeapp.domain.model.UserSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val settings: UserSettings = UserSettings(),
    val syncSettings: SyncSettings = SyncSettings(),
    val libraryUpdateSettings: com.erumi.nativeapp.core.notifications.LibraryUpdateSettings =
        com.erumi.nativeapp.core.notifications.LibraryUpdateSettings(),
    val isSyncing: Boolean = false,
    val isTestingSync: Boolean = false,
    val cacheClearedMessage: String? = null,
    val isIgnoringBatteryOptimizations: Boolean = true
)

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val container = ErumiApplication.container(application)
    private val preferencesDataStore = container.userPreferencesDataStore
    private val syncManager = container.desktopSyncManager
    private val libraryUpdatePrefs = container.libraryUpdatePreferences
    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()
    private var lastWifiOnly: Boolean? = null

    init {
        viewModelScope.launch {
            preferencesDataStore.userSettingsFlow.collect { s ->
                _uiState.update { it.copy(settings = s) }
                if (lastWifiOnly != s.wifiOnlyDownloads) {
                    lastWifiOnly = s.wifiOnlyDownloads
                    viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                        ErumiDownloadUtil.updateRequirements(getApplication(), s.wifiOnlyDownloads)
                    }
                }
            }
        }
        viewModelScope.launch {
            syncManager.preferences.settingsFlow.collect { s ->
                _uiState.update { it.copy(syncSettings = s) }
            }
        }
        viewModelScope.launch {
            libraryUpdatePrefs.settingsFlow.collect { s ->
                _uiState.update { it.copy(libraryUpdateSettings = s) }
            }
        }
        checkBatteryOptimization()
    }

    fun checkBatteryOptimization() {
        val isIgnoring = DownloadHelper.isIgnoringBatteryOptimizations(getApplication())
        _uiState.update { it.copy(isIgnoringBatteryOptimizations = isIgnoring) }
    }

    fun requestBatteryOptimization(): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            DownloadHelper.getBatteryOptimizationIntent(getApplication())
        } else {
            null
        }
    }

    fun setPreferredQuality(quality: String) {
        viewModelScope.launch { preferencesDataStore.updatePreferredQuality(quality) }
    }

    fun setAutoNext(autoNext: Boolean) {
        viewModelScope.launch { preferencesDataStore.updateAutoNextEpisode(autoNext) }
    }

    fun setDefaultAudio(audio: String) {
        viewModelScope.launch { preferencesDataStore.updateDefaultAudio(audio) }
    }

    fun setSkipIntro(skip: Boolean) {
        viewModelScope.launch { preferencesDataStore.updateSkipIntro(skip) }
    }

    fun setSkipIntroSeconds(seconds: Int) {
        viewModelScope.launch { preferencesDataStore.updateSkipIntroSeconds(seconds) }
    }

    fun setDefaultSubtitleLang(lang: String) {
        viewModelScope.launch { preferencesDataStore.updateDefaultSubtitleLang(lang) }
    }

    fun setWifiOnlyDownloads(wifiOnly: Boolean) {
        viewModelScope.launch {
            preferencesDataStore.updateWifiOnlyDownloads(wifiOnly)
        }
    }

    fun setLibraryUpdatesEnabled(enabled: Boolean) {
        viewModelScope.launch {
            libraryUpdatePrefs.setEnabled(enabled)
            val updated = libraryUpdatePrefs.getSettings()
            com.erumi.nativeapp.core.notifications.LibraryUpdateScheduler.syncSchedule(getApplication(), updated)
        }
    }

    fun setLibraryUpdatesInterval(hours: Int) {
        viewModelScope.launch {
            libraryUpdatePrefs.setIntervalHours(hours)
            val updated = libraryUpdatePrefs.getSettings()
            com.erumi.nativeapp.core.notifications.LibraryUpdateScheduler.syncSchedule(getApplication(), updated)
        }
    }

    fun setLibraryUpdatesWifiOnly(wifiOnly: Boolean) {
        viewModelScope.launch {
            libraryUpdatePrefs.setWifiOnly(wifiOnly)
            val updated = libraryUpdatePrefs.getSettings()
            com.erumi.nativeapp.core.notifications.LibraryUpdateScheduler.syncSchedule(getApplication(), updated)
        }
    }

    fun checkLibraryUpdatesNow() {
        com.erumi.nativeapp.core.notifications.LibraryUpdateScheduler.checkNow(getApplication())
        _uiState.update { it.copy(cacheClearedMessage = "Checking your library for updates in the background...") }
    }

    fun setAppTheme(theme: String) {
        viewModelScope.launch {
            preferencesDataStore.updateAppTheme(theme)
        }
    }

    fun setThemeMode(mode: String) {
        viewModelScope.launch {
            preferencesDataStore.updateThemeMode(mode)
        }
    }

    @OptIn(ExperimentalCoilApi::class)
    fun clearImageCache() {
        viewModelScope.launch(Dispatchers.IO) {
            val imageLoader = Coil.imageLoader(getApplication())
            imageLoader.memoryCache?.clear()
            imageLoader.diskCache?.clear()
            _uiState.update { it.copy(cacheClearedMessage = "Image cache cleared successfully!") }
        }
    }

    fun dismissCacheMessage() {
        _uiState.update { it.copy(cacheClearedMessage = null) }
    }

    fun saveSyncConfig(serverUrl: String, pairingCode: String) {
        viewModelScope.launch {
            syncManager.preferences.saveServerConfig(serverUrl, pairingCode)
            _uiState.update { it.copy(cacheClearedMessage = "Desktop Sync settings saved.") }
        }
    }

    fun testSyncConnection(serverUrl: String? = null) {
        if (_uiState.value.isTestingSync) return
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingSync = true) }
            val url = serverUrl ?: _uiState.value.syncSettings.serverUrl
            when (val res = syncManager.testConnection(url)) {
                is SyncOutcome.Success -> {
                    val info = res.data
                    val msg = "Connected to ${info.app ?: "ErumiDesktop"} ${info.version.orEmpty()}".trim()
                    _uiState.update { it.copy(isTestingSync = false, cacheClearedMessage = msg) }
                }
                is SyncOutcome.Error -> {
                    _uiState.update { it.copy(isTestingSync = false, cacheClearedMessage = res.message) }
                }
            }
        }
    }

    fun syncWithDesktop(serverUrlOverride: String? = null, pairingCodeOverride: String? = null) {
        if (_uiState.value.isSyncing) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true) }
            when (val res = syncManager.syncNow(serverUrlOverride, pairingCodeOverride)) {
                is SyncOutcome.Success -> {
                    val st = res.data
                    val msg = "Synced: ${st.animeLibraryCount} anime, ${st.mangaLibraryCount} manhua, ${st.animeHistoryCount + st.mangaHistoryCount} history"
                    _uiState.update { it.copy(isSyncing = false, cacheClearedMessage = msg) }
                }
                is SyncOutcome.Error -> {
                    _uiState.update { it.copy(isSyncing = false, cacheClearedMessage = res.message) }
                }
            }
        }
    }
}
