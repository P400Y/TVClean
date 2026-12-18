package com.tvclean.core.adb

import java.io.Closeable

/**
 * Platform-neutral ADB transport boundary.
 * Android implements this directly with java.net.Socket / javax.net.ssl.SSLSocket + NsdManager.
 * A future iOS target implements this via Network.framework (NWConnection) or an approved
 * local network bridge without rewriting protocol framing or TV management logic.
 */
interface AdbTransport : Closeable {
    val isConnected: Boolean
    val host: String
    val port: Int

    suspend fun writePacket(packet: ByteArray)
    suspend fun readBytes(count: Int): ByteArray
}

enum class PlatformSupportLevel {
    NATIVE_WIRELESS_ADB,
    RESTRICTED_BRIDGE_REQUIRED
}

data class PlatformCapabilities(
    val platformName: String,
    val supportLevel: PlatformSupportLevel,
    val supportsNativeMdnsDiscovery: Boolean,
    val supportsDirectTlsPairing: Boolean,
    val limitationSummary: String?
)

sealed class AdbFailure(
    val userTitle: String,
    val userMessage: String,
    val isRecoverable: Boolean = true
) : Exception(userMessage) {
    class InvalidAddress(detail: String) : AdbFailure(
        userTitle = "Invalid TV address",
        userMessage = detail
    )

    class PairingRejected(detail: String) : AdbFailure(
        userTitle = "Pairing failed",
        userMessage = detail
    )

    class AuthenticationRequired : AdbFailure(
        userTitle = "Authorization needed on TV",
        userMessage = "Check your television screen and confirm the 'Allow USB/Wireless debugging' prompt, then reconnect."
    )

    class ConnectionTimeout(host: String, port: Int) : AdbFailure(
        userTitle = "TV did not respond",
        userMessage = "Timed out connecting to $host:$port. Verify Wireless Debugging is still enabled and both devices share the same Wi-Fi network."
    )

    class Disconnected(detail: String) : AdbFailure(
        userTitle = "Connection lost",
        userMessage = detail
    )

    class UnsupportedCommand(command: String, reason: String) : AdbFailure(
        userTitle = "Not supported by this TV",
        userMessage = "$reason ($command)",
        isRecoverable = false
    )

    class InsufficientPrivileges(detail: String) : AdbFailure(
        userTitle = "Permission restricted on TV",
        userMessage = detail,
        isRecoverable = false
    )
}
