package dev.kipkit.launcher.selfupdate

import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ApkCheckTest {
    private val installed = ApkFacts("dev.kipkit.launcher", "0.1.0-alpha.1", 2, setOf("key"))
    private val good = ApkFacts("dev.kipkit.launcher", "0.1.0-alpha.2", 3, setOf("key"))

    @Test
    fun `the next version from the same key is accepted`() {
        assertNull(rejectApk(good, "0.1.0-alpha.2", installed))
    }

    @Test
    fun `SEC-UPD-05 another app, key or version is rejected`() {
        assertNotNull(rejectApk(null, "0.1.0-alpha.2", installed))
        assertNotNull(rejectApk(good.copy(packageName = "com.evil"), "0.1.0-alpha.2", installed))
        assertNotNull(rejectApk(good.copy(signers = setOf("other")), "0.1.0-alpha.2", installed))
        assertNotNull(rejectApk(good, "0.1.0-alpha.3", installed))
        assertNotNull(rejectApk(good.copy(versionCode = 2), "0.1.0-alpha.2", installed))
    }

    @Test
    fun `signers Android does not expose leave the key check to the install`() {
        assertNull(rejectApk(good.copy(signers = emptySet()), "0.1.0-alpha.2", installed))
    }
}
