package dev.kipkit.launcher.runtime

import dev.kipkit.launcher.runtime.auth.SignIn
import dev.kipkit.launcher.runtime.notify.NotificationBackend
import java.io.File

/**
 * What the runtime needs from the rest of the launcher. `:app` implements it (backed by `:storage`)
 * and exposes it from its `Application` through [RuntimeHostProvider].
 */
public interface RuntimeHost {
    /** The installed app, or `null` if it is not installed (the runtime then refuses to open it). */
    public suspend fun installedApp(appId: String): InstalledApp?

    public val keyValueStore: AppKeyValueStore

    /** The launcher-wide sign-in state; one instance, shared with the callback activity. */
    public val signIn: SignIn

    public val notifications: NotificationBackend

    /** Developer mode enables WebView remote debugging. */
    public val developerMode: Boolean

    /** An installed app was opened in a window: the launcher may look for an update of it. */
    public fun appOpened(appId: String) {}
}

/** Implemented by the launcher's `Application` class. */
public interface RuntimeHostProvider {
    public val runtimeHost: RuntimeHost
}

/** An installed app, as read from the launcher's own database. Never built from the package at run time. */
public data class InstalledApp(
    val id: String,
    /** DNS label of the per-app origin: `https://{label}.kipkit.invalid`. */
    val label: String,
    val name: String,
    val version: String,
    /** Extracted package directory: `filesDir/apps/{label}/{version}/`. */
    val directory: File,
    /** Manifest entry point, relative to [directory]. */
    val entry: String,
    /** Permissions currently granted (declared and not revoked). */
    val grantedPermissions: Set<String>,
    /** Allowed network host patterns from the manifest (`api.example.com`, `*.example.com`). */
    val networkHosts: List<String>,
    /** `network.lan` from the manifest: HTTPS to `.local`, `.lan`, `.home.arpa` and `.ts.net` hosts. */
    val networkLan: Boolean = false,
)

/** Per-app key-value storage behind `host.storage` (limits in `sdk-api.md` → Key-value storage). */
public interface AppKeyValueStore {
    /** Serialized JSON value, or `null` if absent. */
    public suspend fun get(
        appId: String,
        key: String,
    ): String?

    /** Throws [QuotaExceededException] if the app would exceed 10 MiB in total. */
    public suspend fun set(
        appId: String,
        key: String,
        jsonValue: String,
    )

    public suspend fun delete(
        appId: String,
        key: String,
    )

    public suspend fun keys(
        appId: String,
        prefix: String,
    ): List<String>

    public suspend fun clear(appId: String)
}

public class QuotaExceededException : Exception("Storage quota exceeded")
