package dev.kipkit.launcher.corepackage

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.TestFactory
import java.io.File
import java.util.stream.Stream

private const val FIXTURES_PROPERTY = "kipkit.fixtures.packages"

class PackageContractTest {
    private val fixtures =
        File(requireNotNull(System.getProperty(FIXTURES_PROPERTY)) { "$FIXTURES_PROPERTY is not set" })
            .also { require(it.isDirectory) { "Fixtures directory not found: $it" } }

    @TestFactory
    fun `shared package fixtures`(): Stream<DynamicTest> =
        listOf("valid", "invalid")
            .flatMap { group ->
                File(fixtures, group).listFiles { file -> file.isDirectory }.orEmpty().sortedBy { it.name }
            }.filterNot(::isPublishOnly)
            .map(::fixtureTest)
            .stream()

    /** Fixtures with `"scope": "publish"` test rules only publishing tools apply (docs/specs/package-format.md#publish-time-host-check). */
    private fun isPublishOnly(directory: File): Boolean =
        Json
            .parseToJsonElement(File(directory, "expected.json").readText())
            .jsonObject["scope"]
            ?.jsonPrimitive
            ?.content == "publish"

    private fun fixtureTest(directory: File): DynamicTest {
        val expected = Json.parseToJsonElement(File(directory, "expected.json").readText()).jsonObject
        val spec = expected["spec"]?.jsonPrimitive?.content
        val name = "${directory.parentFile.name}/${directory.name}"
        return dynamicTest(if (spec == null) name else "$spec: ${directory.name}") {
            assertMatches(expected, validatePackage(File(directory, "package.kip").readBytes()))
        }
    }

    private fun assertMatches(
        expected: JsonObject,
        actual: PackageResult,
    ) {
        if (expected.getValue("ok").jsonPrimitive.content == "true") {
            val valid = assertInstanceOf(PackageResult.Valid::class.java, actual)
            assertEquals(expected.getValue("id").jsonPrimitive.content, valid.manifest.id)
            assertEquals(expected.getValue("version").jsonPrimitive.content, valid.manifest.version)
        } else {
            val invalid = assertInstanceOf(PackageResult.Invalid::class.java, actual)
            assertEquals(expected.getValue("error").jsonPrimitive.content, invalid.code.name)
        }
    }
}
