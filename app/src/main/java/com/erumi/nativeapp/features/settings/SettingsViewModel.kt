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
import com.erumi.nativeapp.domain.model.UserSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val settings: UserSettings = UserSettings(),
    val cacheClearedMessage: String? = null,
    val isIgnoringBatteryOptimizations: Boolean = true
)

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val preferencesDataStore = ErumiApplication.container(application).userPreferencesDataStore
    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()
    private var lastWifiOnly: Boolean? = null

    init {
        viewModelScope.launch {
            preferencesDataStore.userSettingsFlow.collect { s ->
                _uiState.update { it.copy(settings = s) }
                if (lastWifiOnly != s.wifiOnlyDownloads) {
                    lastWifiOnly = s.wifiOnlyDownloads
                    ErumiDownloadUtil.updateRequirements(getApplication(), s.wifiOnlyDownloads)
                }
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

    fun setAppTheme(theme: String) {
        viewModelScope.launch {
            preferencesDataStore.updateAppTheme(theme)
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
}
