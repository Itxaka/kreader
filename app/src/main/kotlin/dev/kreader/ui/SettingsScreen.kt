package dev.kreader.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.RadioButton
import androidx.compose.ui.semantics.Role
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
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import dev.kreader.data.ColorTheme
import dev.kreader.data.HomeView
import dev.kreader.data.PageTheme
import dev.kreader.data.ProgressDisplay
import dev.kreader.data.ReadMode
import dev.kreader.data.ReaderPrefs
import dev.kreader.data.TopLabel
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

@Composable
fun SettingsScreen(
    homeView: HomeView,
    prefs: ReaderPrefs,
    serverUrl: String?,
    onHomeView: (HomeView) -> Unit,
    onPrefs: (ReaderPrefs) -> Unit,
    onChangeServer: () -> Unit,
    onDownloads: () -> Unit,
    onBack: () -> Unit,
) {
    var confirm by remember { mutableStateOf(false) }
    Scaffold(topBar = { Bar("Settings", onBack, null) }) { pad ->
        Column(
            Modifier.padding(pad).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Choice("Start screen", listOf(HomeView.ALL to "All books", HomeView.LIBRARIES to "Libraries"), homeView, onHomeView)
            Choice(
                "Name at the top of the page",
                listOf(TopLabel.TITLE to "Book title", TopLabel.FILENAME to "File name"),
                prefs.topLabel,
            ) { onPrefs(prefs.copy(topLabel = it)) }
            Choice(
                "Progress at the bottom",
                listOf(
                    ProgressDisplay.PERCENT to "Percentage", ProgressDisplay.PAGE to "Page number",
                    ProgressDisplay.BOTH to "Both", ProgressDisplay.NONE to "Nothing",
                ),
                prefs.progress,
            ) { onPrefs(prefs.copy(progress = it)) }
            Choice(
                "Comics and PDFs",
                listOf(ReadMode.DOWNLOAD to "Download for offline reading", ReadMode.STREAM to "Stream, keep nothing on the device"),
                prefs.mode,
            ) { onPrefs(prefs.copy(mode = it)) }
            Text(
                "Streaming loads one page at a time, so a huge PDF opens at once and uses no storage. It needs a connection. Long-press a book to download it anyway. EPUBs are always downloaded.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = onDownloads) { Text("Manage downloads") }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).selectable(selected = prefs.sync, role = Role.Switch, onClick = { onPrefs(prefs.copy(sync = !prefs.sync)) }),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Sync progress with Kavita", style = MaterialTheme.typography.bodyLarge)
                    Text("Your place follows you between apps and devices. EPUBs sync by chapter, not by line.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                androidx.compose.material3.Switch(checked = prefs.sync, onCheckedChange = null)
            }
            Text("Colours", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp))
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                ColorTheme.entries.forEach { t ->
                    val p = Palette.of(t)
                    Column(
                        Modifier.weight(1f).selectable(selected = prefs.colors == t, role = Role.RadioButton, onClick = { onPrefs(prefs.copy(colors = t)) }),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier.size(52.dp).clip(CircleShape).background(p.page)
                                .border(if (prefs.colors == t) 3.dp else 1.dp, if (prefs.colors == t) p.accent else InkDim, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { Box(Modifier.size(22.dp).clip(CircleShape).background(p.accent)) }
                        Text(t.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).selectable(selected = prefs.volumeKeys, role = Role.Switch, onClick = { onPrefs(prefs.copy(volumeKeys = !prefs.volumeKeys)) }),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Volume keys turn pages", style = MaterialTheme.typography.bodyLarge)
                    Text("Comics and PDFs. Volume down is the next page.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                androidx.compose.material3.Switch(checked = prefs.volumeKeys, onCheckedChange = null)
            }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).selectable(selected = prefs.spreads, role = Role.Switch, onClick = { onPrefs(prefs.copy(spreads = !prefs.spreads)) }),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Two pages in landscape", style = MaterialTheme.typography.bodyLarge)
                    Text("Comics and PDFs. The cover stays on its own.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                androidx.compose.material3.Switch(checked = prefs.spreads, onCheckedChange = null)
            }
            Choice(
                "Book page (EPUB)",
                listOf(PageTheme.DARK to "Dark", PageTheme.LIGHT to "Light (dark text on white)"),
                prefs.theme,
            ) { onPrefs(prefs.copy(theme = it)) }
            Text("Server", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp))
            Text(serverUrl?.toHttpUrlOrNull()?.host ?: "")
            OutlinedButton(onClick = { confirm = true }) { Text("Change server") }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Change server?") },
            text = { Text("Saved books and your place in them will be removed from this device.") },
            confirmButton = { TextButton(onClick = { confirm = false; onChangeServer() }) { Text("Change") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun <T> Choice(title: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp))
    options.forEach { (value, label) ->
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected = selected == value, role = Role.RadioButton, onClick = { onSelect(value) }),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = selected == value, onClick = null)
            Text(label)
        }
    }
}
