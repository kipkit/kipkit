package dev.kipkit.launcher.install

import dev.kipkit.launcher.corepackage.Manifest
import dev.kipkit.launcher.storage.AppInstall
import dev.kipkit.launcher.storage.AppSource
import dev.kipkit.launcher.storage.NetworkRule
import dev.kipkit.launcher.storage.StoredApp
import dev.kipkit.launcher.storage.TaskRule
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class SupportTest {
    @TempDir
    lateinit var temp: File

    private fun stored(
        id: String,
        version: String,
        registryBase: String? = null,
        code: String? = null,
    ) = StoredApp(id, appLabel(id), "App", version, registryBase, code, "key", "index.html", "icon.png", 1, 1, AppSource.REGISTRY, false)

    private val appsDirectory get() = File(temp, "files/apps")
    private val cacheDirectory get() = File(temp, "cache")

    @Test
    fun `the label is a plus the first 25 lowercase base32 characters of the SHA-256 of the id`() {
        assertEquals("am4fa5sxu3mfprigs4asepyjhc", appLabel("dev.kipkit.fixtures.minimal"))
        assertEquals(26, appLabel("a").length)
        assertTrue(appLabel("com.example.Some-App_1").all { it in 'a'..'z' || it in '2'..'7' })
    }

    @Test
    fun `network_rules hold the declared hosts and, with lan, the local network suffixes`() {
        fun manifest(network: Manifest.Network) =
            Manifest(1, "a.b", "App", null, "1.0.0", Manifest.Author("x"), "icon.png", "index.html", 1, network = network)

        assertEquals(listOf(NetworkRule("api.example.com", false)), networkRulesOf(manifest(Manifest.Network(listOf("api.example.com")))))
        assertEquals(LOCAL_NETWORK_PATTERNS, networkRulesOf(manifest(Manifest.Network(lan = true))).map { it.pattern })
        assertEquals(emptyList<NetworkRule>(), networkRulesOf(manifest(Manifest.Network())))
    }

    @Test
    fun `SEC-STO-03 clearing data wipes web storage, key-value, schedules and notifications but keeps the app`() {
        val store = FakeAppStore().apply { rows["a.b"] = AppInstall(stored("a.b", "1.0.0"), emptyList(), emptyList(), null) }
        val keyValue = FakeKeyValueStore()
        val wiped = mutableListOf<String>()
        val notificationsCleared = mutableListOf<Pair<String, Boolean>>()
        val cleaner = AppCleaner(store, keyValue, { wiped += it }, { id, channel -> notificationsCleared += id to channel }, appsDirectory)
        File(appsDirectory, "${appLabel("a.b")}/1.0.0").mkdirs()

        runBlocking { cleaner.clearData("a.b") }

        assertEquals(listOf("a.b"), wiped)
        assertEquals(listOf("a.b"), keyValue.cleared)
        assertEquals(listOf("a.b"), store.schedulesCleared)
        assertEquals(listOf("a.b" to false), notificationsCleared)
        assertTrue(store.rows.containsKey("a.b"))
        assertTrue(File(appsDirectory, "${appLabel("a.b")}/1.0.0").isDirectory)
    }

    @Test
    fun `SEC-STO-03 uninstalling removes data, notifications and channel, rows and the app directory`() {
        val store = FakeAppStore().apply { rows["a.b"] = AppInstall(stored("a.b", "1.0.0"), emptyList(), emptyList(), null) }
        val keyValue = FakeKeyValueStore()
        val wiped = mutableListOf<String>()
        File(appsDirectory, "${appLabel("a.b")}/1.0.0").mkdirs()

        val notificationsCleared = mutableListOf<Pair<String, Boolean>>()
        val cleaner = AppCleaner(store, keyValue, { wiped += it }, { id, channel -> notificationsCleared += id to channel }, appsDirectory)

        runBlocking { cleaner.uninstall("a.b") }

        assertEquals(listOf("a.b"), wiped)
        assertEquals(listOf("a.b"), keyValue.cleared)
        assertEquals(listOf("a.b" to true), notificationsCleared)
        assertTrue(store.rows.isEmpty())
        assertEquals(emptyList<File>(), appsDirectory.listFiles().orEmpty().toList())
    }

    @Test
    fun `SEC-BG-06 uninstalling cancels the background tasks, clearing data keeps them`() {
        val store = FakeAppStore().apply { rows["a.b"] = AppInstall(stored("a.b", "1.0.0"), emptyList(), emptyList(), null) }
        val cancelled = mutableListOf<String>()
        val cleaner = AppCleaner(store, FakeKeyValueStore(), {}, { _, _ -> }, appsDirectory, { cancelled += it })

        runBlocking { cleaner.clearData("a.b") }
        assertEquals(emptyList<String>(), cancelled)

        runBlocking { cleaner.uninstall("a.b") }
        assertEquals(listOf("a.b"), cancelled)
    }

    @Test
    fun `tasks of a manifest become task rules`() {
        val manifest =
            Manifest(
                1,
                "a.b",
                "App",
                null,
                "1.0.0",
                Manifest.Author("x"),
                "icon.png",
                "index.html",
                1,
                permissions = listOf("background"),
                tasks = listOf(Manifest.Task("check", "tasks/check.js", "30m", null, true)),
            )

        assertEquals(listOf(TaskRule("check", "tasks/check.js", "30m", null, true)), tasksOf(manifest))
    }

    @Test
    fun `uninstalling keeps a registry app in the library with its icon, and not an app from a file`() {
        val fromRegistry = stored("a.b", "1.0.0", "https://apps.test", "K7Q2XM")
        val fromFile = stored("c.d", "1.0.0")
        val store =
            FakeAppStore().apply {
                rows["a.b"] = AppInstall(fromRegistry, emptyList(), emptyList(), null)
                rows["c.d"] = AppInstall(fromFile, emptyList(), emptyList(), null)
            }
        File(appsDirectory, "${appLabel("a.b")}/1.0.0/icon.png").apply { parentFile.mkdirs() }.writeText("png")
        val cleaner = AppCleaner(store, FakeKeyValueStore(), {}, { _, _ -> }, appsDirectory)

        runBlocking {
            cleaner.uninstall("a.b")
            cleaner.uninstall("c.d")
        }

        assertEquals(mapOf("a.b" to "png"), store.library)
    }

    @Test
    fun `SEC-PKG-13 startup removes staging directories and app directories without a database row`() {
        val installed = listOf(stored("a.b", "2.0.0"))
        File(cacheDirectory, "${STAGING_PREFIX}1/x").apply { parentFile.mkdirs() }.writeText("x")
        File(cacheDirectory, "image_cache").mkdirs()
        File(appsDirectory, "${appLabel("a.b")}/2.0.0").mkdirs()
        File(appsDirectory, "${appLabel("a.b")}/1.0.0").mkdirs()
        File(appsDirectory, "aorphan/1.0.0").mkdirs()

        sweepOrphans(InstallDirectories(appsDirectory, cacheDirectory), installed)

        assertEquals(listOf("image_cache"), cacheDirectory.list().orEmpty().toList())
        assertEquals(listOf(appLabel("a.b")), appsDirectory.list().orEmpty().toList())
        assertEquals(listOf("2.0.0"), File(appsDirectory, appLabel("a.b")).list().orEmpty().toList())
    }

    @Test
    fun `network text puts wildcard patterns in plain words and warns about the local network`() {
        assertEquals(
            listOf(
                "Connect to: api.example.com",
                "Connect to: atlassian.net and its subdomains",
                "Connect to devices on your local network",
            ),
            describeNetwork(listOf("api.example.com", "*.atlassian.net"), allowsLocalNetwork = true),
        )
        assertFalse(describeNetwork(emptyList(), allowsLocalNetwork = false).isNotEmpty())
    }
}
