package dev.kipkit.launcher.selfupdate

import dev.kipkit.launcher.corepackage.isNewerVersion
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

// docs/specs/launcher-android.md#launcher-updates
internal const val MAX_FEED_BYTES = 1L shl 20
internal const val MAX_APK_BYTES = 200L shl 20
private val SHA256_DIGEST = Regex("^sha256:([0-9a-f]{64})$")
private val PRE_RELEASE = Regex("^(alpha|beta|nightly)\\.[0-9]+$")

/** Release channels, from least to most stable: a launcher accepts its own channel or a more stable one. */
enum class ReleaseChannel {
    NIGHTLY,
    ALPHA,
    BETA,
    STABLE,
    ;

    val id: String get() = name.lowercase()

    companion object {
        fun fromId(id: String?): ReleaseChannel? = entries.firstOrNull { it.id == id }
    }
}

/** The channel a version belongs to, from its pre-release label; null for labels no channel uses. */
fun channelOf(version: String): ReleaseChannel? {
    val withoutBuild = version.substringBefore('+')
    if ('-' !in withoutBuild) return ReleaseChannel.STABLE
    val label = withoutBuild.substringAfter('-')
    if (!PRE_RELEASE.matches(label)) return null
    return ReleaseChannel.fromId(label.substringBefore('.'))
}

data class LauncherRelease(
    val version: String,
    val channel: ReleaseChannel,
    val apkUrl: String,
    val size: Long,
    val sha256: String,
)

/** Releases from a GitHub `GET /repos/{repo}/releases` body; anything that does not fit the spec is skipped. */
fun parseReleases(body: String): List<LauncherRelease> {
    val root = runCatching { Json.parseToJsonElement(body) }.getOrNull() as? JsonArray ?: return emptyList()
    return root.mapNotNull { (it as? JsonObject)?.let(::parseRelease) }
}

private fun parseRelease(release: JsonObject): LauncherRelease? {
    if (release.boolean("draft") != false) return null
    val tag = release.string("tag_name") ?: return null
    if (!tag.startsWith("v")) return null
    val version = tag.removePrefix("v")
    val channel = channelOf(version) ?: return null
    val apks =
        (release["assets"] as? JsonArray)
            .orEmpty()
            .mapNotNull { it as? JsonObject }
            .filter { it.string("name")?.endsWith(".apk") == true }
    val apk = apks.singleOrNull() ?: return null
    val url = apk.string("browser_download_url")?.takeIf { it.startsWith("https://") } ?: return null
    val size = apk.long("size")?.takeIf { it in 1..MAX_APK_BYTES } ?: return null
    val sha256 =
        apk
            .string("digest")
            ?.let { SHA256_DIGEST.matchEntire(it) }
            ?.groupValues
            ?.get(1) ?: return null
    return LauncherRelease(version, channel, url, size, sha256)
}

/** The highest release newer than [current] on [channel] or a more stable one, or null. */
fun pickUpdate(
    releases: List<LauncherRelease>,
    current: String,
    channel: ReleaseChannel,
): LauncherRelease? =
    releases
        .filter { it.channel >= channel && isNewerVersion(it.version, current) }
        .fold(null as LauncherRelease?) { best, release ->
            if (best == null || isNewerVersion(release.version, best.version)) release else best
        }

private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

private fun JsonObject.boolean(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull

private fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull
