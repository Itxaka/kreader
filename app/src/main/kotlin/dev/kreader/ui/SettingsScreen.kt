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
import androidx.compose.material3.Slider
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
import dev.kreader.data.FontChoice
import dev.kreader.data.HomeView
import dev.kreader.data.ProgressDisplay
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
                "Font (books)",
                listOf(
                    FontChoice.SERIF to "Serif", FontChoice.SANS to "Sans serif",
                    FontChoice.DYSLEXIC to "Easy to read (OpenDyslexic)", FontChoice.MONO to "Monospace",
                ),
                prefs.font,
            ) { onPrefs(prefs.copy(font = it)) }
            Text("Text size (books)", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp))
            Slider(
                value = prefs.fontSize,
                onValueChange = { onPrefs(prefs.copy(fontSize = it)) },
                valueRange = 0.8f..2.0f,
                steps = 11,
            )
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
