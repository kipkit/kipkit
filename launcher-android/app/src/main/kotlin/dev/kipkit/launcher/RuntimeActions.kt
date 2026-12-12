package dev.kipkit.launcher

import android.content.Context
import dev.kipkit.launcher.runtime.MiniAppActivity

fun openApp(
    context: Context,
    appId: String,
) = context.startActivity(MiniAppActivity.intent(context, appId))
