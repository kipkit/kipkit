package dev.kipkit.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.kipkit.launcher.LauncherViewModel
import dev.kipkit.launcher.install.InstallState
import dev.kipkit.launcher.openApp
import dev.kipkit.launcher.storage.StoredApp

private enum class Screen {
    Home,
    Settings,
    Scan,
}

private enum class Confirmation {
    ClearData,
    Uninstall,
}

@Composable
fun LauncherApp(viewModel: LauncherViewModel) {
    var screen by rememberSaveable { mutableStateOf(Screen.Home) }
    var isAddOpen by rememberSaveable { mutableStateOf(false) }
    val installState by viewModel.installState.collectAsStateWithLifecycle()
    BackHandler(enabled = screen != Screen.Home) { screen = Screen.Home }
    when (screen) {
        Screen.Home -> Home(viewModel, installState, onSettings = { screen = Screen.Settings }, onAdd = { isAddOpen = true })
        Screen.Settings -> Settings(viewModel, onBack = { screen = Screen.Home })
        Screen.Scan ->
            QrScannerScreen(
                onResult = {
                    screen = Screen.Home
                    viewModel.submit(it)
                },
                onClose = { screen = Screen.Home },
            )
    }
    if (isAddOpen) {
        AddAppSheet(
            onSubmit = {
                isAddOpen = false
                viewModel.submit(it)
            },
            onScan = {
                isAddOpen = false
                screen = Screen.Scan
            },
            onDismiss = { isAddOpen = false },
        )
    }
    InstallOverlay(installState, viewModel)
}

@Composable
private fun Home(
    viewModel: LauncherViewModel,
    installState: InstallState,
    onSettings: () -> Unit,
    onAdd: () -> Unit,
) {
    val context = LocalContext.current
    val apps by viewModel.apps.collectAsStateWithLifecycle()
    var pending by rememberSaveable { mutableStateOf<Pair<Confirmation, String>?>(null) }
    HomeScreen(
        apps = apps,
        installState = installState,
        iconFileOf = viewModel::iconFile,
        onAdd = onAdd,
        onSettings = onSettings,
        onOpen = { openApp(context, it.id) },
        onClearData = { pending = Confirmation.ClearData to it.id },
        onUninstall = { pending = Confirmation.Uninstall to it.id },
    )
    pending?.let { (action, appId) ->
        val app = apps.orEmpty().firstOrNull { it.id == appId }
        if (app == null) {
            pending = null
        } else {
            ConfirmDialog(
                action = action,
                app = app,
                onConfirm = {
                    if (action == Confirmation.Uninstall) viewModel.uninstall(appId) else viewModel.clearData(appId)
                    pending = null
                },
                onDismiss = { pending = null },
            )
        }
    }
}

@Composable
private fun ConfirmDialog(
    action: Confirmation,
    app: StoredApp,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isUninstall = action == Confirmation.Uninstall
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isUninstall) "Uninstall ${app.name}?" else "Clear data of ${app.name}?") },
        text = {
            Text(
                if (isUninstall) {
                    "The app and everything it saved are removed from this device."
                } else {
                    "Everything the app saved is deleted. The app stays installed."
                },
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(if (isUninstall) "Uninstall" else "Clear data") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun Settings(
    viewModel: LauncherViewModel,
    onBack: () -> Unit,
) {
    val defaultRegistry by viewModel.defaultRegistry.collectAsStateWithLifecycle()
    val developerMode by viewModel.developerMode.collectAsStateWithLifecycle()
    SettingsScreen(
        defaultRegistry = defaultRegistry,
        developerMode = developerMode,
        onSaveRegistry = viewModel::saveDefaultRegistry,
        onDeveloperMode = viewModel::setDeveloperMode,
        onBack = onBack,
    )
}

@Composable
private fun InstallOverlay(
    state: InstallState,
    viewModel: LauncherViewModel,
) {
    when (state) {
        is InstallState.Reviewing -> ReviewSheet(state.review, onInstall = viewModel::confirmInstall, onCancel = viewModel::dismissInstall)
        is InstallState.Failed -> FailureDialog(state.failure, onDismiss = viewModel::dismissInstall)
        is InstallState.Installed -> LaunchedEffect(state) { viewModel.dismissInstall() }
        else -> Unit
    }
}
