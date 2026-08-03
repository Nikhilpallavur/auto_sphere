package com.autosphere.app.core.network

/**
 * A snapshot of the device's connectivity.
 *
 * @property isOnline at least one network with `NET_CAPABILITY_INTERNET` is available.
 * @property isValidated Android has confirmed that network actually reaches the
 *   internet. Distinguishing this from [isOnline] is what separates "connected"
 *   from "connected to a captive-portal hotspot that eats every request" — the
 *   second is the case that produces baffling timeouts.
 * @property isMetered the active network is cellular or a metered hotspot.
 *   Reported for display only: AutoSphere never withholds work over it, because
 *   for plenty of users cellular is the *only* connection they have.
 */
data class NetworkStatus(
    val isOnline: Boolean,
    val isValidated: Boolean,
    val isMetered: Boolean,
) {
    /** Online *and* confirmed to reach the internet — the bar for "safe to call". */
    val isUsable: Boolean get() = isOnline && isValidated

    val isOffline: Boolean get() = !isOnline

    companion object {
        /**
         * Optimistic default, used only for the split second before the first real
         * reading. Assuming offline instead would flash the offline banner on every
         * cold start and disable buttons that work perfectly well.
         */
        val Unknown = NetworkStatus(isOnline = true, isValidated = true, isMetered = false)

        val Offline = NetworkStatus(isOnline = false, isValidated = false, isMetered = false)
    }
}
