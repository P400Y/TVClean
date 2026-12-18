package com.tvclean.app.adb

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import com.tvclean.core.adb.AdbFailure
import com.tvclean.core.adb.AdbTransport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket

class AndroidTcpTransport private constructor(
    private val socket: Socket,
    override val host: String,
    override val port: Int
) : AdbTransport {

    private val input = DataInputStream(socket.getInputStream())
    private val output: OutputStream = socket.getOutputStream()

    override val isConnected: Boolean
        get() = socket.isConnected && !socket.isClosed

    override suspend fun writePacket(packet: ByteArray) = withContext(Dispatchers.IO) {
        output.write(packet)
        output.flush()
    }

    override suspend fun readBytes(count: Int): ByteArray = withContext(Dispatchers.IO) {
        val buffer = ByteArray(count)
        input.readFully(buffer)
        buffer
    }

    override fun close() {
        runCatching { socket.close() }
    }

    companion object {
        suspend fun open(host: String, port: Int, timeoutMs: Int = 8_000): Result<AndroidTcpTransport> =
            withContext(Dispatchers.IO) {
                try {
                    val sock = Socket()
                    sock.tcpNoDelay = true
                    sock.soTimeout = 30_000
                    sock.connect(InetSocketAddress(host, port), timeoutMs)
                    Result.success(AndroidTcpTransport(sock, host, port))
                } catch (_: java.net.SocketTimeoutException) {
                    Result.failure(AdbFailure.ConnectionTimeout(host, port))
                } catch (e: Exception) {
                    Result.failure(
                        AdbFailure.Disconnected(e.message ?: "Unable to open TCP connection to $host:$port")
                    )
                }
            }
    }
}

data class DiscoveredTvService(
    val serviceName: String,
    val host: String,
    val port: Int,
    val isPairingService: Boolean
)

class NsdDiscoveryManager(context: Context) {
    private val appContext = context.applicationContext
    private val nsdManager = appContext.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val wifiManager = appContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

    fun discoverServices(pairing: Boolean): Flow<DiscoveredTvService> = callbackFlow {
        val serviceType = if (pairing) "_adb-tls-pairing._tcp." else "_adb-tls-connect._tcp."
        val multicastLock = wifiManager.createMulticastLock("tvclean-nsd").apply {
            setReferenceCounted(false)
            acquire()
        }

        val listener = object : NsdManager.DiscoveryListener {
            override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) {
                close()
            }

            override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) {}
            override fun onDiscoveryStarted(serviceType: String?) {}
            override fun onDiscoveryStopped(serviceType: String?) {}

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                @Suppress("DEPRECATION")
                nsdManager.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(info: NsdServiceInfo?, errorCode: Int) {}
                    override fun onServiceResolved(resolved: NsdServiceInfo) {
                        val hostAddress = resolved.host?.hostAddress ?: return
                        trySend(
                            DiscoveredTvService(
                                serviceName = resolved.serviceName,
                                host = hostAddress,
                                port = resolved.port,
                                isPairingService = pairing
                            )
                        )
                    }
                })
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {}
        }

        nsdManager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
        awaitClose {
            runCatching { nsdManager.stopServiceDiscovery(listener) }
            runCatching { if (multicastLock.isHeld) multicastLock.release() }
        }
    }
}
