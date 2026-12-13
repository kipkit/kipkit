package dev.kipkit.launcher.runtime

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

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
        assertEquals(listOf("storage"), capabilitiesFor(emptySet()))
    }

    @Test
    fun `granting a permission of a milestone not shipped yet adds no capability`() {
        assertEquals(listOf("storage"), capabilitiesFor(setOf("notifications", "secrets")))
    }

    @Test
    fun `auth is a capability only once the auth permission is granted`() {
        assertEquals(listOf("storage"), capabilitiesFor(setOf("notifications")))
        assertEquals(listOf("storage", "auth"), capabilitiesFor(setOf("auth")))
        assertTrue(buildInitScript(app(grants = setOf("auth"))).contains("\"capabilities\":[\"storage\",\"auth\"]"))
    }

    @Test
    fun `the init script defines the shape the SDK reads`() {
        val script = buildInitScript(app())

        assertTrue(script.startsWith("Object.defineProperty(window,\"__kipkitInit\",{value:Object.freeze("))
        assertTrue(script.contains("\"apiVersion\":1"))
        assertTrue(script.contains("\"runtime\":\"android\""))
        assertTrue(script.contains("\"app\":{\"id\":\"dev.example.app\",\"version\":\"1.2.3\",\"name\":\"My App\"}"))
        assertTrue(script.contains("\"capabilities\":[\"storage\"]"))
    }

    @Test
    fun `an app name cannot break out of the script`() {
        val script = buildInitScript(app(name = "\"});alert(1);({\u2028"))

        assertFalse(script.contains("\u2028"))
        assertTrue(script.contains("\\\"})"))
        assertEquals(1, Regex("alert\\(1\\)").findAll(script).count())
    }
}
