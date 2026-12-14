package dev.kipkit.launcher.install

import dev.kipkit.launcher.corepackage.PackageResult
import dev.kipkit.launcher.corepackage.validatePackage
import dev.kipkit.launcher.storage.AppSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

private const val MINIMAL_ID = "dev.kipkit.fixtures.minimal"
private const val APP_ID = "dev.kipkit.tests.sample"
private const val DOWNLOAD_TIMEOUT_MILLIS = 10_000L

class InstallerTest {
    @TempDir
    lateinit var temp: File

    private val registry = TestRegistry()
    private val store = FakeAppStore()
    private val settings = FakeSettings()
    private val icon = fixtureIcon()
    private val authorKey = AuthorKey()

    private val appsDirectory get() = File(temp, "files/apps")
    private val cacheDirectory get() = File(temp, "cache")

    @AfterEach
    fun stopRegistry() = registry.close()

    private val openApps = mutableSetOf<String>()

    private fun newInstaller(): Installer {
        cacheDirectory.mkdirs()
        return Installer(
            store,
            settings,
            InstallDirectories(appsDirectory, cacheDirectory),
            io = Dispatchers.Unconfined,
            isOpen = { it in openApps },
        )
    }

    private fun install(
        installer: Installer = newInstaller(),
        input: String = "${registry.base}/i/$APP_CODE",
    ): InstallState =
        runBlocking {
            installer.resolve(input)
            installer.confirm()
            installer.state.value
        }

    private fun app(
        version: String,
        key: AuthorKey = authorKey,
        rotationFrom: AuthorKey? = null,
        replacedAfterSigning: Map<String, ByteArray> = emptyMap(),
        permissions: List<String> = listOf("notifications"),
    ) = TestApp(APP_ID, version, key, icon, rotationFrom, replacedAfterSigning = replacedAfterSigning, permissions = permissions)

    private fun failureCode(state: InstallState): String = (state as InstallState.Failed).failure.code

    private fun assertNothingInstalled() {
        assertTrue(store.rows.isEmpty(), "database rows")
        assertEquals(emptyList<File>(), appsDirectory.listFiles().orEmpty().toList(), "app files")
        assertEquals(emptyList<File>(), cacheDirectory.listFiles().orEmpty().toList(), "staging files")
    }

    @Test
    fun `E2E-01 installs from a bare code against the default registry`() {
        settings.defaultRegistry = registry.base
        registry.publish(app("1.0.0"))

        val state = install(input = "K7Q-2XM")

        assertEquals(InstallState.Installed(APP_ID), state)
        val row = store.rows.getValue(APP_ID)
        assertEquals(authorKey.publicKey, row.app.pinnedKey)
        assertEquals(AppSource.REGISTRY, row.app.source)
        assertEquals(listOf("notifications"), row.permissions)
        assertEquals(listOf("api.example.com"), row.networkRules.map { it.pattern })
        assertTrue(File(appsDirectory, "${appLabel(APP_ID)}/1.0.0/index.html").isFile)
        assertEquals(emptyList<File>(), cacheDirectory.listFiles().orEmpty().toList())
    }

    @Test
    fun `the review carries what the sheet needs`() {
        registry.publish(app("1.0.0"))
        val installer = newInstaller()

        runBlocking { installer.resolve("${registry.base}/i/$APP_CODE") }

        val review = (installer.state.value as InstallState.Reviewing).review
        assertEquals("Test app", review.name)
        assertEquals("Test Author", review.authorName)
        assertEquals(authorFingerprint(authorKey.publicKey), review.authorFingerprint)
        assertEquals(registry.base, review.registryBase)
        assertEquals("Test registry", review.registryName)
        assertEquals(listOf("notifications"), review.permissions)
        assertEquals(listOf("api.example.com"), review.networkHosts)
        assertTrue(review.icon != null)
        assertEquals(null, review.installedVersion)
    }

    @Test
    fun `installs the shared registry fixture`() {
        registry.publishDirectory(File(requireNotNull(System.getProperty("kipkit.fixtures.registry")), "valid"))

        assertEquals(InstallState.Installed(MINIMAL_ID), install())
        assertTrue(File(appsDirectory, "${appLabel(MINIMAL_ID)}/1.0.0/index.html").isFile)
    }

