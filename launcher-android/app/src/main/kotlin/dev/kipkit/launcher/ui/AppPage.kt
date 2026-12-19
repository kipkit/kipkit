package dev.kipkit.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dev.kipkit.launcher.R
import dev.kipkit.launcher.install.AppPageModel
import dev.kipkit.launcher.install.PageMode
import dev.kipkit.launcher.install.PermissionIcon
import dev.kipkit.launcher.install.domainsOf
import dev.kipkit.launcher.install.formatSize
import dev.kipkit.launcher.install.plainPermissions
import dev.kipkit.launcher.text.asString
import kotlinx.coroutines.delay
import java.io.File

private val ICON = 88.dp
private const val SLOW_INSTALL_MILLIS = 300L

/** What the page's buttons do. Anything the current mode does not show is left unused. */
class AppPageActions(
    val onBack: () -> Unit,
    val onInstall: () -> Unit = {},
    val onOpen: () -> Unit = {},
    val onShare: () -> Unit = {},
    /** `null` when the app has no install link to show. */
    val onShowQr: (() -> Unit)? = null,
    val onCancelInstall: () -> Unit = {},
    val onAddToHomeScreen: (() -> Unit)? = null,
    val onClearData: () -> Unit = {},
    val onUninstall: () -> Unit = {},
)

/** Where an install stands while the page is open. */
enum class InstallProgress {
    Idle,

    /** Downloading: can still be cancelled. */
    Downloading,

    /** Verifying and placing files: cannot be cancelled. */
    Placing,
}

/**
 * The page of one app (docs/specs/launcher-android.md#app-page): what it is, what it can do, and exactly which addresses it may
 * contact. Opens in a confirmation state ("Install X?") when it comes from a link, code or QR.
 */
@Composable
fun AppPage(
    model: AppPageModel,
    iconFile: File?,
    progress: InstallProgress,
    actions: AppPageActions,
) {
    Box(modifier = Modifier.fillMaxSize().background(kipkit.background)) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.statusBarsPadding()) {
                ScreenBar(
                    title = "",
                    onBack = actions.onBack,
                    actions = {
                        if (model.mode != PageMode.Installed && model.canShare) {
                            IconButton(onClick = actions.onShare, modifier = Modifier.size(Space.touch)) {
                                Icon(
                                    Icons.Default.Share,
                                    contentDescription = stringResource(R.string.install_share_cd, model.name),
                                    tint = kipkit.ink,
                                )
                            }
                        }
                    },
                )
            }
            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Space.l),
                verticalArrangement = Arrangement.spacedBy(Space.l),
            ) {
                Header(model, iconFile)
                if (model.mode != PageMode.Installed) Question(model)
                model.description?.let {
                    Section(
                        stringResource(R.string.page_section_does),
                    ) { Text(it, style = MaterialTheme.typography.bodyLarge, color = kipkit.ink) }
                }
                Section(stringResource(R.string.page_section_can_do)) { Permissions(model) }
                Section(stringResource(R.string.page_section_connects)) { Connections(model) }
                About(model)
                if (model.mode == PageMode.Installed) Manage(model, actions)
                Box(Modifier.size(Space.s))
            }
            BottomBar(model, progress, actions)
        }
    }
}

@Composable
private fun Header(
    model: AppPageModel,
    iconFile: File?,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(Space.m), verticalAlignment = Alignment.CenterVertically) {
        if (model.iconBytes != null) {
            IconImage(model.iconBytes, model.name.take(1), ICON)
        } else if (iconFile != null) {
            IconImage(iconFile, model.name.take(1), ICON)
        } else {
            IconImage(null as ByteArray?, model.name.take(1), ICON)
        }
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs), modifier = Modifier.weight(1f)) {
            Text(model.name, style = MaterialTheme.typography.headlineMedium, color = kipkit.ink)
            model.authorName?.let {
                Text(stringResource(R.string.page_by_author, it), style = MaterialTheme.typography.bodyMedium, color = kipkit.muted)
            }
            val facts =
                model.sizeBytes?.let { stringResource(R.string.page_version_size, model.version, formatSize(it).asString()) }
                    ?: stringResource(R.string.page_version, model.version)
            Text(facts, style = MaterialTheme.typography.bodySmall, color = kipkit.muted)
        }
    }
}

