package dev.kipkit.launcher.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.kipkit.launcher.BuildConfig
import dev.kipkit.launcher.LauncherViewModel
import dev.kipkit.launcher.R
import dev.kipkit.launcher.install.AppPageModel
import dev.kipkit.launcher.install.InstallReview
import dev.kipkit.launcher.install.InstallState
import dev.kipkit.launcher.install.appPageOf
import dev.kipkit.launcher.install.isAlreadyInstalled
import dev.kipkit.launcher.openApp
import dev.kipkit.launcher.selfupdate.LauncherUpdateState
import dev.kipkit.launcher.storage.StoredApp

private enum class Screen {
    Onboarding,
    Home,
    Settings,
    Library,
    Scan,

    /** The page of an app that is on the phone. */
    App,
}

private enum class Confirmation {
    ClearData,
    Uninstall,
}

@Composable
fun LauncherApp(viewModel: LauncherViewModel) {
    var screen by rememberSaveable { mutableStateOf(if (viewModel.isOnboardingSeen) Screen.Home else Screen.Onboarding) }
    var pageAppId by rememberSaveable { mutableStateOf<String?>(null) }
    var pageFrom by rememberSaveable { mutableStateOf(Screen.Home) }
    var isAddOpen by rememberSaveable { mutableStateOf(false) }
    var pending by rememberSaveable { mutableStateOf<Pair<Confirmation, String>?>(null) }
    var qr by remember { mutableStateOf<QrRequest?>(null) }
    val context = LocalContext.current
    val installState by viewModel.installState.collectAsStateWithLifecycle()
    val apps by viewModel.apps.collectAsStateWithLifecycle()
    val closeOnboarding = {
        viewModel.finishOnboarding()
        screen = Screen.Home
    }
    val openPage = { appId: String ->
        pageFrom = if (screen == Screen.App) pageFrom else screen
        pageAppId = appId
        screen = Screen.App
    }
    BackHandler(enabled = screen != Screen.Home) {
        when (screen) {
            Screen.Onboarding -> closeOnboarding()
            Screen.App -> screen = pageFrom
            else -> screen = Screen.Home
        }
    }
    when (screen) {
        Screen.Onboarding ->
            Onboarding(viewModel, onAdd = { isAddOpen = true }, onScan = {
                viewModel.finishOnboarding()
                screen = Screen.Scan
            }, onOpenInstalled = openPage, onDone = closeOnboarding)
        Screen.Home ->
            Home(
                viewModel,
                onSettings = { screen = Screen.Settings },
                onLibrary = { screen = Screen.Library },
                onAdd = { isAddOpen = true },
                onInfo = { openPage(it.id) },
                onConfirm = { action, app -> pending = action to app.id },
                onShowQr = { qr = it },
            )
        Screen.Library -> Library(viewModel, onBack = { screen = Screen.Home }, onOpenInstalled = openPage)
        Screen.Settings -> Settings(viewModel, onBack = { screen = Screen.Home }, onIntro = { screen = Screen.Onboarding })
        Screen.Scan ->
            QrScannerScreen(
                onResult = {
                    screen = Screen.Home
                    viewModel.submit(it)
                },
                onClose = { screen = Screen.Home },
            )
        Screen.App ->
            InstalledAppPage(
                viewModel,
                appId = pageAppId,
                onBack = { screen = pageFrom },
                onConfirm = { action, app -> pending = action to app.id },
                onShowQr = { qr = it },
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
    pending?.let { (action, appId) ->
        val app = apps.orEmpty().firstOrNull { it.id == appId }
        if (app == null) {
            pending = null
        } else {
            ConfirmDialog(
                action = action,
                app = app,
                onConfirm = {
                    if (action == Confirmation.Uninstall) {
                        viewModel.uninstall(appId)
                        if (screen == Screen.App) screen = pageFrom
                    } else {
                        viewModel.clearData(appId)
                    }
                    pending = null
                },
                onDismiss = { pending = null },
            )
        }
    }
    qr?.let { request ->
        QrDialog(
            request,
            onShare = { shareApp(context, request.name, request.link) },
            onDismiss = { qr = null },
        )
    }
    InstallOverlay(
        installState,
        viewModel,
        onShowInstalled = {
            viewModel.dismissInstall()
            openPage(it)
        },
        onInstalled = { screen = Screen.Home },
    )
    // An app was added: the introduction has done its job even if the user never taps "Get started".
    LaunchedEffect(installState is InstallState.Installed) { if (installState is InstallState.Installed) viewModel.finishOnboarding() }
}

@Composable
private fun Home(
    viewModel: LauncherViewModel,
    onSettings: () -> Unit,
    onLibrary: () -> Unit,
    onAdd: () -> Unit,
    onInfo: (StoredApp) -> Unit,
    onConfirm: (Confirmation, StoredApp) -> Unit,
    onShowQr: (QrRequest) -> Unit,
) {
    val context = LocalContext.current
    val apps by viewModel.apps.collectAsStateWithLifecycle()
    val justInstalled by viewModel.justInstalled.collectAsStateWithLifecycle()
    val updates by viewModel.updatesAwaitingConsent.collectAsStateWithLifecycle()
    val launcherUpdate by viewModel.launcherUpdate.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val canPin = remember { viewModel.isPinSupported }
    HomeScreen(
        apps = apps,
        updates = updates,
        launcherUpdate = launcherUpdate,
        justInstalled = justInstalled,
        iconFileOf = viewModel::iconFile,
        canPin = canPin,
        canShare = { viewModel.shareLinkOf(it) != null },
        snackbarHostState = snackbarHostState,
        actions =
            HomeActions(
                onAdd = onAdd,
                onSettings = onSettings,
                onLibrary = onLibrary,
                onOpen = { openApp(context, it.id) },
                onInfo = onInfo,
                onShare = { app -> viewModel.shareLinkOf(app)?.let { shareApp(context, app.name, it) } },
                onShowQr = { app -> viewModel.shareLinkOf(app)?.let { onShowQr(QrRequest(app.name, it)) } },
                onAddToHomeScreen = { addToHomeScreen(context, viewModel, it) },
                onClearData = { onConfirm(Confirmation.ClearData, it) },
                onUninstall = { onConfirm(Confirmation.Uninstall, it) },
                onUpdate = viewModel::reviewUpdate,
                onTileAnimationEnd = viewModel::finishTileAnimation,
                onInstallLauncherUpdate = viewModel::installLauncherUpdate,
                onDismissLauncherNotice = viewModel::dismissLauncherNotice,
            ),
    )
    val launcherFailure = (launcherUpdate as? LauncherUpdateState.Failed)?.message
    val failureText = launcherFailure?.let { stringResource(R.string.launcher_update_failed, it) }
    LaunchedEffect(launcherFailure) {
        if (failureText == null) return@LaunchedEffect
        snackbarHostState.showSnackbar(
            failureText,
            duration = SnackbarDuration.Long,
        )
        viewModel.dismissLauncherNotice()
    }
    val installed = apps.orEmpty().firstOrNull { it.id == justInstalled }
    val readyText = installed?.let { stringResource(R.string.home_app_ready, it.name) }
    val openText = stringResource(R.string.action_open)
    LaunchedEffect(installed?.id) {
        val app = installed ?: return@LaunchedEffect
        val result =
            snackbarHostState.showSnackbar(
                readyText.orEmpty(),
                openText,
                duration = SnackbarDuration.Short,
            )
        if (result == SnackbarResult.ActionPerformed) openApp(context, app.id)
    }
}

private fun addToHomeScreen(
    context: android.content.Context,
    viewModel: LauncherViewModel,
    app: StoredApp,
) {
    if (!viewModel.addToHomeScreen(app)) Toast.makeText(context, R.string.home_shortcut_failed, Toast.LENGTH_SHORT).show()
}

/** The page of an app that is on the phone: what is stored first, then the registry's description and author when they arrive. */
@Composable
private fun InstalledAppPage(
    viewModel: LauncherViewModel,
    appId: String?,
    onBack: () -> Unit,
    onConfirm: (Confirmation, StoredApp) -> Unit,
    onShowQr: (QrRequest) -> Unit,
) {
    val context = LocalContext.current
    val apps by viewModel.apps.collectAsStateWithLifecycle()
    val app = apps.orEmpty().firstOrNull { it.id == appId }
    // Uninstalled from here (or from elsewhere): there is no page left to show.
    LaunchedEffect(apps != null && app == null) { if (apps != null && app == null) onBack() }
    if (app == null) return
    val model by produceState<AppPageModel?>(null, app.id, app.version) {
        val local = viewModel.localPage(app)
        value = local
        value = viewModel.describedPage(app) ?: local
    }
    val shown = model ?: return
    AppPage(
        model = shown,
        iconFile = viewModel.iconFile(app),
        progress = InstallProgress.Idle,
        actions =
            AppPageActions(
                onBack = onBack,
                onOpen = { openApp(context, app.id) },
                onShare = { shown.shareLink?.let { shareApp(context, app.name, it) } },
                onShowQr = shown.shareLink?.let { link -> { onShowQr(QrRequest(app.name, link)) } },
                onAddToHomeScreen = if (viewModel.isPinSupported) ({ addToHomeScreen(context, viewModel, app) }) else null,
                onClearData = { onConfirm(Confirmation.ClearData, app) },
                onUninstall = { onConfirm(Confirmation.Uninstall, app) },
            ),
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
        containerColor = kipkit.surface,
        title = {
            Text(
                stringResource(if (isUninstall) R.string.confirm_uninstall_title else R.string.confirm_clear_title, app.name),
                color = kipkit.ink,
            )
        },
        text = {
            Text(
                stringResource(if (isUninstall) R.string.confirm_uninstall_body else R.string.confirm_clear_body, app.name),
                color = kipkit.muted,
            )
        },
        confirmButton = {
            QuietButton(
                stringResource(if (isUninstall) R.string.menu_uninstall else R.string.confirm_clear_action),
                onConfirm,
            )
        },
        dismissButton = { QuietButton(stringResource(R.string.action_cancel), onDismiss) },
    )
}

@Composable
private fun Onboarding(
    viewModel: LauncherViewModel,
    onAdd: () -> Unit,
    onScan: () -> Unit,
    onOpenInstalled: (String) -> Unit,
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
                onOpenInstalled = onOpenInstalled,
                onRetry = viewModel::loadLibrary,
                onDone = onDone,
            ),
    )
}

