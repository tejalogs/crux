package org.crux.ui.screen.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import moe.tlaster.precompose.molecule.producePresenter
import org.crux.R
import org.crux.data.ai.OnDeviceHardwareBackend
import org.crux.ui.component.CruxDropdownMenu
import org.crux.ui.component.toggleRowSemantics
import org.crux.ui.presenter.invoke
import org.crux.ui.presenter.settings.AiConfigPresenter
import org.crux.ui.theme.first
import org.crux.ui.theme.item
import org.crux.ui.theme.last

/**
 * Hardware backend, MTP, Ollama endpoint and summary prompt rows, shown under Advanced > AI engine.
 * Owns its presenter so the Advanced screen does not need one.
 */
@Composable
internal fun AiEngineSettingsSection(modifier: Modifier = Modifier) {
    val state by producePresenter("ai_engine_settings") { remember { AiConfigPresenter() }.invoke() }
    var showBackendMenu by remember { mutableStateOf(false) }
    var textEditDialog by remember { mutableStateOf<TextEditDialogState?>(null) }

    val tldrPromptTitle = stringResource(id = R.string.settings_ai_config_tldr_prompt)
    val onDeviceOllamaTitle = stringResource(id = R.string.settings_ai_config_on_device_ollama)
    val onDeviceOllamaDesc = stringResource(id = R.string.settings_ai_config_on_device_ollama_desc)
    val onDeviceOllamaHint = stringResource(id = R.string.settings_ai_config_on_device_ollama_hint)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
    ) {
        BackendRow(
            backendId = state.onDeviceHardwareBackend,
            expanded = showBackendMenu,
            onExpandedChange = { showBackendMenu = it },
            onSelect = { state.setOnDeviceHardwareBackend(it) },
        )

        SegmentedListItem(
            modifier = Modifier.toggleRowSemantics(state.onDeviceMtpEnabled).settingsSearchTarget("mtp"),
            onClick = { state.setOnDeviceMtpEnabled(!state.onDeviceMtpEnabled) },
            shapes = ListItemDefaults.item(),
            content = {
                Text(text = stringResource(id = R.string.settings_ai_config_on_device_mtp))
            },
            supportingContent = {
                Text(
                    text = stringResource(id = R.string.settings_ai_config_on_device_mtp_desc),
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            trailingContent = {
                Switch(
                    checked = state.onDeviceMtpEnabled,
                    onCheckedChange = null,
                )
            },
        )

        SegmentedListItem(
            modifier = Modifier.settingsSearchTarget("ollama"),
            checked = textEditDialog?.field == AiConfigEditField.OnDeviceEndpoint,
            onCheckedChange = { checked ->
                if (checked) {
                    textEditDialog =
                        TextEditDialogState(
                            field = AiConfigEditField.OnDeviceEndpoint,
                            title = onDeviceOllamaTitle,
                            placeholder = onDeviceOllamaHint,
                            value = state.onDeviceLocalhostEndpoint,
                            hint = onDeviceOllamaDesc,
                            onConfirm = { newValue ->
                                state.setOnDeviceLocalhostEndpoint(newValue)
                            },
                        )
                } else if (textEditDialog?.field == AiConfigEditField.OnDeviceEndpoint) {
                    textEditDialog = null
                }
            },
            shapes = ListItemDefaults.item(),
            content = {
                Text(text = onDeviceOllamaTitle)
            },
            supportingContent = {
                Text(
                    text = state.onDeviceLocalhostEndpoint.ifBlank { onDeviceOllamaHint },
                    style = MaterialTheme.typography.bodySmall,
                )
            },
        )

        SegmentedListItem(
            modifier = Modifier.settingsSearchTarget("tldr_prompt"),
            checked = textEditDialog?.field == AiConfigEditField.TldrPrompt,
            onCheckedChange = { checked ->
                if (checked) {
                    textEditDialog =
                        TextEditDialogState(
                            field = AiConfigEditField.TldrPrompt,
                            title = tldrPromptTitle,
                            placeholder = "",
                            value = state.tldrPrompt,
                            onConfirm = { newValue ->
                                state.setTldrPrompt(newValue)
                            },
                        )
                } else if (textEditDialog?.field == AiConfigEditField.TldrPrompt) {
                    textEditDialog = null
                }
            },
            enabled = state.aiTldr,
            shapes = ListItemDefaults.last(),
            content = {
                Text(text = tldrPromptTitle)
            },
            supportingContent = {
                Text(
                    text =
                        state.tldrPrompt.ifBlank {
                            stringResource(id = R.string.settings_ai_config_value_empty_placeholder)
                        },
                    style = MaterialTheme.typography.bodySmall,
                )
            },
        )
    }

    textEditDialog?.let { dialog ->
        TextEditDialog(
            title = dialog.title,
            placeholder = dialog.placeholder,
            value = dialog.value,
            suggestions = dialog.suggestions,
            hint = dialog.hint,
            onDismiss = { textEditDialog = null },
            onConfirm = { newValue ->
                dialog.onConfirm(newValue)
                textEditDialog = null
            },
        )
    }
}

@Composable
private fun BackendRow(
    backendId: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSelect: (String) -> Unit,
) {
    val backend = OnDeviceHardwareBackend.fromId(backendId)
    SegmentedListItem(
        modifier = Modifier.settingsSearchTarget("hardware_backend"),
        checked = expanded,
        onCheckedChange = onExpandedChange,
        shapes = ListItemDefaults.first(),
        content = {
            Text(text = stringResource(id = R.string.settings_ai_config_on_device_backend))
        },
        supportingContent = {
            Text(
                text = backend.label,
                style = MaterialTheme.typography.bodySmall,
            )
        },
        trailingContent = {
            Box {
                TextButton(onClick = { onExpandedChange(true) }) {
                    Text(text = backend.name)
                }
                CruxDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { onExpandedChange(false) },
                ) {
                    OnDeviceHardwareBackend.entries.forEach { entry ->
                        DropdownMenuItem(
                            text = { Text(text = entry.label) },
                            onClick = {
                                onExpandedChange(false)
                                onSelect(entry.id)
                            },
                        )
                    }
                }
            }
        },
    )
}

