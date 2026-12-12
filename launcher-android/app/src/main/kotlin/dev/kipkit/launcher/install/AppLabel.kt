package dev.kipkit.launcher.install

// docs/specs/launcher-android.md#per-app-origin
private const val LABEL_PREFIX = "a"
private const val LABEL_BASE32_CHARACTERS = 25

/** DNS label of the per-app origin: `a` + the first 25 lowercase Base32 (RFC 4648) characters of SHA-256 of the app id. */
fun appLabel(appId: String): String =
    LABEL_PREFIX + base32Prefix(sha256(appId.toByteArray(Charsets.UTF_8)), LABEL_BASE32_CHARACTERS, LOWERCASE_ALPHABET)
