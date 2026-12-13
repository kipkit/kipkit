package dev.kipkit.launcher.runtime

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FileChooserTest {
    @Test
    fun `SEC-RT-18 without files read the picker is never shown`() =
        runBlocking {
            var shown = 0
            assertFalse(
                openFileChooser({ false }) {
                    shown++
                    true
                },
            )
            assertEquals(0, shown)
        }

    @Test
    fun `with files read the picker decides`() =
        runBlocking {
            assertTrue(openFileChooser({ true }) { true })
            assertFalse(openFileChooser({ true }) { false })
        }
}
