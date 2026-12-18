package com.tvclean.core.adb

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Standard ADB wire protocol constants and packet encoder/decoder.
 * Reference: Android system/core/adb/protocol.txt
 */
object AdbProtocol {
    const val A_SYNC = 0x434e5953
    const val A_CNXN = 0x4e584e43
    const val A_OPEN = 0x4e45504f
    const val A_OKAY = 0x59414b4f
    const val A_CLSE = 0x45534c43
    const val A_WRTE = 0x45545257
    const val A_AUTH = 0x48545541

    const val A_VERSION = 0x01000001
    const val MAX_PAYLOAD = 1024 * 1024

    const val AUTH_TOKEN = 1
    const val AUTH_SIGNATURE = 2
    const val AUTH_RSAPUBLICKEY = 3

    const val HEADER_SIZE = 24

    data class AdbPacket(
        val command: Int,
        val arg0: Int,
        val arg1: Int,
        val payload: ByteArray
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is AdbPacket) return false
            return command == other.command &&
                arg0 == other.arg0 &&
                arg1 == other.arg1 &&
                payload.contentEquals(other.payload)
        }

        override fun hashCode(): Int {
            var result = command
            result = 31 * result + arg0
            result = 31 * result + arg1
            result = 31 * result + payload.contentHashCode()
            return result
        }
    }

    fun checksum(payload: ByteArray): Int {
        var sum = 0
        for (b in payload) {
            sum += (b.toInt() and 0xFF)
        }
        return sum
    }

    fun encode(command: Int, arg0: Int, arg1: Int, payload: ByteArray = ByteArray(0)): ByteArray {
        if (RustCoreBridge.isNativeLoaded) {
            val encoded = RustCoreBridge.nativeEncodePacket(command, arg0, arg1, payload)
            if (encoded.size == HEADER_SIZE + payload.size) {
                return encoded
            }
        }
        val header = ByteBuffer.allocate(HEADER_SIZE + payload.size).order(ByteOrder.LITTLE_ENDIAN)
        header.putInt(command)
        header.putInt(arg0)
        header.putInt(arg1)
        header.putInt(payload.size)
        header.putInt(checksum(payload))
        header.putInt(command xor -1)
        if (payload.isNotEmpty()) {
            header.put(payload)
        }
        return header.array()
    }

    fun decodeHeader(headerBytes: ByteArray): Header {
        require(headerBytes.size == HEADER_SIZE) { "ADB header must be 24 bytes" }
        if (RustCoreBridge.isNativeLoaded) {
            val decoded = RustCoreBridge.nativeDecodeHeader(headerBytes)
            if (decoded.size == 6) {
                if (decoded[0] == 1) {
                    return Header(decoded[1], decoded[2], decoded[3], decoded[4], decoded[5])
                }
                throw AdbFailure.Disconnected("Corrupt or oversized ADB frame rejected by Rust core")
            }
        }
        val buf = ByteBuffer.wrap(headerBytes).order(ByteOrder.LITTLE_ENDIAN)
        val cmd = buf.int
        val arg0 = buf.int
        val arg1 = buf.int
        val length = buf.int
        val crc = buf.int
        val magic = buf.int
        if ((cmd xor -1) != magic) {
            throw AdbFailure.Disconnected("Corrupt ADB frame magic: expected ${(cmd xor -1)}, got $magic")
        }
        if (length < 0 || length > MAX_PAYLOAD) {
            throw AdbFailure.Disconnected("Invalid ADB payload size: $length")
        }
        return Header(cmd, arg0, arg1, length, crc)
    }

    data class Header(
        val command: Int,
        val arg0: Int,
        val arg1: Int,
        val length: Int,
        val checksum: Int
    )
}
