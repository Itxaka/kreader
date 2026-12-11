package dev.kreader.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.kreader.data.BookEntity
import dev.kreader.data.BookRepository
import dev.kreader.data.ReadMode
import dev.kreader.data.SettingsRepository
import kotlinx.coroutines.flow.map
import dev.kreader.opds.OpdsError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

sealed interface SeriesEvent {
    data class Open(val bookId: Long, val replace: Boolean) : SeriesEvent
    data class Message(val text: String) : SeriesEvent
}

class SeriesViewModel(private val repo: BookRepository, settings: SettingsRepository, private val seriesId: Long, private val openBookId: Long = -1L) : ViewModel() {
    val mode = settings.readerPrefs.map { it.mode }.stateIn(viewModelScope, SharingStarted.Eagerly, ReadMode.DOWNLOAD)

    val books = repo.books(seriesId).stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val downloading = repo.downloader.progress

    private val _title = MutableStateFlow("")
    val title: StateFlow<String> = _title
    private val _offline = MutableStateFlow(false)
    val offline: StateFlow<Boolean> = _offline

    private val _events = Channel<SeriesEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()
    private val jobs = HashMap<Long, Job>()

    init {
        viewModelScope.launch {
            _title.value = repo.seriesTitle(seriesId)
            try { repo.refresh(seriesId) } catch (e: OpdsError) { _offline.value = true }
            // A series with one file never shows its own screen: go straight into the book.
            val list = repo.booksOnce(seriesId)
            if (list.size == 1) tap(list[0], replace = true)
            // Arrived from "next volume": go straight into that book.
            else if (openBookId >= 0) list.firstOrNull { it.id == openBookId }?.let { tap(it, replace = true) }
        }
    }

    fun tap(book: BookEntity, replace: Boolean = false) {
        val path = book.localPath
        if (path != null && File(path).exists()) {
            _events.trySend(SeriesEvent.Open(book.id, replace))
            return
        }
        jobs[book.id]?.let { if (it.isActive) { it.cancel(); return } }
        if (_offline.value) {
            _events.trySend(SeriesEvent.Message("Not downloaded"))
            return
        }
        // Stream mode: comics and PDFs open straight from the server. EPUBs are small and always downloaded.
        if (mode.value == ReadMode.STREAM && canStream(book)) {
            _events.trySend(SeriesEvent.Open(book.id, replace))
            return
        }
        download(book, open = true, replace = replace)
    }

    fun canStream(book: BookEntity) = book.format != "EPUB" && book.streamUrl != null && (book.pageCount ?: 0) > 0

    /** Keeps a copy on the device. Also the long-press "download for offline" in stream mode. */
    fun download(book: BookEntity, open: Boolean = false, replace: Boolean = false) {
        if (jobs[book.id]?.isActive == true) return
        jobs[book.id] = viewModelScope.launch {
            try {
                val file = repo.downloader.download(book)
                repo.markDownloaded(book, file)
                if (open) _events.trySend(SeriesEvent.Open(book.id, replace))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.trySend(SeriesEvent.Message("Download failed. Tap to try again."))
            }
        }
    }

    fun markRead(book: BookEntity, read: Boolean) {
        viewModelScope.launch { repo.markRead(book, read) }
    }

    fun removeDownload(book: BookEntity) {
        viewModelScope.launch { repo.removeDownload(book) }
    }
}

@Composable
fun SeriesScreen(
    seriesId: Long,
    onBack: () -> Unit,
    onOpen: (bookId: Long, replace: Boolean) -> Unit,
    openBookId: Long = -1L,
    vm: SeriesViewModel = viewModel(key = "series-$seriesId", factory = seriesFactory(seriesId, openBookId)),
) {
    val books by vm.books.collectAsStateWithLifecycle()
    val progress by vm.downloading.collectAsStateWithLifecycle()
    val offline by vm.offline.collectAsStateWithLifecycle()
    val title by vm.title.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var menuFor by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(Unit) {
        vm.events.collect {
            when (it) {
                is SeriesEvent.Open -> onOpen(it.bookId, it.replace)
                is SeriesEvent.Message -> Toast.makeText(context, it.text, Toast.LENGTH_SHORT).show()
            }
        }
    }

    Scaffold(topBar = { Bar(title, onBack, null) }) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            val list = books
            if (list == null || (list.isEmpty() && !offline)) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            } else {
                CoverGrid {
                    items(list, key = { it.id }) { b ->
                        val isDownloaded = b.localPath != null
                        Box {
                            CoverItem(
                                title = b.title,
                                coverUrl = b.coverUrl,
                                onClick = { vm.tap(b) },
                                onLongClick = { menuFor = b.id },
                                dimmed = offline && !isDownloaded,
                                downloaded = isDownloaded,
                                readProgress = b.progress,
                                downloading = progress[b.id],
                            )
                            DropdownMenu(expanded = menuFor == b.id, onDismissRequest = { menuFor = null }) {
                                if (b.format != "EPUB") {
                                    DropdownMenuItem(
                                        text = { Text(if (b.progress >= 0.98f) "Mark as unread" else "Mark as read") },
                                        onClick = { menuFor = null; vm.markRead(b, b.progress < 0.98f) },
                                    )
                                }
                                if (isDownloaded) DropdownMenuItem(
                                    text = { Text("Remove download") },
                                    onClick = { menuFor = null; vm.removeDownload(b) },
                                ) else if (vm.canStream(b) || b.format == "EPUB") DropdownMenuItem(
                                    text = { Text("Download for offline") },
                                    onClick = { menuFor = null; vm.download(b) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
