package dev.kipkit.launcher.install

import dev.kipkit.launcher.corepackage.Manifest
import dev.kipkit.launcher.storage.AppDeclaration
import dev.kipkit.launcher.storage.AppSource
import dev.kipkit.launcher.storage.StoredApp
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

private const val ID = "dev.kipkit.tests.sample"

class UpdatesTest {
    private fun stored(
        version: String = "1.0.0",
        id: String = ID,
        source: AppSource = AppSource.REGISTRY,
    ) = StoredApp(id, appLabel(id), "App", version, "https://r.example", "K7Q2XM", "key", "index.html", "icon.png", 1, 1, source, false)

    private fun offered(
        version: String = "1.1.0",
        id: String = ID,
        permissions: List<String> = listOf("notifications"),
        network: Manifest.Network = Manifest.Network(listOf("api.example.com")),
    ) = Manifest(1, id, "App", null, version, Manifest.Author("x"), "icon.png", "index.html", 1, permissions, network)

    private val declared = AppDeclaration(setOf("notifications"), setOf("api.example.com"))

    @Test
    fun `a newer version asking for the same things installs silently`() {
        assertEquals(UpdateDecision.Silent, decideUpdate(stored(), declared, offered()))
        assertEquals(UpdateDecision.Silent, decideUpdate(stored(), declared, offered(permissions = emptyList())))
    }

    @Test
    fun `a permission the user revoked is not new`() {
        val revokedToo = AppDeclaration(setOf("notifications", "auth"), setOf("api.example.com"))

        assertEquals(UpdateDecision.Silent, decideUpdate(stored(), revokedToo, offered(permissions = listOf("notifications", "auth"))))
    }

    @Test
    fun `SEC-PKG-14 new permissions or network hosts need consent`() {
        assertEquals(
            UpdateDecision.NeedsConsent(listOf("auth"), emptyList()),
            decideUpdate(stored(), declared, offered(permissions = listOf("notifications", "auth"))),
        )
        assertEquals(
            UpdateDecision.NeedsConsent(emptyList(), listOf("evil.example.com")),
            decideUpdate(stored(), declared, offered(network = Manifest.Network(listOf("api.example.com", "evil.example.com")))),
        )
        val lan = decideUpdate(stored(), declared, offered(network = Manifest.Network(listOf("api.example.com"), lan = true)))
        assertEquals(LOCAL_NETWORK_PATTERNS, (lan as UpdateDecision.NeedsConsent).addedHosts)
    }

    @Test
    fun `SEC-PKG-14 the same or an older version, or another app, is never an update`() {
        assertEquals(UpdateDecision.None, decideUpdate(stored(), declared, offered(version = "1.0.0")))
        assertEquals(UpdateDecision.None, decideUpdate(stored(), declared, offered(version = "0.9.0")))
        assertEquals(UpdateDecision.None, decideUpdate(stored(), declared, offered(id = "dev.kipkit.tests.other")))
    }

    @Test
    fun `each registry app is checked at most once an hour and file installs never`() {
        var time = 0L
        val checked = mutableListOf<String>()
        val apps = listOf(stored(), stored(id = "dev.kipkit.tests.file", source = AppSource.FILE))
        val updates =
            AppUpdates({ apps }, { app ->
                checked += app.id
                UpdateResult.UpToDate
            }, now = { time })

        runBlocking { updates.checkDue() }
        time += UPDATE_CHECK_INTERVAL_MILLIS - 1
        runBlocking { updates.checkDue(ID) }
        time += 1
        runBlocking { updates.checkDue(ID) }

        assertEquals(listOf(ID, ID), checked)
    }

    @Test
    fun `a version that needs consent is remembered until a check finds none`() {
        var result: UpdateResult = UpdateResult.NeedsConsent("1.1.0")
        var time = 0L
        val updates = AppUpdates({ listOf(stored()) }, { result }, now = { time })

        runBlocking { updates.checkDue() }
        assertEquals(mapOf(ID to "1.1.0"), updates.awaitingConsent.value)

        result = UpdateResult.Failed("E_NETWORK")
        time += UPDATE_CHECK_INTERVAL_MILLIS
        runBlocking { updates.checkDue() }
        assertEquals(mapOf(ID to "1.1.0"), updates.awaitingConsent.value)

        result = UpdateResult.UpToDate
        time += UPDATE_CHECK_INTERVAL_MILLIS
        runBlocking { updates.checkDue() }
        assertEquals(emptyMap<String, String>(), updates.awaitingConsent.value)
    }
}
