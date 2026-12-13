package dev.kipkit.launcher.runtime

import android.app.Activity
import android.content.Intent
import android.net.Uri

/** The `content:` URIs a system picker returned for `<input type=file>`, or `null` when the user cancelled. */
internal fun pickedUris(
    resultCode: Int,
    data: Intent?,
): Array<Uri>? {
    if (resultCode != Activity.RESULT_OK || data == null) return null
    val clip = data.clipData
    val uris =
        if (clip != null) {
            List(clip.itemCount) { clip.getItemAt(it).uri }.filterNotNull()
        } else {
            listOfNotNull(data.data)
        }
    return uris.filter { it.scheme == "content" }.toTypedArray().takeIf { it.isNotEmpty() }
}
