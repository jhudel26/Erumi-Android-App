package com.erumi.nativeapp.features.settings

import android.content.Intent
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.erumi.nativeapp.BuildConfig
import com.erumi.nativeapp.core.common.Constants
import com.erumi.nativeapp.core.sync.SyncPreferences
import com.erumi.nativeapp.core.updater.UpdateManager
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.erumi.nativeapp.manga.data.sources.MangaSourceManager
import com.erumi.nativeapp.manga.domain.models.MangaImageScale
import com.erumi.nativeapp.manga.domain.models.MangaReadingDirection
import com.erumi.nativeapp.manga.domain.models.MangaReadingMode
import com.erumi.nativeapp.manga.presentation.settings.MangaSettingsViewModel
import com.erumi.nativeapp.shared.ui.tour.ErumiTourStep
import com.erumi.nativeapp.shared.ui.tour.LocalErumiTourState
import com.erumi.nativeapp.shared.ui.tour.TourTargetKey
import com.erumi.nativeapp.shared.ui.tour.tourHighlight
import com.erumi.nativeapp.ui.theme.ErumiBackground
import com.erumi.nativeapp.ui.theme.ErumiCardBg
import com.erumi.nativeapp.ui.theme.ErumiElevatedSurface
import com.erumi.nativeapp.ui.theme.ErumiError
import com.erumi.nativeapp.ui.theme.ErumiHairline
import com.erumi.nativeapp.ui.theme.ErumiMuted
import com.erumi.nativeapp.ui.theme.ErumiPrimary
import com.erumi.nativeapp.ui.theme.ErumiPrimaryText
import com.erumi.nativeapp.ui.theme.ErumiSecondaryText
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = viewModel(),
    mangaViewModel: MangaSettingsViewModel = viewModel(),
    onRequestBatteryOptimization: (Intent) -> Unit = {},
    onReplayTour: (() -> Unit)? = null
) {
    val state by viewModel.uiState.collectAsState()
    val settings = state.settings
    val mangaReader by mangaViewModel.readerSettings.collectAsState()
    val mangaDownloads by mangaViewModel.downloadSettings.collectAsState()
    val activeSourceId by mangaViewModel.activeSourceId.collectAsState()
    val sources = mangaViewModel.sources

    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val tourState = LocalErumiTourState.current

    LaunchedEffect(tourState?.currentStep) {
        val targetIndex = when (tourState?.currentStep) {
            ErumiTourStep.ANIME_SETTINGS_EXPERIENCE -> 1
            ErumiTourStep.ANIME_SETTINGS_PLAYBACK -> 2
            ErumiTourStep.ANIME_SETTINGS_READER -> 3
            ErumiTourStep.ANIME_SETTINGS_DOWNLOADS -> 4
            ErumiTourStep.ANIME_SETTINGS_STORAGE -> 5
            else -> null
        }
        if (targetIndex != null) {
            listState.animateScrollToItem(targetIndex)
        }
    }

    var showQualityDialog by remember { mutableStateOf(false) }
    var showAudioDialog by remember { mutableStateOf(false) }
    var showSubtitleDialog by remember { mutableStateOf(false) }
    var showSkipSecondsDialog by remember { mutableStateOf(false) }
    var showSourceDialog by remember { mutableStateOf(false) }
    var showReadingModeDialog by remember { mutableStateOf(false) }
    var showDirectionDialog by remember { mutableStateOf(false) }
    var showScaleDialog by remember { mutableStateOf(false) }
    var showAutoScrollDelayDialog by remember { mutableStateOf(false) }
    var showClearMangaHistoryDialog by remember { mutableStateOf(false) }
    var showDesktopSyncDialog by remember { mutableStateOf(false) }

    val launchPairingQrScanner: () -> Unit = {
        val options = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .enableAutoZoom()
            .build()
        val scanner = GmsBarcodeScanning.getClient(context, options)
        scanner.startScan()
            .addOnSuccessListener { barcode ->
                val raw = barcode.rawValue.orEmpty()
                val parsed = SyncPreferences.parsePairingQr(raw)
                if (parsed != null) {
                    val (url, code) = parsed
                    showDesktopSyncDialog = false
                    viewModel.syncWithDesktop(url, code)
                } else {
                    scope.launch {
                        snackbarHostState.showSnackbar("Invalid Erumi Desktop QR code.")
                    }
                }
            }
            .addOnFailureListener { e ->
                scope.launch {
                    snackbarHostState.showSnackbar(
                        "QR scanner unavailable: ${e.localizedMessage ?: "use manual pairing."}"
                    )
                }
            }
    }

    LaunchedEffect(state.cacheClearedMessage) {
        state.cacheClearedMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
            viewModel.dismissCacheMessage()
        }
    }

    val activeSourceName = remember(activeSourceId, sources) {
        if (activeSourceId == MangaSourceManager.AUTO_SOURCE_ID) {
            "Auto (All Sources)"
        } else {
            sources.firstOrNull { it.id == activeSourceId }?.name ?: activeSourceId
        }
    }

    Scaffold(
        containerColor = ErumiBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Editorial Header
            item(key = "hdr_settings") {
                Column {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = ErumiPrimaryText
                    )
                    Text(
                        text = "Appearance, Playback, Reader & Offline Controls",
                        style = MaterialTheme.typography.labelMedium,
                        color = ErumiMuted
                    )
                }
            }

            // 1. Appearance (Live Dark Cinema / OLED Black Theme Switcher)
            item(key = "sec_appearance") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsSectionHeader("APPEARANCE")
                    SettingsCard(modifier = Modifier.tourHighlight(TourTargetKey.ANIME_SETTINGS_EXPERIENCE)) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Palette,
                                    contentDescription = null,
                                    tint = ErumiPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(
                                        text = "Color Surface",
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = ErumiPrimaryText
                                    )
                                    Text(
                                        text = "Switch instantly between Dark Cinema and true OLED Black",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ErumiMuted
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ThemePresetCard(
                                    title = "Dark Cinema",
                                    subtitle = "Deep Obsidian",
                                    canvasPreview = Color(0xFF0A0D12),
                                    surfacePreview = Color(0xFF171E28),
                                    accentPreview = Color(0xFF14B8A6),
                                    selected = settings.appTheme != Constants.THEME_OLED_BLACK,
                                    onClick = { viewModel.setAppTheme(Constants.THEME_DARK_CINEMA) },
                                    modifier = Modifier.weight(1f)
                                )
                                ThemePresetCard(
                                    title = "OLED Black",
                                    subtitle = "Pure #000000",
                                    canvasPreview = Color(0xFF000000),
                                    surfacePreview = Color(0xFF101318),
                                    accentPreview = Color(0xFF2DD4BF),
                                    selected = settings.appTheme == Constants.THEME_OLED_BLACK,
                                    onClick = { viewModel.setAppTheme(Constants.THEME_OLED_BLACK) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // 2. Anime Playback
            item(key = "sec_anime_playback") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsSectionHeader("ANIME PLAYBACK")
                    SettingsCard(modifier = Modifier.tourHighlight(TourTargetKey.ANIME_SETTINGS_PLAYBACK)) {
                        SettingsItem(
                            icon = Icons.Default.HighQuality,
                            title = "Preferred Quality",
                            subtitle = settings.preferredQuality,
                            onClick = { showQualityDialog = true }
                        )
                        HorizontalDivider(color = ErumiHairline, thickness = 0.5.dp)
                        SettingsItem(
                            icon = Icons.Default.RecordVoiceOver,
                            title = "Default Audio Track",
                            subtitle = if (settings.defaultAudio == "dub") "English Dub" else "Japanese Sub",
                            onClick = { showAudioDialog = true }
                        )
                        HorizontalDivider(color = ErumiHairline, thickness = 0.5.dp)
                        SettingsItem(
                            icon = Icons.Default.Subtitles,
                            title = "Subtitle Language",
                            subtitle = settings.defaultSubtitleLang.uppercase(),
                            onClick = { showSubtitleDialog = true }
                        )
                        HorizontalDivider(color = ErumiHairline, thickness = 0.5.dp)
                        SettingsSwitchItem(
                            icon = Icons.Default.PlayArrow,
                            title = "Auto-Play Next Episode",
                            subtitle = "Automatically advance when an episode finishes",
                            checked = settings.autoNextEpisode,
                            onCheckedChange = { viewModel.setAutoNext(it) }
                        )
                        HorizontalDivider(color = ErumiHairline, thickness = 0.5.dp)
                        SettingsSwitchItem(
                            icon = Icons.Default.FastForward,
                            title = "Show Skip Intro Button",
                            subtitle = "Quick jump forward past opening credits",
                            checked = settings.skipIntro,
                            onCheckedChange = { viewModel.setSkipIntro(it) }
                        )
                        if (settings.skipIntro) {
                            HorizontalDivider(color = ErumiHairline, thickness = 0.5.dp)
                            SettingsItem(
                                icon = Icons.Default.FastForward,
                                title = "Skip Intro Duration",
                                subtitle = "${settings.skipIntroSeconds} seconds",
                                onClick = { showSkipSecondsDialog = true }
                            )
                        }
                    }
                }
            }

            // 3. Manhua Reader & Catalog Source
            item(key = "sec_manhua_reader") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsSectionHeader("MANHUA READER & CATALOG")
                    SettingsCard(modifier = Modifier.tourHighlight(TourTargetKey.MANGA_SETTINGS_READER)) {
                        SettingsItem(
                            icon = Icons.Default.Public,
                            title = "Catalog Source",
                            subtitle = activeSourceName,
                            onClick = { showSourceDialog = true }
                        )
                        HorizontalDivider(color = ErumiHairline, thickness = 0.5.dp)
                        SettingsItem(
                            icon = Icons.AutoMirrored.Filled.MenuBook,
                            title = "Reading Mode",
                            subtitle = when (mangaReader.readingMode) {
                                MangaReadingMode.VERTICAL -> "Vertical Scroll (Webtoon)"
                                MangaReadingMode.HORIZONTAL -> "Horizontal Paged"
                            },
                            onClick = { showReadingModeDialog = true }
                        )
                        HorizontalDivider(color = ErumiHairline, thickness = 0.5.dp)
                        SettingsItem(
                            icon = Icons.Default.SwapHoriz,
                            title = "Reading Direction",
                            subtitle = when (mangaReader.readingDirection) {
                                MangaReadingDirection.LTR -> "Left to Right"
                                MangaReadingDirection.RTL -> "Right to Left (Manga)"
                            },
                            onClick = { showDirectionDialog = true }
                        )
                        HorizontalDivider(color = ErumiHairline, thickness = 0.5.dp)
                        SettingsItem(
                            icon = Icons.Default.AspectRatio,
                            title = "Image Scaling",
                            subtitle = when (mangaReader.imageScale) {
                                MangaImageScale.FIT_WIDTH -> "Fit Width"
                                MangaImageScale.FIT_HEIGHT -> "Fit Height"
                                MangaImageScale.ORIGINAL -> "Original Size"
                            },
                            onClick = { showScaleDialog = true }
                        )
                        HorizontalDivider(color = ErumiHairline, thickness = 0.5.dp)
                        SettingsSwitchItem(
                            icon = Icons.Default.Fullscreen,
                            title = "Fullscreen Reader",
                            subtitle = "Hide system bars while reading chapters",
                            checked = mangaReader.fullscreen,
                            onCheckedChange = { mangaViewModel.updateReader(mangaReader.copy(fullscreen = it)) }
                        )
                        HorizontalDivider(color = ErumiHairline, thickness = 0.5.dp)
                        SettingsSwitchItem(
                            icon = Icons.Default.BookmarkAdded,
                            title = "Auto-Save Reading Progress",
                            subtitle = "Remember last opened chapter and page",
                            checked = mangaReader.autoSaveProgress,
                            onCheckedChange = { mangaViewModel.updateReader(mangaReader.copy(autoSaveProgress = it)) }
                        )
                        HorizontalDivider(color = ErumiHairline, thickness = 0.5.dp)
                        SettingsItem(
                            icon = Icons.Default.Timer,
                            title = "Auto-Scroll Page Delay",
                            subtitle = "${mangaReader.autoScrollIntervalSec} seconds per page",
                            onClick = { showAutoScrollDelayDialog = true }
                        )
                    }
                }
            }

            // 4. Downloads & Background Permissions
            item(key = "sec_downloads") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsSectionHeader("DOWNLOADS")
                    SettingsCard(modifier = Modifier.tourHighlight(TourTargetKey.ANIME_SETTINGS_DOWNLOADS)) {
                        SettingsSwitchItem(
                            icon = Icons.Default.Wifi,
                            title = "Download Over Wi-Fi Only",
                            subtitle = "Prevent episode & chapter downloads on mobile data",
                            checked = settings.wifiOnlyDownloads,
                            onCheckedChange = { enabled ->
                                viewModel.setWifiOnlyDownloads(enabled)
                                mangaViewModel.updateDownloads(mangaDownloads.copy(wifiOnly = enabled))
                            }
                        )
                        SettingsItem(
                            icon = Icons.Default.BatteryChargingFull,
                            title = "Unrestricted Background Downloads",
                            subtitle = if (state.isIgnoringBatteryOptimizations) {
                                "Allowed — Erumi can download in the background"
                            } else {
                                "Exempt Erumi from battery optimization"
                            },
                            onClick = {
                                if (state.isIgnoringBatteryOptimizations) {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Battery optimization is already unrestricted.")
                                    }
                                } else {
                                    viewModel.requestBatteryOptimization()?.let(onRequestBatteryOptimization)
                                        ?: scope.launch {
                                            snackbarHostState.showSnackbar("Battery optimization is already unrestricted.")
                                        }
                                }
                            }
                        )
                    }
                }
            }

            // 5. Storage & Cache
            item(key = "sec_storage") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsSectionHeader("STORAGE & HISTORY")
                    SettingsCard(modifier = Modifier.tourHighlight(TourTargetKey.ANIME_SETTINGS_STORAGE)) {
                        SettingsItem(
                            icon = Icons.Default.CleaningServices,
                            title = "Clear Image Cache",
                            subtitle = "Free up memory and disk cache for posters & banners",
                            onClick = { viewModel.clearImageCache() }
                        )
                        HorizontalDivider(color = ErumiHairline, thickness = 0.5.dp)
                        SettingsItem(
                            icon = Icons.Default.DeleteSweep,
                            title = "Clear Manhua Reading History",
                            subtitle = "Remove saved chapter and page progress logs",
                            onClick = { showClearMangaHistoryDialog = true }
                        )
                    }
                }
            }

            // 5.5 Desktop Sync (LAN Wi-Fi sync with ErumiDesktop)
            item(key = "sec_desktop_sync") {
                val syncCfg = state.syncSettings
                val lastSyncText = remember(syncCfg.lastSyncAt, syncCfg.lastSyncSummary) {
                    if (syncCfg.lastSyncAt > 0L) {
                        val fmt = java.text.DateFormat.getDateTimeInstance(
                            java.text.DateFormat.SHORT,
                            java.text.DateFormat.SHORT
                        ).format(java.util.Date(syncCfg.lastSyncAt))
                        if (syncCfg.lastSyncSummary.isNotBlank()) {
                            "Last: $fmt · ${syncCfg.lastSyncSummary}"
                        } else {
                            "Last synced: $fmt"
                        }
                    } else {
                        "Sync watch history, reading progress & libraries over Wi-Fi"
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsSectionHeader("DESKTOP SYNC")
                    SettingsCard {
                        SettingsItem(
                            icon = Icons.Default.QrCodeScanner,
                            title = "Scan QR Code to Pair",
                            subtitle = "Scan from ErumiDesktop → Mobile / LAN to pair & sync instantly",
                            onClick = launchPairingQrScanner
                        )
                        HorizontalDivider(color = ErumiHairline, thickness = 0.5.dp)
                        SettingsItem(
                            icon = Icons.Default.Computer,
                            title = "Configure Manually",
                            subtitle = if (syncCfg.serverUrl.isNotBlank()) {
                                "${syncCfg.serverUrl}${if (syncCfg.pairingCode.isNotBlank()) " · Paired" else ""}"
                            } else {
                                "Enter PC Server URL & Pairing Code"
                            },
                            onClick = { showDesktopSyncDialog = true }
                        )
                        HorizontalDivider(color = ErumiHairline, thickness = 0.5.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !state.isSyncing) {
                                    if (syncCfg.serverUrl.isBlank() || syncCfg.pairingCode.isBlank()) {
                                        showDesktopSyncDialog = true
                                    } else {
                                        viewModel.syncWithDesktop()
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(ErumiPrimary.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (state.isSyncing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = ErumiPrimary
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Sync,
                                        contentDescription = null,
                                        tint = ErumiPrimary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (state.isSyncing) "Syncing with Desktop..." else "Sync Now",
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = ErumiPrimaryText
                                )
                                Text(
                                    text = lastSyncText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ErumiMuted,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = ErumiMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // 6. Help & About
            item(key = "sec_about") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsSectionHeader("ABOUT ERUMI")
                    SettingsCard {
                        SettingsItem(
                            icon = Icons.Default.Info,
                            title = "App Version",
                            subtitle = "Erumi v${BuildConfig.VERSION_NAME}"
                        )
                        HorizontalDivider(color = ErumiHairline, thickness = 0.5.dp)
                        SettingsItem(
                            icon = Icons.Default.SystemUpdate,
                            title = "Check for Updates",
                            subtitle = "Check for a newer release",
                            onClick = { UpdateManager.getInstance(context).checkForUpdates(force = true) }
                        )
                        if (onReplayTour != null) {
                            HorizontalDivider(color = ErumiHairline, thickness = 0.5.dp)
                            SettingsItem(
                                icon = Icons.AutoMirrored.Filled.HelpOutline,
                                title = "Replay Guided Tour",
                                subtitle = "Walk through Erumi's unified controls",
                                onClick = onReplayTour
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(92.dp)) }
        }
    }

    // Selection Dialogs
    if (showQualityDialog) {
        OptionPickerDialog(
            title = "Preferred Quality",
            options = listOf("1080p", "720p", "480p", "360p").map { it to it },
            selectedValue = settings.preferredQuality,
            onSelect = {
                viewModel.setPreferredQuality(it)
                showQualityDialog = false
            },
            onDismiss = { showQualityDialog = false }
        )
    }

    if (showAudioDialog) {
        OptionPickerDialog(
            title = "Default Audio",
            options = listOf("sub" to "Japanese (Subbed)", "dub" to "English (Dubbed)"),
            selectedValue = settings.defaultAudio,
            onSelect = {
                viewModel.setDefaultAudio(it)
                showAudioDialog = false
            },
            onDismiss = { showAudioDialog = false }
        )
    }

    if (showSubtitleDialog) {
        OptionPickerDialog(
            title = "Default Subtitle Language",
            options = listOf(
                "en" to "English",
                "es" to "Spanish",
                "fr" to "French",
                "de" to "German",
                "pt" to "Portuguese",
                "ar" to "Arabic",
                "id" to "Indonesian",
                "off" to "Disabled"
            ),
            selectedValue = settings.defaultSubtitleLang,
            onSelect = {
                viewModel.setDefaultSubtitleLang(it)
                showSubtitleDialog = false
            },
            onDismiss = { showSubtitleDialog = false }
        )
    }

    if (showSkipSecondsDialog) {
        OptionPickerDialog(
            title = "Skip Intro Duration",
            options = listOf(60, 75, 85, 90, 105).map { it to "$it seconds" },
            selectedValue = settings.skipIntroSeconds,
            onSelect = {
                viewModel.setSkipIntroSeconds(it)
                showSkipSecondsDialog = false
            },
            onDismiss = { showSkipSecondsDialog = false }
        )
    }

    if (showSourceDialog) {
        val sourceOptions = buildList {
            add(MangaSourceManager.AUTO_SOURCE_ID to "Auto (All Sources)")
            sources.forEach { add(it.id to "${it.name} (${it.baseUrl.removePrefix("https://")})") }
        }
        OptionPickerDialog(
            title = "Manhua Catalog Source",
            options = sourceOptions,
            selectedValue = activeSourceId,
            onSelect = {
                mangaViewModel.setActiveSource(it)
                showSourceDialog = false
            },
            onDismiss = { showSourceDialog = false }
        )
    }

    if (showReadingModeDialog) {
        OptionPickerDialog(
            title = "Reading Mode",
            options = listOf(
                MangaReadingMode.VERTICAL to "Vertical Scroll (Webtoon)",
                MangaReadingMode.HORIZONTAL to "Horizontal Paged"
            ),
            selectedValue = mangaReader.readingMode,
            onSelect = {
                mangaViewModel.updateReader(mangaReader.copy(readingMode = it))
                showReadingModeDialog = false
            },
            onDismiss = { showReadingModeDialog = false }
        )
    }

    if (showDirectionDialog) {
        OptionPickerDialog(
            title = "Reading Direction",
            options = listOf(
                MangaReadingDirection.LTR to "Left to Right",
                MangaReadingDirection.RTL to "Right to Left (Manga)"
            ),
            selectedValue = mangaReader.readingDirection,
            onSelect = {
                mangaViewModel.updateReader(mangaReader.copy(readingDirection = it))
                showDirectionDialog = false
            },
            onDismiss = { showDirectionDialog = false }
        )
    }

    if (showScaleDialog) {
        OptionPickerDialog(
            title = "Image Scaling",
            options = listOf(
                MangaImageScale.FIT_WIDTH to "Fit Width",
                MangaImageScale.FIT_HEIGHT to "Fit Height",
                MangaImageScale.ORIGINAL to "Original Size"
            ),
            selectedValue = mangaReader.imageScale,
            onSelect = {
                mangaViewModel.updateReader(mangaReader.copy(imageScale = it))
                showScaleDialog = false
            },
            onDismiss = { showScaleDialog = false }
        )
    }

    if (showAutoScrollDelayDialog) {
        OptionPickerDialog(
            title = "Auto-Scroll Page Delay",
            options = listOf(
                3 to "3 seconds",
                5 to "5 seconds (Default)",
                8 to "8 seconds",
                10 to "10 seconds",
                15 to "15 seconds",
                20 to "20 seconds",
                30 to "30 seconds"
            ),
            selectedValue = mangaReader.autoScrollIntervalSec,
            onSelect = {
                mangaViewModel.updateReader(mangaReader.copy(autoScrollIntervalSec = it))
                showAutoScrollDelayDialog = false
            },
            onDismiss = { showAutoScrollDelayDialog = false }
        )
    }

    if (showClearMangaHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showClearMangaHistoryDialog = false },
            containerColor = ErumiElevatedSurface,
            titleContentColor = ErumiPrimaryText,
            textContentColor = ErumiSecondaryText,
            title = { Text("Clear Reading History", style = MaterialTheme.typography.titleMedium) },
            text = { Text("Clear all saved manhua reading progress and history entries?") },
            confirmButton = {
                TextButton(onClick = {
                    mangaViewModel.clearHistory()
                    showClearMangaHistoryDialog = false
                    scope.launch {
                        snackbarHostState.showSnackbar("Manhua reading history cleared.")
                    }
                }) {
                    Text("Clear", color = ErumiError, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearMangaHistoryDialog = false }) {
                    Text("Cancel", color = ErumiSecondaryText)
                }
            }
        )
    }

    if (showDesktopSyncDialog) {
        var urlInput by rememberSaveable { mutableStateOf(state.syncSettings.serverUrl) }
        var codeInput by rememberSaveable { mutableStateOf(state.syncSettings.pairingCode) }
        AlertDialog(
            onDismissRequest = { showDesktopSyncDialog = false },
            containerColor = ErumiElevatedSurface,
            titleContentColor = ErumiPrimaryText,
            textContentColor = ErumiSecondaryText,
            title = { Text("Desktop Sync (LAN / Wi-Fi)", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Open ErumiDesktop → Mobile / LAN on the same Wi-Fi to get your Server URL and 6-character Pairing Code.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ErumiMuted
                    )
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("Server URL") },
                        placeholder = { Text("http://192.168.1.10:3000") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = { codeInput = it.uppercase().take(12) },
                        label = { Text("Pairing Code") },
                        placeholder = { Text("ABC123") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = launchPairingQrScanner
                        ) {
                            Icon(
                                imageVector = Icons.Default.QrCodeScanner,
                                contentDescription = null,
                                tint = ErumiPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Scan QR", color = ErumiPrimary, fontWeight = FontWeight.SemiBold)
                        }
                        TextButton(
                            enabled = !state.isTestingSync && urlInput.isNotBlank(),
                            onClick = { viewModel.testSyncConnection(urlInput) }
                        ) {
                            Text(
                                text = if (state.isTestingSync) "Testing..." else "Test Connection",
                                color = ErumiPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val u = urlInput.trim()
                    val c = codeInput.trim().uppercase()
                    showDesktopSyncDialog = false
                    if (u.isNotBlank() && c.length >= 4) {
                        viewModel.syncWithDesktop(u, c)
                    } else {
                        viewModel.saveSyncConfig(u, c)
                    }
                }) {
                    Text("Save & Sync", color = ErumiPrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDesktopSyncDialog = false }) {
                    Text("Cancel", color = ErumiSecondaryText)
                }
            }
        )
    }
}

@Composable
private fun ThemePresetCard(
    title: String,
    subtitle: String,
    canvasPreview: Color,
    surfacePreview: Color,
    accentPreview: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = if (selected) ErumiPrimary else ErumiHairline
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = ErumiCardBg,
        modifier = modifier
            .border(if (selected) 1.5.dp else 0.5.dp, borderColor, RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Color swatch preview bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(canvasPreview)
                    .border(0.5.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(8.dp))
                    .padding(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .width(26.dp)
                            .height(14.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(surfacePreview)
                    )
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(accentPreview)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = ErumiPrimaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = ErumiMuted,
                        maxLines = 1
                    )
                }
                if (selected) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Active theme",
                        tint = ErumiPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        color = ErumiPrimary,
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

@Composable
private fun SettingsCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ErumiCardBg,
        modifier = modifier
            .fillMaxWidth()
            .border(0.5.dp, ErumiHairline, RoundedCornerShape(14.dp))
    ) {
        Column {
            content()
        }
    }
}

@Composable
private fun SettingsItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = ErumiPrimary,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = ErumiPrimaryText
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = ErumiMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (onClick != null) {
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = ErumiMuted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun SettingsSwitchItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = ErumiPrimary,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = ErumiPrimaryText
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = ErumiMuted
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ErumiBackground,
                checkedTrackColor = ErumiPrimary,
                uncheckedThumbColor = ErumiMuted,
                uncheckedTrackColor = ErumiElevatedSurface
            )
        )
    }
}

@Composable
private fun <T> OptionPickerDialog(
    title: String,
    options: List<Pair<T, String>>,
    selectedValue: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ErumiElevatedSurface,
        titleContentColor = ErumiPrimaryText,
        textContentColor = ErumiPrimaryText,
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                options.forEach { (value, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelect(value) }
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = value == selectedValue,
                            onClick = { onSelect(value) },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = ErumiPrimary,
                                unselectedColor = ErumiMuted
                            )
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = ErumiPrimaryText
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = ErumiSecondaryText)
            }
        }
    )
}
