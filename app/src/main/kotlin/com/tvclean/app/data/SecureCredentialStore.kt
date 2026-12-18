package com.tvclean.app.data

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.tvclean.core.adb.AdbCrypto

/**
 * Persists the phone's RSA-2048 ADB identity key inside Android Keystore-backed
 * EncryptedSharedPreferences. One-time Wireless Debugging pairing codes are never saved.
 */
class SecureCredentialStore(context: Context) {
    private val masterKey = MasterKey.Builder(context.applicationContext)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val prefs = EncryptedSharedPreferences.create(
        context.applicationContext,
        "tvclean_secure_adb_keys",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun getOrCreateIdentity(): AdbCrypto {
        val priv = prefs.getString(KEY_PRIVATE, null)
        val pub = prefs.getString(KEY_PUBLIC, null)
        if (!priv.isNullOrBlank() && !pub.isNullOrBlank()) {
            return runCatching { AdbCrypto.fromEncoded(priv, pub) }
                .getOrElse { generateAndSave() }
        }
        return generateAndSave()
    }

    private fun generateAndSave(): AdbCrypto {
        val created = AdbCrypto.generate()
        prefs.edit()
            .putString(KEY_PRIVATE, created.exportPrivateKeyPkcs8())
            .putString(KEY_PUBLIC, created.exportPublicKeyX509())
            .apply()
        return created
    }

    companion object {
        private const val KEY_PRIVATE = "adb_rsa_private_pkcs8"
        private const val KEY_PUBLIC = "adb_rsa_public_x509"
    }
}
