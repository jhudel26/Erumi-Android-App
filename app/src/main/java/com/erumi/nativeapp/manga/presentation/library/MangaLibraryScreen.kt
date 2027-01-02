package com.erumi.nativeapp.manga.presentation.library

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.erumi.nativeapp.ErumiApplication
import com.erumi.nativeapp.manga.domain.models.MangaLibraryItem
import com.erumi.nativeapp.manga.domain.models.MangaLibraryStatus
import com.erumi.nativeapp.manga.presentation.components.MangaCoverImage
import com.erumi.nativeapp.shared.ui.components.FilterChipRow
import com.erumi.nativeapp.shared.ui.components.MediaEmptyState
import com.erumi.nativeapp.ui.components.PressScale
import com.erumi.nativeapp.ui.theme.ErumiBackground
import com.erumi.nativeapp.ui.theme.ErumiElevatedSurface
import com.erumi.nativeapp.ui.theme.ErumiError
import com.erumi.nativeapp.ui.theme.ErumiPrimary
import com.erumi.nativeapp.ui.theme.ErumiPrimaryText
import com.erumi.nativeapp.ui.theme.ErumiSecondaryText
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MangaLibraryViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = ErumiApplication.container(application).mangaRepository
    val items: StateFlow<List<MangaLibraryItem>> = repo.observeLibrary()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun updateStatus(mangaId: String, status: MangaLibraryStatus) {
        viewModelScope.launch { repo.updateLibraryStatus(mangaId, status) }
    }

    fun remove(mangaId: String) {
        viewModelScope.launch { repo.removeFromLibrary(mangaId) }
    }
}

@Composable
fun MangaLibraryScreen(
    onOpenManga: (mangaId: String, title: String) -> Unit,
    viewModel: MangaLibraryViewModel = viewModel()
) {
    val items by viewModel.items.collectAsState()
    var selectedFilter by remember { mutableStateOf("All") }
    var itemPendingRemove by remember { mutableStateOf<MangaLibraryItem?>(null) }

    val statusOptions = remember {
        listOf("All", "Reading", "Completed", "On Hold", "Plan to Read", "Dropped")
    }

    val filteredItems = remember(items, selectedFilter) {
        val sorted = items.sortedByDescending { it.updatedAt }
        when (selectedFilter) {
            "Reading" -> sorted.filter { it.status == MangaLibraryStatus.READING }
            "Completed" -> sorted.filter { it.status == MangaLibraryStatus.COMPLETED }
            "On Hold" -> sorted.filter { it.status == MangaLibraryStatus.ON_HOLD }
            "Plan to Read" -> sorted.filter { it.status == MangaLibraryStatus.PLAN_TO_READ }
            "Dropped" -> sorted.filter { it.status == MangaLibraryStatus.DROPPED }
            else -> sorted
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ErumiBackground)
            .statusBarsPadding()
    ) {
        Text(
            text = "Library",
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = ErumiPrimaryText,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)
        )
        Text(
            text = "Your saved manhua collection and bookmarked series",
            style = MaterialTheme.typography.bodyMedium,
            color = ErumiSecondaryText,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
        )

        if (items.isNotEmpty()) {
            FilterChipRow(
                options = statusOptions,
                selected = selectedFilter,
                onSelected = { selectedFilter = it }
            )
        }

        when {
            items.isEmpty() -> {
                MediaEmptyState(
                    message = "Your library is empty",
                    subtitle = "Bookmark your favorite manhua to track what you're reading"
                )
            }
            filteredItems.isEmpty() -> {
                MediaEmptyState(
                    message = "No titles marked '$selectedFilter'",
                    subtitle = "Select another category or update a title's status"
                )
            }
            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(112.dp),
                    contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 104.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(filteredItems, key = { it.mangaId }) { item ->
                        var menu by remember { mutableStateOf(false) }
                        PressScale(
                            onClick = { onOpenManga(item.mangaId, item.title) },
                            onLongClick = { menu = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.clip(RoundedCornerShape(12.dp))
                            ) {
                                MangaCoverImage(
                                    url = item.coverUrl,
                                    contentDescription = item.title,
                                    modifier = Modifier.fillMaxWidth().aspectRatio(0.7f)
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        color = ErumiPrimaryText
                                    ),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = item.status.name.replace('_', ' ').lowercase()
                                        .replaceFirstChar { it.titlecase() },
                                    style = MaterialTheme.typography.labelSmall.copy(color = ErumiPrimary),
                                    modifier = Modifier
                                        .clickable { menu = true }
                                        .padding(vertical = 4.dp)
                                )
                                DropdownMenu(
                                    expanded = menu,
                                    onDismissRequest = { menu = false },
                                    modifier = Modifier.background(ErumiElevatedSurface)
                                ) {
                                    MangaLibraryStatus.entries.forEach { status ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = status.name.replace('_', ' ').lowercase()
                                                        .replaceFirstChar { it.titlecase() },
                                                    color = if (item.status == status) ErumiPrimary else ErumiPrimaryText
                                                )
                                            },
                                            onClick = {
                                                viewModel.updateStatus(item.mangaId, status)
                                                menu = false
                                            }
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Remove from Library", color = ErumiError) },
                                        onClick = {
                                            menu = false
                                            itemPendingRemove = item
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    itemPendingRemove?.let { item ->
        AlertDialog(
            onDismissRequest = { itemPendingRemove = null },
            containerColor = ErumiElevatedSurface,
            title = { Text("Remove from Library?", color = ErumiPrimaryText) },
            text = { Text("Remove \"${item.title}\" from your library?", color = ErumiSecondaryText) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.remove(item.mangaId)
                        itemPendingRemove = null
                    }
                ) {
                    Text("Remove", color = ErumiError)
                }
            },
            dismissButton = {
                TextButton(onClick = { itemPendingRemove = null }) {
                    Text("Cancel", color = ErumiSecondaryText)
                }
            }
        )
    }
}
