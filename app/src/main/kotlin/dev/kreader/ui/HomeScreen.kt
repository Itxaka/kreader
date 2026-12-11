package dev.kreader.ui

import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Switch
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import coil.compose.AsyncImage
import dev.kreader.data.BookEntity
import dev.kreader.data.HomeView

/** Decides what the entry screen is: everything at once, or the libraries (skipped when there is only one). */
@Composable
fun HomeScreen(
    homeView: HomeView,
    catalogVm: CatalogViewModel,
    onSeries: (Long) -> Unit,
    onLibrary: (Long) -> Unit,
    onBook: (Long) -> Unit,
    onSettings: () -> Unit,
) {
    val libraries by catalogVm.libraries.collectAsStateWithLifecycle()
    val libs = libraries
    when {
        homeView == HomeView.ALL -> SeriesGridScreen(0, null, catalogVm, onSeries, onSettings, onBook)
        libs == null -> Box(Modifier.fillMaxSize())
        libs.size == 1 -> SeriesGridScreen(libs[0].id, null, catalogVm, onSeries, onSettings)
        else -> LibraryListScreen(catalogVm, onLibrary, onSettings)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryListScreen(catalogVm: CatalogViewModel, onLibrary: (Long) -> Unit, onSettings: () -> Unit) {
    val libs by catalogVm.libraries.collectAsStateWithLifecycle()
    val previews by catalogVm.libraryPreviews.collectAsStateWithLifecycle()
    val refresh by catalogVm.refreshState.collectAsStateWithLifecycle()
    val direction by catalogVm.direction.collectAsStateWithLifecycle()
    var menuFor by remember { mutableStateOf<Long?>(null) }
    Scaffold(topBar = { Bar("Library", onBack = null, onSettings = onSettings) }) { pad ->
        PullToRefreshBox(refresh.busy, catalogVm::refresh, Modifier.padding(pad)) {
            CoverGrid {
                items(libs.orEmpty(), key = { it.id }) { lib ->
                    val rtl = lib.id in direction.libraries
                    Box {
                        CoverItem(lib.title, null, { onLibrary(lib.id) }, onLongClick = { menuFor = lib.id }, collage = previews[lib.id]?.covers.orEmpty(), subtitle = previews[lib.id]?.let { "${it.seriesCount} series" })
                        RtlMenu(menuFor == lib.id, rtl, { menuFor = null }) { catalogVm.setLibraryRtl(lib.id, !rtl) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeriesGridScreen(
    libraryId: Long,
    onBack: (() -> Unit)?,
    catalogVm: CatalogViewModel,
    onSeries: (Long) -> Unit,
    onSettings: () -> Unit,
    onBook: (Long) -> Unit = {},
    vm: GridViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
        key = "grid-$libraryId",
        factory = gridFactory(libraryId),
    ),
) {
    val series by vm.series.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val refresh by catalogVm.refreshState.collectAsStateWithLifecycle()
    val direction by catalogVm.direction.collectAsStateWithLifecycle()
    val reading by catalogVm.continueReading.collectAsStateWithLifecycle()
    var menuFor by remember { mutableStateOf<Long?>(null) }
    Scaffold(containerColor = Color.Transparent, topBar = { Bar("Books", onBack, onSettings) }) { pad ->
        PullToRefreshBox(refresh.busy, catalogVm::refresh, Modifier.padding(pad)) {
            Box(Modifier.fillMaxSize()) {
                CoverGrid {
                    item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { vm.query.value = it },
                            placeholder = { Text("Search series, authors, volumes") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (libraryId == 0L && query.isBlank() && reading != null) item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                        ContinueCard(reading!!, onBook)
                    }
                    if (refresh.offline) item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                        Text("Can't reach the server. Showing saved books.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    items(series.orEmpty(), key = { it.id }) { s ->
                        val rtl = direction.forSeries(s.id, s.libraryId)
                        Box {
                            CoverItem(s.title, s.coverUrl, { onSeries(s.id) }, onLongClick = { menuFor = s.id })
                            RtlMenu(menuFor == s.id, rtl, { menuFor = null }) { catalogVm.setSeriesRtl(s.id, !rtl) }
                        }
                    }
                }
                if (series?.isEmpty() == true && !refresh.busy) {
                    Text(
                        if (query.isBlank()) "No books yet." else "Nothing matches.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center).padding(32.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Bar(title: String, onBack: (() -> Unit)?, onSettings: (() -> Unit)?) {
    TopAppBar(
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        navigationIcon = {
            if (onBack != null) IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        },
        actions = {
            if (onSettings != null) IconButton(onSettings) { Icon(Icons.Filled.Settings, "Settings") }
        },
        modifier = Modifier.background(Brush.verticalGradient(listOf(Accent.copy(alpha = 0.22f), Color.Transparent))),
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
    )
}

/** Long-press menu on a library or series cover: one switch, "reads right to left" (manga). */
@Composable
fun RtlMenu(expanded: Boolean, checked: Boolean, onDismiss: () -> Unit, onToggle: () -> Unit) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text("Read right to left") },
            trailingIcon = { Switch(checked = checked, onCheckedChange = null) },
            onClick = { onToggle(); onDismiss() },
        )
    }
}

/** "Pick up where you left off": the book you read last, with its progress and one tap to resume. */
@Composable
fun ContinueCard(book: BookEntity, onBook: (Long) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Surface).clickable { onBook(book.id) }.padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = book.coverUrl,
            contentDescription = book.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.width(72.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp)),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Continue reading", style = MaterialTheme.typography.bodyMedium, color = Accent)
            Text(book.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            LinearProgressIndicator(progress = { book.progress.coerceIn(0f, 1f) }, color = Accent, trackColor = Color(0x33FFFFFF), modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)))
            Text("${maxOf(1, (book.progress * 100).toInt())}% read", style = MaterialTheme.typography.bodyMedium, color = InkDim)
        }
    }
}