/** "Install X?": the question this page asks, before anything is installed. */
@Composable
private fun Question(model: AppPageModel) {
    val isUpdate = model.mode == PageMode.Update
    val title =
        if (isUpdate) {
            stringResource(R.string.install_question_update, model.name, model.version)
        } else {
            stringResource(R.string.install_question_install, model.name)
        }
    val detail =
        if (isUpdate) {
            stringResource(R.string.install_detail_update, model.installedVersion.orEmpty())
        } else {
            stringResource(R.string.install_detail_install)
        }
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.padding(Space.m), horizontalArrangement = Arrangement.spacedBy(Space.m)) {
            Box(
                modifier =
                    Modifier
                        .padding(top = 6.dp)
                        .size(10.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(kipkit.spark),
            )
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = kipkit.ink)
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = kipkit.muted)
            }
        }
    }
}

@Composable
private fun Section(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = kipkit.ink)
        content()
    }
}

private fun iconOf(icon: PermissionIcon): ImageVector =
    when (icon) {
        PermissionIcon.Notifications -> Icons.Default.Notifications
        PermissionIcon.Clock -> Icons.Default.DateRange
        PermissionIcon.Background -> Icons.Default.Refresh
        PermissionIcon.Lock -> Icons.Default.Lock
        PermissionIcon.FileOpen -> Icons.AutoMirrored.Filled.List
        PermissionIcon.FileSave -> Icons.Default.Create
        PermissionIcon.Clipboard -> Icons.Default.Edit
        PermissionIcon.SignIn -> Icons.Default.Person
    }

@Composable
private fun Permissions(model: AppPageModel) {
    val lines = plainPermissions(model.permissions)
    if (lines.isEmpty()) {
        Text(
            stringResource(R.string.page_no_permissions),
            style = MaterialTheme.typography.bodyLarge,
            color = kipkit.ink,
        )
        return
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(vertical = Space.xs)) {
            lines.forEachIndexed { index, line ->
                if (index > 0) HorizontalDivider(color = kipkit.line, modifier = Modifier.padding(start = 72.dp))
                FactRow(iconOf(line.icon), line.text.asString())
            }
        }
    }
}

@Composable
private fun Connections(model: AppPageModel) {
    val domains = domainsOf(model.hosts)
    if (domains.isEmpty() && !model.allowsLocalNetwork) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(vertical = Space.xs)) { FactRow(null, stringResource(R.string.page_no_network)) }
        }
        Text(stringResource(R.string.page_blocks_all), style = MaterialTheme.typography.bodyMedium, color = kipkit.muted)
        return
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(vertical = Space.xs)) {
            domains.forEachIndexed { index, domain ->
                if (index > 0) HorizontalDivider(color = kipkit.line, modifier = Modifier.padding(start = 72.dp))
                FactRow(null, domain.pattern, domain.note?.asString(), mono = true)
            }
            if (model.allowsLocalNetwork) {
                if (domains.isNotEmpty()) HorizontalDivider(color = kipkit.line, modifier = Modifier.padding(start = 72.dp))
                FactRow(null, stringResource(R.string.page_local_network), stringResource(R.string.page_local_network_note))
            }
        }
    }
    Text(
        stringResource(R.string.page_blocks_others),
        style = MaterialTheme.typography.bodyMedium,
        color = kipkit.muted,
    )
}

/** One line of a list: a chip with a picture (or a globe), the text, and an optional second line. */
@Composable
private fun FactRow(
    icon: ImageVector?,
    text: String,
    note: String? = null,
    mono: Boolean = false,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s),
        horizontalArrangement = Arrangement.spacedBy(Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) IconChip(icon) else IconChip(null) { GlobeIcon() }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text,
                style = if (mono) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyLarge,
                color = kipkit.ink,
                fontFamily = if (mono) FontFamily.Monospace else null,
            )
            note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = kipkit.muted) }
        }
    }
}

/**
 * Where the app comes from. Before installing, the registry and the author key stay on the page (docs/02-security.md: the review
 * shows author, fingerprint and registry), the key in small print. Once the app is here they fold into *Details*.
 */
@Composable
private fun About(model: AppPageModel) {
    if (model.mode == PageMode.Installed) {
        Details(model)
    } else {
        Section(stringResource(R.string.page_section_source)) { SourceFacts(model) }
    }
}

@Composable
private fun SourceFacts(model: AppPageModel) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        model.registryHost?.let {
            Text(stringResource(R.string.page_from_host, it), style = MaterialTheme.typography.bodyLarge, color = kipkit.ink)
        }
        model.authorFingerprint?.let {
            Text(
                stringResource(R.string.page_author_key, it),
                style = MaterialTheme.typography.bodySmall,
                color = kipkit.muted,
                fontFamily = FontFamily.Monospace,
            )
        }
        Text(stringResource(R.string.page_sandboxed), style = MaterialTheme.typography.bodyMedium, color = kipkit.muted)
    }
}

