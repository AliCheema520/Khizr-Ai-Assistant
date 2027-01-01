package com.example.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "KhizrNetworkMonitor"

data class KhizrConnectivitySnapshot(
    val isOnline: Boolean = false,
    val networkLabel: String = "Checking…",
    val lastChangedAtMs: Long = 0L,
    val isMetered: Boolean = false,
    val offlineSinceMs: Long = 0L,
    val reconnectCount: Int = 0
) {
    fun offlineDurationMs(nowMs: Long = System.currentTimeMillis()): Long =
        if (!isOnline && offlineSinceMs > 0L) (nowMs - offlineSinceMs).coerceAtLeast(0L) else 0L
}

/**
 * Monitors system network availability via [ConnectivityManager.NetworkCallback]
 * so KHIZR can restore its Gemini connection on reconnect and pause cloud wake loops
 * when offline to conserve battery.
 */
class KhizrNetworkMonitor(context: Context) {

    private val appContext = context.applicationContext
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _snapshot = MutableStateFlow(readCurrentSnapshot())
    val snapshot: StateFlow<KhizrConnectivitySnapshot> = _snapshot.asStateFlow()

    private val _isOnline = MutableStateFlow(_snapshot.value.isOnline)
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _reconnectEvents = MutableSharedFlow<Long>(extraBufferCapacity = 8)
    val reconnectEvents: SharedFlow<Long> = _reconnectEvents.asSharedFlow()

    @Volatile
    private var isRegistered = false
    private var hasSeenInitialState = false
    private var offlineStartMs = 0L
    private var reconnectCounter = 0

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            refreshNow()
        }

        override fun onLost(network: Network) {
            refreshNow()
        }

        override fun onUnavailable() {
            updateSnapshot(
                KhizrConnectivitySnapshot(
                    isOnline = false,
                    networkLabel = "Offline",
                    lastChangedAtMs = System.currentTimeMillis()
                )
            )
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            val evaluated = evaluateCapabilities(networkCapabilities)
            updateSnapshot(evaluated)
        }
    }

    fun start() {
        if (isRegistered) return
        val cm = connectivityManager ?: return
        runCatching {
            cm.registerDefaultNetworkCallback(networkCallback)
            isRegistered = true
            refreshNow()
        }.onFailure { err ->
            Log.w(TAG, "Unable to register default network callback", err)
        }
    }

    fun stop() {
        if (!isRegistered) return
        val cm = connectivityManager ?: return
        runCatching {
            cm.unregisterNetworkCallback(networkCallback)
        }.onFailure { err ->
            Log.w(TAG, "Failed unregistering default network callback", err)
        }
        isRegistered = false
    }

    fun refreshNow(): KhizrConnectivitySnapshot {
        val current = readCurrentSnapshot()
        updateSnapshot(current)
        return current
    }

    private fun readCurrentSnapshot(): KhizrConnectivitySnapshot {
        val cm = connectivityManager ?: return KhizrConnectivitySnapshot(
            isOnline = false,
            networkLabel = "Unavailable",
            lastChangedAtMs = System.currentTimeMillis()
        )
        return try {
            val active = cm.activeNetwork
            val caps = if (active != null) cm.getNetworkCapabilities(active) else null
            evaluateCapabilities(caps)
        } catch (e: SecurityException) {
            Log.w(TAG, "Missing ACCESS_NETWORK_STATE while reading activeNetwork", e)
            KhizrConnectivitySnapshot(
                isOnline = false,
                networkLabel = "Permission missing",
                lastChangedAtMs = System.currentTimeMillis()
            )
        } catch (e: Exception) {
            Log.w(TAG, "Error inspecting network capabilities", e)
            KhizrConnectivitySnapshot(
                isOnline = false,
                networkLabel = "Offline",
                lastChangedAtMs = System.currentTimeMillis()
            )
        }
    }

    private fun evaluateCapabilities(caps: NetworkCapabilities?): KhizrConnectivitySnapshot {
        if (caps == null) {
            return KhizrConnectivitySnapshot(
                isOnline = false,
                networkLabel = "Offline",
                lastChangedAtMs = System.currentTimeMillis()
            )
        }
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val isMetered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        val online = hasInternet && isValidated
        val label = when {
            !online -> if (hasInternet) "Connecting…" else "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Online"
        }
        return KhizrConnectivitySnapshot(
            isOnline = online,
            networkLabel = label,
            lastChangedAtMs = System.currentTimeMillis(),
            isMetered = isMetered
        )
    }

    @Synchronized
    private fun updateSnapshot(next: KhizrConnectivitySnapshot) {
        val wasOnline = _isOnline.value
        val now = next.lastChangedAtMs.takeIf { it > 0L } ?: System.currentTimeMillis()
        val isGenuineReconnect = hasSeenInitialState && !wasOnline && next.isOnline

        if (!next.isOnline) {
            if (offlineStartMs == 0L) {
                offlineStartMs = now
            }
        } else {
            offlineStartMs = 0L
            if (isGenuineReconnect) {
                reconnectCounter++
            }
        }
        hasSeenInitialState = true

        val enriched = next.copy(
            offlineSinceMs = offlineStartMs,
            reconnectCount = reconnectCounter
        )
        val changed = _snapshot.value.isOnline != enriched.isOnline ||
            _snapshot.value.networkLabel != enriched.networkLabel ||
            _snapshot.value.isMetered != enriched.isMetered ||
            _snapshot.value.reconnectCount != enriched.reconnectCount ||
            _snapshot.value.offlineSinceMs != enriched.offlineSinceMs
        if (changed) {
            _snapshot.value = enriched
            _isOnline.value = enriched.isOnline
        }
        if (!wasOnline && enriched.isOnline) {
            _reconnectEvents.tryEmit(enriched.lastChangedAtMs)
        }
    }
}
