package dev.kipkit.launcher.runtime.auth

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent

/** Opens a validated sign-in URL outside the app; `false` when nothing on the device can show it. */
internal fun interface AuthBrowser {
    fun open(url: String): Boolean
}

/** Where a sign-in page may be shown. There is no WebView option on purpose (SEC-RT-24). */
internal sealed interface BrowserLaunch {
    val url: String

    data class CustomTab(
        override val url: String,
    ) : BrowserLaunch

    data class ExternalBrowser(
        override val url: String,
    ) : BrowserLaunch
}

internal fun browserLaunchFor(
    url: String,
    hasCustomTabsProvider: Boolean,
): BrowserLaunch = if (hasCustomTabsProvider) BrowserLaunch.CustomTab(url) else BrowserLaunch.ExternalBrowser(url)

/** Launches from [activity] so the Custom Tab joins the app's task and closing it returns to the app. */
internal fun openInSystemBrowser(
    activity: Activity,
    url: String,
): Boolean {
    val launch = browserLaunchFor(url, CustomTabsClient.getPackageName(activity, null) != null)
    if (launch is BrowserLaunch.CustomTab && launchCustomTab(activity, launch.url)) return true
    return launchExternalBrowser(activity, url)
}

private fun launchCustomTab(
    activity: Activity,
    url: String,
): Boolean =
    try {
        CustomTabsIntent.Builder().build().launchUrl(activity, Uri.parse(url))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }

private fun launchExternalBrowser(
    activity: Activity,
    url: String,
): Boolean =
    try {
        activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
