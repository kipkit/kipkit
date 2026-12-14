package dev.kipkit.launcher.corepackage

import java.math.BigInteger

private const val CORE_PARTS = 3

private class SemVer(
    val core: List<BigInteger>,
    val preRelease: List<String>,
)

private fun parseSemVer(version: String): SemVer? {
    val withoutBuild = version.substringBefore('+')
    val core = withoutBuild.substringBefore('-').split('.').map { it.toBigIntegerOrNull() ?: return null }
    if (core.size != CORE_PARTS) return null
    val preRelease = if ('-' in withoutBuild) withoutBuild.substringAfter('-').split('.') else emptyList()
    return SemVer(core, preRelease)
}

private fun isNumeric(identifier: String): Boolean = identifier.all { it in '0'..'9' }

private fun compareIdentifiers(
    left: String,
    right: String,
): Int =
    when {
        isNumeric(left) && isNumeric(right) -> BigInteger(left).compareTo(BigInteger(right))
        isNumeric(left) -> -1
        isNumeric(right) -> 1
        else -> left.compareTo(right)
    }

private fun comparePreRelease(
    left: List<String>,
    right: List<String>,
): Int =
    when {
        left.isEmpty() && right.isEmpty() -> 0
        left.isEmpty() -> 1
        right.isEmpty() -> -1
        else ->
            left.zip(right).map { (l, r) -> compareIdentifiers(l, r) }.firstOrNull { it != 0 }
                ?: left.size.compareTo(right.size)
    }

/** SemVer 2.0 precedence (build metadata ignored); null when either version is malformed. */
internal fun compareVersions(
    left: String,
    right: String,
): Int? {
    val first = parseSemVer(left) ?: return null
    val second = parseSemVer(right) ?: return null
    val core =
        first.core
            .zip(second.core)
            .map { (l, r) -> l.compareTo(r) }
            .firstOrNull { it != 0 }
    return core ?: comparePreRelease(first.preRelease, second.preRelease)
}

/** True when [candidate] has higher SemVer precedence than [installed]; false when either is malformed. */
public fun isNewerVersion(
    candidate: String,
    installed: String,
): Boolean = (compareVersions(candidate, installed) ?: 0) > 0
