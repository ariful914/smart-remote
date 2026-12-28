package com.example.smartremote.discovery

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.example.smartremote.model.TvDevice
import java.net.Inet4Address

class TvDiscovery(context: Context) {
    private val nsd = context.getSystemService(NsdManager::class.java)
    private val wifi = context.applicationContext.getSystemService(WifiManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private var listener: NsdManager.DiscoveryListener? = null
    private var multicast: WifiManager.MulticastLock? = null

    fun start(onDevice: (TvDevice) -> Unit, onError: (String) -> Unit) {
        stop()
        // Some phones filter multicast packets while Wi-Fi power saving is active.
        try {
            multicast = wifi?.createMulticastLock("SmartRemote:discovery")?.apply { acquire() }
        } catch (_: SecurityException) {
            // System NSD can still work without the optional lock.
        }

        val scan = object : NsdManager.DiscoveryListener {
            private val pending = ArrayDeque<NsdServiceInfo>()
            private var resolving = false

            override fun onDiscoveryStarted(type: String) = Unit
            override fun onDiscoveryStopped(type: String) = Unit
            override fun onStopDiscoveryFailed(type: String, error: Int) = Unit
            override fun onServiceLost(service: NsdServiceInfo) = Unit

            override fun onStartDiscoveryFailed(type: String, error: Int) {
                main.post {
                    if (listener === this) {
                        stop()
                        onError("Discovery failed ($error). Try the TV IP address.")
                    }
                }
            }

            override fun onServiceFound(service: NsdServiceInfo) {
                main.post {
                    if (listener !== this) return@post
                    pending.addLast(service)
                    resolveNext()
                }
            }

            // Older NSD implementations allow only one outstanding resolve.
            @Suppress("DEPRECATION")
            private fun resolveNext() {
                if (listener !== this || resolving) return
                val next = pending.removeFirstOrNull() ?: return
                resolving = true
                val owner = this
                val callback = object : NsdManager.ResolveListener {
                    override fun onResolveFailed(info: NsdServiceInfo, error: Int) {
                        main.post {
                            if (listener !== owner) return@post
                            onError("Could not resolve ${info.serviceName} ($error)")
                            resolving = false
                            resolveNext()
                        }
                    }

                    override fun onServiceResolved(info: NsdServiceInfo) {
                        main.post {
                            if (listener !== owner) return@post
                            val addresses = if (Build.VERSION.SDK_INT >= 34) info.hostAddresses
                                else listOfNotNull(info.host)
                            val address = addresses.firstOrNull { it is Inet4Address }
                                ?: addresses.firstOrNull()
                            address?.hostAddress?.let { host ->
                                onDevice(TvDevice(info.serviceName, host,
                                    info.port.takeIf { it in 1..65535 } ?: 6466,
                                    if (Build.VERSION.SDK_INT >= 33) info.network else null))
                            }
                            resolving = false
                            resolveNext()
                        }
                    }
                }
                try {
                    nsd.resolveService(next, callback)
                } catch (_: RuntimeException) {
                    callback.onResolveFailed(next, NsdManager.FAILURE_INTERNAL_ERROR)
                }
            }
        }
        listener = scan
        try {
            nsd.discoverServices("_androidtvremote2._tcp.", NsdManager.PROTOCOL_DNS_SD, scan)
        } catch (e: RuntimeException) {
            stop()
            throw e
        }
    }

    fun stop() {
        val active = listener
        listener = null
        try {
            if (active != null) nsd.stopServiceDiscovery(active)
        } catch (_: IllegalArgumentException) {
            // Android already unregistered the failed scan.
        } finally {
            multicast?.release()
            multicast = null
        }
    }
}
