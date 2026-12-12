package dev.kipkit.launcher.runtime

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Files

class ResourceResolverTest {
    @TempDir
    lateinit var workspace: File

    private lateinit var appDirectory: File
    private lateinit var resolver: ResourceResolver

    @BeforeEach
    fun createApp() {
        appDirectory = File(workspace, "app").also { it.mkdirs() }
        write("index.html", "<html></html>")
        write("assets/app.js", "1")
        write("assets/data.json", "{}")
        write("_kipkit/signature.json", "{}")
        write("_kipkit/manifest.json", "{}")
        File(workspace, "secret.txt").writeText("secret")
        resolver = ResourceResolver(appDirectory, "index.html")
    }

    private fun write(
        relativePath: String,
        content: String,
    ) {
        File(appDirectory, relativePath).also { it.parentFile?.mkdirs() }.writeText(content)
    }

    private fun assertFound(
        expectedRelativePath: String,
        path: String,
    ) {
        val resolution = resolver.resolve(path)
        assertEquals(Resolution.Found(File(appDirectory, expectedRelativePath).canonicalFile), resolution, path)
    }

    private fun assertNotFound(path: String) = assertEquals(Resolution.NotFound, resolver.resolve(path), path)

    @Test
    fun `serves existing files`() {
        assertFound("assets/app.js", "assets/app.js")
        assertFound("assets/app.js", "/assets/app.js")
        assertFound("index.html", "index.html")
    }

    @Test
    fun `the root and extensionless unknown paths fall back to the entry`() {
        assertFound("index.html", "")
        assertFound("index.html", "/")
        assertFound("index.html", "settings/profile")
        assertFound("index.html", "assets/")
        assertFound("index.html", "assets")
    }

    @Test
    fun `unknown paths with an extension are 404`() {
        assertNotFound("assets/missing.js")
        assertNotFound("favicon.ico")
    }

    @Test
    fun `SEC-RT-11 reserved paths are 404`() {
        assertNotFound("_kipkit/signature.json")
        assertNotFound("/_kipkit/signature.json")
        assertNotFound("_KIPKIT/manifest.json")
        assertNotFound("_kipkit/files/token")
        assertNotFound("_kipkit")
        assertNotFound("_kipkit/")
    }

    @Test
    fun `SEC-RT-12 traversal and odd encodings are 404`() {
        val paths =
            listOf(
                "../secret.txt",
                "/../secret.txt",
                "assets/../../secret.txt",
                "assets/../index.html",
                "./index.html",
                "%2e%2e/secret.txt",
                "%2E%2E%2Fsecret.txt",
                "assets/%2e%2e/%2e%2e/secret.txt",
                "%252e%252e/secret.txt",
                "assets\\..\\..\\secret.txt",
                "assets/app.js%00.png",
                "assets//app.js",
                "assets/app.js\u0000",
                "%5c..%5csecret.txt",
            )

        paths.forEach(::assertNotFound)
    }

    @Test
    fun `SEC-RT-12 a symlink pointing outside the app directory is 404`() {
        val link = File(appDirectory, "escape.txt").toPath()
        val isSymlinkCreated = runCatching { Files.createSymbolicLink(link, File(workspace, "secret.txt").toPath()) }.isSuccess
        assumeTrue(isSymlinkCreated, "symbolic links are not available here")

        assertNotFound("escape.txt")
    }

    @Test
    fun `SEC-RT-11 a symlink into the reserved directory is 404`() {
        val link = File(appDirectory, "sig.json").toPath()
        val isSymlinkCreated =
            runCatching {
                Files.createSymbolicLink(
                    link,
                    File(appDirectory, "_kipkit/signature.json").toPath(),
                )
            }.isSuccess
        assumeTrue(isSymlinkCreated, "symbolic links are not available here")

        assertNotFound("sig.json")
    }

    @Test
    fun `a directory is not a file`() {
        assertNotFound("assets.d/x.js")
        assertFound("index.html", "assets")
    }

    @Test
    fun `a missing entry is 404 instead of an error`() {
        val noEntry = ResourceResolver(appDirectory, "missing.html")

        assertEquals(Resolution.NotFound, noEntry.resolve("anything"))
    }
}
