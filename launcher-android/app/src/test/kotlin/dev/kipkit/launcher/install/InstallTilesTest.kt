package dev.kipkit.launcher.install

import dev.kipkit.launcher.storage.AppSource
import dev.kipkit.launcher.storage.StoredApp
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

class InstallTilesTest {
    private fun review(
        name: String = "Notes",
        installedVersion: String? = null,
    ) = InstallReview(
        "a.b.${name.lowercase()}",
        "K7Q2XM",
        "http://r",
        "R",
        name,
        "1.0.0",
        "Ann",
        "fp",
        10,
        emptyList(),
        emptyList(),
        false,
        null,
        installedVersion,
    )

    private fun stored(name: String) =
        StoredApp(
            "a.b.${name.lowercase()}",
            "label",
            name,
            "1.0.0",
            null,
            null,
            "key",
            "index.html",
            "icon.png",
            1,
            1,
            AppSource.REGISTRY,
            false,
        )

    private fun tile(
        state: InstallState,
        previous: InstallTile? = null,
    ) = nextTile(previous, state)

    @Test
    fun `downloading fills the tile with the progress`() {
        val tile = tile(InstallState.Downloading(review(), 0.4f))!!

        assertEquals(TilePhase.Downloading, tile.phase)
        assertEquals(0.4f, tile.fraction)
    }

    @Test
    fun `verifying and installing keep the tile grey without a measure`() {
        assertEquals(TilePhase.Working, tile(InstallState.Verifying(review()))!!.phase)
        assertEquals(TilePhase.Working, tile(InstallState.Installing(review()))!!.phase)
    }

    @Test
    fun `installed turns a running tile into a done tile that survives idle until its animation ends`() {
        val running = tile(InstallState.Installing(review()))
        val done = tile(InstallState.Installed("a.b.notes"), running)!!

        assertEquals(TilePhase.Done, done.phase)
        assertSame(done, tile(InstallState.Idle, done))
    }

    @Test
    fun `a failed install turns a running tile into a failed tile`() {
        val running = tile(InstallState.Downloading(review(), 0.5f))

        assertEquals(TilePhase.Failed, tile(InstallState.Failed(InstallFailure("E_INTEGRITY", "x")), running)!!.phase)
    }

    @Test
    fun `a failure before the download shows no tile`() {
        assertNull(tile(InstallState.Failed(InstallFailure("E_REGISTRY_NOT_FOUND", "x"))))
    }

    @Test
    fun `cancelling returns to idle and removes the tile`() {
        val running = tile(InstallState.Downloading(review(), 0.5f))

        assertNull(tile(InstallState.Idle, running))
    }

    @Test
    fun `a tile for an update remembers it is one`() {
        assertEquals(true, tile(InstallState.Downloading(review(installedVersion = "0.9.0"), 0f))!!.isUpdate)
    }

    @Test
    fun `a new app's tile sits where its name sorts among the installed apps`() {
        val running = tile(InstallState.Downloading(review("Maps"), 0.2f))

        val entries = gridEntries(listOf(stored("Calendar"), stored("Notes"), stored("Weather")), running)

        assertEquals(listOf("Calendar", "Maps", "Notes", "Weather"), entries.map { it.name })
    }

    @Test
    fun `an update's tile is attached to the installed app instead of adding a cell`() {
        val running = tile(InstallState.Downloading(review("Notes"), 0.2f))

        val entries = gridEntries(listOf(stored("Calendar"), stored("Notes")), running)

        assertEquals(2, entries.size)
        assertNull(entries[0].tile)
        assertSame(running, entries[1].tile)
    }
}
