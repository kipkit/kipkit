package dev.kipkit.launcher.install

import com.google.crypto.tink.subtle.Ed25519Sign
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private val base64Url = Base64.getUrlEncoder().withoutPadding()

private fun sha256Hex(content: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(content).joinToString("") {
        "%02x".format(it)
    }

fun encode(bytes: ByteArray): String = base64Url.encodeToString(bytes)

/** An Ed25519 author key pair for tests. */
class AuthorKey {
    private val pair = Ed25519Sign.KeyPair.newKeyPair()
    val publicKey: String = encode(pair.publicKey)

    fun sign(message: String): String = encode(Ed25519Sign(pair.privateKey).sign(message.toByteArray(Charsets.UTF_8)))
}

/** A signed `.kip` built in memory, with the registry metadata that announces it. */
class TestApp(
    val id: String,
    val version: String,
    val key: AuthorKey,
    private val icon: ByteArray,
    private val rotationFrom: AuthorKey? = null,
    private val extraFiles: Map<String, ByteArray> = emptyMap(),
    private val replacedAfterSigning: Map<String, ByteArray> = emptyMap(),
    permissions: List<String> = listOf("notifications"),
) {
    val manifestJson =
        """{"manifestVersion":1,"id":"$id","name":"Test app","version":"$version","author":{"name":"Test Author"},""" +
            """"icon":"icon.png","minHostApi":1,"permissions":[${permissions.joinToString(",") { "\"$it\"" }}],""" +
            """"network":{"connect":["api.example.com"]}}"""

    private val contentFiles: Map<String, ByteArray> =
        mapOf("manifest.json" to manifestJson.toByteArray(), "icon.png" to icon, "index.html" to "<html></html>".toByteArray()) + extraFiles

    private val digest: String =
        contentFiles.keys
            .sorted()
            .joinToString("") { "$it\t${sha256Hex(contentFiles.getValue(it))}\n" }
            .let { sha256Hex(it.toByteArray()) }

    val signature: String = key.sign("kipkit-signature-v1\n$id\n$version\n$digest")

    val signatureJson = """{"v":1,"alg":"ed25519","publicKey":"${key.publicKey}","digest":"$digest","sig":"$signature"}"""

    val packageBytes: ByteArray = zip(contentFiles + replacedAfterSigning + signatureFiles())

    val packagePath = "packages/$id/$version.kip"

    fun metadataJson(
        code: String,
        announcedKey: String = key.publicKey,
    ): String =
        """{"protocol":1,"code":"$code","manifest":$manifestJson,"size":${packageBytes.size},"sha256":"${sha256Hex(packageBytes)}",""" +
            """"packageUrl":"$packagePath","iconUrl":"apps/$code/icon.png",""" +
            """"signature":{"v":1,"alg":"ed25519","publicKey":"$announcedKey","digest":"$digest","sig":"$signature"},""" +
            """"publishedAt":"2026-01-01T00:00:00.000Z"}"""

    private fun signatureFiles(): Map<String, ByteArray> {
        val files = mutableMapOf("_kipkit/signature.json" to signatureJson.toByteArray())
        if (rotationFrom != null) {
            val rotationSignature = rotationFrom.sign("kipkit-rotation-v1\n$id\n${key.publicKey}")
            files["_kipkit/rotation.json"] =
                """{"v":1,"from":"${rotationFrom.publicKey}","to":"${key.publicKey}","sig":"$rotationSignature"}""".toByteArray()
        }
        return files
    }
}

private fun zip(files: Map<String, ByteArray>): ByteArray {
    val output = ByteArrayOutputStream()
    ZipOutputStream(output).use { zip ->
        for ((path, content) in files) {
            zip.putNextEntry(ZipEntry(path))
            zip.write(content)
            zip.closeEntry()
        }
    }
    return output.toByteArray()
}

fun fixtureIcon(): ByteArray {
    val root = File(requireNotNull(System.getProperty("kipkit.fixtures.registry")))
    return File(root, "valid/apps/K7Q2XM/icon.png").readBytes()
}
