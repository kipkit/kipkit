package dev.kipkit.launcher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
    Scaffold(
        bottomBar = {
            Button(
                onClick = actions.onDone,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
            ) { Text("Get started") }
        },
    ) { contentPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(contentPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Welcome to Kipkit", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Kipkit runs small apps that you or an AI made. They install in seconds, work offline, " +
                        "and can only do what you allow when you install them.",
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text("Add an app", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
                Text(
                    "Type a code (like 9ED6ZA), paste a link, or scan a QR code. Whoever made the app gives you one of them.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(onClick = actions.onAdd, modifier = Modifier.weight(1f)) { Text("Enter a code") }
                    OutlinedButton(onClick = actions.onScan, modifier = Modifier.weight(1f)) { Text("Scan QR") }
                }
                Text("Try a sample app", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
            }
            Samples(shelf, installedIds, catalogIcon, actions)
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
    val padding = Modifier.padding(horizontal = 24.dp)
    when (val state = shelf?.state) {
        null ->
            Text(
                "Sample apps appear here once a default registry is set in Settings.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = padding,
            )
        CatalogState.Loading ->
            Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        is CatalogState.Failed ->
            Column(modifier = padding) {
                Text("Could not load the sample apps. Check your connection.", style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = actions.onRetry) { Text("Try again") }
            }
        is CatalogState.NoCatalog ->
            Text(
                "This registry does not list sample apps.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = padding,
            )
        is CatalogState.Loaded ->
            state.entries.forEach { entry ->
                CatalogRow(
                    base = shelf.base,
                    entry = entry,
                    isInstalled = entry.id in installedIds,
                    catalogIcon = catalogIcon,
                    actions = LibraryActions(actions.onInstall, onForget = {}, onRetry = actions.onRetry, onBack = {}),
                )
            }
    }
}
