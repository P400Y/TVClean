package com.tvclean.core.adb

import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.PublicKey
import java.security.Signature
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/**
 * Generates, serializes, and signs ADB RSA-2048 identity keys using Android's
 * 524-byte RSAPublicKey binary layout (adb/crypto/rsa_2048_key.cpp).
 */
class AdbCrypto(val keyPair: KeyPair) {

    fun signToken(token: ByteArray): ByteArray {
        val signature = Signature.getInstance("SHA1withRSA")
        signature.initSign(keyPair.private)
        signature.update(token)
        return signature.sign()
    }

    /**
     * Encodes the RSA-2048 public key into ADB's Base64 struct format:
     * struct RSAPublicKey {
     *   uint32_t len;           // 64 words (2048 bits)
     *   uint32_t n0inv;         // -1 / n[0] mod 2^32
     *   uint32_t n[64];         // modulus in little-endian 32-bit words
     *   uint32_t rr[64];        // R^2 mod N in little-endian 32-bit words
     *   uint32_t exponent;      // 65537
     * }
     */
    fun encodedAdbPublicKey(userLabel: String = "tvclean@android"): ByteArray {
        val rsaPub = keyPair.public as RSAPublicKey
        val n = rsaPub.modulus
        val keySizeWords = 64
        val wordBase = BigInteger.ONE.shiftLeft(32)

        val r = BigInteger.ONE.shiftLeft(keySizeWords * 32)
        val rr = r.multiply(r).mod(n)
        val n0inv = n.mod(wordBase).modInverse(wordBase).negate().mod(wordBase)

        val buf = ByteBuffer.allocate(524).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(keySizeWords)
        buf.putInt(n0inv.toInt())
        writeBigIntWords(buf, n, keySizeWords)
        writeBigIntWords(buf, rr, keySizeWords)
        buf.putInt(rsaPub.publicExponent.toInt())

        val b64 = Base64.getEncoder().encodeToString(buf.array())
        return "$b64 $userLabel\u0000".toByteArray(Charsets.UTF_8)
    }

    fun exportPrivateKeyPkcs8(): String = Base64.getEncoder().encodeToString(keyPair.private.encoded)
    fun exportPublicKeyX509(): String = Base64.getEncoder().encodeToString(keyPair.public.encoded)

    private fun writeBigIntWords(buf: ByteBuffer, value: BigInteger, words: Int) {
        var rem = value
        val mask = BigInteger.valueOf(0xFFFFFFFFL)
        for (i in 0 until words) {
            buf.putInt(rem.and(mask).toInt())
            rem = rem.shiftRight(32)
        }
    }

    companion object {
        fun generate(): AdbCrypto {
            val gen = KeyPairGenerator.getInstance("RSA")
            gen.initialize(2048)
            return AdbCrypto(gen.generateKeyPair())
        }

        fun fromEncoded(privatePkcs8Base64: String, publicX509Base64: String): AdbCrypto {
            val kf = KeyFactory.getInstance("RSA")
            val priv: PrivateKey = kf.generatePrivate(
                PKCS8EncodedKeySpec(Base64.getDecoder().decode(privatePkcs8Base64))
            )
            val pub: PublicKey = kf.generatePublic(
                X509EncodedKeySpec(Base64.getDecoder().decode(publicX509Base64))
            )
            return AdbCrypto(KeyPair(pub, priv))
        }
    }
}
