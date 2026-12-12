package dev.kipkit.launcher.coreregistry

import mockwebserver3.MockResponse
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

private const val KIBIBYTE = 1024
private const val APP_CODE = "K7Q2XM"
private const val REGISTRY_PREFIX = """{"protocol":1,"mode":"static","name":""""
private const val REGISTRY_SUFFIX = "\"}"
private const val SERVER_ERROR = 500

class RegistryClientTest {
    private val developerClient = RegistryClient(developerMode = true)

    private fun registryBody(totalBytes: Int): ByteArray =
        (REGISTRY_PREFIX + "a".repeat(totalBytes - REGISTRY_PREFIX.length - REGISTRY_SUFFIX.length) + REGISTRY_SUFFIX).toByteArray()

    private fun failureOf(result: RegistryResult<*>): RegistryErrorCode = (result as RegistryResult.Failure).code

    private fun redirectChain(redirects: Int) =
        FunctionDispatcher { request ->
            val step =
                request.url.encodedPath
                    .removePrefix("/r")
                    .toIntOrNull() ?: 0
            if (step < redirects) respond(302, headers = mapOf("Location" to "/r${step + 1}")) else respond(body = registryBody(KIBIBYTE))
        }

    @Test
    fun `SEC-REG-01 does not contact an http registry outside developer mode`() {
        startLoopbackServer(redirectChain(0)).use { server ->
            val result = RegistryClient(developerMode = false).fetchRegistry(server.base())

            assertEquals(RegistryErrorCode.E_REGISTRY_INSECURE, failureOf(result))
            assertEquals(0, server.requestCount)
        }
    }

    @Test
    fun `SEC-REG-02 rejects a redirect to another http origin`() {
        val dispatcher = FunctionDispatcher { respond(302, headers = mapOf("Location" to "http://localhost:1/kipkit-registry.json")) }
        startLoopbackServer(dispatcher).use { server ->
            val result = developerClient.fetchRegistry(server.base())

            assertEquals(RegistryErrorCode.E_REGISTRY_INSECURE, failureOf(result))
            assertEquals(1, server.requestCount)
        }
    }

    @Test
    fun `SEC-REG-02 allows https hops and refuses an https to http downgrade`() {
        val base = "https://apps.salex.dev/kipkit".toHttpUrl()

        assertTrue(isPermitted("https://cdn.example/packages/a.kip".toHttpUrl(), base))
        assertFalse(isPermitted("http://apps.salex.dev/kipkit/packages/a.kip".toHttpUrl(), base))
    }

    @Test
    fun `follows up to 3 redirects`() {
        startLoopbackServer(redirectChain(3)).use { server ->
            assertInstanceOf(RegistryResult.Success::class.java, developerClient.fetchRegistry(server.base()))
        }
    }

    @Test
    fun `gives up after more than 3 redirects`() {
        startLoopbackServer(redirectChain(4)).use { server ->
            assertEquals(RegistryErrorCode.E_REGISTRY_UNREACHABLE, failureOf(developerClient.fetchRegistry(server.base())))
        }
    }

    @Test
    fun `SEC-REG-03 cuts a metadata stream that has no Content-Length at 64 KiB`() {
        val dispatcher =
            FunctionDispatcher {
                mockwebserver3.MockResponse
                    .Builder()
                    .chunkedBody("x".repeat(64 * KIBIBYTE + 1), KIBIBYTE)
                    .build()
            }
        startLoopbackServer(dispatcher).use { server ->
            assertEquals(RegistryErrorCode.E_REGISTRY_TOO_LARGE, failureOf(developerClient.fetchApp(server.base(), APP_CODE)))
        }
    }

    @Test
    fun `SEC-REG-03 accepts a registry file of exactly 16 KiB and refuses one byte more`() {
        val sizes = mutableListOf(16 * KIBIBYTE, 16 * KIBIBYTE + 1)
        startLoopbackServer(FunctionDispatcher { respond(body = registryBody(sizes.removeFirst())) }).use { server ->
            assertInstanceOf(RegistryResult.Success::class.java, developerClient.fetchRegistry(server.base()))
            assertEquals(RegistryErrorCode.E_REGISTRY_TOO_LARGE, failureOf(developerClient.fetchRegistry(server.base())))
        }
    }

    @Test
    fun `reports a missing app as not found`() {
        startLoopbackServer(FunctionDispatcher { respond(404) }).use { server ->
            assertEquals(RegistryErrorCode.E_REGISTRY_NOT_FOUND, failureOf(developerClient.fetchApp(server.base(), APP_CODE)))
        }
    }

    @Test
    fun `reports a failing server as unreachable`() {
        startLoopbackServer(FunctionDispatcher { respond(SERVER_ERROR) }).use { server ->
            assertEquals(RegistryErrorCode.E_REGISTRY_UNREACHABLE, failureOf(developerClient.fetchRegistry(server.base())))
        }
    }

    @Test
    fun `rejects metadata that belongs to another code`() {
        val fixture = File(requireNotNull(System.getProperty("kipkit.fixtures.registry")), "valid/apps/$APP_CODE.json").readBytes()
        startLoopbackServer(FunctionDispatcher { respond(body = fixture) }).use { server ->
            assertEquals(RegistryErrorCode.E_REGISTRY_INVALID, failureOf(developerClient.fetchApp(server.base(), "ABCDEF")))
        }
    }
}
