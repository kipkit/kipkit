package dev.kipkit.launcher.runtime

/**
 * Runs before any page script, in every frame including `about:blank`, `srcdoc` and sandboxed ones (hence the `*` origin rule).
 * WebRTC opens UDP sockets to STUN/TURN servers and peers, which neither the CSP nor request interception can see (SEC-RT-28).
 */
internal const val NETWORK_LOCKDOWN_SCRIPT =
    "(function(){var names=Object.getOwnPropertyNames(window).filter(function(n){return /^(webkit)?RTC/.test(n)});" +
        "names.forEach(function(n){try{delete window[n]}catch(e){}})})();"

internal val NETWORK_LOCKDOWN_ORIGINS: Set<String> = setOf("*")
