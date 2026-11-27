package com.example.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Encrypts proxy credentials locally using Android Keystore AES-256-GCM
 * and supports passphrase-encrypted backup files.
 */
object CredentialCryptoManager {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "zexan_proxy_cred_key_v1"
    private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_LENGTH_BITS = 128
    private const val GCM_IV_LENGTH_BYTES = 12
    private const val PREFIX_V1 = "ENCv1:"

    private const val BACKUP_PREFIX = "ZEXAN_ENC_V1:"
    private const val PBKDF2_ITERATIONS = 100_000
    private const val SALT_BYTES = 16

    @Synchronized
    private fun getOrCreateMasterKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existingKey = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existingKey != null) return existingKey

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    fun encrypt(plainText: String): String {
        if (plainText.isEmpty()) return ""
        return try {
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateMasterKey())
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
            val combined = ByteArray(iv.size + cipherBytes.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(cipherBytes, 0, combined, iv.size, cipherBytes.size)
            PREFIX_V1 + Base64.encodeToString(combined, Base64.NO_WRAP)
        } catch (_: Exception) {
            // Fallback safe handling if Keystore is unavailable on an unusual test JVM
            ""
        }
    }

    fun decrypt(cipherText: String): String {
        if (cipherText.isEmpty()) return ""
        if (!cipherText.startsWith(PREFIX_V1)) return cipherText
        return try {
            val encoded = cipherText.removePrefix(PREFIX_V1)
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size <= GCM_IV_LENGTH_BYTES) return ""
            val iv = combined.copyOfRange(0, GCM_IV_LENGTH_BYTES)
            val encrypted = combined.copyOfRange(GCM_IV_LENGTH_BYTES, combined.size)
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            val spec = GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateMasterKey(), spec)
            String(cipher.doFinal(encrypted), StandardCharsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }

    fun encryptBackup(plainJson: String, passphrase: String): String {
        require(passphrase.length >= 6) { "Passphrase must be at least 6 characters." }
        val rng = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { rng.nextBytes(it) }
        val iv = ByteArray(GCM_IV_LENGTH_BYTES).also { rng.nextBytes(it) }
        val key = deriveBackupKey(passphrase, salt)
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        val encrypted = cipher.doFinal(plainJson.toByteArray(StandardCharsets.UTF_8))
        val payload = ByteArray(salt.size + iv.size + encrypted.size)
        System.arraycopy(salt, 0, payload, 0, salt.size)
        System.arraycopy(iv, 0, payload, salt.size, iv.size)
        System.arraycopy(encrypted, 0, payload, salt.size + iv.size, encrypted.size)
        return BACKUP_PREFIX + Base64.encodeToString(payload, Base64.NO_WRAP)
    }

    fun decryptBackup(blob: String, passphrase: String): String {
        val trimmed = blob.trim()
        require(trimmed.startsWith(BACKUP_PREFIX)) { "Invalid encrypted ZeXaN backup format." }
        val payload = Base64.decode(trimmed.removePrefix(BACKUP_PREFIX), Base64.NO_WRAP)
        require(payload.size > SALT_BYTES + GCM_IV_LENGTH_BYTES) { "Corrupted backup payload." }
        val salt = payload.copyOfRange(0, SALT_BYTES)
        val iv = payload.copyOfRange(SALT_BYTES, SALT_BYTES + GCM_IV_LENGTH_BYTES)
        val encrypted = payload.copyOfRange(SALT_BYTES + GCM_IV_LENGTH_BYTES, payload.size)
        val key = deriveBackupKey(passphrase, salt)
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        return String(cipher.doFinal(encrypted), StandardCharsets.UTF_8)
    }

    fun isEncryptedBackup(content: String): Boolean =
        content.trimStart().startsWith(BACKUP_PREFIX)

    private fun deriveBackupKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        val secret = factory.generateSecret(spec)
        return SecretKeySpec(secret.encoded, "AES")
    }
}

object ProxyLogRedactor {
    fun safeEndpoint(host: String, port: Int, protocol: String): String =
        "$protocol://$host:$port"
}
