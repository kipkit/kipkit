package dev.kipkit.launcher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

private const val REGISTRY_HINT = "Used for codes without a registry, e.g. https://pc.my-tailnet.ts.net"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    defaultRegistry: String?,
    developerMode: Boolean,
    onSaveRegistry: suspend (String) -> String?,
    onDeveloperMode: (Boolean) -> Unit,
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
            modifier = Modifier.padding(contentPadding).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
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
