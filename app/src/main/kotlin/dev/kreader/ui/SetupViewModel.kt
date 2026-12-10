package dev.kreader.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.kreader.data.SettingsRepository
import dev.kreader.opds.OpdsClient
import dev.kreader.opds.OpdsError
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class SetupState(val input: String = "", val busy: Boolean = false, val error: String? = null)

class SetupViewModel(
    private val opds: OpdsClient,
    private val settings: SettingsRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(SetupState())
    val state: StateFlow<SetupState> = _state

    fun onInput(text: String) {
        _state.value = SetupState(input = text)
    }

    fun connect() {
        val url = opds.normalize(_state.value.input)
        if (url == null) {
            _state.value = _state.value.copy(error = "That doesn't look like a link. Paste the OPDS link from Kavita.")
            return
        }
        _state.value = _state.value.copy(busy = true, error = null)
        viewModelScope.launch {
            try {
                val feed = opds.fetch(url)
                if (feed.entries.isEmpty()) throw OpdsError.NotOpds()
                settings.setServerUrl(url.toString())
            } catch (e: OpdsError) {
                _state.value = _state.value.copy(busy = false, error = explain(e))
            }
        }
    }

    private fun explain(e: OpdsError): String = when (e) {
        is OpdsError.BadUrl -> "That doesn't look like a link. Paste the OPDS link from Kavita."
        is OpdsError.Unreachable -> "Can't reach the server. Are you on the home Wi-Fi?"
        is OpdsError.Unauthorized -> "The server refused the link. Copy it again from Kavita."
        is OpdsError.Http -> "The server answered with an error (${e.code}). Check the link."
        is OpdsError.NotOpds -> "That link isn't a Kavita book feed. Copy the OPDS link from Kavita."
    }
}
