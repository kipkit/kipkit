package dev.kipkit.launcher.coreregistry

import dev.kipkit.launcher.corepackage.PackageErrorCode
import dev.kipkit.launcher.corepackage.PackageResult

/** Error codes a registry operation fails with. See docs/specs/registry-protocol.md. */
public enum class RegistryErrorCode {
    E_REF_INVALID,
    E_REGISTRY_INSECURE,
    E_REGISTRY_UNREACHABLE,
    E_REGISTRY_NOT_FOUND,
    E_REGISTRY_TOO_LARGE,
    E_REGISTRY_INVALID,
    E_REGISTRY_PROTOCOL,
    E_INTEGRITY,
    E_METADATA_MISMATCH,
}

public sealed interface RegistryResult<out T> {
    public data class Success<out T>(
        val value: T,
    ) : RegistryResult<T>

    public data class Failure(
        val code: RegistryErrorCode,
        val message: String,
    ) : RegistryResult<Nothing>
}

public sealed interface PackageDownload {
    /** A package that matches the metadata the user reviewed. Signature pinning (TOFU) is still pending. */
    public class Verified(
        public val validated: PackageResult.Valid,
    ) : PackageDownload

    public data class Failed(
        val code: RegistryErrorCode,
        val message: String,
    ) : PackageDownload

    public data class InvalidPackage(
        val code: PackageErrorCode,
        val message: String,
    ) : PackageDownload
}

internal fun failure(
    code: RegistryErrorCode,
    message: String,
): RegistryResult.Failure = RegistryResult.Failure(code, message)

internal inline fun <T, R> RegistryResult<T>.andThen(next: (T) -> RegistryResult<R>): RegistryResult<R> =
    when (this) {
        is RegistryResult.Success -> next(value)
        is RegistryResult.Failure -> this
    }

internal inline fun <T> RegistryResult<T>.getOrReturn(exit: (RegistryResult.Failure) -> Nothing): T =
    when (this) {
        is RegistryResult.Success -> value
        is RegistryResult.Failure -> exit(this)
    }
