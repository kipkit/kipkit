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
import androidx.compose.ui.text.input.ImeAction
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
            Text("Add an app", style = MaterialTheme.typography.titleLarge, color = kipkit.ink)
            Text(
                "Type the code you were given, or paste the link.",
                style = MaterialTheme.typography.bodyLarge,
                color = kipkit.muted,
            )
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text("Code or link") },
                supportingText = { Text("For example K7Q-2XM") },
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
                    QuietButton("Paste", onClick = {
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
                SecondaryButton("Scan QR", onScan, Modifier.weight(1f))
                PrimaryButton("Continue", { onSubmit(input) }, Modifier.weight(1f), enabled = input.isNotBlank())
            }
        }
    }
}
