package dev.kipkit.launcher.corepackage

import kotlinx.serialization.Serializable

private const val DEFAULT_ENTRY = "index.html"

/** Mirrors docs/schemas/manifest.schema.json. Only built from JSON that already passed the schema. */
@Serializable
public data class Manifest(
    val manifestVersion: Int,
    val id: String,
    val name: String,
    val description: String? = null,
    val version: String,
    val author: Author,
    val icon: String,
    val entry: String = DEFAULT_ENTRY,
    val minHostApi: Int,
    val permissions: List<String> = emptyList(),
    val network: Network = Network(),
    val tasks: List<Task> = emptyList(),
) {
    @Serializable
    public data class Author(
        val name: String,
        val url: String? = null,
    )

    @Serializable
    public data class Network(
        val connect: List<String> = emptyList(),
        val lan: Boolean = false,
    )

    @Serializable
    public data class Task(
        val id: String,
        val script: String,
        val every: String,
        val at: String? = null,
        val requiresNetwork: Boolean = false,
    )
}
