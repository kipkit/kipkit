package dev.kipkit.launcher.install

import dev.kipkit.launcher.corepackage.authorFingerprint as packageFingerprint

/**
 * `ABCD-EFGH-JKMN-PQRS` of an author key, for the review sheet before the package exists.
 * Delegates to the single implementation in `:core-package`.
 */
fun authorFingerprint(publicKey: String): String = packageFingerprint(publicKey)
