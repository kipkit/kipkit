package dev.kipkit.launcher.ui

import android.content.Context
import android.content.Intent
import dev.kipkit.launcher.R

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
            .putExtra(Intent.EXTRA_TEXT, context.getString(R.string.share_text, name, link))
    context.startActivity(Intent.createChooser(send, context.getString(R.string.share_chooser, name)))
}
