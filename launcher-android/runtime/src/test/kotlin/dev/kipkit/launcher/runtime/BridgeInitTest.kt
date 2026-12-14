package dev.kipkit.launcher.runtime

import dev.kipkit.launcher.runtime.notify.NotificationSupport
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

private val SYSTEM_ALLOWS = NotificationSupport(isEnabled = true, canScheduleExact = false)
private val SYSTEM_ALLOWS_EXACT = NotificationSupport(isEnabled = true, canScheduleExact = true)
private val SYSTEM_BLOCKS = NotificationSupport(isEnabled = false, canScheduleExact = true)

class BridgeInitTest {
    private fun app(
        name: String = "My App",
        grants: Set<String> = emptySet(),
    ) = InstalledApp(
        id = "dev.example.app",
        label = "aabcdefghijklmnopqrstuvwxy",
        name = name,
        version = "1.2.3",
        directory = File("unused"),
        entry = "index.html",
        grantedPermissions = grants,
        networkHosts = emptyList(),
    )

    @Test
    fun `storage is always a capability`() {
        assertEquals(listOf("storage"), capabilitiesFor(emptySet(), SYSTEM_ALLOWS))
    }

    @Test
    fun `granting a permission of a milestone not shipped yet adds no capability`() {
        assertEquals(listOf("storage", "background"), capabilitiesFor(setOf("secrets", "background"), SYSTEM_ALLOWS))
    }

    @Test
    fun `notify and schedule need the notifications permission and the system allowing notifications`() {
        assertEquals(listOf("storage", "notify", "schedule"), capabilitiesFor(setOf("notifications"), SYSTEM_ALLOWS))
        assertEquals(listOf("storage"), capabilitiesFor(setOf("notifications"), SYSTEM_BLOCKS))
        assertEquals(listOf("storage"), capabilitiesFor(emptySet(), SYSTEM_ALLOWS))
    }

    @Test
    fun `schedule exact needs its permission, notifications and the system allowing exact alarms`() {
        val both = setOf("notifications", "notifications.exact")

        assertEquals(listOf("storage", "notify", "schedule", "schedule.exact"), capabilitiesFor(both, SYSTEM_ALLOWS_EXACT))
        assertEquals(listOf("storage", "notify", "schedule"), capabilitiesFor(both, SYSTEM_ALLOWS))
        assertEquals(listOf("storage", "notify", "schedule"), capabilitiesFor(setOf("notifications"), SYSTEM_ALLOWS_EXACT))
        assertEquals(listOf("storage"), capabilitiesFor(both, SYSTEM_BLOCKS))
    }

    @Test
    fun `auth is a capability only once the auth permission is granted`() {
        assertEquals(listOf("storage"), capabilitiesFor(setOf("secrets"), SYSTEM_ALLOWS))
        assertEquals(listOf("storage", "auth"), capabilitiesFor(setOf("auth"), SYSTEM_ALLOWS))
        assertTrue(buildInitScript(app(grants = setOf("auth")), SYSTEM_ALLOWS).contains("\"capabilities\":[\"storage\",\"auth\"]"))
    }

    @Test
    fun `the init script defines the shape the SDK reads`() {
        val script = buildInitScript(app(), SYSTEM_ALLOWS)

        assertTrue(script.startsWith("Object.defineProperty(window,\"__kipkitInit\",{value:Object.freeze("))
        assertTrue(script.contains("\"apiVersion\":1"))
        assertTrue(script.contains("\"runtime\":\"android\""))
        assertTrue(script.contains("\"app\":{\"id\":\"dev.example.app\",\"version\":\"1.2.3\",\"name\":\"My App\"}"))
        assertTrue(script.contains("\"capabilities\":[\"storage\"]"))
    }

    @Test
    fun `an app name cannot break out of the script`() {
        val script = buildInitScript(app(name = "\"});alert(1);({\u2028"), SYSTEM_ALLOWS)

        assertFalse(script.contains("\u2028"))
        assertTrue(script.contains("\\\"})"))
        assertEquals(1, Regex("alert\\(1\\)").findAll(script).count())
    }

    @Test
    fun `an event message has the shape the SDK expects from the host`() {
        assertEquals("""{"v":1,"ev":"resume"}""", eventMessage("resume"))
        assertEquals("""{"v":1,"ev":"pause"}""", eventMessage("pause"))
    }
}
