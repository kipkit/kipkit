package dev.kipkit.launcher.ui

import android.content.Context
import android.content.Intent
import dev.kipkit.launcher.install.shareText

/** Opens the Android share sheet with the app's name and the link that installs it in Kipkit. */
fun shareApp(
    context: Context,
    name: String,
    link: String,
) {
    val send =
        Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, name)
            .putExtra(Intent.EXTRA_TEXT, shareText(name, link))
    context.startActivity(Intent.createChooser(send, "Share $name"))
}
