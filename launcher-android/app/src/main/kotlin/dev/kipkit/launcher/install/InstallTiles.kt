package dev.kipkit.launcher.install

import dev.kipkit.launcher.storage.StoredApp

enum class TilePhase {
    /** Filling with the share of the package received. */
    Downloading,

    /** Verifying and installing: nothing left to measure. */
    Working,

    /** Installed: the tile pops and turns to full colour. */
    Done,

    /** The install failed: the tile shakes and goes. */
    Failed,
}

/** The grey tile of an app being installed, from the first byte to its pop (or shake). [fraction] is 0..1 of the package size. */
class InstallTile(
    val appId: String,
    val name: String,
    val icon: ByteArray?,
    val isUpdate: Boolean,
    val phase: TilePhase,
    val fraction: Float = 0f,
) {
    val isRunning: Boolean get() = phase == TilePhase.Downloading || phase == TilePhase.Working

    private val isFinished: Boolean get() = !isRunning

    fun withPhase(next: TilePhase) = InstallTile(appId, name, icon, isUpdate, next)

    /** Finished tiles stay until the screen reports their animation is over. */
    internal fun keptWhenIdle(): InstallTile? = takeIf { isFinished }
}

private fun tileOf(
    review: InstallReview,
    phase: TilePhase,
    fraction: Float = 0f,
) = InstallTile(review.appId, review.name, review.icon, review.installedVersion != null, phase, fraction)

/** The tile after [state] follows [previous]. */
fun nextTile(
    previous: InstallTile?,
    state: InstallState,
): InstallTile? =
    when (state) {
        is InstallState.Downloading -> tileOf(state.review, TilePhase.Downloading, state.progress)
        is InstallState.Verifying -> tileOf(state.review, TilePhase.Working)
        is InstallState.Installing -> tileOf(state.review, TilePhase.Working)
        is InstallState.Installed -> finished(previous, TilePhase.Done) { it.appId == state.appId }
        is InstallState.Failed -> finished(previous, TilePhase.Failed) { true }
        InstallState.Idle, InstallState.Resolving, is InstallState.Reviewing -> previous?.keptWhenIdle()
    }

private inline fun finished(
    previous: InstallTile?,
    phase: TilePhase,
    matches: (InstallTile) -> Boolean,
): InstallTile? =
    when {
        previous == null -> null
        previous.isRunning && matches(previous) -> previous.withPhase(phase)
        else -> previous.keptWhenIdle()
    }

/** One cell of the app grid: an installed app, an app being installed, or both (an update). */
class GridEntry(
    val appId: String,
    val app: StoredApp?,
    val tile: InstallTile?,
) {
    val name: String get() = app?.name ?: requireNotNull(tile).name
}

/** Installed apps in their stored order, with [tile] attached to its app or placed where its name sorts. */
fun gridEntries(
    apps: List<StoredApp>,
    tile: InstallTile?,
): List<GridEntry> {
    val entries = apps.map { GridEntry(it.id, it, tile?.takeIf { t -> t.appId == it.id }) }
    if (tile == null || apps.any { it.id == tile.appId }) return entries
    val index = entries.indexOfFirst { it.name.compareTo(tile.name, ignoreCase = true) > 0 }
    val placeholder = GridEntry(tile.appId, null, tile)
    return if (index < 0) entries + placeholder else entries.take(index) + placeholder + entries.drop(index)
}
