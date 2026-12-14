package dev.kipkit.launcher.selfupdate

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

private const val PACKAGE = "dev.kipkit.launcher"

/** Writes "package|versionName|versionCode" as the APK; [inspect] reads it back. */
private class FakeSource(
    var feed: String,
    var apkPackage: String = PACKAGE,
    var fail: Boolean = false,
) : ReleaseSource {
    var feedCalls = 0

    override fun fetchFeed(url: String): String {
        feedCalls++
        if (fail) throw UpdateException("E_UPDATE_UNREACHABLE", "offline")
        return feed
    }

    override fun downloadApk(
        release: LauncherRelease,
        target: File,
    ) {
        target.writeText("$apkPackage|${release.version}|${codeOf(release.version)}")
    }
}

private fun codeOf(version: String): Long = version.split('.').fold(0L) { code, part -> code * 100 + part.toLong() }

private fun inspect(file: File): ApkFacts? =
    runCatching {
        val (pkg, name, code) = file.readText().split('|')
        ApkFacts(pkg, name, code.toLong(), setOf("key"))
    }.getOrNull()

private class MemoryPreferences : UpdatePreferences {
    override var lastCheck: Long = 0
    override var channel: ReleaseChannel = ReleaseChannel.STABLE
    override var lastRunVersion: String? = null
}

class LauncherUpdaterTest {
    @TempDir
    lateinit var directory: File

    private var clock = 10 * LAUNCHER_CHECK_INTERVAL_MILLIS
    private var installed = ApkFacts(PACKAGE, "0.1.0", 100, setOf("key"))
    private val source = FakeSource(feed = "[${releaseJson("v0.1.1")}]")
    private val preferences = MemoryPreferences()

    private fun updater(repo: String = "owner/kipkit-releases") =
        LauncherUpdater(repo, directory, source, { installed }, ::inspect, preferences, { clock })

    private fun apk(version: String) = File(directory, "kipkit-$version.apk")

    @Test
    fun `without a release repository nothing is fetched`() =
        runBlocking {
            val updater = updater(repo = "")

            updater.restore()
            updater.checkDue()

            assertEquals(0, source.feedCalls)
            assertNull(updater.state.value)
        }

    @Test
    fun `a newer release is downloaded once and offered`() =
        runBlocking {
            val updater = updater()

            updater.checkDue()
            updater.checkDue()

            assertEquals(LauncherUpdateState.Ready("0.1.1"), updater.state.value)
            assertTrue(apk("0.1.1").isFile)
            assertEquals(1, source.feedCalls)
        }

    @Test
    fun `a failed check waits for the next interval`() =
        runBlocking {
            val updater = updater()
            source.fail = true

            updater.checkDue()
            source.fail = false
            updater.checkDue()
            clock += LAUNCHER_CHECK_INTERVAL_MILLIS
            updater.checkDue()

            assertEquals(2, source.feedCalls)
            assertEquals(LauncherUpdateState.Ready("0.1.1"), updater.state.value)
        }

    @Test
    fun `SEC-UPD-05 an APK of another app is deleted and not offered`() =
        runBlocking {
            source.apkPackage = "com.evil"
            val updater = updater()

            updater.checkDue()

            assertNull(updater.state.value)
            assertEquals(emptyList<String>(), directory.list()!!.toList())
        }

    @Test
    fun `SEC-UPD-06 a failed install deletes the APK, a cancelled one keeps it`() =
        runBlocking {
            val updater = updater()
            updater.checkDue()

            assertEquals(apk("0.1.1"), updater.takeReady())
            updater.installDeferred()
            assertEquals(LauncherUpdateState.Ready("0.1.1"), updater.state.value)
            assertTrue(apk("0.1.1").isFile)

            updater.takeReady()
            updater.installFailed("Conflict")
            assertEquals(LauncherUpdateState.Failed("Conflict"), updater.state.value)
            assertFalse(apk("0.1.1").exists())
        }

    @Test
    fun `SEC-UPD-06 startup keeps only the newest usable APK`() =
        runBlocking {
            File(directory, "kipkit-0.1.3.apk.part").writeText("half")
            apk("0.1.0").writeText("$PACKAGE|0.1.0|100") // the version now running
            apk("0.1.1").writeText("$PACKAGE|0.1.1|101")
            apk("0.1.2").writeText("$PACKAGE|0.1.2|102")
            apk("0.1.3").writeText("com.evil|0.1.3|103")
            val updater = updater()

            updater.restore()

            assertEquals(listOf("kipkit-0.1.2.apk"), directory.list()!!.toList())
            assertEquals(LauncherUpdateState.Ready("0.1.2"), updater.state.value)
        }

    @Test
    fun `a check the user asks for ignores the interval and says what it found`() =
        runBlocking {
            val updater = updater()
            source.feed = "[]"
            updater.checkDue()

            assertEquals(UpdateCheck.UpToDate, updater.checkNow())
            source.fail = true
            assertEquals(UpdateCheck.Failed("offline"), updater.checkNow())
            source.fail = false
            source.feed = "[${releaseJson("v0.1.1")}]"
            assertEquals(UpdateCheck.Ready("0.1.1"), updater.checkNow())
            assertEquals(4, source.feedCalls)
        }

    @Test
    fun `SEC-UPD-04 leaving beta drops a downloaded beta and checks stable again`() =
        runBlocking {
            source.feed = "[${releaseJson("v0.2.0", prerelease = true)},${releaseJson("v0.1.1")}]"
            val updater = updater()
            updater.setChannel(ReleaseChannel.BETA)
            updater.checkDue()
            assertEquals(LauncherUpdateState.Ready("0.2.0"), updater.state.value)

            updater.setChannel(ReleaseChannel.STABLE)

            assertNull(updater.state.value)
            assertEquals(emptyList<String>(), directory.list()!!.toList())
            assertEquals(ReleaseChannel.STABLE, updater.channel.value)
            assertEquals(UpdateCheck.Ready("0.1.1"), updater.checkNow())
        }

    @Test
    fun `the first start after an update says so once`() =
        runBlocking {
            updater().restore()
            installed = installed.copy(versionName = "0.1.1", versionCode = 101)
            val updated = updater()

            updated.restore()
            assertEquals(LauncherUpdateState.Updated("0.1.1"), updated.state.value)
            updated.dismissNotice()
            assertNull(updated.state.value)

            val again = updater()
            again.restore()
            assertNull(again.state.value)
        }
}
