package dev.kreader.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.kreader.data.BookEntity
import dev.kreader.data.BookRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

data class DownloadItem(val book: BookEntity, val bytes: Long)

class DownloadsViewModel(private val repo: BookRepository) : ViewModel() {
    /** Null until the first read. File sizes are read off the main thread. */
    val items = repo.downloads
        .map { list -> list.map { DownloadItem(it, it.localPath?.let(::File)?.length() ?: 0L) } }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun remove(book: BookEntity) { viewModelScope.launch { repo.removeDownload(book) } }
    fun removeAll() { viewModelScope.launch { repo.removeAllDownloads() } }
}

/** "1.4 GB", "312 MB", "48 KB". Decimal units, like the file manager. */
internal fun formatBytes(bytes: Long): String = when {
    bytes >= 1_000_000_000L -> "%.1f GB".format(java.util.Locale.ROOT, bytes / 1e9)
    bytes >= 1_000_000L -> "${bytes / 1_000_000L} MB"
    bytes >= 1_000L -> "${bytes / 1_000L} KB"
    else -> "$bytes B"
}

@Composable
fun DownloadsScreen(
    onBack: () -> Unit,
    vm: DownloadsViewModel = viewModel(factory = downloadsFactory()),
) {
    val items by vm.items.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf(false) }
    Scaffold(topBar = { Bar("Downloads", onBack, null) }) { pad ->
        val list = items
        Box(Modifier.fillMaxSize().padding(pad)) {
            when {
                list == null -> Unit
                list.isEmpty() -> Text(
                    "Nothing is saved on this device.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Center).padding(32.dp),
                )
                else -> LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                    item {
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("${list.size} ${if (list.size == 1) "book" else "books"}", style = MaterialTheme.typography.titleMedium)
                                Text(formatBytes(list.sumOf { it.bytes }), color = Accent)
                            }
                            OutlinedButton({ confirm = true }) { Text("Remove all") }
                        }
                    }
                    items(list, key = { it.book.id }) { d ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                                Text(d.book.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text("${d.book.format} · ${formatBytes(d.bytes)}", style = MaterialTheme.typography.bodyMedium, color = InkDim)
                            }
                            IconButton({ vm.remove(d.book) }) { Icon(Icons.Filled.Delete, "Remove ${d.book.title}") }
                        }
                    }
                }
            }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Remove all downloads?") },
            text = { Text("Books stay on the server. Your place in them is kept.") },
            confirmButton = { TextButton({ confirm = false; vm.removeAll() }) { Text("Remove") } },
            dismissButton = { TextButton({ confirm = false }) { Text("Cancel") } },
        )
    }
}
