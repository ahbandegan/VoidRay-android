package ir.amirhesambandegan.voidray.core.security

import ir.amirhesambandegan.voidray.core.common.AppResult
import ir.amirhesambandegan.voidray.core.util.FormatExtensions
import ir.amirhesambandegan.voidray.core.util.VoidRayLogger
import ir.amirhesambandegan.voidray.data.mapper.ProfileEntityMapper
import ir.amirhesambandegan.voidray.data.mapper.SubscriptionEntityMapper
import ir.amirhesambandegan.voidray.data.remote.subscription.SubscriptionFetcher
import ir.amirhesambandegan.voidray.domain.model.ProxyProtocol
import ir.amirhesambandegan.voidray.domain.model.ServerProfile
import ir.amirhesambandegan.voidray.domain.model.Subscription
import ir.amirhesambandegan.voidray.domain.model.VpnEngineType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityAndUtilityTest {

    private class FakeCryptoEngine : CryptoEngine {
        override fun encrypt(plainText: String): String =
            "ENC:" + FormatExtensions.encodeBase64Standard(plainText.reversed())

        override fun decrypt(cipherText: String): String {
            require(cipherText.startsWith("ENC:"))
            return FormatExtensions.decodeBase64Tolerant(cipherText.removePrefix("ENC:"))!!.reversed()
        }
    }

    @Test
    fun `ProfileEntityMapper encrypts rawConfig and rawUri at rest`() {
        val storage = AndroidSecureStorage(FakeCryptoEngine())
        val mapper = ProfileEntityMapper(storage)

        val secretUri = "vless://11111111-2222-3333-4444-555555555555@secret.host:443#Secret"
        val profile = ServerProfile(
            name = "Secret",
            protocol = ProxyProtocol.VLESS,
            serverAddress = "secret.host",
            serverPort = 443,
            engineType = VpnEngineType.SING_BOX,
            rawUri = secretUri,
            rawConfig = secretUri,
        )

        val entity = (mapper.toEntity(profile) as AppResult.Success).value
        assertNotEquals(secretUri, entity.rawConfigEncrypted)
        assertNotEquals(secretUri, entity.rawUriEncrypted)
        assertFalse(entity.rawConfigEncrypted.contains("11111111"))

        val restored = mapper.toDomain(entity)!!
        assertEquals(secretUri, restored.rawConfig)
        assertEquals(secretUri, restored.rawUri)
    }

    @Test
    fun `SubscriptionEntityMapper encrypts subscription URL at rest`() {
        val storage = AndroidSecureStorage(FakeCryptoEngine())
        val mapper = SubscriptionEntityMapper(storage)

        val sub = Subscription(
            name = "Provider",
            url = "https://panel.example.com/sub/topSecretToken999",
        )
        val entity = (mapper.toEntity(sub) as AppResult.Success).value
        assertFalse(entity.urlEncrypted.contains("topSecretToken999"))
        assertEquals(sub.url, mapper.toDomain(entity)!!.url)
    }

    @Test
    fun `VoidRayLogger sanitizes UUIDs, proxy links, passwords, and subscription URLs`() {
        val raw = "Connecting vless://11111111-2222-3333-4444-555555555555@host:443?pbk=abc " +
            "with password=mySecret123 and sub https://example.com/subscribe?token=xyz999"

        val safe = VoidRayLogger.sanitize(raw)
        assertFalse(safe.contains("11111111-2222-3333-4444-555555555555"))
        assertFalse(safe.contains("mySecret123"))
        assertFalse(safe.contains("xyz999"))
        assertTrue(safe.contains("[REDACTED]"))
    }

    @Test
    fun `SubscriptionFetcher parses Subscription-Userinfo and Base64 Profile-Title`() {
        val fetcher = SubscriptionFetcher()
        val info = fetcher.parseUserInfoHeader("upload=1024; download=2048; total=1048576; expire=1900000000")
        assertEquals(1024L, info["upload"])
        assertEquals(2048L, info["download"])
        assertEquals(1048576L, info["total"])
        assertEquals(1900000000L, info["expire"])

        val encodedTitle = "base64:" + FormatExtensions.encodeBase64Standard("VoidRay VIP")
        assertEquals("VoidRay VIP", fetcher.decodeProfileTitle(encodedTitle))
        assertEquals("Plain Name", fetcher.decodeProfileTitle("Plain Name"))
    }
}
