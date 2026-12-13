package dev.kipkit.launcher

import android.content.Context
import dev.kipkit.launcher.runtime.MiniAppActivity

fun openApp(
    context: Context,
    appId: String,
) = context.startActivity(MiniAppActivity.intent(context, appId))

/** Closes the app if it is open, so its data can be cleared or removed. Main thread only. */
fun closeApp(appId: String) = MiniAppActivity.close(appId)
