package dev.kreader.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.kreader.data.BookRepository
import dev.kreader.data.CatalogRepository
import dev.kreader.data.Direction
import dev.kreader.data.SettingsRepository
import dev.kreader.opds.OpdsError
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class RefreshState(val busy: Boolean = false, val offline: Boolean = false)

/** Lives as long as the activity: keeps the cached catalogue fresh. */
class CatalogViewModel(
    private val catalog: CatalogRepository,
    private val settings: SettingsRepository,
    private val books: BookRepository,
) : ViewModel() {
    private val _refresh = MutableStateFlow(RefreshState())
    val refreshState: StateFlow<RefreshState> = _refresh

    val libraries = catalog.libraries.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val libraryPreviews = catalog.libraryPreviews.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val continueReading = books.inProgress.map { it.firstOrNull() }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val direction = settings.direction.stateIn(viewModelScope, SharingStarted.Eagerly, Direction())

    fun setLibraryRtl(id: Long, on: Boolean) { viewModelScope.launch { settings.setLibraryRtl(id, on) } }
    fun setSeriesRtl(id: Long, on: Boolean) { viewModelScope.launch { settings.setSeriesRtl(id, on) } }

    init { refresh() }

    fun refresh() {
        if (_refresh.value.busy) return
        viewModelScope.launch {
            val url = settings.serverUrl.first() ?: return@launch
            _refresh.value = RefreshState(busy = true)
            _refresh.value = try {
                catalog.refresh(url)
                RefreshState()
            } catch (e: OpdsError) {
                RefreshState(offline = true)
            }
        }
    }

    fun forgetServer() {
        viewModelScope.launch {
            books.clearAll()
            catalog.clear()
            settings.clearServer()
        }
    }
}

/** One cover grid: every library (id 0) or one library, optionally filtered. */
@OptIn(ExperimentalCoroutinesApi::class)
class GridViewModel(catalog: CatalogRepository, private val libraryId: Long) : ViewModel() {
    val query = MutableStateFlow("")
    val series = query.flatMapLatest { catalog.series(libraryId, it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