@Composable
private fun Library(
    viewModel: LauncherViewModel,
    onBack: () -> Unit,
    onOpenInstalled: (String) -> Unit,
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
                onOpenInstalled = onOpenInstalled,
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
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    SettingsScreen(
        defaultRegistry = defaultRegistry,
        developerMode = developerMode,
        themeMode = themeMode,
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
        onThemeMode = viewModel::setThemeMode,
        onIntro = onIntro,
        onBack = onBack,
    )
}

/**
 * The install flow, full screen above whatever is open: a lookup skeleton, then the app's page asking "Install X?",
 * then the page again with a bar while it installs. A link to an app that is already here opens that app's page instead.
 */
@Composable
private fun InstallOverlay(
    state: InstallState,
    viewModel: LauncherViewModel,
    onShowInstalled: (appId: String) -> Unit,
    onInstalled: () -> Unit,
) {
    val context = LocalContext.current
    when (state) {
        InstallState.Resolving -> {
            BackHandler { viewModel.dismissInstall() }
            AppPageLoading(onBack = viewModel::dismissInstall)
        }
        is InstallState.Reviewing -> {
            if (isAlreadyInstalled(state.review)) {
                LaunchedEffect(state.review.appId) { onShowInstalled(state.review.appId) }
            } else {
                BackHandler { viewModel.dismissInstall() }
                ReviewPage(state.review, InstallProgress.Idle, viewModel, context)
            }
        }
        is InstallState.Downloading -> {
            BackHandler {}
            ReviewPage(state.review, InstallProgress.Downloading, viewModel, context)
        }
        is InstallState.Verifying -> {
            BackHandler {}
            ReviewPage(state.review, InstallProgress.Placing, viewModel, context)
        }
        is InstallState.Installing -> {
            BackHandler {}
            ReviewPage(state.review, InstallProgress.Placing, viewModel, context)
        }
        is InstallState.Failed -> FailureDialog(state.failure, onDismiss = viewModel::dismissInstall)
        is InstallState.Installed ->
            LaunchedEffect(state) {
                viewModel.dismissInstall()
                onInstalled()
            }
        InstallState.Idle -> Unit
    }
}

@Composable
private fun ReviewPage(
    review: InstallReview,
    progress: InstallProgress,
    viewModel: LauncherViewModel,
    context: android.content.Context,
) {
    val model = remember(review) { appPageOf(review) }
    Box(
        modifier =
            androidx.compose.ui.Modifier
                .fillMaxSize(),
    ) {
        AppPage(
            model = model,
            iconFile = null,
            progress = progress,
            actions =
                AppPageActions(
                    onBack = viewModel::dismissInstall,
                    onInstall = viewModel::confirmInstall,
                    onShare = { model.shareLink?.let { shareApp(context, model.name, it) } },
                    onCancelInstall = viewModel::cancelInstall,
                ),
        )
    }
}
