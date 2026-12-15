package dev.kipkit.launcher.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.kipkit.launcher.R
import dev.kipkit.launcher.selfupdate.ReleaseChannel
import dev.kipkit.launcher.selfupdate.UpdateCheck
import dev.kipkit.launcher.text.UiText
import dev.kipkit.launcher.text.asString
import dev.kipkit.launcher.text.uiText
import kotlinx.coroutines.launch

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
    onSaveRegistry: suspend (String) -> UiText?,
    onDeveloperMode: (Boolean) -> Unit,
    onThemeMode: (ThemeMode) -> Unit,
    onIntro: () -> Unit,
    onBack: () -> Unit,
) {
    var registry by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<UiText?>(null) }
    var isSaved by rememberSaveable { mutableStateOf(false) }
    var isWarningOpen by rememberSaveable { mutableStateOf(false) }
    val developerModeLabel = stringResource(R.string.settings_developer_mode)
    val scope = rememberCoroutineScope()
    LaunchedEffect(defaultRegistry) { if (registry.isEmpty()) registry = defaultRegistry.orEmpty() }
    Column(modifier = Modifier.fillMaxSize().background(kipkit.background).statusBarsPadding()) {
        ScreenBar(title = stringResource(R.string.settings_title), onBack = onBack)
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Space.m)
                    .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            SettingsCard(stringResource(R.string.settings_look)) { AppearanceSection(themeMode, onThemeMode) }
            if (Build.VERSION.SDK_INT >=
                Build.VERSION_CODES.TIRAMISU
            ) {
                SettingsCard(stringResource(R.string.settings_language)) { LanguageSection() }
            }
            SettingsCard(stringResource(R.string.settings_about)) { UpdatesSection(updates) }
            SettingsCard(stringResource(R.string.settings_registry_title)) {
                OutlinedTextField(
                    value = registry,
                    onValueChange = {
                        registry = it
                        isSaved = false
                        error = null
                    },
                    label = { Text(stringResource(R.string.settings_registry_address)) },
                    supportingText = {
                        Text(
                            error?.asString()
                                ?: stringResource(if (isSaved) R.string.settings_registry_saved else R.string.settings_registry_hint),
                        )
                    },
                    isError = error != null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                SecondaryButton(
                    stringResource(R.string.action_save),
                    onClick = {
                        scope.launch {
                            error = onSaveRegistry(registry)
                            isSaved = error == null
                        }
                    },
                )
            }
            SettingsCard(stringResource(R.string.settings_help)) { SecondaryButton(stringResource(R.string.settings_show_intro), onIntro) }
            SettingsCard(stringResource(R.string.settings_developers)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.settings_developer_mode),
                            style = MaterialTheme.typography.titleSmall,
                            color = kipkit.ink,
                        )
                        Text(
                            stringResource(R.string.settings_developer_mode_body),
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
                        modifier = Modifier.semantics { contentDescription = developerModeLabel },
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
            stringResource(R.string.settings_theme_system),
            stringResource(R.string.settings_theme_system_body),
            mode == ThemeMode.System,
            true,
        ) { onMode(ThemeMode.System) }
        ChannelOption(
            stringResource(R.string.settings_theme_light),
            stringResource(R.string.settings_theme_light_body),
            mode == ThemeMode.Light,
            true,
        ) { onMode(ThemeMode.Light) }
        ChannelOption(
            stringResource(R.string.settings_theme_dark),
            stringResource(R.string.settings_theme_dark_body),
            mode == ThemeMode.Dark,
            true,
        ) { onMode(ThemeMode.Dark) }
    }
}

@Composable
private fun UpdatesSection(updates: LauncherUpdateSettings) {
    var result by remember { mutableStateOf<UiText?>(null) }
    var isChecking by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun run(action: suspend () -> UpdateCheck) {
        scope.launch {
            isChecking = true
            result = UiText.Res(R.string.settings_checking)
            result = describe(action())
            isChecking = false
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.settings_version, updates.version), style = MaterialTheme.typography.bodyLarge, color = kipkit.ink)
        if (!updates.isOn) {
            Text(stringResource(R.string.settings_no_self_update), style = MaterialTheme.typography.bodySmall, color = kipkit.muted)
            return@Column
        }
        Column(modifier = Modifier.selectableGroup()) {
            ChannelOption(
                title = stringResource(R.string.settings_channel_stable),
                description = stringResource(R.string.settings_channel_stable_body),
                isSelected = updates.channel == ReleaseChannel.STABLE,
                isEnabled = !isChecking,
            ) { run { updates.onChannel(ReleaseChannel.STABLE) } }
            ChannelOption(
                title = stringResource(R.string.settings_channel_beta),
                description = stringResource(R.string.settings_channel_beta_body),
                isSelected = updates.channel == ReleaseChannel.BETA,
                isEnabled = !isChecking,
            ) { run { updates.onChannel(ReleaseChannel.BETA) } }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            SecondaryButton(stringResource(R.string.settings_check_updates), onClick = { run(updates.onCheck) }, enabled = !isChecking)
            result?.let {
                Text(
                    it.asString(),
                    style = MaterialTheme.typography.bodySmall,
                    color = kipkit.muted,
                    modifier = Modifier.weight(1f),
                )
            }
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

internal fun describe(check: UpdateCheck): UiText =
    when (check) {
        UpdateCheck.Off -> UiText.Res(R.string.settings_no_self_update)
        UpdateCheck.UpToDate -> UiText.Res(R.string.settings_up_to_date)
        is UpdateCheck.Ready -> uiText(R.string.settings_update_ready, check.version)
        is UpdateCheck.Failed -> uiText(R.string.settings_check_failed, check.message)
    }

@Composable
private fun DeveloperModeWarning(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_developer_warning_title)) },
        text = {
            Text(stringResource(R.string.settings_developer_warning_body))
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.settings_turn_on)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** The system's own per-app language screen (Android 13+): the phone keeps the choice, Kipkit just follows it. */
@Composable
private fun LanguageSection() {
    val context = LocalContext.current
    Text(stringResource(R.string.settings_language_body), style = MaterialTheme.typography.bodyMedium, color = kipkit.muted)
    SecondaryButton(
        stringResource(R.string.settings_language_action),
        onClick = {
            val intent =
                Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        },
        icon = Icons.Default.Settings,
    )
}
