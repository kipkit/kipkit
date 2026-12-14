package dev.kipkit.launcher.coreregistry

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.File

private const val FIXTURES_PROPERTY = "kipkit.fixtures.registry"
private const val KIBIBYTE = 1024

class CatalogTest {
    private val client = RegistryClient(developerMode = true)
    private val validRegistry =
        File(File(requireNotNull(System.getProperty(FIXTURES_PROPERTY)) { "$FIXTURES_PROPERTY is not set" }), "valid")

    private fun failureOf(result: RegistryResult<*>): RegistryErrorCode = (result as RegistryResult.Failure).code

    private fun serving(body: String) = FunctionDispatcher { respond(body = body.toByteArray()) }

    @Test
    fun `reads the catalog of the shared fixture registry and its icons`() {
        startLoopbackServer(DirectoryDispatcher(validRegistry)).use { server ->
            val entries = (client.fetchCatalog(server.base()) as RegistryResult.Success).value

            assertEquals(listOf("K7Q2XM"), entries.map { it.code })
            val entry = entries.single()
            assertEquals(RegistryResult.Success::class, client.fetchIcon(server.base(), entry.code, entry.iconUrl)::class)
        }
    }

    @Test
    fun `a registry without a catalog answers not found`() {
        startLoopbackServer(FunctionDispatcher { respond(404) }).use { server ->
            assertEquals(RegistryErrorCode.E_REGISTRY_NOT_FOUND, failureOf(client.fetchCatalog(server.base())))
        }
    }

    @Test
    fun `SEC-REG-09 refuses a catalog that fails its schema`() {
        val badCode = """{"protocol":1,"apps":[{"code":"ILOU00","id":"a.b","name":"X","version":"1.0.0"}]}"""
        val controlCharacter = """{"protocol":1,"apps":[{"code":"K7Q2XM","id":"a.b","name":"X\u0007","version":"1.0.0"}]}"""
        for (body in listOf(badCode, controlCharacter, """{"protocol":2,"apps":[]}""", "[]")) {
            startLoopbackServer(serving(body)).use { server ->
                assertEquals(RegistryErrorCode.E_REGISTRY_INVALID, failureOf(client.fetchCatalog(server.base())), body)
            }
        }
    }

    @Test
    fun `SEC-REG-09 cuts a catalog larger than 256 KiB`() {
        val padding = "x".repeat(256 * KIBIBYTE)
        startLoopbackServer(serving("""{"protocol":1,"apps":[],"padding":"$padding"}""")).use { server ->
            assertEquals(RegistryErrorCode.E_REGISTRY_TOO_LARGE, failureOf(client.fetchCatalog(server.base())))
        }
    }
}
