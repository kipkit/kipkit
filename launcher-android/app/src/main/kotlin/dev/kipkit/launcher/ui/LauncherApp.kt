package dev.kipkit.launcher.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.kipkit.launcher.BuildConfig
import dev.kipkit.launcher.LauncherViewModel
import dev.kipkit.launcher.install.InstallState
import dev.kipkit.launcher.install.InstallTile
import dev.kipkit.launcher.install.TilePhase
import dev.kipkit.launcher.openApp
import dev.kipkit.launcher.selfupdate.LauncherUpdateState
import dev.kipkit.launcher.storage.StoredApp

private enum class Screen {
    Onboarding,
    Home,
    Settings,
    Library,
    Scan,
}

private enum class Confirmation {
    ClearData,
    Uninstall,
}

@Composable
fun LauncherApp(viewModel: LauncherViewModel) {
    var screen by rememberSaveable { mutableStateOf(if (viewModel.isOnboardingSeen) Screen.Home else Screen.Onboarding) }
    var isAddOpen by rememberSaveable { mutableStateOf(false) }
    val installState by viewModel.installState.collectAsStateWithLifecycle()
    val closeOnboarding = {
        viewModel.finishOnboarding()
        screen = Screen.Home
    }
    BackHandler(enabled = screen != Screen.Home) { if (screen == Screen.Onboarding) closeOnboarding() else screen = Screen.Home }
    when (screen) {
        Screen.Onboarding ->
            Onboarding(
                viewModel,
                onAdd = { isAddOpen = true },
                onScan = {
                    viewModel.finishOnboarding()
                    screen = Screen.Scan
                },
                onDone = closeOnboarding,
            )
        Screen.Home ->
            Home(
                viewModel,
                installState,
                onSettings = { screen = Screen.Settings },
                onLibrary = { screen = Screen.Library },
                onAdd = { isAddOpen = true },
            )
        Screen.Library -> Library(viewModel, onBack = { screen = Screen.Home })
        Screen.Settings -> Settings(viewModel, onBack = { screen = Screen.Home }, onIntro = { screen = Screen.Onboarding })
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
    // An app was added: the introduction has done its job even if the user never taps "Get started".
    LaunchedEffect(installState is InstallState.Installed) { if (installState is InstallState.Installed) viewModel.finishOnboarding() }
}

@Composable
private fun Home(
    viewModel: LauncherViewModel,
    installState: InstallState,
    onSettings: () -> Unit,
    onLibrary: () -> Unit,
    onAdd: () -> Unit,
) {
    val context = LocalContext.current
    val apps by viewModel.apps.collectAsStateWithLifecycle()
    val installTile by viewModel.installTile.collectAsStateWithLifecycle()
    val updates by viewModel.updatesAwaitingConsent.collectAsStateWithLifecycle()
    val launcherUpdate by viewModel.launcherUpdate.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val canPin = remember { viewModel.isPinSupported }
    var pending by rememberSaveable { mutableStateOf<Pair<Confirmation, String>?>(null) }
    var isCancelOpen by rememberSaveable { mutableStateOf(false) }
    val addToHomeScreen = { app: StoredApp ->
        if (!viewModel.addToHomeScreen(app)) Toast.makeText(context, "Could not add the shortcut", Toast.LENGTH_SHORT).show()
    }
    HomeScreen(
        apps = apps,
        updates = updates,
        launcherUpdate = launcherUpdate,
        installTile = installTile,
        isResolving = installState is InstallState.Resolving,
        iconFileOf = viewModel::iconFile,
        canPin = canPin,
        snackbarHostState = snackbarHostState,
        actions =
            HomeActions(
                onAdd = onAdd,
                onSettings = onSettings,
                onLibrary = onLibrary,
                onOpen = { openApp(context, it.id) },
                onAddToHomeScreen = addToHomeScreen,
                onClearData = { pending = Confirmation.ClearData to it.id },
                onUninstall = { pending = Confirmation.Uninstall to it.id },
                onUpdate = viewModel::reviewUpdate,
                onCancelInstall = { isCancelOpen = true },
                onTileAnimationEnd = viewModel::finishTileAnimation,
                onInstallLauncherUpdate = viewModel::installLauncherUpdate,
                onDismissLauncherNotice = viewModel::dismissLauncherNotice,
            ),
    )
    val launcherFailure = (launcherUpdate as? LauncherUpdateState.Failed)?.message
    LaunchedEffect(launcherFailure) {
        if (launcherFailure == null) return@LaunchedEffect
        snackbarHostState.showSnackbar("Kipkit was not updated: $launcherFailure", duration = SnackbarDuration.Long)
        viewModel.dismissLauncherNotice()
    }
    val installed = installTile?.takeIf { it.phase == TilePhase.Done && !it.isUpdate }
    var offer by remember { mutableStateOf<InstallTile?>(null) }
    LaunchedEffect(installed?.appId) { if (installed != null) offer = installed }
    LaunchedEffect(offer) {
        val offered = offer ?: return@LaunchedEffect
        val action = if (canPin) "Add to home screen" else null
        val result = snackbarHostState.showSnackbar("${offered.name} installed", action, duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) apps.orEmpty().firstOrNull { it.id == offered.appId }?.let(addToHomeScreen)
        offer = null
    }
    val downloading = installTile?.takeIf { it.phase == TilePhase.Downloading }
    if (downloading != null && isCancelOpen) {
        CancelInstallDialog(
            name = downloading.name,
            onConfirm = {
                isCancelOpen = false
                viewModel.cancelInstall()
            },
            onDismiss = { isCancelOpen = false },
        )
    }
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
private fun CancelInstallDialog(
    name: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cancel installing $name?") },
        text = { Text("The download stops and nothing is kept on this device.") },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Cancel install") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Keep installing") } },
    )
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
                    "${app.name} and everything it saved will be removed from this device. This cannot be undone."
                } else {
                    "Everything ${app.name} saved on this device will be deleted. The app stays installed. This cannot be undone."
                },
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(if (isUninstall) "Uninstall" else "Clear data") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun Onboarding(
    viewModel: LauncherViewModel,
    onAdd: () -> Unit,
    onScan: () -> Unit,
    onDone: () -> Unit,
) {
    val shelves by viewModel.shelves.collectAsStateWithLifecycle()
    val apps by viewModel.apps.collectAsStateWithLifecycle()
    val defaultRegistry by viewModel.defaultRegistry.collectAsStateWithLifecycle()
    LaunchedEffect(defaultRegistry) { viewModel.loadLibrary() }
    OnboardingScreen(
        shelf = shelves.firstOrNull { it.base == defaultRegistry },
        installedIds = apps.orEmpty().map { it.id }.toSet(),
        catalogIcon = viewModel::catalogIcon,
        actions =
            OnboardingActions(
                onAdd = onAdd,
                onScan = onScan,
                onInstall = viewModel::installFromLibrary,
                onRetry = viewModel::loadLibrary,
                onDone = onDone,
            ),
    )
}

