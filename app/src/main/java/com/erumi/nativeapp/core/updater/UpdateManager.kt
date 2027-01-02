package com.erumi.nativeapp.core.updater

import android.content.Context
import android.content.Intent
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
 * Lifecycle-aware coordinator for checking updates from Cloudflare R2,
 * downloading & cryptographically verifying APKs in-app, and launching
 * Android's native PackageInstaller UI in one tap (with browser fallback).
 */
class UpdateManager private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val preferences = UpdatePreferences(appContext)
    private val checker = UpdateChecker(appContext)
    private val downloader = ApkDownloader(appContext)
    private val verifier = ApkVerifier(appContext)
    private val installer = ApkInstaller(appContext)

    private val _uiState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val uiState: StateFlow<UpdateUiState> = _uiState.asStateFlow()

    private val jobLock = Any()
    private var checkJob: Job? = null
    private var downloadJob: Job? = null
    private var activeCheckIsForced: Boolean = false
    @Volatile private var lastIsUnsupportedVersion: Boolean = false
    @Volatile private var downloadCancelledByDismiss: Boolean = false
    @Volatile private var hasCheckedThisSession: Boolean = false
    @Volatile private var startupCleanupDone: Boolean = false

    fun createUnknownSourcesSettingsIntent(): Intent =
        installer.createUnknownSourcesSettingsIntent()

    /**
     * Checks for updates if [force] is true, on the first check of the app session,
     * or if the last successful check is older than [UpdateConfig.CHECK_INTERVAL_MS].
     */
    fun checkForUpdates(force: Boolean = false) {
        synchronized(jobLock) {
            if (downloadJob?.isActive == true) return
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
                    if (!startupCleanupDone) {
                        // Clean up already-installed or obsolete APK files only
                        if (snap.pendingVersionCode > 0 && snap.pendingVersionCode <= version.first) {
                            downloader.cleanupOtherVersions(keepVersionCode = null)
                            preferences.clearPendingApk()
                        } else if (snap.pendingVersionCode > 0) {
                            downloader.cleanupOtherVersions(keepVersionCode = snap.pendingVersionCode)
                        }
                        startupCleanupDone = true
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

                        // Skip optional prompt if user tapped "Remind Me Later" within the last 7 days
                        val snoozeElapsed = System.currentTimeMillis() - snapshot.dismissedAtMs
                        val snoozeActive = snapshot.dismissedVersionCode == result.manifest.versionCode &&
                            snapshot.dismissedAtMs > 0L &&
                            snoozeElapsed in 0L until SNOOZE_DURATION_MS
                        if (!force && !result.isMandatory && snoozeActive) {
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

    /**
     * One-tap in-app flow: downloads the APK with live progress, verifies SHA-256 +
     * package ID + signing certificate, and launches Android's PackageInstaller UI.
     */
    fun startInAppUpdate(manifest: UpdateManifest, isMandatory: Boolean) {
        synchronized(jobLock) {
            if (downloadJob?.isActive == true) return
            downloadCancelledByDismiss = false
            val previous = _uiState.value
            if (previous is UpdateUiState.Available) {
                lastIsUnsupportedVersion = previous.isUnsupportedVersion
            }
            downloadJob = scope.launch {
                val expectedSize = manifest.fileSizeBytes ?: -1L
                _uiState.value = UpdateUiState.Downloading(
                    manifest = manifest,
                    percent = 0,
                    downloadedBytes = 0L,
                    totalBytes = expectedSize,
                    isMandatory = isMandatory
                )

                val downloadResult = try {
                    downloader.download(manifest) { percent, downloaded, total ->
                        _uiState.value = UpdateUiState.Downloading(
                            manifest = manifest,
                            percent = percent,
                            downloadedBytes = downloaded,
                            totalBytes = total,
                            isMandatory = isMandatory
                        )
                    }
                } catch (_: kotlinx.coroutines.CancellationException) {
                    ApkDownloadResult.Cancelled
                }

                when (downloadResult) {
                    is ApkDownloadResult.Cancelled -> {
                        if (downloadCancelledByDismiss) {
                            _uiState.value = UpdateUiState.Idle
                        } else {
                            val (code, name) = withContext(Dispatchers.IO) { checker.getInstalledVersion() }
                            _uiState.value = UpdateUiState.Available(
                                manifest = manifest,
                                currentVersionName = name,
                                currentVersionCode = code,
                                isMandatory = isMandatory,
                                isUnsupportedVersion = lastIsUnsupportedVersion
                            )
                        }
                    }

                    is ApkDownloadResult.Error -> {
                        _uiState.value = UpdateUiState.Error(
                            message = downloadResult.message,
                            isMandatory = isMandatory,
                            canRetry = true,
                            manifest = manifest
                        )
                    }

                    is ApkDownloadResult.Success -> {
                        _uiState.value = UpdateUiState.Verifying(
                            manifest = manifest,
                            isMandatory = isMandatory
                        )

                        when (val verifyResult = verifier.verify(downloadResult.apkFile, manifest)) {
                            is ApkVerificationResult.Rejected -> {
                                preferences.clearPendingApk()
                                _uiState.value = UpdateUiState.Error(
                                    message = verifyResult.reason,
                                    isMandatory = isMandatory,
                                    canRetry = true,
                                    manifest = manifest
                                )
                            }

                            is ApkVerificationResult.Verified -> {
                                withContext(Dispatchers.IO) {
                                    downloader.cleanupOtherVersions(keepVersionCode = manifest.versionCode)
                                    preferences.savePendingApk(
                                        path = verifyResult.apkFile.absolutePath,
                                        versionCode = manifest.versionCode,
                                        sha256 = manifest.sha256
                                    )
                                }
                                launchVerifiedInstall(manifest, verifyResult.apkFile, isMandatory)
                            }
                        }
                    }
                }
            }
        }
    }

    fun installVerifiedApk(manifest: UpdateManifest, apkFile: File, isMandatory: Boolean) {
        scope.launch {
            launchVerifiedInstall(manifest, apkFile, isMandatory)
        }
    }

    fun onUnknownSourcesPermissionReturned() {
        val state = _uiState.value
        if (state is UpdateUiState.PermissionRequired) {
            if (installer.canRequestPackageInstalls()) {
                launchVerifiedInstall(state.manifest, state.apkFile, state.isMandatory)
            }
        }
    }

    private fun launchVerifiedInstall(manifest: UpdateManifest, apkFile: File, isMandatory: Boolean) {
        when (val result = installer.launchInstall(apkFile)) {
            InstallLaunchResult.Launched -> {
                _uiState.value = UpdateUiState.ReadyToInstall(
                    manifest = manifest,
                    apkFile = apkFile,
                    isMandatory = isMandatory
                )
            }

            InstallLaunchResult.PermissionRequired -> {
                _uiState.value = UpdateUiState.PermissionRequired(
                    manifest = manifest,
                    apkFile = apkFile,
                    isMandatory = isMandatory
                )
            }

            is InstallLaunchResult.Error -> {
                _uiState.value = UpdateUiState.Error(
                    message = result.message,
                    isMandatory = isMandatory,
                    canRetry = true,
                    manifest = manifest
                )
            }
        }
    }

    fun cancelDownload() {
        synchronized(jobLock) {
            downloadCancelledByDismiss = false
            downloadJob?.cancel()
            downloadJob = null
        }
    }

    fun remindMeLater(manifest: UpdateManifest) {
        scope.launch {
            preferences.setDismissedVersionCode(manifest.versionCode)
            _uiState.value = UpdateUiState.Idle
        }
    }

    fun retryLastCheck() {
        val current = _uiState.value
        if (current is UpdateUiState.Error && current.manifest != null) {
            startInAppUpdate(current.manifest, current.isMandatory)
        } else {
            checkForUpdates(force = true)
        }
    }

    fun dismissDialog() {
        val state = _uiState.value
        if (!state.isMandatoryState) {
            synchronized(jobLock) {
                downloadCancelledByDismiss = true
                downloadJob?.cancel()
                downloadJob = null
                if (activeCheckIsForced) {
                    checkJob?.cancel()
                }
            }
            _uiState.value = UpdateUiState.Idle
        }
    }

    companion object {
        private const val SNOOZE_DURATION_MS = 7L * 24L * 60L * 60L * 1000L

        @Volatile
        private var instance: UpdateManager? = null

        fun getInstance(context: Context): UpdateManager {
            return instance ?: synchronized(this) {
                instance ?: UpdateManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
