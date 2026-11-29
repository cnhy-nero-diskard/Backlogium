package com.example.backlogium.data.agent

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.inject.Inject
import kotlin.coroutines.resume

internal class AgentDiscovery @Inject constructor(@ApplicationContext context: Context) {
    private val manager = context.getSystemService(NsdManager::class.java)

    @Suppress("DEPRECATION")
    fun discover(): Flow<DesktopCandidate> = callbackFlow {
        val found = Channel<NsdServiceInfo>(Channel.BUFFERED)
        // Android 13 only allows one resolution at a time.
        launch {
            for (service in found) {
                val info = manager.resolve(service) ?: continue
                val id = info.attributes["id"]?.toString(Charsets.UTF_8)?.takeIf { it.isAgentHex(32) }
                    ?: continue
                if (info.port !in 1..65535) continue
                val name = info.attributes["name"]?.toString(Charsets.UTF_8)?.trim()
                    ?.takeUnless { it.any(Char::isISOControl) }.orEmpty()
                val hosts = if (Build.VERSION.SDK_INT >= 34) info.hostAddresses else listOfNotNull(info.host)
                hosts.forEach { host ->
                    val address = host.hostAddress ?: return@forEach
                    if (host.isLinkLocalAddress && ':' in address) return@forEach
                    trySend(DesktopCandidate(AgentAddress(address, info.port), id, name))
                }
            }
        }
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(type: String) = Unit
            override fun onDiscoveryStopped(type: String) { close() }
            override fun onServiceLost(service: NsdServiceInfo) = Unit
            override fun onServiceFound(service: NsdServiceInfo) { found.trySend(service) }
            override fun onStartDiscoveryFailed(type: String, code: Int) { close() }
            override fun onStopDiscoveryFailed(type: String, code: Int) { close() }
        }
        try {
            manager.discoverServices("_backlogium._tcp.", NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (failure: RuntimeException) {
            close(failure)
        }
        awaitClose {
            found.close()
            runCatching { manager.stopServiceDiscovery(listener) }
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun NsdManager.resolve(service: NsdServiceInfo): NsdServiceInfo? =
        suspendCancellableCoroutine { continuation ->
            val listener = object : NsdManager.ResolveListener {
                override fun onResolveFailed(service: NsdServiceInfo, code: Int) = continuation.resume(null)
                override fun onServiceResolved(service: NsdServiceInfo) = continuation.resume(service)
            }
            try {
                resolveService(service, listener)
                continuation.invokeOnCancellation {
                    if (Build.VERSION.SDK_INT >= 34) runCatching { stopServiceResolution(listener) }
                }
            } catch (_: RuntimeException) {
                continuation.resume(null)
            }
        }
}
