package com.example.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class QueuedOnlineAction(
    val id: String,
    val type: String,
    val label: String,
    val projectId: String,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Monitors real device network connectivity using Android ConnectivityManager
 * and manages an offline action queue for cloud sync requests when internet is unavailable.
 */
class NetworkMonitor(context: Context) {
    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _isOnline = MutableStateFlow(checkCurrentConnectivity())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _forceOfflineMode = MutableStateFlow(false)
    val forceOfflineMode: StateFlow<Boolean> = _forceOfflineMode.asStateFlow()

    private val _pendingQueue = MutableStateFlow<List<QueuedOnlineAction>>(emptyList())
    val pendingQueue: StateFlow<List<QueuedOnlineAction>> = _pendingQueue.asStateFlow()

    val isEffectivelyOnline: Boolean
        get() = _isOnline.value && !_forceOfflineMode.value

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _isOnline.value = checkCurrentConnectivity()
        }

        override fun onLost(network: Network) {
            _isOnline.value = checkCurrentConnectivity()
        }

        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            _isOnline.value = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
    }

    init {
        runCatching {
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            connectivityManager?.registerNetworkCallback(req, networkCallback)
        }
    }

    fun checkCurrentConnectivity(): Boolean {
        val cm = connectivityManager ?: return false
        return runCatching {
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
        }.getOrDefault(false)
    }

    fun setForceOfflineMode(offline: Boolean) {
        _forceOfflineMode.value = offline
    }

    fun enqueueOfflineAction(action: QueuedOnlineAction) {
        val current = _pendingQueue.value
        if (current.none { it.type == action.type && it.projectId == action.projectId }) {
            _pendingQueue.value = current + action
        }
    }

    fun removeQueuedAction(id: String) {
        _pendingQueue.value = _pendingQueue.value.filterNot { it.id == id }
    }

    fun clearQueue() {
        _pendingQueue.value = emptyList()
    }
}