    @Test
    fun `E2E-03 a package changed in transit is refused and nothing is installed`() {
        val signed = app("1.0.0")
        registry.publish(signed, packageBytes = signed.packageBytes.copyOf().also { it[it.size / 2] = (it[it.size / 2] + 1).toByte() })

        assertEquals("E_INTEGRITY", failureCode(install()))
        assertNothingInstalled()
    }

    @Test
    fun `E2E-03 a package whose files changed after signing is refused and nothing is installed`() {
        registry.publish(app("1.0.0", replacedAfterSigning = mapOf("index.html" to "<script>evil()</script>".toByteArray())))

        assertEquals("E_SIG_DIGEST", failureCode(install()))
        assertNothingInstalled()
    }

    @Test
    fun `a package signed by another key than the sheet showed is refused`() {
        registry.publish(app("1.0.0"), announcedKey = AuthorKey().publicKey)

        assertEquals("E_METADATA_MISMATCH", failureCode(install()))
        assertNothingInstalled()
    }

    @Test
    fun `SEC-PKG-13 a database failure leaves no files and no rows`() {
        registry.publish(app("1.0.0"))
        store.failOnSave = true

        assertEquals("E_INSTALL_FAILED", failureCode(install()))
        assertNothingInstalled()
    }

    @Test
    fun `SEC-PKG-13 an app directory that cannot be created leaves no staging files`() {
        registry.publish(app("1.0.0"))
        appsDirectory.mkdirs()
        File(appsDirectory, appLabel(APP_ID)).writeText("in the way")

        assertEquals("E_INSTALL_FAILED", failureCode(install()))
        assertTrue(store.rows.isEmpty())
        assertEquals(emptyList<File>(), cacheDirectory.listFiles().orEmpty().toList())
    }

    @Test
    fun `cancelling a download in progress leaves nothing behind and returns to idle`() {
        registry.publish(app("1.0.0"), isPackageSlow = true)
        cacheDirectory.mkdirs()
        val installer = Installer(store, settings, InstallDirectories(appsDirectory, cacheDirectory))

        runBlocking {
            installer.resolve("${registry.base}/i/$APP_CODE")
            val install = launch(Dispatchers.Default) { installer.confirm() }
            withTimeout(DOWNLOAD_TIMEOUT_MILLIS) { installer.state.first { it is InstallState.Downloading && it.progress > 0f } }
            install.cancelAndJoin()
        }

        assertEquals(InstallState.Idle, installer.state.value)
        assertNothingInstalled()
    }

    @Test
    fun `a failed install can be dismissed and another started`() {
        registry.publish(app("1.0.0"), packageBytes = ByteArray(8))
        val installer = newInstaller()
        install(installer)

        installer.dismiss()

        assertEquals(InstallState.Idle, installer.state.value)
    }

    @Test
    fun `an http registry is refused outside developer mode`() {
        registry.publish(app("1.0.0"))
        settings.developerMode = false

        assertEquals("E_REGISTRY_INSECURE", failureCode(install()))
    }

    @Test
    fun `an update with the same key installs, keeps the pin and removes the old version`() {
        registry.publish(app("1.0.0"))
        install()
        val installedAt =
            store.rows
                .getValue(APP_ID)
                .app.installedAt
        registry.publish(app("1.1.0"))

        val installer = newInstaller()
        runBlocking { installer.resolve("${registry.base}/i/$APP_CODE") }
        assertEquals("1.0.0", (installer.state.value as InstallState.Reviewing).review.installedVersion)
        runBlocking { installer.confirm() }

        assertEquals(InstallState.Installed(APP_ID), installer.state.value)
        val row = store.rows.getValue(APP_ID).app
        assertEquals("1.1.0", row.version)
        assertEquals(authorKey.publicKey, row.pinnedKey)
        assertEquals(installedAt, row.installedAt)
        assertEquals(listOf("1.1.0"), File(appsDirectory, appLabel(APP_ID)).list().orEmpty().toList())
    }

    @Test
    fun `an automatic update with nothing new to consent to installs without the sheet`() {
        registry.publish(app("1.0.0"))
        install()
        registry.publish(app("1.1.0"))
        val installer = newInstaller()

        val result = runBlocking { installer.update(store.rows.getValue(APP_ID).app) }

        assertEquals(UpdateResult.Updated("1.1.0"), result)
        assertEquals(InstallState.Idle, installer.state.value)
        assertEquals(
            "1.1.0",
            store.rows
                .getValue(APP_ID)
                .app.version,
        )
        assertEquals(listOf("1.1.0"), File(appsDirectory, appLabel(APP_ID)).list().orEmpty().toList())
    }

