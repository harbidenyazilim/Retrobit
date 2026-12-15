package com.retrobit.app.ui.screens

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.io.Closeable
import java.net.Inet4Address

data class DiscoveredPhonePadHost(
    val serviceName: String,
    val hostAddress: String,
    val port: Int
)

/**
 * Zero-config local network discovery via Android NsdManager (mDNS `_retrobit-pad._udp.`) so
 * PhonePad clients automatically list nearby Retrobit TVs/tablets on the same Wi-Fi network.
 */
internal object PhonePadDiscovery {
    const val SERVICE_TYPE = "_retrobit-pad._udp."
    private const val TAG = "PhonePadNsd"

    class Advertiser(context: Context, displayName: String, port: Int = PhonePadLan.PORT) : Closeable {
        private val nsd = context.applicationContext.getSystemService(NsdManager::class.java)
        @Volatile private var registered = false
        private val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {
                registered = true
                Log.i(TAG, "advertised=${info.serviceName}")
            }
            override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) {
                Log.w(TAG, "register_failed=$errorCode")
            }
            override fun onServiceUnregistered(info: NsdServiceInfo) {
                registered = false
            }
            override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) = Unit
        }

        init {
            runCatching {
                val info = NsdServiceInfo().apply {
                    serviceName = displayName.ifBlank { "Retrobit TV" }.take(32)
                    serviceType = SERVICE_TYPE
                    setPort(port)
                }
                nsd?.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
            }
        }

        override fun close() {
            if (registered) {
                runCatching { nsd?.unregisterService(listener) }
                registered = false
            }
        }
    }

    class Browser(
        context: Context,
        private val onHostsChanged: (List<DiscoveredPhonePadHost>) -> Unit
    ) : Closeable {
        private val nsd = context.applicationContext.getSystemService(NsdManager::class.java)
        private val main = Handler(Looper.getMainLooper())
        private val found = linkedMapOf<String, DiscoveredPhonePadHost>()
        @Volatile private var active = false

        private val discoveryListener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) { active = true }
            override fun onServiceFound(service: NsdServiceInfo) {
                if (!service.serviceType.contains("retrobit-pad")) return
                resolve(service)
            }
            override fun onServiceLost(service: NsdServiceInfo) {
                synchronized(found) { found.remove(service.serviceName) }
                publish()
            }
            override fun onDiscoveryStopped(serviceType: String) { active = false }
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                Log.w(TAG, "start_discovery_failed=$errorCode")
                active = false
            }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) { active = false }
        }

        init {
            runCatching {
                nsd?.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discoveryListener)
            }
        }

        @Suppress("DEPRECATION")
        private fun resolve(service: NsdServiceInfo) {
            runCatching {
                nsd?.resolveService(service, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) = Unit
                    override fun onServiceResolved(info: NsdServiceInfo) {
                        val addr = if (Build.VERSION.SDK_INT >= 34) {
                            info.hostAddresses.firstOrNull { it is Inet4Address }?.hostAddress
                                ?: info.host?.hostAddress
                        } else {
                            info.host?.hostAddress
                        } ?: return
                        if (addr.startsWith("127.")) return
                        val host = DiscoveredPhonePadHost(
                            serviceName = info.serviceName,
                            hostAddress = addr,
                            port = info.port
                        )
                        synchronized(found) { found[host.serviceName] = host }
                        publish()
                    }
                })
            }
        }

        private fun publish() {
            val snapshot = synchronized(found) { found.values.toList() }
            main.post { onHostsChanged(snapshot) }
        }

        override fun close() {
            if (active) {
                runCatching { nsd?.stopServiceDiscovery(discoveryListener) }
                active = false
            }
        }
    }
}