/** A small fold-out for what only a curious person needs: the registry, the author key and how the app is kept. */
@Composable
private fun Details(model: AppPageModel) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = Space.touch)
                    .clip(RoundedCornerShape(Corners.control))
                    .clickable(role = Role.Button, onClick = { isOpen = !isOpen }),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.page_section_details),
                style = MaterialTheme.typography.titleSmall,
                color = kipkit.muted,
                modifier = Modifier.weight(1f),
            )
            Icon(
                Icons.Default.ArrowDropDown,
                contentDescription = stringResource(if (isOpen) R.string.page_hide_details else R.string.page_show_details),
                tint = kipkit.muted,
                modifier = Modifier.graphicsLayer { rotationZ = if (isOpen) 180f else 0f },
            )
        }
        if (isOpen) SourceFacts(model)
    }
}

@Composable
private fun Manage(
    model: AppPageModel,
    actions: AppPageActions,
) {
    Section(stringResource(R.string.page_section_manage)) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
            actions.onShowQr?.let { SecondaryButton(stringResource(R.string.menu_show_qr), it, Modifier.fillMaxWidth()) }
            actions.onAddToHomeScreen?.let { SecondaryButton(stringResource(R.string.menu_add_to_home), it, Modifier.fillMaxWidth()) }
            SecondaryButton(stringResource(R.string.menu_clear_data), actions.onClearData, Modifier.fillMaxWidth())
            SecondaryButton(
                stringResource(R.string.page_uninstall_app, model.name),
                actions.onUninstall,
                Modifier.fillMaxWidth(),
                isDanger = true,
            )
        }
    }
}

@Composable
private fun BottomBar(
    model: AppPageModel,
    progress: InstallProgress,
    actions: AppPageActions,
) {
    Column(modifier = Modifier.fillMaxWidth().background(kipkit.background).navigationBarsPadding()) {
        HorizontalDivider(color = kipkit.line)
        if (progress != InstallProgress.Idle) {
            Busy(progress, actions)
            return@Column
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.m),
            horizontalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            if (model.mode == PageMode.Installed) {
                PrimaryButton(stringResource(R.string.action_open), actions.onOpen, Modifier.weight(1f))
                if (model.canShare) {
                    SecondaryIconButton(Icons.Default.Share, stringResource(R.string.action_share), actions.onShare)
                }
            } else {
                SecondaryButton(stringResource(R.string.install_not_now), actions.onBack, Modifier.weight(1f))
                PrimaryButton(
                    stringResource(if (model.mode == PageMode.Update) R.string.action_update else R.string.action_install),
                    actions.onInstall,
                    Modifier.weight(1.6f),
                )
            }
        }
    }
}

/** Installs finish in a blink on a good connection, so a bar shows only if one lasts longer than 300 ms. */
@Composable
private fun Busy(
    progress: InstallProgress,
    actions: AppPageActions,
) {
    val isSlow by produceState(false) {
        delay(SLOW_INSTALL_MILLIS)
        value = true
    }
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.m),
        verticalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.m)) {
            Text(
                stringResource(R.string.install_installing),
                style = MaterialTheme.typography.titleSmall,
                color = kipkit.ink,
                modifier = Modifier.weight(1f),
            )
            if (progress == InstallProgress.Downloading) QuietButton(stringResource(R.string.action_cancel), actions.onCancelInstall)
        }
        if (isSlow) LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = kipkit.primary, trackColor = kipkit.surfaceHigh)
    }
}

/** The page while the registry is being asked: grey blocks where the text will be, so the screen does not jump. */
@Composable
fun AppPageLoading(onBack: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize().background(kipkit.background).statusBarsPadding()) {
        ScreenBar(title = "", onBack = onBack)
        Column(modifier = Modifier.padding(horizontal = Space.l), verticalArrangement = Arrangement.spacedBy(Space.m)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.m), verticalAlignment = Alignment.CenterVertically) {
                Block(Modifier.size(ICON))
                Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                    Block(Modifier.size(180.dp, 24.dp))
                    Block(Modifier.size(120.dp, 16.dp))
                }
            }
            Block(Modifier.fillMaxWidth().height(88.dp))
            Block(Modifier.fillMaxWidth().height(160.dp))
            Text(stringResource(R.string.install_looking_up), style = MaterialTheme.typography.bodyMedium, color = kipkit.muted)
        }
    }
}

@Composable
private fun Block(modifier: Modifier) {
    Box(modifier = modifier.clip(RoundedCornerShape(Corners.control)).background(kipkit.surface))
}