@Composable
private fun Library(
    viewModel: LauncherViewModel,
    onBack: () -> Unit,
) {
    val removed by viewModel.removedApps.collectAsStateWithLifecycle()
    val shelves by viewModel.shelves.collectAsStateWithLifecycle()
    val apps by viewModel.apps.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.loadLibrary() }
    LibraryScreen(
        removed = removed,
        shelves = shelves,
        installedIds = apps.orEmpty().map { it.id }.toSet(),
        removedIcon = viewModel::removedIcon,
        catalogIcon = viewModel::catalogIcon,
        actions =
            LibraryActions(
                onInstall = viewModel::installFromLibrary,
                onForget = viewModel::forget,
                onRetry = viewModel::loadLibrary,
                onBack = onBack,
            ),
    )
}

@Composable
private fun Settings(
    viewModel: LauncherViewModel,
    onBack: () -> Unit,
    onIntro: () -> Unit,
) {
    val defaultRegistry by viewModel.defaultRegistry.collectAsStateWithLifecycle()
    val developerMode by viewModel.developerMode.collectAsStateWithLifecycle()
    val channel by viewModel.launcherChannel.collectAsStateWithLifecycle()
    SettingsScreen(
        defaultRegistry = defaultRegistry,
        developerMode = developerMode,
        updates =
            LauncherUpdateSettings(
                version = BuildConfig.VERSION_NAME,
                isOn = viewModel.isLauncherUpdaterOn,
                channel = channel,
                onChannel = viewModel::setLauncherChannel,
                onCheck = viewModel::checkLauncherNow,
            ),
        onSaveRegistry = viewModel::saveDefaultRegistry,
        onDeveloperMode = viewModel::setDeveloperMode,
        onIntro = onIntro,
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
