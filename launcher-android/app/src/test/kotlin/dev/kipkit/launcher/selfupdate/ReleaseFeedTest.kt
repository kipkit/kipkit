package dev.kipkit.launcher.selfupdate

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

private val SHA = "a".repeat(64)

internal fun releaseJson(
    tag: String,
    draft: Boolean = false,
    assets: String = apkAsset(),
): String = """{"tag_name":"$tag","draft":$draft,"prerelease":true,"assets":[$assets]}"""

internal fun apkAsset(
    name: String = "kipkit.apk",
    size: Long = 1000,
    digest: String? = "sha256:$SHA",
    url: String = "https://github.com/o/r/releases/download/x/$name",
): String {
    val digestField = digest?.let { ""","digest":"$it"""" }.orEmpty()
    return """{"name":"$name","size":$size,"browser_download_url":"$url"$digestField}"""
}

class ReleaseFeedTest {
    @Test
    fun `the pre-release label sets the channel`() {
        assertEquals(ReleaseChannel.STABLE, channelOf("1.2.0"))
        assertEquals(ReleaseChannel.BETA, channelOf("1.2.0-beta.3"))
        assertEquals(ReleaseChannel.ALPHA, channelOf("0.1.0-alpha.1"))
        assertEquals(ReleaseChannel.NIGHTLY, channelOf("0.2.0-nightly.20261214"))
        assertNull(channelOf("1.0.0-rc.1"))
        assertNull(channelOf("1.0.0-alpha"))
    }

    @Test
    fun `a well-formed release is read`() {
        val releases = parseReleases("[${releaseJson("v0.1.0-alpha.2")}]")

        assertEquals(
            listOf(
                LauncherRelease("0.1.0-alpha.2", ReleaseChannel.ALPHA, "https://github.com/o/r/releases/download/x/kipkit.apk", 1000, SHA),
            ),
            releases,
        )
    }

    @Test
    fun `SEC-UPD-04 drafts, unknown labels and assets without a digest are not offered`() {
        val feed =
            listOf(
                releaseJson("v0.2.0-alpha.1", draft = true),
                releaseJson("v0.2.0-rc.1"),
                releaseJson("v0.2.0-alpha.2", assets = apkAsset(digest = null)),
                releaseJson("v0.2.0-alpha.3", assets = apkAsset(digest = "md5:abc")),
                releaseJson("v0.2.0-alpha.4", assets = apkAsset(url = "http://example.com/k.apk")),
                releaseJson("v0.2.0-alpha.5", assets = apkAsset() + "," + apkAsset(name = "other.apk")),
                releaseJson("v0.2.0-alpha.6", assets = apkAsset(size = MAX_APK_BYTES + 1)),
                releaseJson("0.2.0-alpha.7"),
            ).joinToString(",", "[", "]")

        assertEquals(emptyList<LauncherRelease>(), parseReleases(feed))
    }

    @Test
    fun `a body that is not a release list gives no releases`() {
        assertEquals(emptyList<LauncherRelease>(), parseReleases("""{"message":"API rate limit exceeded"}"""))
        assertEquals(emptyList<LauncherRelease>(), parseReleases("not json"))
    }

    private fun release(version: String) = LauncherRelease(version, channelOf(version)!!, "https://x/k.apk", 1, SHA)

    @Test
    fun `SEC-UPD-04 a channel takes its own and more stable releases, never less stable ones`() {
        val releases = listOf(release("0.1.0"), release("0.2.0-beta.1"), release("0.3.0-alpha.1"), release("0.4.0-nightly.1"))

        assertEquals("0.1.0", pickUpdate(releases, "0.0.9", ReleaseChannel.STABLE)?.version)
        assertEquals("0.2.0-beta.1", pickUpdate(releases, "0.0.9", ReleaseChannel.BETA)?.version)
        assertEquals("0.3.0-alpha.1", pickUpdate(releases, "0.0.9", ReleaseChannel.ALPHA)?.version)
        assertEquals("0.4.0-nightly.1", pickUpdate(releases, "0.0.9", ReleaseChannel.NIGHTLY)?.version)
    }

    @Test
    fun `an alpha user moves on to the stable release once it is out`() {
        val releases = listOf(release("1.0.0-alpha.9"), release("1.0.0"))

        assertEquals("1.0.0", pickUpdate(releases, "1.0.0-alpha.9", ReleaseChannel.ALPHA)?.version)
    }

    @Test
    fun `nothing is offered when no release is newer`() {
        val releases = listOf(release("0.1.0-alpha.1"), release("0.1.0-alpha.2"))

        assertNull(pickUpdate(releases, "0.1.0-alpha.2", ReleaseChannel.ALPHA))
    }
}
