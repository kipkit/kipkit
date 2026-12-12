package dev.kipkit.launcher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.kipkit.launcher.install.InstallReview
import dev.kipkit.launcher.install.describeNetwork
import dev.kipkit.launcher.install.describePermission
import dev.kipkit.launcher.install.formatSize

private val ICON_SIZE = 72.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewSheet(
    review: InstallReview,
    onInstall: () -> Unit,
    onCancel: () -> Unit,
) {
    val isUpdate = review.installedVersion != null
    ModalBottomSheet(onDismissRequest = onCancel) {
        Column(
            modifier = Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Header(review)
            HorizontalDivider()
            Source(review)
            HorizontalDivider()
            Access(review)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text("Cancel") }
                Button(onClick = onInstall, modifier = Modifier.weight(1f)) { Text(if (isUpdate) "Update" else "Install") }
            }
        }
    }
}

@Composable
private fun Header(review: InstallReview) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        IconImage(review.icon, review.name.take(1), ICON_SIZE)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(review.name, style = MaterialTheme.typography.titleLarge)
            Text("by ${review.authorName}", style = MaterialTheme.typography.bodyMedium)
            Text("Author key ${review.authorFingerprint}", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Source(review: InstallReview) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val version =
            if (review.installedVersion ==
                null
            ) {
                "Version " + review.version
            } else {
                "Update from " + review.installedVersion + " to " + review.version
            }
        Text("$version · ${formatSize(review.sizeBytes)}", style = MaterialTheme.typography.bodyMedium)
        Text("From ${review.registryName} (${review.registryBase})", style = MaterialTheme.typography.bodyMedium)
        Text("Installed inside Kipkit, not as an Android app.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun Access(review: InstallReview) {
    val network = describeNetwork(review.networkHosts, review.allowsLocalNetwork)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("This app can", style = MaterialTheme.typography.titleSmall)
        review.permissions.forEach { Text("• ${describePermission(it)}", style = MaterialTheme.typography.bodyMedium) }
        network.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
        if (review.permissions.isEmpty() && network.isEmpty()) {
            Text("Nothing beyond running on its own. It cannot connect to the internet.", style = MaterialTheme.typography.bodyMedium)
        }
    }
}
