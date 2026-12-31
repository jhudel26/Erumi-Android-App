package com.erumi.nativeapp

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import android.net.Uri
import android.widget.Toast
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.lifecycleScope
import com.erumi.nativeapp.core.common.Constants
import com.erumi.nativeapp.core.updater.UpdateConfig
import com.erumi.nativeapp.core.updater.UpdateDialogHost
import com.erumi.nativeapp.core.updater.UpdateManager
import com.erumi.nativeapp.manga.data.local.ExperiencePreferences
import com.erumi.nativeapp.navigation.ErumiNavGraph
import com.erumi.nativeapp.ui.splash.ErumiSplashScreen
import com.erumi.nativeapp.ui.theme.ErumiBackground
import com.erumi.nativeapp.ui.theme.ErumiTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

class MainActivity : ComponentActivity() {
    private val batteryOptimizationLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        // SettingsScreen refreshes exemption state on Lifecycle.Event.ON_RESUME
    }

    private val unknownSourcesLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        UpdateManager.getInstance(applicationContext).onUnknownSourcesPermissionReturned()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val keepSystemSplash = AtomicBoolean(true)
        val splash = installSplashScreen()
        splash.setKeepOnScreenCondition { keepSystemSplash.get() }
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        setContent {
            val container = remember { ErumiApplication.container(applicationContext) }
            val userSettings by container.userPreferencesDataStore.userSettingsFlow.collectAsState(
                initial = com.erumi.nativeapp.domain.model.UserSettings(appTheme = Constants.DEFAULT_APP_THEME)
            )

            ErumiTheme(appTheme = userSettings.appTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = ErumiBackground
                ) {
                    var showBrandedSplash by rememberSaveable { mutableStateOf(true) }
                    var prefsLoaded by rememberSaveable { mutableStateOf(false) }
                    var batteryOptimizationIntent by remember { mutableStateOf<Intent?>(null) }
                    var tutorialCompleted by rememberSaveable { mutableStateOf(false) }

                    val experiencePrefs = remember { ExperiencePreferences(applicationContext) }
                    val updateManager = remember { UpdateManager.getInstance(applicationContext) }
                    val updateState by updateManager.uiState.collectAsState()
                    val lifecycleOwner = LocalLifecycleOwner.current

                    DisposableEffect(lifecycleOwner) {
                        val observer = LifecycleEventObserver { _, event ->
                            if (event == Lifecycle.Event.ON_RESUME) {
                                updateManager.checkForUpdates(force = false)
                            }
                        }
                        lifecycleOwner.lifecycle.addObserver(observer)
                        onDispose {
                            lifecycleOwner.lifecycle.removeObserver(observer)
                        }
                    }

                    LaunchedEffect(Unit) {
                        if (!prefsLoaded) {
                            val animeDone = experiencePrefs.animeTutorialCompleted.first()
                            val mangaDone = experiencePrefs.mangaTutorialCompleted.first()
                            // Await first persisted theme emission to avoid cold-launch Dark/OLED flash
                            runCatching { container.userPreferencesDataStore.userSettingsFlow.first() }
                            tutorialCompleted = animeDone || mangaDone
                            prefsLoaded = true
                        }
                        keepSystemSplash.set(false)
                    }

                    // Handle battery optimization intent
                    LaunchedEffect(batteryOptimizationIntent) {
                        batteryOptimizationIntent?.let { intent ->
                            batteryOptimizationLauncher.launch(intent)
                            batteryOptimizationIntent = null
                        }
                    }

                    // Immersive full screen during branded launch splash only
                    LaunchedEffect(showBrandedSplash) {
                        val insetsController = WindowCompat.getInsetsController(window, window.decorView)
                        insetsController.systemBarsBehavior =
                            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        if (showBrandedSplash) {
                            insetsController.hide(WindowInsetsCompat.Type.systemBars())
                        } else {
                            insetsController.show(WindowInsetsCompat.Type.systemBars())
                        }
                    }

                    if (showBrandedSplash) {
                        ErumiSplashScreen(
                            ready = prefsLoaded,
                            onFinished = { showBrandedSplash = false }
                        )
                    } else {
                        ErumiNavGraph(
                            onRequestBatteryOptimization = { intent ->
                                batteryOptimizationIntent = intent
                            },
                            startTourOnLaunch = !tutorialCompleted,
                            onTourCompleted = {
                                tutorialCompleted = true
                                lifecycleScope.launch {
                                    experiencePrefs.setAnimeTutorialCompleted(true)
                                    experiencePrefs.setMangaTutorialCompleted(true)
                                }
                            }
                        )

                        UpdateDialogHost(
                            state = updateState,
                            currentVersionName = BuildConfig.VERSION_NAME,
                            currentVersionCode = BuildConfig.VERSION_CODE,
                            onStartInAppUpdate = { manifest, isMandatory ->
                                updateManager.startInAppUpdate(manifest, isMandatory)
                            },
                            onInstallVerifiedApk = { manifest, apkFile, isMandatory ->
                                updateManager.installVerifiedApk(manifest, apkFile, isMandatory)
                            },
                            onRequestInstallPermission = {
                                runCatching {
                                    unknownSourcesLauncher.launch(updateManager.createUnknownSourcesSettingsIntent())
                                }.onFailure {
                                    Toast.makeText(
                                        this@MainActivity,
                                        "Unable to open install permission settings",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            },
                            onCancelDownload = {
                                updateManager.cancelDownload()
                            },
                            onOpenDownloadUrl = { manifest, isMandatory ->
                                val cleanedUrl = manifest.apkUrl.trim()
                                val targetUri = runCatching { Uri.parse(cleanedUrl) }.getOrNull()
                                val host = targetUri?.host?.lowercase(java.util.Locale.US).orEmpty()
                                val portOk = targetUri != null && (targetUri.port == -1 || targetUri.port == 443)
                                val isTrustedHttps = targetUri != null &&
                                    targetUri.scheme.equals("https", ignoreCase = true) &&
                                    targetUri.userInfo.isNullOrEmpty() &&
                                    portOk &&
                                    host in UpdateConfig.allowedHosts
                                if (!isTrustedHttps) {
                                    Toast.makeText(
                                        this@MainActivity,
                                        "Update URL blocked by security validation",
                                        Toast.LENGTH_LONG
                                    ).show()
                                    return@UpdateDialogHost
                                }
                                val intent = Intent(Intent.ACTION_VIEW, targetUri).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                val opened = runCatching { startActivity(intent) }.isSuccess
                                if (!opened) {
                                    Toast.makeText(
                                        this@MainActivity,
                                        "No browser app available to open the update link",
                                        Toast.LENGTH_LONG
                                    ).show()
                                } else if (!isMandatory) {
                                    updateManager.dismissDialog()
                                }
                            },
                            onRemindLater = { manifest ->
                                updateManager.remindMeLater(manifest)
                            },
                            onRetry = {
                                updateManager.retryLastCheck()
                            },
                            onDismiss = {
                                updateManager.dismissDialog()
                            }
                        )
                    }
                }
            }
        }
    }
}
