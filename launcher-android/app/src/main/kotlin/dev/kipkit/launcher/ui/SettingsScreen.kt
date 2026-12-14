package dev.kipkit.launcher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.kipkit.launcher.selfupdate.ReleaseChannel
import dev.kipkit.launcher.selfupdate.UpdateCheck
import kotlinx.coroutines.launch

private const val REGISTRY_HINT = "Used for codes without a registry, e.g. https://pc.my-tailnet.ts.net"

/** The launcher's own version and updates, as Settings shows them. */
class LauncherUpdateSettings(
    val version: String,
    val isOn: Boolean,
    val channel: ReleaseChannel,
    val onChannel: suspend (ReleaseChannel) -> UpdateCheck,
    val onCheck: suspend () -> UpdateCheck,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    defaultRegistry: String?,
    developerMode: Boolean,
    updates: LauncherUpdateSettings,
    onSaveRegistry: suspend (String) -> String?,
    onDeveloperMode: (Boolean) -> Unit,
    onIntro: () -> Unit,
    onBack: () -> Unit,
) {
    var registry by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var isSaved by rememberSaveable { mutableStateOf(false) }
    var isWarningOpen by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(defaultRegistry) { if (registry.isEmpty()) registry = defaultRegistry.orEmpty() }
    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("Settings") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Back") } },
            )
        },
    ) { contentPadding ->
        Column(
            modifier = Modifier.padding(contentPadding).verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            UpdatesSection(updates)
            HorizontalDivider()
            OutlinedButton(onClick = onIntro) { Text("Show the introduction") }
            OutlinedTextField(
                value = registry,
                onValueChange = {
                    registry = it
                    isSaved = false
                    error = null
                },
                label = { Text("Default registry") },
                supportingText = { Text(error ?: if (isSaved) "Saved" else REGISTRY_HINT) },
                isError = error != null,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = {
                    scope.launch {
                        error = onSaveRegistry(registry)
                        isSaved = error == null
                    }
                },
            ) { Text("Save registry") }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Developer mode", style = MaterialTheme.typography.titleMedium)
                    Text("Allow http://127.0.0.1 registries and WebView debugging", style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = developerMode, onCheckedChange = { if (it) isWarningOpen = true else onDeveloperMode(false) })
            }
        }
    }
    if (isWarningOpen) {
        DeveloperModeWarning(
            onConfirm = {
                isWarningOpen = false
                onDeveloperMode(true)
            },
            onDismiss = { isWarningOpen = false },
        )
    }
}

@Composable
private fun UpdatesSection(updates: LauncherUpdateSettings) {
    var result by remember { mutableStateOf<String?>(null) }
    var isChecking by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun run(action: suspend () -> UpdateCheck) {
        scope.launch {
            isChecking = true
            result = "Checking…"
            result = describe(action())
            isChecking = false
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Kipkit ${updates.version}", style = MaterialTheme.typography.titleMedium)
        if (!updates.isOn) {
            Text("This build does not update itself.", style = MaterialTheme.typography.bodySmall)
            return@Column
        }
        Column(modifier = Modifier.selectableGroup()) {
            ChannelOption(
                title = "Stable",
                description = "Tested versions. Recommended.",
                isSelected = updates.channel == ReleaseChannel.STABLE,
                isEnabled = !isChecking,
            ) { run { updates.onChannel(ReleaseChannel.STABLE) } }
            ChannelOption(
                title = "Beta",
                description = "New versions first, to help test them. They may have bugs.",
                isSelected = updates.channel == ReleaseChannel.BETA,
                isEnabled = !isChecking,
            ) { run { updates.onChannel(ReleaseChannel.BETA) } }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            OutlinedButton(onClick = { run(updates.onCheck) }, enabled = !isChecking) { Text("Check for updates") }
            result?.let { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun ChannelOption(
    title: String,
    description: String,
    isSelected: Boolean,
    isEnabled: Boolean,
    onSelect: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .selectable(selected = isSelected, enabled = isEnabled, role = Role.RadioButton, onClick = onSelect)
                .padding(vertical = 4.dp),
    ) {
        RadioButton(selected = isSelected, onClick = null, enabled = isEnabled)
        Column(modifier = Modifier.padding(start = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(description, style = MaterialTheme.typography.bodySmall)
        }
    }
}

private fun describe(check: UpdateCheck): String =
    when (check) {
        UpdateCheck.Off -> "This build does not update itself."
        UpdateCheck.UpToDate -> "Kipkit is up to date."
        is UpdateCheck.Ready -> "Kipkit ${check.version} is ready. Install it from the home screen."
        is UpdateCheck.Failed -> "Could not check: ${check.message}"
    }

@Composable
private fun DeveloperModeWarning(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Turn on developer mode?") },
        text = {
            Text(
                "Developer mode lets you install from an unencrypted registry on this device (http://127.0.0.1) " +
                    "and lets a computer inspect the apps you run. Turn it on only while building apps.",
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Turn on") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