    @Test
    fun `an automatic update keeps the old files while a window of the app is open`() {
        registry.publish(app("1.0.0"))
        install()
        registry.publish(app("1.1.0"))
        openApps += APP_ID

        runBlocking { newInstaller().update(store.rows.getValue(APP_ID).app) }

        assertEquals(setOf("1.0.0", "1.1.0"), File(appsDirectory, appLabel(APP_ID)).list().orEmpty().toSet())
        assertEquals(
            "1.1.0",
            store.rows
                .getValue(APP_ID)
                .app.version,
        )
    }

    @Test
    fun `SEC-PKG-14 an automatic update that adds a permission is not installed`() {
        registry.publish(app("1.0.0"))
        install()
        registry.publish(app("1.1.0", permissions = listOf("notifications", "auth")))

        val result = runBlocking { newInstaller().update(store.rows.getValue(APP_ID).app) }

        assertEquals(UpdateResult.NeedsConsent("1.1.0"), result)
        assertEquals(
            "1.0.0",
            store.rows
                .getValue(APP_ID)
                .app.version,
        )
        assertEquals(listOf("1.0.0"), File(appsDirectory, appLabel(APP_ID)).list().orEmpty().toList())
    }

    @Test
    fun `an automatic update signed with another key is refused like any install`() {
        registry.publish(app("1.0.0"))
        install()
        registry.publish(app("1.1.0", key = AuthorKey()))

        val result = runBlocking { newInstaller().update(store.rows.getValue(APP_ID).app) }

        assertEquals(UpdateResult.Failed("E_KEY_MISMATCH"), result)
        assertEquals(
            "1.0.0",
            store.rows
                .getValue(APP_ID)
                .app.version,
        )
    }

    @Test
    fun `SEC-SIG-06 an update signed with another key is refused and the installed app stays`() {
        registry.publish(app("1.0.0"))
        install()
        registry.publish(app("1.1.0", key = AuthorKey()))

        assertEquals("E_KEY_MISMATCH", failureCode(install()))
        assertEquals(
            "1.0.0",
            store.rows
                .getValue(APP_ID)
                .app.version,
        )
        assertEquals(listOf("1.0.0"), File(appsDirectory, appLabel(APP_ID)).list().orEmpty().toList())
        assertEquals(emptyList<File>(), cacheDirectory.listFiles().orEmpty().toList())
    }

    @Test
    fun `SEC-SIG-05 the same or a lower version is refused`() {
        registry.publish(app("1.1.0"))
        install()

        registry.publish(app("1.1.0"))
        assertEquals("E_DOWNGRADE", failureCode(install()))

        registry.publish(app("1.0.0"))
        assertEquals("E_DOWNGRADE", failureCode(install()))
        assertEquals(
            "1.1.0",
            store.rows
                .getValue(APP_ID)
                .app.version,
        )
    }

    @Test
    fun `SEC-SIG-07 a valid rotation is accepted and the pin moves to the new key`() {
        registry.publish(app("1.0.0"))
        install()
        val newKey = AuthorKey()
        registry.publish(app("2.0.0", key = newKey, rotationFrom = authorKey))

        assertEquals(InstallState.Installed(APP_ID), install())
        assertEquals(
            newKey.publicKey,
            store.rows
                .getValue(APP_ID)
                .app.pinnedKey,
        )
    }

    @Test
    fun `SEC-SIG-08 a rotation signed by a key other than the pinned one is refused`() {
        registry.publish(app("1.0.0"))
        install()
        registry.publish(app("2.0.0", key = AuthorKey(), rotationFrom = AuthorKey()))

        assertEquals("E_KEY_MISMATCH", failureCode(install()))
        assertEquals(
            authorKey.publicKey,
            store.rows
                .getValue(APP_ID)
                .app.pinnedKey,
        )
    }

    @Test
    fun `the fingerprint shown before download is the one of the validated package`() {
        val bytes = File(requireNotNull(System.getProperty("kipkit.fixtures.registry")), "valid/packages/$MINIMAL_ID/1.0.0.kip").readBytes()

        val valid = validatePackage(bytes)

        assertInstanceOf(PackageResult.Valid::class.java, valid)
        valid as PackageResult.Valid
        assertEquals(valid.fingerprint, authorFingerprint(valid.signature.publicKey))
    }
}
