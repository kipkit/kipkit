package dev.kipkit.launcher.runtime

// Same pattern as `network.connect` in docs/schemas/manifest.schema.json.
private val PATTERN = Regex("^(\\*\\.)?((?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63})(?::([0-9]{1,5}))?$")

private const val MAX_PORT = 65535

/** A `network.connect` entry: `api.example.com`, `*.example.com`, optionally with `:port`. */
internal class HostPattern private constructor(
    val source: String,
    private val host: String,
    private val isWildcard: Boolean,
    private val port: Int,
) {
    fun matches(
        requestHost: String,
        requestPort: Int,
    ): Boolean {
        if (requestPort != port) return false
        if (isWildcard) return requestHost.endsWith(".$host")
        return requestHost == host
    }

    companion object {
        /** `null` for anything the manifest schema would reject: it never reaches the CSP or the matcher. */
        fun parse(pattern: String): HostPattern? {
            val match = PATTERN.matchEntire(pattern) ?: return null
            val port = match.groupValues[3].ifEmpty { null }?.toInt() ?: HTTPS_PORT
            if (port > MAX_PORT) return null
            return HostPattern(pattern, match.groupValues[2], match.groupValues[1].isNotEmpty(), port)
        }
    }
}
