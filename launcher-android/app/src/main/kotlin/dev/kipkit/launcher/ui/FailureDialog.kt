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
import androidx.compose.ui.res.stringResource
import dev.kipkit.launcher.R
import dev.kipkit.launcher.install.InstallFailure
import dev.kipkit.launcher.install.describeFailure
import dev.kipkit.launcher.text.asString

@Composable
fun FailureDialog(
    failure: InstallFailure,
    onDismiss: () -> Unit,
) {
    var showDetails by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.failure_title)) },
        text = {
            Column {
                Text(describeFailure(failure.code).asString())
                TextButton(onClick = {
                    showDetails = !showDetails
                }) { Text(stringResource(if (showDetails) R.string.failure_hide_details else R.string.failure_show_details)) }
                if (showDetails) {
                    Text(failure.code, style = MaterialTheme.typography.labelLarge)
                    Text(failure.message, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_ok)) } },
    )
}
