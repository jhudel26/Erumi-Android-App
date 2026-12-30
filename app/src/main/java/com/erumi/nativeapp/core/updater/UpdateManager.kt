package com.erumi.nativeapp.core.updater

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Lifecycle-aware coordinator for checking updates from Cloudflare R2
 * and handing off verified release downloads to the system browser.
 */
class UpdateManager private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val preferences = UpdatePreferences(appContext)
    private val checker = UpdateChecker(appContext)

    private val _uiState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val uiState: StateFlow<UpdateUiState> = _uiState.asStateFlow()

    private val jobLock = Any()
    private var checkJob: Job? = null
    private var activeCheckIsForced: Boolean = false
    @Volatile private var hasCheckedThisSession: Boolean = false
    @Volatile private var legacyCleanupDone: Boolean = false

    /**
     * Checks for updates if [force] is true, on the first check of the app session,
     * or if the last successful check is older than [UpdateConfig.CHECK_INTERVAL_MS].
     * Safe to call on startup and foreground resume.
     */
    fun checkForUpdates(force: Boolean = false) {
        synchronized(jobLock) {
            if (checkJob?.isActive == true) {
                if (force && !activeCheckIsForced) {
                    checkJob?.cancel()
                } else {
                    return
                }
            }

            val isFirstSessionCheck = !hasCheckedThisSession
            activeCheckIsForced = force

            checkJob = scope.launch {
                val (installedCode, installedName, snapshot) = withContext(Dispatchers.IO) {
                    val version = checker.getInstalledVersion()
                    val snap = preferences.getSnapshot()
                    if (!legacyCleanupDone) {
                        // Clean up any leftover in-app update APKs from older releases.
                        val legacyUpdatesDir = File(appContext.filesDir, UpdateConfig.UPDATES_DIR_NAME)
                        if (legacyUpdatesDir.exists()) {
                            runCatching { legacyUpdatesDir.deleteRecursively() }
                        }
                        if (snap.pendingVersionCode > 0 || !snap.pendingApkPath.isNullOrBlank()) {
                            preferences.clearPendingApk()
                        }
                        legacyCleanupDone = true
                    }
                    Triple(version.first, version.second, snap)
                }

                if (!force && !isFirstSessionCheck) {
                    val elapsed = System.currentTimeMillis() - snapshot.lastSuccessfulCheckAtMs
                    if (snapshot.lastSuccessfulCheckAtMs > 0L && elapsed >= 0L && elapsed < UpdateConfig.CHECK_INTERVAL_MS) {
                        return@launch
                    }
                } else if (force) {
                    _uiState.value = UpdateUiState.Checking
                }

                when (val result = checker.checkForUpdate()) {
                    is UpdateCheckResult.UpToDate -> {
                        hasCheckedThisSession = true
                        preferences.recordSuccessfulCheck()
                        if (force) {
                            _uiState.value = UpdateUiState.UpToDate(installedName, installedCode)
                        } else if (_uiState.value is UpdateUiState.Checking) {
                            _uiState.value = UpdateUiState.Idle
                        }
                    }

                    is UpdateCheckResult.UpdateAvailable -> {
                        hasCheckedThisSession = true
                        preferences.recordSuccessfulCheck()

                        // Skip optional prompt if user tapped "Remind Me Later" for this version
                        if (!force && !result.isMandatory &&
                            snapshot.dismissedVersionCode == result.manifest.versionCode
                        ) {
                            return@launch
                        }

                        _uiState.value = UpdateUiState.Available(
                            manifest = result.manifest,
                            currentVersionName = result.installedVersionName,
                            currentVersionCode = result.installedVersionCode,
                            isMandatory = result.isMandatory,
                            isUnsupportedVersion = result.isUnsupportedVersion
                        )
                    }

                    is UpdateCheckResult.Error -> {
                        hasCheckedThisSession = true
                        Log.w(UpdateConfig.TAG, "Update check error: ${result.message}")
                        val current = _uiState.value
                        val keepMandatory = current is UpdateUiState.Available && current.isMandatory
                        if (force && !keepMandatory) {
                            _uiState.value = UpdateUiState.Error(
                                message = result.message,
                                isMandatory = false,
                                canRetry = true,
                                manifest = null
                            )
                        } else if (_uiState.value is UpdateUiState.Checking) {
                            _uiState.value = UpdateUiState.Idle
                        }
                    }
                }
            }
        }
    }

    fun remindMeLater(manifest: UpdateManifest) {
        scope.launch {
            preferences.setDismissedVersionCode(manifest.versionCode)
            _uiState.value = UpdateUiState.Idle
        }
    }

    fun retryLastCheck() {
        checkForUpdates(force = true)
    }

    fun dismissDialog() {
        val state = _uiState.value
        val isMandatory = when (state) {
            is UpdateUiState.Available -> state.isMandatory
            is UpdateUiState.Error -> state.isMandatory
            else -> false
        }
        if (!isMandatory) {
            synchronized(jobLock) {
                if (activeCheckIsForced) {
                    checkJob?.cancel()
                }
            }
            _uiState.value = UpdateUiState.Idle
        }
    }

    companion object {
        @Volatile
        private var instance: UpdateManager? = null

        fun getInstance(context: Context): UpdateManager {
            return instance ?: synchronized(this) {
                instance ?: UpdateManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
