package dev.kipkit.launcher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import dev.kipkit.launcher.R
import kotlinx.coroutines.launch

/** Asks for the code or link of an app. The one place the word "link" and "code" are explained. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddAppSheet(
    onSubmit: (String) -> Unit,
    onScan: () -> Unit,
    onDismiss: () -> Unit,
) {
    var input by rememberSaveable { mutableStateOf("") }
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = kipkit.background) {
        Column(
            modifier = Modifier.padding(horizontal = Space.l).padding(bottom = Space.l).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            Text(stringResource(R.string.add_title), style = MaterialTheme.typography.titleLarge, color = kipkit.ink)
            Text(
                stringResource(R.string.add_body),
                style = MaterialTheme.typography.bodyLarge,
                color = kipkit.muted,
            )
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text(stringResource(R.string.add_field_label)) },
                supportingText = { Text(stringResource(R.string.add_field_example)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { if (input.isNotBlank()) onSubmit(input) }),
                colors =
                    OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = kipkit.primary,
                        unfocusedBorderColor = kipkit.line,
                        focusedTextColor = kipkit.ink,
                        unfocusedTextColor = kipkit.ink,
                        focusedLabelColor = kipkit.primary,
                        unfocusedLabelColor = kipkit.muted,
                        cursorColor = kipkit.primary,
                    ),
                modifier = Modifier.fillMaxWidth(),
                trailingIcon = {
                    QuietButton(stringResource(R.string.add_paste), onClick = {
                        scope.launch {
                            val text =
                                clipboard
                                    .getClipEntry()
                                    ?.clipData
                                    ?.getItemAt(0)
                                    ?.text
                            if (text != null) input = text.toString()
                        }
                    })
                },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s), modifier = Modifier.fillMaxWidth()) {
                SecondaryButton(stringResource(R.string.add_scan), onScan, Modifier.weight(1f))
                PrimaryButton(stringResource(R.string.add_continue), { onSubmit(input) }, Modifier.weight(1f), enabled = input.isNotBlank())
            }
        }
    }
}
