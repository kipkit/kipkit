package dev.kipkit.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.kipkit.launcher.selfupdate.ReleaseChannel
import dev.kipkit.launcher.selfupdate.UpdateCheck
import kotlinx.coroutines.launch

private const val REGISTRY_HINT = "Used when you type a code without a website, e.g. https://apps.kipkit.dev"

/** The launcher's own version and updates, as Settings shows them. */
class LauncherUpdateSettings(
    val version: String,
    val isOn: Boolean,
    val channel: ReleaseChannel,
    val onChannel: suspend (ReleaseChannel) -> UpdateCheck,
    val onCheck: suspend () -> UpdateCheck,
)

@Composable
fun SettingsScreen(
    defaultRegistry: String?,
    developerMode: Boolean,
    themeMode: ThemeMode,
    updates: LauncherUpdateSettings,
    onSaveRegistry: suspend (String) -> String?,
    onDeveloperMode: (Boolean) -> Unit,
    onThemeMode: (ThemeMode) -> Unit,
    onIntro: () -> Unit,
    onBack: () -> Unit,
) {
    var registry by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var isSaved by rememberSaveable { mutableStateOf(false) }
    var isWarningOpen by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(defaultRegistry) { if (registry.isEmpty()) registry = defaultRegistry.orEmpty() }
    Column(modifier = Modifier.fillMaxSize().background(kipkit.background).statusBarsPadding()) {
        ScreenBar(title = "Settings", onBack = onBack)
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Space.m)
                    .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            SettingsCard("Look") { AppearanceSection(themeMode, onThemeMode) }
            SettingsCard("About Kipkit") { UpdatesSection(updates) }
            SettingsCard("Where to find apps") {
                OutlinedTextField(
                    value = registry,
                    onValueChange = {
                        registry = it
                        isSaved = false
                        error = null
                    },
                    label = { Text("Address") },
                    supportingText = { Text(error ?: if (isSaved) "Saved" else REGISTRY_HINT) },
                    isError = error != null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                SecondaryButton(
                    "Save",
                    onClick = {
                        scope.launch {
                            error = onSaveRegistry(registry)
                            isSaved = error == null
                        }
                    },
                )
            }
            SettingsCard("Help") { SecondaryButton("Show the introduction", onIntro) }
            SettingsCard("For developers") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Developer mode", style = MaterialTheme.typography.titleSmall, color = kipkit.ink)
                        Text(
                            "Allow http://127.0.0.1 registries and WebView debugging",
                            style = MaterialTheme.typography.bodySmall,
                            color = kipkit.muted,
                        )
                    }
                    Switch(
                        checked = developerMode,
                        onCheckedChange = { if (it) isWarningOpen = true else onDeveloperMode(false) },
                        colors =
                            SwitchDefaults.colors(
                                checkedTrackColor = kipkit.primary,
                                checkedThumbColor = kipkit.onPrimary,
                                uncheckedTrackColor = kipkit.surfaceHigh,
                                uncheckedThumbColor = kipkit.muted,
                                uncheckedBorderColor = kipkit.muted,
                            ),
                        modifier = Modifier.semantics { contentDescription = "Developer mode" },
                    )
                }
            }
            Box(Modifier.size(Space.m))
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
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Space.m), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = kipkit.ink)
            content()
        }
    }
}

@Composable
private fun AppearanceSection(
    mode: ThemeMode,
    onMode: (ThemeMode) -> Unit,
) {
    Column(modifier = Modifier.selectableGroup()) {
        ChannelOption(
            "Same as the phone",
            "Light or dark, as your phone is set.",
            mode == ThemeMode.System,
            true,
        ) { onMode(ThemeMode.System) }
        ChannelOption("Light", "White background.", mode == ThemeMode.Light, true) { onMode(ThemeMode.Light) }
        ChannelOption("Dark", "Easier on the eyes at night.", mode == ThemeMode.Dark, true) { onMode(ThemeMode.Dark) }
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
        Text("Version ${updates.version}", style = MaterialTheme.typography.bodyLarge, color = kipkit.ink)
        if (!updates.isOn) {
            Text("This build does not update itself.", style = MaterialTheme.typography.bodySmall, color = kipkit.muted)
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
            SecondaryButton("Check for updates", onClick = { run(updates.onCheck) }, enabled = !isChecking)
            result?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = kipkit.muted, modifier = Modifier.weight(1f)) }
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
                .heightIn(min = Space.touch)
                .padding(vertical = 4.dp),
    ) {
        RadioButton(
            selected = isSelected,
            onClick = null,
            enabled = isEnabled,
            colors = RadioButtonDefaults.colors(selectedColor = kipkit.primary, unselectedColor = kipkit.muted),
        )
        Column(modifier = Modifier.padding(start = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = kipkit.ink)
            Text(description, style = MaterialTheme.typography.bodySmall, color = kipkit.muted)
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
