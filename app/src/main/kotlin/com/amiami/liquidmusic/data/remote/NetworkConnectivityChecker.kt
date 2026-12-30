package com.amiami.liquidmusic.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

interface NetworkPolicyChecker {
    fun isOnUnmeteredWifi(): Boolean
}

class AndroidNetworkPolicyChecker(
    context: Context,
) : NetworkPolicyChecker {
    private val appContext = context.applicationContext

    override fun isOnUnmeteredWifi(): Boolean {
        val cm = appContext.getSystemService(ConnectivityManager::class.java) ?: return true
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }
}
