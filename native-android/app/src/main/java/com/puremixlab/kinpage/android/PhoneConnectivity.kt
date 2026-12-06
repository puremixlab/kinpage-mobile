package com.puremixlab.kinpage.android

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.util.concurrent.atomic.AtomicReference

private data class DefaultNetwork(val network: Network?, val validated: Boolean? = null)

internal fun ConnectivityManager.defaultNetworkChanges(): Flow<Boolean> = callbackFlow {
    val current = AtomicReference(DefaultNetwork(activeNetwork))
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            val next = DefaultNetwork(network)
            current.set(next)
            trySend(next)
        }

        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            val previous = current.get()
            val next = DefaultNetwork(network, capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
            if (previous.network == network && current.compareAndSet(previous, next)) trySend(next)
        }

        override fun onLost(network: Network) {
            val previous = current.get()
            val next = DefaultNetwork(null)
            if (previous.network == network && current.compareAndSet(previous, next)) trySend(next)
        }
    }
    registerDefaultNetworkCallback(callback)
    trySend(current.get())
    awaitClose { unregisterNetworkCallback(callback) }
}.distinctUntilChanged().map { it.network != null }
