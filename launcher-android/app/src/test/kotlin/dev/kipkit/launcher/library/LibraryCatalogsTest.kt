package dev.kipkit.launcher.library

import dev.kipkit.launcher.storage.AppSource
import dev.kipkit.launcher.storage.RemovedApp
import dev.kipkit.launcher.storage.StoredApp
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class LibraryCatalogsTest {
    private fun installed(
        id: String,
        base: String?,
    ) = StoredApp(
        id,
        "label",
        "App",
        "1.0.0",
        base,
        base?.let { "K7Q2XM" },
        "key",
        "index.html",
        "icon.png",
        1,
        1,
        AppSource.REGISTRY,
        false,
    )

    @Test
    fun `browses the default registry first, then each registry an app came from once, and none for file installs`() {
        val bases =
            registriesToBrowse(
                defaultRegistry = "https://b.test",
                installed = listOf(installed("a.a", "https://a.test"), installed("a.b", null), installed("a.c", "https://b.test")),
                removed =
                    listOf(
                        RemovedApp("a.d", "D", "https://c.test", "K7Q2XM", 1),
                        RemovedApp("a.e", "E", "https://a.test", "K7Q2XM", 1),
                    ),
            )

        assertEquals(listOf("https://b.test", "https://a.test", "https://c.test"), bases)
    }
}
