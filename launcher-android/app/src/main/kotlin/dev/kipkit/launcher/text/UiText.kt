package dev.kipkit.launcher.text

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/**
 * A sentence for the user that is not worded yet: code that has no `Context` (the view model, install checks, catalogs)
 * returns one of these and the screen turns it into the phone's language when it draws it
 * (docs/specs/launcher-android.md#languages). Keeping the resource id and its arguments, instead of English text, keeps the logic
 * testable and means a language change shows at once.
 */
sealed interface UiText {
    /** A string resource; [args] fill its `%1$s` placeholders. An argument is a `String`, a number or another [UiText]. */
    data class Res(
        @StringRes val id: Int,
        val args: List<Any> = emptyList(),
    ) : UiText

    /** A plurals resource for [count]; [count] is also the first argument. */
    data class Plural(
        @PluralsRes val id: Int,
        val count: Int,
        val args: List<Any> = listOf(count),
    ) : UiText

    /** Text that comes from outside and is shown as it is: an app's own name, a permission this version does not know. */
    data class Raw(
        val value: String,
    ) : UiText
}

fun UiText.resolve(context: Context): String =
    when (this) {
        is UiText.Res -> context.getString(id, *args.map { resolveArg(it, context) }.toTypedArray())
        is UiText.Plural -> context.resources.getQuantityString(id, count, *args.map { resolveArg(it, context) }.toTypedArray())
        is UiText.Raw -> value
    }

private fun resolveArg(
    arg: Any,
    context: Context,
): Any = if (arg is UiText) arg.resolve(context) else arg

/** The text in the language the screen is drawn in. */
@Composable
fun UiText.asString(): String = resolve(LocalContext.current)

/** `uiText(R.string.hello, name)` for [UiText.Res]. */
fun uiText(
    @StringRes id: Int,
    vararg args: Any,
): UiText = UiText.Res(id, args.toList())
