package ir.amirhesambandegan.voidray.data.repository

import android.content.Context
import ir.amirhesambandegan.voidray.core.common.AppResult
import ir.amirhesambandegan.voidray.core.security.AndroidSecureStorage
import ir.amirhesambandegan.voidray.core.security.CryptoEngine
import ir.amirhesambandegan.voidray.core.util.FormatExtensions
import ir.amirhesambandegan.voidray.data.local.database.dao.ServerProfileDao
import ir.amirhesambandegan.voidray.data.local.database.entity.ServerProfileEntity
import ir.amirhesambandegan.voidray.data.mapper.ProfileEntityMapper
import ir.amirhesambandegan.voidray.data.remote.parser.ShareLinkParser
import ir.amirhesambandegan.voidray.data.remote.parser.SubscriptionDecoder
import ir.amirhesambandegan.voidray.domain.model.AppSettings
import ir.amirhesambandegan.voidray.domain.model.ProxyProtocol
import ir.amirhesambandegan.voidray.domain.model.ServerProfile
import ir.amirhesambandegan.voidray.domain.model.VpnEngineType
import ir.amirhesambandegan.voidray.domain.model.VpnStatistics
import ir.amirhesambandegan.voidray.engine.api.EngineConfig
import ir.amirhesambandegan.voidray.engine.api.EngineProvider
import ir.amirhesambandegan.voidray.engine.api.EngineState
import ir.amirhesambandegan.voidray.engine.api.VpnEngine
import ir.amirhesambandegan.voidray.engine.api.VpnEngineFactory
import ir.amirhesambandegan.voidray.engine.api.VpnPlatformBridge
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileRepositoryImplTest {

    private class InMemoryCrypto : CryptoEngine {
        override fun encrypt(plainText: String): String =
            "ENC:" + FormatExtensions.encodeBase64Standard(plainText)

        override fun decrypt(cipherText: String): String =
            FormatExtensions.decodeBase64Tolerant(cipherText.removePrefix("ENC:"))!!
    }

    private class InMemoryProfileDao : ServerProfileDao() {
        private val store = LinkedHashMap<String, ServerProfileEntity>()
        private val state = MutableStateFlow<List<ServerProfileEntity>>(emptyList())

        private fun publish() {
            state.value = store.values.sortedWith(
                compareByDescending<ServerProfileEntity> { it.isSelected }
                    .thenByDescending { it.createdAt },
            )
        }

        override fun observeAll(): Flow<List<ServerProfileEntity>> = state
        override fun observeSelected(): Flow<ServerProfileEntity?> =
            state.map { list -> list.firstOrNull { it.isSelected } }

        override suspend fun getAll(): List<ServerProfileEntity> = state.value
        override suspend fun getById(profileId: String): ServerProfileEntity? = store[profileId]
        override suspend fun getSelected(): ServerProfileEntity? = store.values.firstOrNull { it.isSelected }
        override suspend fun count(): Int = store.size

        override suspend fun upsert(profile: ServerProfileEntity) {
            store[profile.id] = profile
            publish()
        }

        override suspend fun upsertAll(profiles: List<ServerProfileEntity>) {
            profiles.forEach { store[it.id] = it }
            publish()
        }

        override suspend fun clearSelection() {
            store.keys.toList().forEach { k ->
                store[k]?.let { store[k] = it.copy(isSelected = false) }
            }
            publish()
        }

        override suspend fun markSelected(profileId: String): Int {
            val existing = store[profileId] ?: return 0
            store[profileId] = existing.copy(isSelected = true)
            publish()
            return 1
        }

        override suspend fun updateLatency(profileId: String, latencyMs: Long, updatedAt: Long) {
            store[profileId]?.let {
                store[profileId] = it.copy(latencyMs = latencyMs, updatedAt = updatedAt)
                publish()
            }
        }

        override suspend fun deleteById(profileId: String) {
            store.remove(profileId)
            publish()
        }

        override suspend fun deleteBySubscriptionId(subscriptionId: String) {
            store.entries.removeAll { it.value.subscriptionId == subscriptionId }
            publish()
        }

        override suspend fun clearAll() {
            store.clear()
            publish()
        }
    }

    private fun createRepo(): Pair<ProfileRepositoryImpl, InMemoryProfileDao> {
        val dao = InMemoryProfileDao()
        val mapper = ProfileEntityMapper(AndroidSecureStorage(InMemoryCrypto()))
        val decoder = SubscriptionDecoder(ShareLinkParser())
        val fakeProvider = object : EngineProvider {
            override val supportedEngineType = VpnEngineType.SING_BOX
            override fun createEngine(): VpnEngine = object : VpnEngine {
                override val engineType = VpnEngineType.SING_BOX
                override val state: StateFlow<EngineState> = MutableStateFlow(EngineState.Idle)
                override val statistics: StateFlow<VpnStatistics> = MutableStateFlow(VpnStatistics())
                override suspend fun initialize(context: Context) = Unit
                override suspend fun validateConfig(rawConfig: String, settings: AppSettings) = AppResult.Success(Unit)
                override suspend fun start(config: EngineConfig, platform: VpnPlatformBridge) = AppResult.Success(Unit)
                override suspend fun stop() = Unit
                override suspend fun reload(config: EngineConfig, platform: VpnPlatformBridge) = AppResult.Success(Unit)
                override suspend fun onNetworkChanged() = Unit
                override fun isRunning() = false
                override fun getStatistics() = VpnStatistics()
                override fun getVersion() = "test"
                override suspend fun release() = Unit
            }

            override fun getNativeVersion() = "test"
        }
        return ProfileRepositoryImpl(dao, mapper, decoder, VpnEngineFactory(fakeProvider)) to dao
    }

    @Test
    fun `import auto-selects first profile, stores encrypted, and delete reassigns selection`() = runTest {
        val (repo, dao) = createRepo()
        val links = """
            vless://11111111-2222-3333-4444-555555555555@a.example.com:443?security=tls#NodeA
            trojan://secretPass@b.example.com:443?sni=b.example.com#NodeB
        """.trimIndent()

        val imported = (repo.importFromText(links) as AppResult.Success).value
        assertEquals(2, imported.importedProfiles.size)

        // First profile selected automatically
        val selected = repo.getSelectedProfile()
        assertNotNull(selected)
        assertEquals("NodeA", selected!!.name)

        // Verify stored encrypted in DAO
        val rawEntity = dao.getById(selected.id)!!
        assertFalse(rawEntity.rawConfigEncrypted.contains("11111111"))

        // Export returns original URI
        val exported = (repo.exportProfile(selected.id) as AppResult.Success).value
        assertTrue(exported.startsWith("vless://"))

        // Deleting selected profile automatically selects the remaining profile
        assertTrue(repo.deleteProfile(selected.id).isSuccess)
        val nextSelected = repo.getSelectedProfile()
        assertNotNull(nextSelected)
        assertEquals("NodeB", nextSelected!!.name)
    }

    @Test
    fun `replaceSubscriptionProfiles preserves selection by matching server name`() = runTest {
        val (repo, _) = createRepo()
        val initial = listOf(
            ServerProfile(
                name = "DE-1",
                protocol = ProxyProtocol.VLESS,
                serverAddress = "de1.example.com",
                serverPort = 443,
                engineType = VpnEngineType.SING_BOX,
                rawConfig = "vless://a@de1.example.com:443#DE-1",
                subscriptionId = "sub1",
            ),
            ServerProfile(
                name = "NL-2",
                protocol = ProxyProtocol.VLESS,
                serverAddress = "nl2.example.com",
                serverPort = 443,
                engineType = VpnEngineType.SING_BOX,
                rawConfig = "vless://b@nl2.example.com:443#NL-2",
                subscriptionId = "sub1",
            ),
        )
        repo.replaceSubscriptionProfiles("sub1", initial)
        val nl = repo.getAllProfiles().first { it.name == "NL-2" }
        repo.selectProfile(nl.id)

        // Refresh subscription with updated list containing NL-2 under a new ID
        val refreshed = listOf(
            ServerProfile(
                name = "US-3",
                protocol = ProxyProtocol.VLESS,
                serverAddress = "us3.example.com",
                serverPort = 443,
                engineType = VpnEngineType.SING_BOX,
                rawConfig = "vless://c@us3.example.com:443#US-3",
                subscriptionId = "sub1",
            ),
            ServerProfile(
                name = "NL-2",
                protocol = ProxyProtocol.VLESS,
                serverAddress = "nl2-new.example.com",
                serverPort = 443,
                engineType = VpnEngineType.SING_BOX,
                rawConfig = "vless://d@nl2-new.example.com:443#NL-2",
                subscriptionId = "sub1",
            ),
        )
        val count = (repo.replaceSubscriptionProfiles("sub1", refreshed) as AppResult.Success).value
        assertEquals(2, count)
        assertEquals("NL-2", repo.getSelectedProfile()?.name)
        assertEquals("nl2-new.example.com", repo.getSelectedProfile()?.serverAddress)
    }
}
