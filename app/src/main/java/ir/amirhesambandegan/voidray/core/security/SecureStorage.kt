package ir.amirhesambandegan.voidray.core.security

import ir.amirhesambandegan.voidray.core.common.AppError
import ir.amirhesambandegan.voidray.core.common.AppResult
import ir.amirhesambandegan.voidray.core.common.runAppCatching

/**
 * Protects sensitive VPN strings (raw configs, URIs, credentials, subscription URLs) at rest.
 */
interface SecureStorage {
    fun encryptSensitive(plainText: String): AppResult<String>
    fun decryptSensitive(cipherText: String): AppResult<String>
}

class AndroidSecureStorage(
    private val cryptoEngine: CryptoEngine,
) : SecureStorage {

    override fun encryptSensitive(plainText: String): AppResult<String> =
        runAppCatching({ AppError.Crypto("Failed to encrypt sensitive data", it) }) {
            cryptoEngine.encrypt(plainText)
        }

    override fun decryptSensitive(cipherText: String): AppResult<String> =
        runAppCatching({ AppError.Crypto("Failed to decrypt sensitive data", it) }) {
            cryptoEngine.decrypt(cipherText)
        }
}
