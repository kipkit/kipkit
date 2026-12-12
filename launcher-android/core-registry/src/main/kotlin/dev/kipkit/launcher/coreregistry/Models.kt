package dev.kipkit.launcher.coreregistry

import dev.kipkit.launcher.corepackage.Manifest
import dev.kipkit.launcher.corepackage.PackageSignature
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
public enum class RegistryMode {
    @SerialName("static")
    STATIC,

    @SerialName("hosted")
    HOSTED,
}

/** Content of `{base}/kipkit-registry.json`. */
@Serializable
public data class RegistryDescription(
    val name: String,
    val mode: RegistryMode,
    val contact: String? = null,
)

/** Content of `{base}/apps/{code}.json`, validated against docs/schemas/registry-app.schema.json. */
public data class RegistryApp(
    val code: String,
    val manifest: Manifest,
    val size: Long,
    val sha256: String,
    val packageUrl: String,
    val iconUrl: String?,
    val signature: PackageSignature,
    val publishedAt: String,
    internal val manifestCopy: JsonElement,
)
