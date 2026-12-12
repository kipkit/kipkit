package dev.kipkit.launcher.corepackage

import io.github.optimumcode.json.schema.JsonSchema
import io.github.optimumcode.json.schema.ValidationError
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement

private const val MANIFEST_SCHEMA_RESOURCE = "/schemas/manifest.schema.json"

// docs/specs/package-format.md#semantic-rules-beyond-the-schema
private const val MIN_TASK_MINUTES = 15
private const val BACKGROUND_PERMISSION = "background"
private val MINUTES_PER_UNIT = mapOf('m' to 1, 'h' to 60, 'd' to 1440)

private val manifestSchema: JsonSchema by lazy {
    val definition =
        requireNotNull(Manifest::class.java.getResourceAsStream(MANIFEST_SCHEMA_RESOURCE)) {
            "$MANIFEST_SCHEMA_RESOURCE is missing from the classpath"
        }.use { it.readBytes().toString(Charsets.UTF_8) }
    JsonSchema.fromDefinition(definition)
}

private val manifestJson = Json { ignoreUnknownKeys = true }

private fun taskMinutes(every: String): Int = every.dropLast(1).toInt() * MINUTES_PER_UNIT.getValue(every.last())

private fun checkTasks(manifest: Manifest): Checked<Manifest> {
    if (manifest.tasks.isNotEmpty() && BACKGROUND_PERMISSION !in manifest.permissions) {
        return fail(PackageErrorCode.E_MANIFEST_INVALID, "tasks require the \"background\" permission")
    }
    if (manifest.tasks
            .map { it.id }
            .toSet()
            .size != manifest.tasks.size
    ) {
        return fail(PackageErrorCode.E_MANIFEST_INVALID, "Task ids must be unique")
    }
    for (task in manifest.tasks) {
        if (taskMinutes(task.every) < MIN_TASK_MINUTES) {
            return fail(PackageErrorCode.E_MANIFEST_INVALID, "Task ${task.id} runs more often than every 15m")
        }
        if (task.at != null && !task.every.endsWith('d')) {
            return fail(PackageErrorCode.E_MANIFEST_INVALID, "Task ${task.id} sets \"at\" without \"every\" in days")
        }
    }
    return Checked.Pass(manifest)
}

private fun decodeManifest(value: JsonElement): Checked<Manifest> =
    try {
        Checked.Pass(manifestJson.decodeFromJsonElement<Manifest>(value))
    } catch (_: SerializationException) {
        fail(PackageErrorCode.E_MANIFEST_INVALID, "manifest.json has values out of range")
    }

private fun describe(error: ValidationError?): String = if (error == null) "is invalid" else "${error.objectPath} ${error.message}"

/** Validates a parsed manifest against the schema and the semantic rules that need no package files. */
internal fun validateManifest(value: JsonElement): Checked<Manifest> {
    val errors = mutableListOf<ValidationError>()
    if (!manifestSchema.validate(value, errors::add)) {
        return fail(PackageErrorCode.E_MANIFEST_INVALID, "manifest.json ${describe(errors.firstOrNull())}")
    }
    return decodeManifest(value).andThen(::checkTasks)
}

/** Paths the manifest references, which must exist in the package. */
internal fun referencedPaths(manifest: Manifest): List<String> = listOf(manifest.entry, manifest.icon) + manifest.tasks.map { it.script }
