package dev.kipkit.launcher.runtime

import androidx.webkit.WebViewFeature

internal fun profileName(label: String): String = "kipkit-$label"

internal fun areProfilesSupported(): Boolean = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
