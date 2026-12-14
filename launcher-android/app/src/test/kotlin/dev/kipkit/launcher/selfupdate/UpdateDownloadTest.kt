package dev.kipkit.launcher.selfupdate

import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import okio.Buffer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.net.InetAddress
import java.security.MessageDigest

class UpdateDownloadTest {
    private val certificate = HeldCertificate.Builder().addSubjectAlternativeName("127.0.0.1").build()
    private val routes = mutableMapOf<String, MockResponse>()
    private val server =
        MockWebServer().apply {
            useHttps(
                HandshakeCertificates
                    .Builder()
                    .heldCertificate(certificate)
                    .build()
                    .sslSocketFactory(),
            )
            dispatcher =
                object : Dispatcher() {
                    override fun dispatch(request: RecordedRequest): MockResponse =
                        routes[request.url.encodedPath] ?: MockResponse.Builder().code(404).build()
                }
            start(InetAddress.getByName("127.0.0.1"), 0)
        }
    private val trust = HandshakeCertificates.Builder().addTrustedCertificate(certificate.certificate).build()
    private val download =
        UpdateDownload(OkHttpClient.Builder().sslSocketFactory(trust.sslSocketFactory(), trust.trustManager).build())

    @TempDir
    lateinit var directory: File

    @AfterEach
    fun stop() = server.close()

    private fun body(bytes: ByteArray) = MockResponse.Builder().body(Buffer().write(bytes)).build()

    // Built from the port, not server.url(): on Linux MockWebServer names 127.0.0.1 "localhost", which the certificate does not cover.
    private fun url(path: String) = "https://127.0.0.1:${server.port}$path"

    private fun release(
        bytes: ByteArray,
        size: Long = bytes.size.toLong(),
        sha256: String = sha256(bytes),
    ) = LauncherRelease("0.1.0-alpha.2", ReleaseChannel.ALPHA, url("/k.apk"), size, sha256)

    private fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun code(block: () -> Unit): String = assertThrows<UpdateException> { block() }.code

    @Test
    fun `the feed and a matching APK are fetched over https`() {
        routes["/feed"] = body("[]".toByteArray())
        val apk = ByteArray(200_000) { it.toByte() }
        routes["/k.apk"] = body(apk)
        val target = File(directory, "kipkit.apk")

        assertEquals("[]", download.fetchFeed(url("/feed")))
        download.downloadApk(release(apk), target)

        assertTrue(target.readBytes().contentEquals(apk))
    }

    @Test
    fun `SEC-UPD-01 http addresses and redirects to http are refused`() {
        routes["/feed"] =
            MockResponse
                .Builder()
                .code(302)
                .addHeader("Location", "http://127.0.0.1:1/feed")
                .build()

        assertEquals("E_UPDATE_INSECURE", code { download.fetchFeed("http://127.0.0.1:1/feed") })
        assertEquals("E_UPDATE_INSECURE", code { download.fetchFeed(url("/feed")) })
    }

    @Test
    fun `SEC-UPD-02 a feed over 1 MiB is cut`() {
        routes["/feed"] = body(ByteArray(MAX_FEED_BYTES.toInt() + 1))

        assertEquals("E_UPDATE_TOO_LARGE", code { download.fetchFeed(url("/feed")) })
    }

    @Test
    fun `SEC-UPD-03 an APK larger than declared or with another digest leaves no file`() {
        val apk = ByteArray(5000) { 7 }
        routes["/k.apk"] = body(apk)
        val target = File(directory, "kipkit.apk")

        assertEquals("E_UPDATE_TOO_LARGE", code { download.downloadApk(release(apk, size = 4000), target) })
        assertEquals("E_UPDATE_INTEGRITY", code { download.downloadApk(release(apk, sha256 = "0".repeat(64)), target) })
        assertEquals("E_UPDATE_INTEGRITY", code { download.downloadApk(release(apk, size = 6000), target) })

        assertFalse(target.exists())
        assertEquals(emptyList<String>(), directory.list()!!.toList())
    }
}
