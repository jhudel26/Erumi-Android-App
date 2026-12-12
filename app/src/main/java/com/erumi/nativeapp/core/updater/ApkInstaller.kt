package com.erumi.nativeapp.core.updater

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File

sealed class InstallLaunchResult {
    data object Launched : InstallLaunchResult()
    data object PermissionRequired : InstallLaunchResult()
    data class Error(val message: String) : InstallLaunchResult()
}

/**
 * Launches Android's native PackageInstaller confirmation UI using a secure
 * FileProvider `content://` URI. Never attempts silent installation.
 */
class ApkInstaller(private val context: Context) {

    fun canRequestPackageInstalls(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun createUnknownSourcesSettingsIntent(): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            )
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }
    }

    fun launchInstall(apkFile: File): InstallLaunchResult {
        Log.d(UpdateConfig.TAG, "launchInstall: apkFile=${apkFile.absolutePath}, exists=${apkFile.exists()}, length=${apkFile.length()}")

        if (!apkFile.exists() || apkFile.length() <= 0L) {
            Log.e(UpdateConfig.TAG, "launchInstall: APK file missing or empty")
            return InstallLaunchResult.Error("Installer package is missing.")
        }

        if (!canRequestPackageInstalls()) {
            Log.w(UpdateConfig.TAG, "launchInstall: Package install permission not granted")
            return InstallLaunchResult.PermissionRequired
        }

        return try {
            val authority = "${context.packageName}.fileprovider"
            Log.d(UpdateConfig.TAG, "launchInstall: Using FileProvider authority=$authority")

            val contentUri = try {
                FileProvider.getUriForFile(context, authority, apkFile)
            } catch (e: IllegalArgumentException) {
                Log.e(UpdateConfig.TAG, "FileProvider.getUriForFile failed - file not in configured paths: ${apkFile.absolutePath}", e)
                return@launchInstall InstallLaunchResult.Error("APK file path not accessible via FileProvider. Check file_paths.xml configuration.")
            } catch (e: Exception) {
                Log.e(UpdateConfig.TAG, "FileProvider.getUriForFile unexpected error", e)
                return@launchInstall InstallLaunchResult.Error("Failed to create content URI: ${e.message}")
            }

            Log.d(UpdateConfig.TAG, "launchInstall: contentUri=$contentUri")

            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, APK_MIME_TYPE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            // Verify the intent can be resolved
            val pm = context.packageManager
            if (intent.resolveActivity(pm) == null) {
                Log.e(UpdateConfig.TAG, "No activity found to handle ACTION_VIEW for APK MIME type")
                return@launchInstall InstallLaunchResult.Error("Android package installer not found on this device.")
            }

            context.startActivity(intent)
            Log.d(UpdateConfig.TAG, "launchInstall: Package installer launched successfully")
            InstallLaunchResult.Launched
        } catch (e: ActivityNotFoundException) {
            Log.e(UpdateConfig.TAG, "Android package installer unavailable", e)
            InstallLaunchResult.Error("Android package installer is unavailable on this device.")
        } catch (e: SecurityException) {
            Log.e(UpdateConfig.TAG, "SecurityException launching installer - URI permission grant failed", e)
            InstallLaunchResult.Error("Permission denied: unable to grant URI permission for APK.")
        } catch (e: Exception) {
            Log.e(UpdateConfig.TAG, "Failed to launch APK installer", e)
            InstallLaunchResult.Error("Unable to start installation: ${e.message ?: "Unknown error"}")
        }
    }

    companion object {
        private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
    }
}
