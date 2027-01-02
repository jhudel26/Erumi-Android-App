package com.erumi.nativeapp.features.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.erumi.nativeapp.ErumiApplication
import com.erumi.nativeapp.core.notifications.InAppNotification
import com.erumi.nativeapp.core.notifications.InAppNotificationStore
import com.erumi.nativeapp.core.notifications.LibraryUpdateScheduler
import com.erumi.nativeapp.core.notifications.LibraryUpdateSettings
import com.erumi.nativeapp.ui.theme.ErumiBackground
import com.erumi.nativeapp.ui.theme.ErumiCardBg
import com.erumi.nativeapp.ui.theme.ErumiElevatedSurface
import com.erumi.nativeapp.ui.theme.ErumiHairline
import com.erumi.nativeapp.ui.theme.ErumiMuted
import com.erumi.nativeapp.ui.theme.ErumiOnPrimary
import com.erumi.nativeapp.ui.theme.ErumiPrimary
import com.erumi.nativeapp.ui.theme.ErumiPrimaryText
import com.erumi.nativeapp.ui.theme.ErumiSecondary
import com.erumi.nativeapp.ui.theme.ErumiSecondaryText
import kotlinx.coroutines.launch

@Composable
fun NotificationsScreen(
    onBackClick: () -> Unit,
    onOpenItem: (mediaType: String, navTarget: String) -> Unit,
    onOpenSettings: () -> Unit = {}
) {
    val context = LocalContext.current
    val prefs = remember(context) { ErumiApplication.container(context).libraryUpdatePreferences }
    val notifications by prefs.notificationsFlow.collectAsState(initial = emptyList())
    val settings by prefs.settingsFlow.collectAsState(initial = LibraryUpdateSettings())
    val unreadCount = remember(notifications) { InAppNotificationStore.countUnread(notifications) }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var showClearDialog by remember { mutableStateOf(false) }

    val subtitleText = remember(unreadCount, settings.lastCheckedAtMs) {
        when {
            unreadCount > 0 -> "$unreadCount unread"
            settings.lastCheckedAtMs > 0L ->
                "All caught up • Checked ${InAppNotificationStore.formatRelativeTime(settings.lastCheckedAtMs)}"
            else -> "Library updates inbox"
        }
    }

    Scaffold(
        containerColor = ErumiBackground,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = ErumiPrimaryText
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Notifications",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = ErumiPrimaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (unreadCount > 0) ErumiPrimary else ErumiMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            LibraryUpdateScheduler.checkNow(context)
                            scope.launch {
                                snackbarHostState.showSnackbar("Checking library for new releases…")
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Check now",
                            tint = ErumiPrimaryText
                        )
                    }
                    IconButton(
                        onClick = {
                            scope.launch { prefs.markAllNotificationsRead() }
                        },
                        enabled = unreadCount > 0
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DoneAll,
                            contentDescription = "Mark all as read",
                            tint = if (unreadCount > 0) ErumiPrimary else ErumiMuted.copy(alpha = 0.45f)
                        )
                    }
                    IconButton(
                        onClick = { showClearDialog = true },
                        enabled = notifications.isNotEmpty()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = "Clear all",
                            tint = if (notifications.isNotEmpty()) ErumiSecondaryText else ErumiMuted.copy(alpha = 0.45f)
                        )
                    }
                }
            }

            if (notifications.isEmpty()) {
                EmptyNotificationsState(
                    updatesEnabled = settings.enabled,
                    onCheckNow = {
                        LibraryUpdateScheduler.checkNow(context)
                        scope.launch {
                            snackbarHostState.showSnackbar("Checking library for new releases…")
                        }
                    },
                    onOpenSettings = onOpenSettings,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 32.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 6.dp,
                        bottom = 24.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(items = notifications, key = { it.id }) { item ->
                        NotificationCard(
                            item = item,
                            onClick = {
                                if (!item.isRead) {
                                    scope.launch { prefs.markNotificationRead(item.id) }
                                }
                                onOpenItem(item.mediaType, item.navTarget)
                            }
                        )
                    }
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = ErumiElevatedSurface,
            titleContentColor = ErumiPrimaryText,
            textContentColor = ErumiSecondaryText,
            title = { Text("Clear notifications?") },
            text = {
                Text("This removes all saved alerts from your in-app inbox. It will not affect your library or watch progress.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        scope.launch { prefs.clearNotifications() }
                    }
                ) {
                    Text("Clear all", color = ErumiPrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancel", color = ErumiSecondaryText)
                }
            }
        )
    }
}

@Composable
private fun NotificationCard(
    item: InAppNotification,
    onClick: () -> Unit
) {
    val isAnime = item.mediaType == "anime"
    val accentColor = if (isAnime) ErumiPrimary else ErumiSecondary
    val borderColor = if (!item.isRead) accentColor.copy(alpha = 0.45f) else ErumiHairline
    val containerColor = if (!item.isRead) ErumiElevatedSurface else ErumiCardBg
    val relativeTime = remember(item.createdAtMs) {
        InAppNotificationStore.formatRelativeTime(item.createdAtMs)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        color = containerColor,
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isAnime) Icons.Rounded.PlayCircle else Icons.AutoMirrored.Rounded.MenuBook,
                    contentDescription = if (isAnime) "Anime" else "Manhua",
                    tint = accentColor,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (isAnime) "ANIME" else "MANHUA",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        ),
                        color = accentColor
                    )
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.labelSmall,
                        color = ErumiMuted
                    )
                    Text(
                        text = relativeTime,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = ErumiMuted
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = if (!item.isRead) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = if (!item.isRead) ErumiPrimaryText else ErumiSecondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (!item.isRead) ErumiSecondaryText else ErumiMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!item.isRead) {
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
            }
        }
    }
}

@Composable
private fun EmptyNotificationsState(
    updatesEnabled: Boolean,
    onCheckNow: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(CircleShape)
                .background(ErumiCardBg)
                .border(1.dp, ErumiHairline, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.NotificationsNone,
                contentDescription = null,
                tint = ErumiMuted,
                modifier = Modifier.size(32.dp)
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "No updates yet",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = ErumiPrimaryText
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (updatesEnabled) {
                "New anime episodes and manhua chapters from your library will show up here automatically."
            } else {
                "Turn on Library Update Notifications in Settings or tap Check now to look for new releases."
            },
            style = MaterialTheme.typography.bodySmall,
            color = ErumiMuted,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onCheckNow,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ErumiPrimary,
                    contentColor = ErumiOnPrimary
                ),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Check now", fontWeight = FontWeight.Bold)
            }
            if (!updatesEnabled) {
                TextButton(onClick = onOpenSettings) {
                    Text("Settings", color = ErumiPrimaryText)
                }
            }
        }
    }
}
