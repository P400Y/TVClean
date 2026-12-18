package com.tvclean.core.adb

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class AdbProtocolTest {
    @Test
    fun packetEncodeDecodeRoundTripPreservesHeaderAndChecksum() {
        val payload = "shell:getprop ro.product.model\u0000".toByteArray(Charsets.UTF_8)
        val encoded = AdbProtocol.encode(AdbProtocol.A_OPEN, 7, 0, payload)
        val headerBytes = encoded.copyOfRange(0, AdbProtocol.HEADER_SIZE)
        val decoded = AdbProtocol.decodeHeader(headerBytes)

        assertEquals(AdbProtocol.A_OPEN, decoded.command)
        assertEquals(7, decoded.arg0)
        assertEquals(0, decoded.arg1)
        assertEquals(payload.size, decoded.length)
        assertEquals(AdbProtocol.checksum(payload), decoded.checksum)
        assertArrayEquals(payload, encoded.copyOfRange(AdbProtocol.HEADER_SIZE, encoded.size))
    }

    @Test
    fun rsa2048KeyEncodesToAndroid524ByteStruct() {
        val crypto = AdbCrypto.generate()
        val encoded = crypto.encodedAdbPublicKey("test@tvclean").toString(Charsets.UTF_8)
        val b64Part = encoded.substringBefore(' ')
        val rawStruct = Base64.getDecoder().decode(b64Part)
        assertEquals(524, rawStruct.size)
        assertTrue(encoded.endsWith(" test@tvclean\u0000"))
    }
}
