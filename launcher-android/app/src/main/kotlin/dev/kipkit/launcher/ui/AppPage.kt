package dev.kipkit.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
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
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dev.kipkit.launcher.install.AppPageModel
import dev.kipkit.launcher.install.PageMode
import dev.kipkit.launcher.install.PermissionIcon
import dev.kipkit.launcher.install.domainsOf
import dev.kipkit.launcher.install.formatSize
import dev.kipkit.launcher.install.plainPermissions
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
                                Icon(Icons.Default.Share, contentDescription = "Share ${model.name}", tint = kipkit.ink)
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
                        "What it does",
                    ) { Text(it, style = MaterialTheme.typography.bodyLarge, color = kipkit.ink) }
                }
                Section("What it can do") { Permissions(model) }
                Section("Connects to") { Connections(model) }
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
            model.authorName?.let { Text("by $it", style = MaterialTheme.typography.bodyMedium, color = kipkit.muted) }
            val facts = listOfNotNull("Version ${model.version}", model.sizeBytes?.let(::formatSize)).joinToString("  ·  ")
            Text(facts, style = MaterialTheme.typography.bodySmall, color = kipkit.muted)
        }
    }
}

/** "Install X?": the question this page asks, before anything is installed. */
@Composable
private fun Question(model: AppPageModel) {
    val title = if (model.mode == PageMode.Update) "Update ${model.name} to ${model.version}?" else "Install ${model.name}?"
    val detail =
        if (model.mode == PageMode.Update) {
            "You have version ${model.installedVersion}. Check what the new version can do, then update."
        } else {
            "Read what it can do and where it connects. Nothing is installed until you say so."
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
            "It needs nothing special. It only runs on its own, on this phone.",
            style = MaterialTheme.typography.bodyLarge,
            color = kipkit.ink,
        )
        return
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(vertical = Space.xs)) {
            lines.forEachIndexed { index, line ->
                if (index > 0) HorizontalDivider(color = kipkit.line, modifier = Modifier.padding(start = 72.dp))
                FactRow(iconOf(line.icon), line.text)
            }
        }
    }
}

@Composable
private fun Connections(model: AppPageModel) {
    val domains = domainsOf(model.hosts)
    if (domains.isEmpty() && !model.allowsLocalNetwork) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(vertical = Space.xs)) { FactRow(null, "Doesn't connect to the internet") }
        }
        Text("Kipkit blocks every address.", style = MaterialTheme.typography.bodyMedium, color = kipkit.muted)
        return
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(vertical = Space.xs)) {
            domains.forEachIndexed { index, domain ->
                if (index > 0) HorizontalDivider(color = kipkit.line, modifier = Modifier.padding(start = 72.dp))
                FactRow(null, domain.pattern, domain.note, mono = true)
            }
            if (model.allowsLocalNetwork) {
                if (domains.isNotEmpty()) HorizontalDivider(color = kipkit.line, modifier = Modifier.padding(start = 72.dp))
                FactRow(null, "Devices on your home network", "Like a printer or a computer at home")
            }
        }
    }
    Text(
        "Kipkit blocks any other address.",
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

@Composable
private fun About(model: AppPageModel) {
    Section("Where it comes from") {
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            model.registryHost?.let { Text("From $it", style = MaterialTheme.typography.bodyLarge, color = kipkit.ink) }
            model.authorFingerprint?.let {
                Text("Author key $it", style = MaterialTheme.typography.bodySmall, color = kipkit.muted, fontFamily = FontFamily.Monospace)
            }
            Text("Installed inside Kipkit, not as an Android app.", style = MaterialTheme.typography.bodyMedium, color = kipkit.muted)
        }
    }
}

@Composable
private fun Manage(
    model: AppPageModel,
    actions: AppPageActions,
) {
    Section("Manage") {
        Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
            actions.onAddToHomeScreen?.let { SecondaryButton("Add to home screen", it, Modifier.fillMaxWidth()) }
            SecondaryButton("Clear saved data", actions.onClearData, Modifier.fillMaxWidth())
            SecondaryButton("Uninstall ${model.name}", actions.onUninstall, Modifier.fillMaxWidth(), isDanger = true)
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
                PrimaryButton("Open", actions.onOpen, Modifier.weight(2f))
                if (model.canShare) SecondaryButton("Share", actions.onShare, Modifier.weight(1.4f), icon = Icons.Default.Share)
            } else {
                SecondaryButton("Not now", actions.onBack, Modifier.weight(1f))
                PrimaryButton(if (model.mode == PageMode.Update) "Update" else "Install", actions.onInstall, Modifier.weight(1.6f))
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
            Text("Installing…", style = MaterialTheme.typography.titleSmall, color = kipkit.ink, modifier = Modifier.weight(1f))
            if (progress == InstallProgress.Downloading) QuietButton("Cancel", actions.onCancelInstall)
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
            Text("Looking it up…", style = MaterialTheme.typography.bodyMedium, color = kipkit.muted)
        }
    }
}

@Composable
private fun Block(modifier: Modifier) {
    Box(modifier = modifier.clip(RoundedCornerShape(Corners.control)).background(kipkit.surface))
}
