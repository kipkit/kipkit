package dev.kipkit.launcher.coreregistry

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.TestFactory
import java.io.File
import java.util.stream.Stream

private const val FIXTURES_PROPERTY = "kipkit.fixtures.registry"

class RegistryContractTest {
    private val fixtures =
        File(requireNotNull(System.getProperty(FIXTURES_PROPERTY)) { "$FIXTURES_PROPERTY is not set" })
            .also { require(it.isDirectory) { "Fixtures directory not found: $it" } }

    @TestFactory
    fun `shared registry fixtures`(): Stream<DynamicTest> =
        (listOf(File(fixtures, "valid")) + File(fixtures, "invalid").listFiles { file -> file.isDirectory }.orEmpty().sortedBy { it.name })
            .map(::fixtureTest)
            .stream()

    private fun fixtureTest(directory: File): DynamicTest {
        val expected = Json.parseToJsonElement(File(directory, "expected.json").readText()).jsonObject
        val spec = expected["spec"]?.jsonPrimitive?.content
        return dynamicTest(if (spec == null) directory.name else "$spec: ${directory.name}") {
            val outcome =
                startLoopbackServer(DirectoryDispatcher(directory)).use { server ->
                    install(RegistryClient(developerMode = true), server.base(), expected.getValue("appCode").jsonPrimitive.content)
                }
            assertEquals(expectedOutcome(expected), outcome)
        }
    }

    private fun expectedOutcome(expected: JsonObject): String =
        if (expected.getValue("ok").jsonPrimitive.content == "true") {
            "${expected.getValue("id").jsonPrimitive.content}@${expected.getValue("version").jsonPrimitive.content}"
        } else {
            expected.getValue("error").jsonPrimitive.content
        }

    private fun install(
        client: RegistryClient,
        base: String,
        code: String,
    ): String {
        val registry = client.fetchRegistry(base)
        if (registry is RegistryResult.Failure) return registry.code.name
        val app =
            when (val fetched = client.fetchApp(base, code)) {
                is RegistryResult.Success -> fetched.value
                is RegistryResult.Failure -> return fetched.code.name
            }
        return when (val download = client.downloadPackage(base, app)) {
            is PackageDownload.Verified -> "${download.validated.manifest.id}@${download.validated.manifest.version}"
            is PackageDownload.Failed -> download.code.name
            is PackageDownload.InvalidPackage -> download.code.name
        }
    }
}
