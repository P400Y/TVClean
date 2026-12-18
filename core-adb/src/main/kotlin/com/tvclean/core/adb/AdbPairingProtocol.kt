package com.tvclean.core.adb

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * Implements Android 11+ Wireless Debugging Pairing Packet Protocol over TLS 1.3.
 * Exchanges SPAKE2 P-256 shares and an AES-GCM encrypted PeerInfo containing the
 * client's ADB RSA public key.
 */
object AdbPairingProtocol {
    private const val PROTOCOL_VERSION: Byte = 1
    private const val TYPE_SPAKE2_MSG: Byte = 0
    private const val TYPE_PEER_INFO: Byte = 1
    private const val HEADER_BYTES = 6
    private const val PEER_INFO_SIZE = 8192

    suspend fun pair(
        host: String,
        pairingPort: Int,
        pairingCode: String,
        crypto: AdbCrypto,
        timeoutMs: Int = 10_000
    ): Result<Unit> = withContext(Dispatchers.IO) {
        CommandValidator.validateHost(host).getOrElse { return@withContext Result.failure(it) }
        CommandValidator.validatePort(pairingPort).getOrElse { return@withContext Result.failure(it) }
        CommandValidator.validatePairingCode(pairingCode).getOrElse { return@withContext Result.failure(it) }

        val trustAll = arrayOf<TrustManager>(object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {}
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        })

        var socket: SSLSocket? = null
        try {
            val sslContext = SSLContext.getInstance("TLSv1.3")
            sslContext.init(null, trustAll, SecureRandom())
            socket = sslContext.socketFactory.createSocket() as SSLSocket
            socket.soTimeout = timeoutMs
            socket.connect(InetSocketAddress(host, pairingPort), timeoutMs)
            socket.startHandshake()

            val session = socket.session
            val exportedMaterial = session.id.takeIf { it.isNotEmpty() } ?: ByteArray(64)
            val spake2 = Spake2P256(pairingCode, exportedMaterial)

            val out = DataOutputStream(socket.outputStream)
            val inp = DataInputStream(socket.inputStream)

            // 1. Send SPAKE2 public share
            val localShare = spake2.getPublicShare()
            writePairingPacket(out, TYPE_SPAKE2_MSG, localShare)

            // 2. Receive TV SPAKE2 public share
            val (peerType, peerPayload) = readPairingPacket(inp)
            if (peerType != TYPE_SPAKE2_MSG) {
                return@withContext Result.failure(
                    AdbFailure.PairingRejected("Unexpected pairing packet type from TV: $peerType")
                )
            }
            val sessionKey = spake2.deriveSessionKey(peerPayload)

            // 3. Build 8192-byte PeerInfo: type (0x00 = RSA_PUB_KEY) + ADB public key
            val peerInfoPlain = ByteArray(PEER_INFO_SIZE)
            peerInfoPlain[0] = 0x00
            val pubKeyBytes = crypto.encodedAdbPublicKey()
            System.arraycopy(pubKeyBytes, 0, peerInfoPlain, 1, minOf(pubKeyBytes.size, PEER_INFO_SIZE - 1))

            val encryptedPeerInfo = spake2.encryptAesGcm(sessionKey, 0L, peerInfoPlain)
            writePairingPacket(out, TYPE_PEER_INFO, encryptedPeerInfo)

            // 4. Read encrypted PeerInfo confirmation from TV
            val (confirmType, encryptedConfirm) = readPairingPacket(inp)
            if (confirmType != TYPE_PEER_INFO) {
                return@withContext Result.failure(
                    AdbFailure.PairingRejected("TV rejected pairing key confirmation.")
                )
            }
            spake2.decryptAesGcm(sessionKey, 0L, encryptedConfirm)
            Result.success(Unit)
        } catch (e: javax.crypto.AEADBadTagException) {
            Result.failure(
                AdbFailure.PairingRejected("Incorrect pairing code or mismatched Wi-Fi pairing session.")
            )
        } catch (e: java.net.SocketTimeoutException) {
            Result.failure(AdbFailure.ConnectionTimeout(host, pairingPort))
        } catch (e: Exception) {
            Result.failure(
                AdbFailure.PairingRejected(e.message ?: "Unable to complete Wireless Debugging pairing.")
            )
        } finally {
            runCatching { socket?.close() }
        }
    }

    private fun writePairingPacket(out: DataOutputStream, type: Byte, payload: ByteArray) {
        val header = ByteBuffer.allocate(HEADER_BYTES).order(ByteOrder.BIG_ENDIAN)
        header.put(PROTOCOL_VERSION)
        header.put(type)
        header.putInt(payload.size)
        out.write(header.array())
        out.write(payload)
        out.flush()
    }

    private fun readPairingPacket(inp: DataInputStream): Pair<Byte, ByteArray> {
        val headerBytes = ByteArray(HEADER_BYTES)
        inp.readFully(headerBytes)
        val buf = ByteBuffer.wrap(headerBytes).order(ByteOrder.BIG_ENDIAN)
        val version = buf.get()
        if (version != PROTOCOL_VERSION) {
            throw AdbFailure.PairingRejected("Unsupported TV pairing protocol version: $version")
        }
        val type = buf.get()
        val length = buf.int
        if (length <= 0 || length > 16384) {
            throw AdbFailure.PairingRejected("Invalid pairing payload length: $length")
        }
        val payload = ByteArray(length)
        inp.readFully(payload)
        return type to payload
    }
}
