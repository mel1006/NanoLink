package com.example.nanolink.canvas

import android.content.Context
import android.net.Network
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import com.example.nanolink.domain.DiscoveredController
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate

internal class CanvasDiscovery(private val context: Context) {
    fun discover(): Flow<List<DiscoveredController>> = callbackFlow {
        trySend(emptyList())
        val manager = context.getSystemService(NsdManager::class.java)
        if (manager == null || !CanvasLanAccess.isGranted(context)) {
            close()
            return@callbackFlow
        }

        // All listener state, including cleanup, is confined to the main executor.
        val executor = context.mainExecutor
        val callbacks = mutableMapOf<ServiceKey, NsdManager.ServiceInfoCallback>()
        val devices = mutableMapOf<ServiceKey, DiscoveredController>()
        var running = false

        fun publish() {
            trySend(devices.values.distinctBy { it.host }.sortedWith(compareBy({ it.name }, { it.host })))
        }

        fun removeDevice(key: ServiceKey) {
            if (devices.remove(key) != null) publish()
        }

        fun unregister(callback: NsdManager.ServiceInfoCallback) {
            // Android can already have removed the callback after a discovery failure.
            runCatching { manager.unregisterServiceInfoCallback(callback) }
        }

        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) = Unit

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                running = false
                close()
            }

            override fun onDiscoveryStopped(serviceType: String) {
                running = false
                close()
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                running = false
                close()
            }

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (!running) return
                val key = ServiceKey(serviceInfo.serviceName, serviceInfo.network)
                if (key in callbacks) return
                val callback = object : NsdManager.ServiceInfoCallback {
                    override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {
                        if (callbacks[key] === this) callbacks.remove(key)
                    }

                    override fun onServiceInfoCallbackUnregistered() {
                        if (callbacks[key] === this) {
                            callbacks.remove(key)
                            removeDevice(key)
                        }
                    }

                    override fun onServiceLost() {
                        if (callbacks[key] === this) removeDevice(key)
                    }

                    override fun onServiceUpdated(serviceInfo: NsdServiceInfo) {
                        if (callbacks[key] !== this) return
                        val device = candidate(serviceInfo)
                        if (device == null) {
                            removeDevice(key)
                        } else {
                            devices[key] = device
                            publish()
                        }
                    }
                }
                callbacks[key] = callback
                try {
                    manager.registerServiceInfoCallback(serviceInfo, executor, callback)
                } catch (_: IllegalArgumentException) {
                    callbacks.remove(key)
                } catch (_: SecurityException) {
                    callbacks.remove(key)
                    close()
                }
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                val key = ServiceKey(serviceInfo.serviceName, serviceInfo.network)
                callbacks.remove(key)?.let(::unregister)
                removeDevice(key)
            }
        }

        executor.execute {
            try {
                manager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, null as Network?, executor, listener)
                running = true
            } catch (_: IllegalArgumentException) {
                close()
            } catch (_: SecurityException) {
                close()
            }
        }

        awaitClose {
            executor.execute {
                callbacks.values.forEach(::unregister)
                callbacks.clear()
                if (running) {
                    running = false
                    runCatching { manager.stopServiceDiscovery(listener) }
                }
            }
        }
    }.conflate()

    private fun candidate(info: NsdServiceInfo): DiscoveredController? {
        if (info.port != CANVAS_PORT) return null
        val model = info.attributes["md"]?.decodeToString()
        if (model != null && model != "NL29") return null
        val hosts = info.hostAddresses.mapNotNull { it.hostAddress?.let(::localCanvasHost) }
        val host = hosts.firstOrNull { ':' !in it } ?: hosts.firstOrNull() ?: return null
        return DiscoveredController(host, info.serviceName, CANVAS_PORT)
    }

    private data class ServiceKey(val name: String, val network: Network?)

    private companion object {
        const val SERVICE_TYPE = "_nanoleafapi._tcp"
    }
}
