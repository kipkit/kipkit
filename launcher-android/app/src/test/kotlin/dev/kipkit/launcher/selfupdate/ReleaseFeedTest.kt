package dev.kipkit.launcher.selfupdate

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

private val SHA = "a".repeat(64)

internal fun releaseJson(
    tag: String,
    prerelease: Boolean? = false,
    draft: Boolean = false,
    assets: String = apkAsset(),
): String {
    val prereleaseField = prerelease?.let { ""","prerelease":$it""" }.orEmpty()
    return """{"tag_name":"$tag","draft":$draft$prereleaseField,"assets":[$assets]}"""
}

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
    fun `the GitHub pre-release flag sets the channel`() {
        val releases = parseReleases("[${releaseJson("v0.2.0", prerelease = true)},${releaseJson("v0.1.0")}]")

        assertEquals(
            listOf(
                LauncherRelease("0.2.0", ReleaseChannel.BETA, "https://github.com/o/r/releases/download/x/kipkit.apk", 1000, SHA),
                LauncherRelease("0.1.0", ReleaseChannel.STABLE, "https://github.com/o/r/releases/download/x/kipkit.apk", 1000, SHA),
            ),
            releases,
        )
    }

    @Test
    fun `SEC-UPD-04 drafts, labelled versions, other assets and assets without a digest are not offered`() {
        val feed =
            listOf(
                releaseJson("v0.2.0", draft = true),
                releaseJson("v0.2.1", prerelease = null),
                releaseJson("v0.2.2-beta.1"),
                releaseJson("v0.2.3", assets = apkAsset(digest = null)),
                releaseJson("v0.2.4", assets = apkAsset(digest = "md5:abc")),
                releaseJson("v0.2.5", assets = apkAsset(url = "http://example.com/k.apk")),
                releaseJson("v0.2.6", assets = apkAsset() + "," + apkAsset(name = "other.apk")),
                releaseJson("v0.2.7", assets = apkAsset(size = MAX_APK_BYTES + 1)),
                releaseJson("v0.2.8", assets = apkAsset(name = "kipkit-0.2.8.apk")),
                releaseJson("0.2.9"),
            ).joinToString(",", "[", "]")

        assertEquals(emptyList<LauncherRelease>(), parseReleases(feed))
    }

    @Test
    fun `a body that is not a release list gives no releases`() {
        assertEquals(emptyList<LauncherRelease>(), parseReleases("""{"message":"API rate limit exceeded"}"""))
        assertEquals(emptyList<LauncherRelease>(), parseReleases("not json"))
    }

    private fun release(
        version: String,
        channel: ReleaseChannel,
    ) = LauncherRelease(version, channel, "https://x/k.apk", 1, SHA)

    @Test
    fun `SEC-UPD-04 stable never takes a beta, beta takes the highest of both`() {
        val releases = listOf(release("0.1.0", ReleaseChannel.STABLE), release("0.2.0", ReleaseChannel.BETA))

        assertEquals("0.1.0", pickUpdate(releases, "0.0.9", ReleaseChannel.STABLE)?.version)
        assertEquals("0.2.0", pickUpdate(releases, "0.0.9", ReleaseChannel.BETA)?.version)
    }

    @Test
    fun `a beta user moves on to a newer stable release`() {
        val releases = listOf(release("1.0.0", ReleaseChannel.BETA), release("1.0.1", ReleaseChannel.STABLE))

        assertEquals("1.0.1", pickUpdate(releases, "1.0.0", ReleaseChannel.BETA)?.version)
    }

    @Test
    fun `the old alpha build takes the first clean release`() {
        assertEquals("0.1.0", pickUpdate(listOf(release("0.1.0", ReleaseChannel.STABLE)), "0.1.0-alpha.1", ReleaseChannel.STABLE)?.version)
    }

    @Test
    fun `nothing is offered when no release is newer`() {
        assertNull(pickUpdate(listOf(release("0.1.0", ReleaseChannel.STABLE)), "0.1.0", ReleaseChannel.BETA))
    }
}
