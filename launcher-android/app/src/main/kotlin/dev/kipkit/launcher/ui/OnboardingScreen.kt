package dev.kipkit.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.kipkit.launcher.coreregistry.CatalogEntry
import dev.kipkit.launcher.library.CatalogState
import dev.kipkit.launcher.library.RegistryShelf

/** What the first-run screen can ask for. */
class OnboardingActions(
    val onAdd: () -> Unit,
    val onScan: () -> Unit,
    val onInstall: (base: String, code: String) -> Unit,
    val onOpenInstalled: (appId: String) -> Unit,
    val onRetry: () -> Unit,
    val onDone: () -> Unit,
)

/**
 * Shown the first time Kipkit opens, and again from Settings (docs/specs/launcher-android.md#first-run): what Kipkit is,
 * how to add an app, and the sample apps of the default registry. [shelf] is that registry's catalog, `null` when there is none.
 */
@Composable
fun OnboardingScreen(
    shelf: RegistryShelf?,
    installedIds: Set<String>,
    catalogIcon: suspend (String, CatalogEntry) -> ByteArray?,
    actions: OnboardingActions,
) {
    Column(modifier = Modifier.fillMaxSize().background(kipkit.background)) {
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .statusBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(top = Space.l, bottom = Space.m),
            verticalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            Column(modifier = Modifier.padding(horizontal = Space.l), verticalArrangement = Arrangement.spacedBy(Space.m)) {
                TileMark(size = 96.dp)
                Text("Welcome to Kipkit", style = MaterialTheme.typography.headlineMedium, color = kipkit.ink)
                Text(
                    "Small apps for everyday things. They install in seconds, work without internet, " +
                        "and can only do what you allow.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = kipkit.muted,
                )
                Text(
                    "Add an app",
                    style = MaterialTheme.typography.titleMedium,
                    color = kipkit.ink,
                    modifier = Modifier.padding(top = Space.s),
                )
                Text(
                    "Type a code (like 9ED6ZA), paste a link, or scan a QR code. Whoever made the app gives you one of them.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = kipkit.muted,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s), modifier = Modifier.fillMaxWidth()) {
                    PrimaryButton("Enter a code", actions.onAdd, Modifier.weight(1f))
                    SecondaryButton("Scan QR", actions.onScan, Modifier.weight(1f))
                }
                Text(
                    "Or try a sample",
                    style = MaterialTheme.typography.titleMedium,
                    color = kipkit.ink,
                    modifier = Modifier.padding(top = Space.s),
                )
            }
            Samples(shelf, installedIds, catalogIcon, actions)
        }
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .background(kipkit.background)
                    .navigationBarsPadding()
                    .padding(Space.m),
        ) {
            PrimaryButton("Get started", actions.onDone, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun Samples(
    shelf: RegistryShelf?,
    installedIds: Set<String>,
    catalogIcon: suspend (String, CatalogEntry) -> ByteArray?,
    actions: OnboardingActions,
) {
    val padding = Modifier.padding(horizontal = Space.l)
    when (val state = shelf?.state) {
        null ->
            Text(
                "Sample apps appear here when a list of apps is set in Settings.",
                style = MaterialTheme.typography.bodyMedium,
                color = kipkit.muted,
                modifier = padding,
            )
        CatalogState.Loading ->
            Box(modifier = Modifier.fillMaxWidth().padding(Space.m), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = kipkit.primary)
            }
        is CatalogState.Failed ->
            Column(modifier = padding) {
                Text(
                    "Could not load the samples. Check your connection.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = kipkit.muted,
                )
                QuietButton("Try again", actions.onRetry)
            }
        is CatalogState.NoCatalog ->
            Text("There are no samples here.", style = MaterialTheme.typography.bodyMedium, color = kipkit.muted, modifier = padding)
        is CatalogState.Loaded ->
            state.entries.forEach { entry ->
                CatalogRow(
                    base = shelf.base,
                    entry = entry,
                    isInstalled = entry.id in installedIds,
                    catalogIcon = catalogIcon,
                    actions =
                        LibraryActions(
                            onInstall = actions.onInstall,
                            onOpenInstalled = actions.onOpenInstalled,
                            onForget = {},
                            onRetry = actions.onRetry,
                            onBack = {},
                        ),
                )
            }
    }
}
