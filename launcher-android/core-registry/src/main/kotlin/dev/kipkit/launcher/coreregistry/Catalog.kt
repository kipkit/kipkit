package dev.kipkit.launcher.coreregistry

import io.github.optimumcode.json.schema.JsonSchema
import io.github.optimumcode.json.schema.JsonSchemaLoader
import io.github.optimumcode.json.schema.ValidationError
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement

// docs/specs/registry-protocol.md#appsjson-catalog
internal const val CATALOG_FILE = "apps.json"
internal const val MAX_CATALOG_BYTES = 256L * 1024
private const val CATALOG_SCHEMA_RESOURCE = "/registry-schemas/registry-catalog.schema.json"

private val json = Json { ignoreUnknownKeys = true }

private val catalogSchema: JsonSchema by lazy {
    val text =
        requireNotNull(CatalogEntry::class.java.getResourceAsStream(CATALOG_SCHEMA_RESOURCE)) { "$CATALOG_SCHEMA_RESOURCE is missing" }
            .use { it.readBytes().toString(Charsets.UTF_8) }
    JsonSchemaLoader.create().fromDefinition(text)
}

/** One app of `{base}/apps.json`. Only for browsing: installing still reads `apps/{code}.json`. */
@Serializable
public data class CatalogEntry(
    val code: String,
    val id: String,
    val name: String,
    val version: String,
    val description: String? = null,
    val iconUrl: String? = null,
)

@Serializable
private class CatalogDocument(
    val apps: List<CatalogEntry>,
)

internal fun parseCatalog(bytes: ByteArray): RegistryResult<List<CatalogEntry>> {
    val root =
        parseJsonElement(bytes) as? JsonObject ?: return failure(RegistryErrorCode.E_REGISTRY_INVALID, "apps.json is not a JSON object")
    val errors = mutableListOf<ValidationError>()
    if (!catalogSchema.validate(root, errors::add)) {
        val first = errors.firstOrNull()
        return failure(RegistryErrorCode.E_REGISTRY_INVALID, "apps.json ${first?.let { "${it.objectPath} ${it.message}" } ?: "is invalid"}")
    }
    return try {
        RegistryResult.Success(json.decodeFromJsonElement<CatalogDocument>(root).apps)
    } catch (_: SerializationException) {
        failure(RegistryErrorCode.E_REGISTRY_INVALID, "apps.json has values out of range")
    }
}
