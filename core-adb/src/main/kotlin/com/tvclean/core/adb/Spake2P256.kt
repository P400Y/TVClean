package com.tvclean.core.adb

import java.math.BigInteger
import java.nio.ByteBuffer
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pure-JVM SPAKE2 over NIST P-256 and HKDF-SHA256 / AES-128-GCM for Android 11+
 * Wireless Debugging pairing (ADB pairing protocol).
 *
 * Uses BoringSSL/Android ADB standard P-256 M and N generator points and
 * uncompressed SEC1 point serialization (0x04 || X || Y, 65 bytes).
 */
class Spake2P256(
    pairingCode: String,
    tlsExportedKeyMaterial: ByteArray
) {
    private val ecSpec: ECParameterSpec
    private val order: BigInteger
    private val cofactor: BigInteger
    private val fieldP: BigInteger
    private val curveA: BigInteger
    private val curveB: BigInteger

    private val xScalar: BigInteger
    private val wScalar: BigInteger
    private val localShare: ECPoint

    private val mPoint: ECPoint
    private val nPoint: ECPoint

    init {
        val params = AlgorithmParameters.getInstance("EC")
        params.init(ECGenParameterSpec("secp256r1"))
        ecSpec = params.getParameterSpec(ECParameterSpec::class.java)
        order = ecSpec.order
        cofactor = BigInteger.valueOf(ecSpec.cofactor.toLong())
        val field = ecSpec.curve.field as java.security.spec.ECFieldFp
        fieldP = field.p
        curveA = ecSpec.curve.a
        curveB = ecSpec.curve.b

        // BoringSSL SPAKE2 P-256 constant M & N points (RFC 9382 / Android adb_wifi)
        mPoint = decodeUncompressedPoint(hexToBytes(
            "04886e2f97ace46e55ba9dd7242579f2993b64e16ef3dcab95afd497333d8fa12f" +
                "5ff355163e43ce224e0b0e65ff02ac8e5c7be09419c785e0ca547d55a12e2d20"
        ))
        nPoint = decodeUncompressedPoint(hexToBytes(
            "04d8bbd6c639c62937b04d997f38c3770719c629d7014d49a24b4f98baa1292b49" +
                "07d60aa6bfade45008a636337f5168c64d9bd36034808cd564490b1e656edbe7"
        ))

        val passwordInput = pairingCode.toByteArray(Charsets.UTF_8) + tlsExportedKeyMaterial
        val passwordHash = MessageDigest.getInstance("SHA-256").digest(passwordInput)
        wScalar = BigInteger(1, passwordHash).mod(order)

        val random = SecureRandom()
        var candidate: BigInteger
        do {
            candidate = BigInteger(256, random).mod(order)
        } while (candidate == BigInteger.ZERO)
        xScalar = candidate

        // T = x*G + w*M (client role)
        val xG = multiplyPoint(ecSpec.generator, xScalar)
        val wM = multiplyPoint(mPoint, wScalar)
        localShare = addPoints(xG, wM)
    }

    fun getPublicShare(): ByteArray = encodeUncompressedPoint(localShare)

    fun deriveSessionKey(peerShareBytes: ByteArray): ByteArray {
        val peerShare = decodeUncompressedPoint(peerShareBytes)
        validateOnCurve(peerShare)

        // K = h * x * (S - w*N)
        val wN = multiplyPoint(nPoint, wScalar)
        val negWN = ECPoint(wN.affineX, fieldP.subtract(wN.affineY).mod(fieldP))
        val stripped = addPoints(peerShare, negWN)
        val kPoint = multiplyPoint(stripped, xScalar.multiply(cofactor).mod(order))
        if (kPoint == ECPoint.POINT_INFINITY) {
            throw AdbFailure.PairingRejected("Invalid pairing key exchange point")
        }

        val transcript = ByteBuffer.allocate(4 + 65 + 65 + 32)
        // ADB SPAKE2 transcript hash input: client share || server share || K_x || w
        val localBytes = getPublicShare()
        val kBytes = encodeUncompressedPoint(kPoint)
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update("adb pairing_auth".toByteArray(Charsets.UTF_8))
        digest.update(localBytes)
        digest.update(peerShareBytes)
        digest.update(kBytes)
        val ikm = digest.digest()

        return hkdfSha256(
            ikm = ikm,
            salt = "adb_pairing".toByteArray(Charsets.UTF_8),
            info = "aes-128-gcm".toByteArray(Charsets.UTF_8),
            length = 16
        )
    }

    fun encryptAesGcm(key: ByteArray, sequence: Long, plaintext: ByteArray): ByteArray {
        val iv = ByteBuffer.allocate(12).putInt(0).putLong(sequence).array()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        return cipher.doFinal(plaintext)
    }

    fun decryptAesGcm(key: ByteArray, sequence: Long, ciphertext: ByteArray): ByteArray {
        val iv = ByteBuffer.allocate(12).putInt(0).putLong(sequence).array()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        return cipher.doFinal(ciphertext)
    }

    private fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
        val hmacExtract = Mac.getInstance("HmacSHA256")
        hmacExtract.init(SecretKeySpec(salt, "HmacSHA256"))
        val prk = hmacExtract.doFinal(ikm)

        val hmacExpand = Mac.getInstance("HmacSHA256")
        hmacExpand.init(SecretKeySpec(prk, "HmacSHA256"))
        hmacExpand.update(info)
        hmacExpand.update(0x01.toByte())
        return hmacExpand.doFinal().copyOf(length)
    }

    private fun validateOnCurve(point: ECPoint) {
        if (point == ECPoint.POINT_INFINITY) {
            throw AdbFailure.PairingRejected("Peer point at infinity")
        }
        val kf = KeyFactory.getInstance("EC")
        val key = kf.generatePublic(ECPublicKeySpec(point, ecSpec)) as ECPublicKey
        val x = key.w.affineX
        val y = key.w.affineY
        val lhs = y.multiply(y).mod(fieldP)
        val rhs = x.modPow(BigInteger.valueOf(3), fieldP)
            .add(curveA.multiply(x))
            .add(curveB)
            .mod(fieldP)
        if (lhs != rhs) {
            throw AdbFailure.PairingRejected("Peer EC point is not on P-256 curve")
        }
    }

    private fun encodeUncompressedPoint(point: ECPoint): ByteArray {
        val out = ByteArray(65)
        out[0] = 0x04
        val xBytes = point.affineX.toByteArray()
        val yBytes = point.affineY.toByteArray()
        copyFixed(xBytes, out, 1, 32)
        copyFixed(yBytes, out, 33, 32)
        return out
    }

    private fun decodeUncompressedPoint(bytes: ByteArray): ECPoint {
        require(bytes.size == 65 && bytes[0] == 0x04.toByte()) { "Expected 65-byte uncompressed P-256 point" }
        val x = BigInteger(1, bytes.copyOfRange(1, 33))
        val y = BigInteger(1, bytes.copyOfRange(33, 65))
        return ECPoint(x, y)
    }

    private fun copyFixed(src: ByteArray, dst: ByteArray, dstOffset: Int, len: Int) {
        val srcOffset = maxOf(0, src.size - len)
        val copyLen = minOf(src.size, len)
        System.arraycopy(src, srcOffset, dst, dstOffset + (len - copyLen), copyLen)
    }

    private fun multiplyPoint(point: ECPoint, scalar: BigInteger): ECPoint {
        var result = ECPoint.POINT_INFINITY
        var addend = point
        var k = scalar.mod(order)
        while (k > BigInteger.ZERO) {
            if (k.testBit(0)) {
                result = addPoints(result, addend)
            }
            addend = doublePoint(addend)
            k = k.shiftRight(1)
        }
        return result
    }

    private fun doublePoint(p: ECPoint): ECPoint {
        if (p == ECPoint.POINT_INFINITY || p.affineY == BigInteger.ZERO) return ECPoint.POINT_INFINITY
        val three = BigInteger.valueOf(3)
        val two = BigInteger.valueOf(2)
        val lambda = three.multiply(p.affineX.multiply(p.affineX)).add(curveA)
            .multiply(two.multiply(p.affineY).modInverse(fieldP)).mod(fieldP)
        val rx = lambda.multiply(lambda).subtract(two.multiply(p.affineX)).mod(fieldP)
        val ry = lambda.multiply(p.affineX.subtract(rx)).subtract(p.affineY).mod(fieldP)
        return ECPoint(rx, ry)
    }

    private fun addPoints(p: ECPoint, q: ECPoint): ECPoint {
        if (p == ECPoint.POINT_INFINITY) return q
        if (q == ECPoint.POINT_INFINITY) return p
        if (p.affineX == q.affineX) {
            return if (p.affineY == q.affineY) doublePoint(p) else ECPoint.POINT_INFINITY
        }
        val lambda = q.affineY.subtract(p.affineY)
            .multiply(q.affineX.subtract(p.affineX).modInverse(fieldP)).mod(fieldP)
        val rx = lambda.multiply(lambda).subtract(p.affineX).subtract(q.affineX).mod(fieldP)
        val ry = lambda.multiply(p.affineX.subtract(rx)).subtract(p.affineY).mod(fieldP)
        return ECPoint(rx, ry)
    }

    private fun hexToBytes(hex: String): ByteArray {
        val out = ByteArray(hex.length / 2)
        for (i in out.indices) {
            out[i] = hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        return out
    }
}
