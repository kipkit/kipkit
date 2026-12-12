package dev.kipkit.launcher.coreregistry

import dev.kipkit.launcher.corepackage.Manifest
import dev.kipkit.launcher.corepackage.PackageSignature
import io.github.optimumcode.json.schema.JsonSchema
import io.github.optimumcode.json.schema.JsonSchemaLoader
import io.github.optimumcode.json.schema.ValidationError
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

// docs/specs/registry-protocol.md#resources
internal const val MAX_REGISTRY_BYTES = 16L * 1024
internal const val MAX_APP_METADATA_BYTES = 64L * 1024
private const val SUPPORTED_PROTOCOL = 1
private const val MANIFEST_SCHEMA_RESOURCE = "/registry-schemas/manifest.schema.json"
private const val REGISTRY_APP_SCHEMA_RESOURCE = "/registry-schemas/registry-app.schema.json"

private val json = Json { ignoreUnknownKeys = true }

private fun readResource(path: String): String =
    requireNotNull(RegistryApp::class.java.getResourceAsStream(path)) { "$path is missing from the classpath" }
        .use { it.readBytes().toString(Charsets.UTF_8) }

private val registryAppSchema: JsonSchema by lazy {
    JsonSchemaLoader
        .create()
        .register(readResource(MANIFEST_SCHEMA_RESOURCE))
        .fromDefinition(readResource(REGISTRY_APP_SCHEMA_RESOURCE))
}

@Serializable
private class SignatureDocument(
    val publicKey: String,
    val digest: String,
    val sig: String,
)

@Serializable
private class AppDocument(
    val code: String,
    val manifest: JsonElement,
    val size: Long,
    val sha256: String,
    val packageUrl: String,
    val iconUrl: String? = null,
    val signature: SignatureDocument,
    val publishedAt: String,
)

private fun decodeUtf8(bytes: ByteArray): String? {
    val decoder =
        Charsets.UTF_8
            .newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
    return try {
        decoder.decode(ByteBuffer.wrap(bytes)).toString()
    } catch (_: CharacterCodingException) {
        null
    }
}

internal fun parseJsonElement(bytes: ByteArray): JsonElement? {
    val text = decodeUtf8(bytes) ?: return null
    return try {
        Json.parseToJsonElement(text)
    } catch (_: SerializationException) {
        null
    }
}

private fun parseRoot(
    bytes: ByteArray,
    name: String,
): RegistryResult<JsonObject> {
    val root = parseJsonElement(bytes) as? JsonObject ?: return failure(RegistryErrorCode.E_REGISTRY_INVALID, "$name is not a JSON object")
    val protocol =
        (root["protocol"] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
            ?: return failure(RegistryErrorCode.E_REGISTRY_INVALID, "$name has no numeric protocol")
    if (protocol != SUPPORTED_PROTOCOL) {
        return failure(RegistryErrorCode.E_REGISTRY_PROTOCOL, "Protocol $protocol is not supported")
    }
    return RegistryResult.Success(root)
}

private fun describe(error: ValidationError?): String = if (error == null) "is invalid" else "${error.objectPath} ${error.message}"

private fun checkSchema(root: JsonObject): RegistryResult<JsonObject> {
    val errors = mutableListOf<ValidationError>()
    if (!registryAppSchema.validate(root, errors::add)) {
        return failure(RegistryErrorCode.E_REGISTRY_INVALID, "Metadata ${describe(errors.firstOrNull())}")
    }
    return RegistryResult.Success(root)
}

private fun toApp(document: AppDocument): RegistryApp =
    RegistryApp(
        code = document.code,
        manifest = json.decodeFromJsonElement<Manifest>(document.manifest),
        size = document.size,
        sha256 = document.sha256,
        packageUrl = document.packageUrl,
        iconUrl = document.iconUrl,
        signature = PackageSignature(document.signature.publicKey, document.signature.digest, document.signature.sig),
        publishedAt = document.publishedAt,
        manifestCopy = document.manifest,
    )

private fun decodeApp(root: JsonObject): RegistryResult<RegistryApp> =
    try {
        RegistryResult.Success(toApp(json.decodeFromJsonElement<AppDocument>(root)))
    } catch (_: SerializationException) {
        failure(RegistryErrorCode.E_REGISTRY_INVALID, "Metadata has values out of range")
    }

internal fun parseRegistryDescription(bytes: ByteArray): RegistryResult<RegistryDescription> =
    parseRoot(bytes, "kipkit-registry.json").andThen { root ->
        try {
            RegistryResult.Success(json.decodeFromJsonElement<RegistryDescription>(root))
        } catch (_: SerializationException) {
            failure(RegistryErrorCode.E_REGISTRY_INVALID, "kipkit-registry.json has missing or invalid fields")
        }
    }

internal fun parseRegistryApp(
    bytes: ByteArray,
    requestedCode: String,
): RegistryResult<RegistryApp> {
    val root = parseRoot(bytes, "App metadata").andThen(::checkSchema).getOrReturn { return it }
    val app = decodeApp(root).getOrReturn { return it }
    if (app.code != requestedCode) return failure(RegistryErrorCode.E_REGISTRY_INVALID, "Metadata is for another code")
    return RegistryResult.Success(app)
}
