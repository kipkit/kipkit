package dev.kipkit.launcher.coreregistry

import dev.kipkit.launcher.corepackage.validateIcon
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient

private const val REGISTRY_FILE = "kipkit-registry.json"
private const val HTTPS_PREFIX = "https://"

private fun resolve(
    base: HttpUrl,
    path: String,
): RegistryResult<HttpUrl> {
    val url = if (path.startsWith(HTTPS_PREFIX)) path.toHttpUrlOrNull() else "${base.asBase()}/$path".toHttpUrlOrNull()
    return if (url == null) {
        failure(RegistryErrorCode.E_REGISTRY_INVALID, "Unusable address in registry metadata")
    } else {
        RegistryResult.Success(url)
    }
}

/** Blocking registry client: call it off the main thread. [developerMode] enables `http://127.0.0.1` registries. */
public class RegistryClient(
    private val developerMode: Boolean,
) {
    private val httpClient = OkHttpClient()

    public fun fetchRegistry(base: String): RegistryResult<RegistryDescription> =
        parseBase(base, developerMode)
            .andThen { baseUrl -> fetch(baseUrl, REGISTRY_FILE, Limits(MAX_REGISTRY_BYTES, JSON_TIMEOUT_SECONDS)) }
            .andThen(::parseRegistryDescription)

    public fun fetchApp(
        base: String,
        code: String,
    ): RegistryResult<RegistryApp> {
        val baseUrl = parseBase(base, developerMode).getOrReturn { return it }
        val normalizedCode = parseCode(code).getOrReturn { return it }
        return fetch(baseUrl, "apps/$normalizedCode.json", Limits(MAX_APP_METADATA_BYTES, JSON_TIMEOUT_SECONDS))
            .andThen { parseRegistryApp(it, normalizedCode) }
    }

    /**
     * The apps the registry lists for browsing (`{base}/apps.json`). A registry without a catalog
     * answers `E_REGISTRY_NOT_FOUND`; an invalid one `E_REGISTRY_INVALID`.
     */
    public fun fetchCatalog(base: String): RegistryResult<List<CatalogEntry>> =
        parseBase(base, developerMode)
            .andThen { baseUrl -> fetch(baseUrl, CATALOG_FILE, Limits(MAX_CATALOG_BYTES, JSON_TIMEOUT_SECONDS)) }
            .andThen(::parseCatalog)

    /** The review sheet icon: [RegistryApp.iconUrl] or `apps/{code}/icon.png`, at most 512 KiB and a valid PNG. */
    public fun fetchIcon(
        base: String,
        app: RegistryApp,
    ): RegistryResult<ByteArray> = fetchIcon(base, app.code, app.iconUrl)

    /** Same as the other overload, for a [CatalogEntry]. */
    public fun fetchIcon(
        base: String,
        code: String,
        iconUrl: String?,
    ): RegistryResult<ByteArray> {
        val baseUrl = parseBase(base, developerMode).getOrReturn { return it }
        val normalizedCode = parseCode(code).getOrReturn { return it }
        val path = iconUrl ?: "apps/$normalizedCode/icon.png"
        val bytes = fetch(baseUrl, path, Limits(MAX_ICON_BYTES, JSON_TIMEOUT_SECONDS)).getOrReturn { return it }
        if (validateIcon(bytes) != null) return failure(RegistryErrorCode.E_REGISTRY_INVALID, "Icon is not a valid PNG")
        return RegistryResult.Success(bytes)
    }

    /**
     * Downloads the package of [app] and runs install steps 5 to 8 of docs/specs/registry-protocol.md.
     * [onProgress] receives the bytes downloaded so far, on the calling thread.
     */
    public fun downloadPackage(
        base: String,
        app: RegistryApp,
        onProgress: (bytesRead: Long) -> Unit = {},
    ): PackageDownload {
        val baseUrl = parseBase(base, developerMode).getOrReturn { return PackageDownload.Failed(it.code, it.message) }
        val limits = Limits(minOf(app.size, MAX_PACKAGE_BYTES), PACKAGE_TIMEOUT_SECONDS, onProgress)
        val bytes = fetch(baseUrl, app.packageUrl, limits).getOrReturn { return PackageDownload.Failed(it.code, it.message) }
        return checkDownloadedPackage(app, bytes)
    }

    private fun fetch(
        base: HttpUrl,
        path: String,
        limits: Limits,
    ): RegistryResult<ByteArray> = resolve(base, path).andThen { url -> HttpFetcher(httpClient, base, limits).fetch(url) }
}
