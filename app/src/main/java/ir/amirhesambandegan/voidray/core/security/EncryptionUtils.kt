package ir.amirhesambandegan.voidray.core.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import ir.amirhesambandegan.voidray.core.common.Constants
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Abstraction for symmetric encryption so storage logic remains unit-testable outside Android Keystore.
 */
interface CryptoEngine {
    fun encrypt(plainText: String): String
    fun decrypt(cipherText: String): String
}

/**
 * AES-256-GCM encryption backed by Android Keystore.
 * Ciphertext format: "v1:" + Base64( [12-byte IV] || [GCM ciphertext + 128-bit auth tag] )
 */
class AndroidKeystoreEncryptionUtils(
    private val keyAlias: String = Constants.KEYSTORE_ALIAS,
) : CryptoEngine {

    private val lock = Any()

    override fun encrypt(plainText: String): String {
        if (plainText.isEmpty()) return ""
        val key = getOrCreateSecretKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)

        val iv = cipher.iv
        val encryptedBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))

        val combined = ByteBuffer.allocate(IV_SIZE_BYTES + encryptedBytes.size)
            .put(iv)
            .put(encryptedBytes)
            .array()

        return VERSION_PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    override fun decrypt(cipherText: String): String {
        if (cipherText.isEmpty()) return ""
        if (!cipherText.startsWith(VERSION_PREFIX)) {
            throw SecurityException("Unsupported encrypted payload format")
        }

        val payload = Base64.decode(
            cipherText.removePrefix(VERSION_PREFIX),
            Base64.NO_WRAP,
        )
        if (payload.size <= IV_SIZE_BYTES) {
            throw SecurityException("Corrupted encrypted payload")
        }

        val iv = payload.copyOfRange(0, IV_SIZE_BYTES)
        val encrypted = payload.copyOfRange(IV_SIZE_BYTES, payload.size)

        val key = getOrCreateSecretKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        val plainBytes = cipher.doFinal(encrypted)
        return String(plainBytes, Charsets.UTF_8)
    }

    private fun getOrCreateSecretKey(): SecretKey {
        synchronized(lock) {
            val keyStore = KeyStore.getInstance(Constants.KEYSTORE_PROVIDER).apply {
                load(null)
            }
            val existing = keyStore.getKey(keyAlias, null) as? SecretKey
            if (existing != null) {
                return existing
            }

            val keyGenerator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES,
                Constants.KEYSTORE_PROVIDER,
            )
            val spec = KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_SIZE_BITS)
                .setRandomizedEncryptionRequired(true)
                .build()

            keyGenerator.init(spec)
            return keyGenerator.generateKey()
        }
    }

    companion object {
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val KEY_SIZE_BITS = 256
        private const val IV_SIZE_BYTES = 12
        private const val GCM_TAG_LENGTH_BITS = 128
        private const val VERSION_PREFIX = "v1:"
    }
}
