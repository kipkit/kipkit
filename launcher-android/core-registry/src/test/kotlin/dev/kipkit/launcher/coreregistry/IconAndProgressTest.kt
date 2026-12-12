package dev.kipkit.launcher.coreregistry

import mockwebserver3.MockResponse
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

private const val KIBIBYTE = 1024
private const val APP_CODE = "K7Q2XM"

class IconAndProgressTest {
    private val client = RegistryClient(developerMode = true)
    private val validFixture =
        File(requireNotNull(System.getProperty("kipkit.fixtures.registry")), "valid")

    private fun <T> withFixtureApp(block: (base: String, app: RegistryApp) -> T): T =
        startLoopbackServer(DirectoryDispatcher(validFixture)).use { server ->
            val app = (client.fetchApp(server.base(), APP_CODE) as RegistryResult.Success).value
            block(server.base(), app)
        }

    private fun iconServedAs(body: MockResponse): RegistryResult<ByteArray> {
        val dispatcher = FunctionDispatcher { request -> if (request.url.encodedPath.endsWith("icon.png")) body else respond(404) }
        return withFixtureApp { _, app ->
            startLoopbackServer(dispatcher).use { server -> client.fetchIcon(server.base(), app) }
        }
    }

    @Test
    fun `fetches the registry icon of a valid app`() {
        withFixtureApp { base, app ->
            val result = client.fetchIcon(base, app) as RegistryResult.Success

            assertArrayEquals(File(validFixture, "apps/$APP_CODE/icon.png").readBytes(), result.value)
        }
    }

    @Test
    fun `an icon over 512 KiB is refused`() {
        val oversized = MockResponse.Builder().chunkedBody("x".repeat(512 * KIBIBYTE + 1), KIBIBYTE).build()

        assertEquals(RegistryErrorCode.E_REGISTRY_TOO_LARGE, (iconServedAs(oversized) as RegistryResult.Failure).code)
    }

    @Test
    fun `an icon that is not a PNG is refused`() {
        val failure = iconServedAs(respond(body = "<html>not a png</html>".toByteArray())) as RegistryResult.Failure

        assertEquals(RegistryErrorCode.E_REGISTRY_INVALID, failure.code)
    }

    @Test
    fun `a missing icon is reported as not found`() {
        assertEquals(RegistryErrorCode.E_REGISTRY_NOT_FOUND, (iconServedAs(respond(404)) as RegistryResult.Failure).code)
    }

    @Test
    fun `reports download progress up to the package size`() {
        withFixtureApp { base, app ->
            val reported = mutableListOf<Long>()

            val download = client.downloadPackage(base, app) { reported += it }

            assertInstanceOf(PackageDownload.Verified::class.java, download)
            assertEquals(app.size, reported.last())
            assertEquals(reported.sorted(), reported)
        }
    }

    @Test
    fun `normalises a registry base for settings`() {
        assertEquals(
            "https://apps.salex.dev/kipkit",
            (parseRegistryBase(" https://apps.salex.dev/kipkit/ ", false) as RegistryResult.Success).value,
        )
        assertEquals("http://127.0.0.1:8787", (parseRegistryBase("http://127.0.0.1:8787", true) as RegistryResult.Success).value)
    }

    @Test
    fun `settings refuse an http registry outside developer mode`() {
        val result = parseRegistryBase("http://127.0.0.1:8787", false)

        assertTrue(result is RegistryResult.Failure && result.code == RegistryErrorCode.E_REGISTRY_INSECURE)
    }
}
