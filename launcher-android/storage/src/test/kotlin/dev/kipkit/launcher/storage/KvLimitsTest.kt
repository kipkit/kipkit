package dev.kipkit.launcher.storage

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class KvLimitsTest {
    @Test
    fun `SEC-STO-02 accepts a key of 256 bytes and refuses 257`() {
        assertTrue(isWithinLimits("k".repeat(MAX_KEY_BYTES), "1", otherKeysBytes = 0))
        assertFalse(isWithinLimits("k".repeat(MAX_KEY_BYTES + 1), "1", otherKeysBytes = 0))
    }

    @Test
    fun `SEC-STO-02 counts key length in UTF-8 bytes, not characters`() {
        val key = "€".repeat(MAX_KEY_BYTES / 3 + 1)

        assertFalse(isWithinLimits(key, "1", otherKeysBytes = 0))
    }

    @Test
    fun `SEC-STO-02 accepts a value of 256 KiB and refuses one byte more`() {
        assertTrue(isWithinLimits("k", "v".repeat(MAX_VALUE_BYTES), otherKeysBytes = 0))
        assertFalse(isWithinLimits("k", "v".repeat(MAX_VALUE_BYTES + 1), otherKeysBytes = 0))
    }

    @Test
    fun `SEC-STO-02 refuses a write that takes the app past 10 MiB`() {
        val used = MAX_TOTAL_BYTES - entryBytes("k", "value")

        assertTrue(isWithinLimits("k", "value", otherKeysBytes = used))
        assertFalse(isWithinLimits("k", "value", otherKeysBytes = used + 1))
    }

    @Test
    fun `an entry counts its key and its value`() {
        assertEquals(1 + 4, entryBytes("k", "true"))
    }

    @Test
    fun `an update keeps revoked permissions revoked and grants new ones`() {
        val merged =
            mergeGrants(
                listOf("notifications", "files.read", "secrets"),
                mapOf(
                    "notifications" to false,
                    "files.read" to true,
                    "gone" to true,
                ),
            )

        assertEquals(listOf("notifications" to false, "files.read" to true, "secrets" to true), merged)
    }
}
