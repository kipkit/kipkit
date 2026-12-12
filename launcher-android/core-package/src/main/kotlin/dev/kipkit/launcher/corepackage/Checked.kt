package dev.kipkit.launcher.corepackage

internal sealed interface Checked<out T> {
    data class Pass<out T>(
        val value: T,
    ) : Checked<T>

    data class Fail(
        val code: PackageErrorCode,
        val message: String,
    ) : Checked<Nothing>
}

internal fun fail(
    code: PackageErrorCode,
    message: String,
): Checked.Fail = Checked.Fail(code, message)

internal inline fun <T, R> Checked<T>.andThen(next: (T) -> Checked<R>): Checked<R> =
    when (this) {
        is Checked.Pass -> next(value)
        is Checked.Fail -> this
    }

internal inline fun <T> Checked<T>.getOrReturn(exit: (Checked.Fail) -> Nothing): T =
    when (this) {
        is Checked.Pass -> value
        is Checked.Fail -> exit(this)
    }
