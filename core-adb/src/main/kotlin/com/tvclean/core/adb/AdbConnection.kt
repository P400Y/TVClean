package com.tvclean.core.adb

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicInteger

/**
 * Authenticated ADB TCP connection supporting CNXN/AUTH handshake and multiplexed
 * shell: stream execution.
 */
class AdbConnection(
    private val transport: AdbTransport,
    private val crypto: AdbCrypto
) {
    private val ioMutex = Mutex()
    private val nextLocalStreamId = AtomicInteger(1)
    private var maxPayload = 256 * 1024

    var remoteSystemBanner: String = ""
        private set

    val isConnected: Boolean
        get() = transport.isConnected

    suspend fun connect(timeoutPromptWaitMs: Int = 15_000): Result<String> = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            try {
                val cnxnBanner = "host::features=shell_v2,cmd,stat_v2\u0000".toByteArray(Charsets.UTF_8)
                transport.writePacket(
                    AdbProtocol.encode(AdbProtocol.A_CNXN, AdbProtocol.A_VERSION, AdbProtocol.MAX_PAYLOAD, cnxnBanner)
                )

                var sentPublicKey = false
                while (true) {
                    val packet = readPacket()
                    when (packet.command) {
                        AdbProtocol.A_CNXN -> {
                            maxPayload = minOf(packet.arg1, AdbProtocol.MAX_PAYLOAD)
                            remoteSystemBanner = packet.payload.toString(Charsets.UTF_8).trimEnd('\u0000')
                            return@withContext Result.success(remoteSystemBanner)
                        }
                        AdbProtocol.A_AUTH -> {
                            if (packet.arg0 != AdbProtocol.AUTH_TOKEN) {
                                return@withContext Result.failure(
                                    AdbFailure.Disconnected("Unexpected ADB AUTH phase ${packet.arg0}")
                                )
                            }
                            if (!sentPublicKey) {
                                val signature = crypto.signToken(packet.payload)
                                transport.writePacket(
                                    AdbProtocol.encode(AdbProtocol.A_AUTH, AdbProtocol.AUTH_SIGNATURE, 0, signature)
                                )
                                sentPublicKey = true
                            } else {
                                val pubKey = crypto.encodedAdbPublicKey()
                                transport.writePacket(
                                    AdbProtocol.encode(AdbProtocol.A_AUTH, AdbProtocol.AUTH_RSAPUBLICKEY, 0, pubKey)
                                )
                            }
                        }
                        else -> {
                            return@withContext Result.failure(
                                AdbFailure.Disconnected("Unexpected ADB handshake frame: 0x${packet.command.toString(16)}")
                            )
                        }
                    }
                }
                @Suppress("UNREACHABLE_CODE")
                Result.failure(AdbFailure.AuthenticationRequired())
            } catch (e: AdbFailure) {
                Result.failure(e)
            } catch (e: Exception) {
                Result.failure(
                    AdbFailure.Disconnected(e.message ?: "ADB connection closed during handshake")
                )
            }
        }
    }

    /**
     * Executes a validated ADB shell command over an OPEN/WRTE/CLSE stream.
     * Enforces CommandValidator allowlisting before opening any stream.
     */
    suspend fun executeShell(validatedCommand: CommandValidator.ValidatedCommand): Result<String> =
        withContext(Dispatchers.IO) {
            ioMutex.withLock {
                if (!transport.isConnected) {
                    return@withContext Result.failure(
                        AdbFailure.Disconnected("No active connection to television.")
                    )
                }
                val localId = nextLocalStreamId.getAndIncrement()
                val destination = "shell:${validatedCommand.command}\u0000".toByteArray(Charsets.UTF_8)

                try {
                    transport.writePacket(AdbProtocol.encode(AdbProtocol.A_OPEN, localId, 0, destination))
                    val output = ByteArrayOutputStream()
                    var remoteId = 0

                    while (true) {
                        val packet = readPacket()
                        when (packet.command) {
                            AdbProtocol.A_OKAY -> {
                                if (packet.arg1 == localId) {
                                    remoteId = packet.arg0
                                }
                            }
                            AdbProtocol.A_WRTE -> {
                                if (packet.arg1 == localId) {
                                    if (remoteId == 0) remoteId = packet.arg0
                                    output.write(packet.payload)
                                    transport.writePacket(
                                        AdbProtocol.encode(AdbProtocol.A_OKAY, localId, remoteId)
                                    )
                                }
                            }
                            AdbProtocol.A_CLSE -> {
                                if (packet.arg1 == localId) {
                                    transport.writePacket(
                                        AdbProtocol.encode(AdbProtocol.A_CLSE, localId, packet.arg0)
                                    )
                                    break
                                }
                            }
                        }
                    }

                    val text = output.toString(Charsets.UTF_8.name())
                    if (text.contains("SecurityException") || text.contains("Permission Denial")) {
                        return@withContext Result.failure(
                            AdbFailure.InsufficientPrivileges(text.trim())
                        )
                    }
                    Result.success(text)
                } catch (e: AdbFailure) {
                    Result.failure(e)
                } catch (e: Exception) {
                    Result.failure(
                        AdbFailure.Disconnected(e.message ?: "TV disconnected while running command.")
                    )
                }
            }
        }

    fun close() {
        runCatching { transport.close() }
    }

    private suspend fun readPacket(): AdbProtocol.AdbPacket {
        val headerBytes = transport.readBytes(AdbProtocol.HEADER_SIZE)
        val header = AdbProtocol.decodeHeader(headerBytes)
        val payload = if (header.length > 0) transport.readBytes(header.length) else ByteArray(0)
        if (AdbProtocol.checksum(payload) != header.checksum) {
            throw AdbFailure.Disconnected("ADB payload checksum mismatch")
        }
        return AdbProtocol.AdbPacket(header.command, header.arg0, header.arg1, payload)
    }
}
