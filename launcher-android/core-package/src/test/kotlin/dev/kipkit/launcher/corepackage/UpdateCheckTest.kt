package dev.kipkit.launcher.corepackage

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

private const val PINNED_KEY = "G0Y2-OfXKRALAcTPJN8mLcZOfgUlP_CQ1xqQLiU7120"
private const val OTHER_KEY = "qzOS_wNRraRtwOPSTy5hH3cYD5LTXaU0ydpXOZMoqz4"

class UpdateCheckTest {
    private fun candidate(
        version: String,
        publicKey: String = PINNED_KEY,
    ) = PackageResult.Valid(
        manifest =
            Manifest(
                manifestVersion = 1,
                id = "dev.kipkit.fixtures.minimal",
                name = "Minimal",
                version = version,
                author = Manifest.Author("Test"),
                icon = "icon.png",
                minHostApi = 1,
            ),
        files = emptyMap(),
        signature = PackageSignature(publicKey, digest = "", sig = ""),
        fingerprint = "",
    )

    @ParameterizedTest(name = "SEC-SIG-05: accepts {0} over installed {1}")
    @CsvSource(
        "1.0.1, 1.0.0",
        "1.10.0, 1.9.0",
        "2.0.0, 1.99.99",
        "1.0.0, 1.0.0-rc.1",
        "1.0.0-rc.1, 1.0.0-beta.11",
        "1.0.0-beta.11, 1.0.0-beta.2",
        "1.0.0-beta, 1.0.0-alpha.beta",
        "1.0.0-alpha.beta, 1.0.0-alpha.1",
        "1.0.0-alpha.1, 1.0.0-alpha",
        "1.0.0-1, 1.0.0-0",
        "1.0.0-alpha, 1.0.0-1",
    )
    fun `SEC-SIG-05 accepts a strictly greater version`(
        candidateVersion: String,
        installedVersion: String,
    ) {
        assertEquals(UpdateCheck.Accepted, checkUpdate(PINNED_KEY, installedVersion, candidate(candidateVersion)))
    }

    @ParameterizedTest(name = "SEC-SIG-05: rejects {0} over installed {1}")
    @CsvSource(
        "1.0.0, 1.0.0",
        "1.0.0+build.2, 1.0.0+build.1",
        "1.0.0, 1.0.0+build.9",
        "1.9.0, 1.10.0",
        "1.0.0-rc.1, 1.0.0",
        "1.0.0-alpha, 1.0.0-alpha.1",
        "1.0.0-beta.2, 1.0.0-beta.11",
        "1.0.0-1, 1.0.0-alpha",
    )
    fun `SEC-SIG-05 rejects an equal or lower version`(
        candidateVersion: String,
        installedVersion: String,
    ) {
        val result = checkUpdate(PINNED_KEY, installedVersion, candidate(candidateVersion))

        assertEquals(PackageErrorCode.E_DOWNGRADE, (result as UpdateCheck.Rejected).code)
    }

    @Test
    @DisplayName("SEC-SIG-06: rejects an update signed with another key")
    fun `SEC-SIG-06 rejects a different key`() {
        val result = checkUpdate(PINNED_KEY, "1.0.0", candidate("2.0.0", publicKey = OTHER_KEY))

        assertEquals(PackageErrorCode.E_KEY_MISMATCH, (result as UpdateCheck.Rejected).code)
    }

    @Test
    @DisplayName("SEC-SIG-06: accepts any key on first install")
    fun `SEC-SIG-06 accepts first install`() {
        assertEquals(UpdateCheck.Accepted, checkUpdate(null, null, candidate("1.0.0", publicKey = OTHER_KEY)))
    }
}