private data class TextEditDialogState(
    val field: AiConfigEditField,
    val title: String,
    val placeholder: String,
    val value: String,
    val suggestions: ImmutableList<String> = persistentListOf(),
    val hint: String = "",
    val onConfirm: (String) -> Unit,
)

private enum class AiConfigEditField {
    TldrPrompt,
    OnDeviceEndpoint,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TextEditDialog(
    title: String,
    placeholder: String,
    value: String,
    suggestions: ImmutableList<String>,
    hint: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember(value) { mutableStateOf(value) }
    var showSuggestions by remember(value) { mutableStateOf(false) }
    val filteredSuggestions =
        remember(text, suggestions) {
            suggestions.filter { item ->
                text.isBlank() || item.contains(text, ignoreCase = true)
            }
        }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = title)
        },
        text = {
            Column {
                if (suggestions.isEmpty()) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = {
                            text = it
                        },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = {
                            if (placeholder.isNotBlank()) {
                                Text(text = placeholder)
                            }
                        },
                    )
                } else {
                    ExposedDropdownMenuBox(
                        expanded = showSuggestions && filteredSuggestions.isNotEmpty(),
                        onExpandedChange = { showSuggestions = it },
                    ) {
                        OutlinedTextField(
                            value = text,
                            onValueChange = {
                                text = it
                                showSuggestions = true
                            },
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable),
                            placeholder = {
                                if (placeholder.isNotBlank()) {
                                    Text(text = placeholder)
                                }
                            },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(
                                    expanded = showSuggestions && filteredSuggestions.isNotEmpty(),
                                )
                            },
                        )
                        ExposedDropdownMenu(
                            expanded = showSuggestions && filteredSuggestions.isNotEmpty(),
                            onDismissRequest = { showSuggestions = false },
                            modifier = Modifier.heightIn(max = 240.dp),
                        ) {
                            filteredSuggestions.forEach { item ->
                                DropdownMenuItem(
                                    text = { Text(item) },
                                    onClick = {
                                        text = item
                                        showSuggestions = false
                                    },
                                )
                            }
                        }
                    }
                }
                if (hint.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = hint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }) {
                Text(text = stringResource(id = android.R.string.ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(id = android.R.string.cancel))
            }
        },
    )
}

