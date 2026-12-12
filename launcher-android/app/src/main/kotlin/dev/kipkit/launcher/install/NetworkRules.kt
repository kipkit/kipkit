package dev.kipkit.launcher.install

import dev.kipkit.launcher.corepackage.Manifest
import dev.kipkit.launcher.storage.NetworkRule

// docs/specs/launcher-android.md#csp: what `network.lan` allows
val LOCAL_NETWORK_PATTERNS = listOf("*.local", "*.ts.net", "*.lan", "*.home.arpa")

/** `network_rules` rows of a manifest: declared hosts, plus the local-network suffixes when `network.lan` is set. */
fun networkRulesOf(manifest: Manifest): List<NetworkRule> {
    val declared = manifest.network.connect.map { NetworkRule(it, lan = false) }
    val local = if (manifest.network.lan) LOCAL_NETWORK_PATTERNS.map { NetworkRule(it, lan = true) } else emptyList()
    return declared + local
}
