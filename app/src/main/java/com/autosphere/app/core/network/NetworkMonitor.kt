package com.autosphere.app.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.util.Log
import androidx.core.content.getSystemService
import com.autosphere.app.core.common.ApplicationScope
import com.autosphere.app.core.common.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Observes whether the device can reach the network.
 *
 * An interface rather than the concrete class so ViewModels and interceptors can
 * be unit-tested against a plain `MutableStateFlow` — `ConnectivityManager` is
 * final and unmockable without Robolectric.
 */
interface NetworkMonitor {
    val status: StateFlow<NetworkStatus>

    /** Convenience for the many call sites that only care about the one bit. */
    val isOnline: Boolean get() = status.value.isOnline
}

/**
 * [NetworkMonitor] backed by `ConnectivityManager`'s callback API.
 *
 * ### Why a set of networks rather than a boolean
 * Callbacks arrive per-network, and devices routinely hold two at once (Wi-Fi
 * plus cellular during a handover). Tracking a set means a `onLost(wifi)` while
 * cellular is still up does not report "offline" — a naive boolean flips to
 * false there and back a moment later, which is exactly the flicker that makes
 * an offline banner look broken.
 *
 * ### Why the initial value is read synchronously
 * `registerNetworkCallback` does not replay current state for already-connected
 * networks in a way we can rely on before the first callback lands. Seeding from
 * [ConnectivityManager.getActiveNetwork] means the first value the UI ever sees
 * is the truth, not a placeholder that resolves a frame later.
 */
@Singleton
class ConnectivityManagerNetworkMonitor @Inject constructor(
    @ApplicationContext private val context: Context,
    @ApplicationScope scope: CoroutineScope,
    @IoDispatcher io: CoroutineDispatcher,
) : NetworkMonitor {

    private val connectivityManager: ConnectivityManager? = context.getSystemService()

    override val status: StateFlow<NetworkStatus> = callbackFlow {
        val manager = connectivityManager
        if (manager == null) {
            // No ConnectivityManager (should not happen outside odd test contexts).
            // Assume reachable and let the request itself fail rather than locking
            // the user out of every action.
            Log.w(TAG, "ConnectivityManager unavailable; assuming online")
            send(NetworkStatus.Unknown)
            awaitClose { }
            return@callbackFlow
        }

        // Networks currently up, by capability. A LinkedHashMap keeps the most
        // recently added last, which is a reasonable stand-in for "preferred".
        val networks = linkedMapOf<Network, NetworkCapabilities>()

        fun publish() {
            trySend(networks.values.toStatus())
        }

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                // Capabilities usually follow immediately in onCapabilitiesChanged;
                // seeding with whatever is known now avoids a gap where the network
                // is up but counted as having no capabilities.
                networks[network] = manager.safeCapabilities(network) ?: return
                publish()
            }

            override fun onCapabilitiesChanged(
                network: Network,
                capabilities: NetworkCapabilities,
            ) {
                networks[network] = capabilities
                publish()
            }

            override fun onLost(network: Network) {
                networks.remove(network)
                publish()
            }

            override fun onUnavailable() {
                networks.clear()
                publish()
            }
        }

        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        // Seed before registering so the first emission is real state.
        manager.activeNetwork
            ?.let { active -> manager.safeCapabilities(active)?.let { networks[active] = it } }
        publish()

        runCatching { manager.registerNetworkCallback(request, callback) }
            .onFailure {
                // Throws on some OEM builds when too many callbacks are registered.
                Log.w(TAG, "registerNetworkCallback failed; assuming online", it)
                trySend(NetworkStatus.Unknown)
            }

        awaitClose {
            runCatching { manager.unregisterNetworkCallback(callback) }
        }
    }
        .conflate()
        .distinctUntilChanged()
        .flowOn(io)
        .stateIn(
            scope = scope,
            // Keeps the callback registered a few seconds past the last collector so
            // a rotation or tab switch does not churn a system callback registration.
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = currentStatus(),
        )

    /** Synchronous read, used as the `stateIn` seed. */
    private fun currentStatus(): NetworkStatus {
        val manager = connectivityManager ?: return NetworkStatus.Unknown
        val active = manager.activeNetwork ?: return NetworkStatus.Offline
        val capabilities = manager.safeCapabilities(active) ?: return NetworkStatus.Offline
        return listOf(capabilities).toStatus()
    }

    private companion object {
        const val TAG = "NetworkMonitor"
    }
}

/**
 * `getNetworkCapabilities` throws `SecurityException` on some devices when the
 * network disappears mid-call. A dropped reading is not worth a crash.
 */
private fun ConnectivityManager.safeCapabilities(network: Network): NetworkCapabilities? =
    runCatching { getNetworkCapabilities(network) }.getOrNull()

/**
 * Collapses every live network into one status.
 *
 * Validation and metering are OR/AND-ed rather than taken from a single network:
 * if *any* network is validated the device can reach the internet, and the
 * connection is only truly unmetered when nothing metered is carrying traffic.
 */
private fun Collection<NetworkCapabilities>.toStatus(): NetworkStatus {
    val usable = filter { it.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) }
    if (usable.isEmpty()) return NetworkStatus.Offline

    return NetworkStatus(
        isOnline = true,
        isValidated = usable.any {
            it.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        },
        isMetered = usable.none {
            it.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        },
    )
}
