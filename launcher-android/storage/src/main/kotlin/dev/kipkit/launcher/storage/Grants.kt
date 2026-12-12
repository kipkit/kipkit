package dev.kipkit.launcher.storage

/** Declared permissions with their grant state: kept from [before] (revocations survive an update), granted when new. */
internal fun mergeGrants(
    declared: List<String>,
    before: Map<String, Boolean>,
): List<Pair<String, Boolean>> = declared.distinct().map { it to (before[it] ?: true) }
