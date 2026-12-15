package dev.kipkit.launcher.install

/** Everything the review sheet shows. Built from the registry metadata, never from the package. */
class InstallReview(
    val appId: String,
    val code: String,
    val registryBase: String,
    val registryName: String,
    val name: String,
    val version: String,
    val authorName: String,
    val authorFingerprint: String,
    val description: String?,
    val sizeBytes: Long,
    val permissions: List<String>,
    val networkHosts: List<String>,
    val allowsLocalNetwork: Boolean,
    val icon: ByteArray?,
    /** Version already installed when this is an update. */
    val installedVersion: String?,
)

/** Error shown to the user: [code] is an `E_*` code from the specs, [message] is for the technical details. */
data class InstallFailure(
    val code: String,
    val message: String,
)

sealed interface InstallState {
    data object Idle : InstallState

    data object Resolving : InstallState

    data class Reviewing(
        val review: InstallReview,
    ) : InstallState

    /** [progress] is 0..1 of the declared package size. */
    data class Downloading(
        val review: InstallReview,
        val progress: Float,
    ) : InstallState

    data class Verifying(
        val review: InstallReview,
    ) : InstallState

    data class Installing(
        val review: InstallReview,
    ) : InstallState

    data class Installed(
        val appId: String,
    ) : InstallState

    data class Failed(
        val failure: InstallFailure,
    ) : InstallState
}
