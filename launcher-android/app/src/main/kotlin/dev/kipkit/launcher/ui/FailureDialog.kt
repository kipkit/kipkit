package dev.kipkit.launcher.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dev.kipkit.launcher.install.InstallFailure
import dev.kipkit.launcher.install.describeFailure

@Composable
fun FailureDialog(
    failure: InstallFailure,
    onDismiss: () -> Unit,
) {
    var showDetails by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Could not install") },
        text = {
            Column {
                Text(describeFailure(failure.code))
                TextButton(onClick = { showDetails = !showDetails }) { Text(if (showDetails) "Hide details" else "Technical details") }
                if (showDetails) {
                    Text(failure.code, style = MaterialTheme.typography.labelLarge)
                    Text(failure.message, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } },
    )
}
