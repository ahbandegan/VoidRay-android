package ir.amirhesambandegan.voidray.domain.usecase

import ir.amirhesambandegan.voidray.core.common.AppResult
import ir.amirhesambandegan.voidray.core.util.VoidRayLogEntry
import ir.amirhesambandegan.voidray.domain.model.ImportResult
import ir.amirhesambandegan.voidray.domain.model.PingResult
import ir.amirhesambandegan.voidray.domain.model.ProxyProtocol
import ir.amirhesambandegan.voidray.domain.model.ServerProfile
import ir.amirhesambandegan.voidray.domain.model.VpnConnectionState
import ir.amirhesambandegan.voidray.domain.model.VpnEngineType
import ir.amirhesambandegan.voidray.domain.model.VpnStatistics
import ir.amirhesambandegan.voidray.domain.repository.ProfileRepository
import ir.amirhesambandegan.voidray.domain.repository.VpnRepository
import ir.amirhesambandegan.voidray.services.VpnStateHolder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VpnStateAndUseCaseTest {

    @Test
    fun `VpnStateHolder resets stats and activeProfileId on disconnect`() {
        val holder = VpnStateHolder()
        holder.updateConnectionState(
            VpnConnectionState.Connected("p1", "Server 1", VpnEngineType.SING_BOX, 1000L),
        )
        holder.updateStatistics(VpnStatistics(uploadBytes = 500L, downloadBytes = 2000L))

        assertEquals("p1", holder.activeProfileId.value)
        assertEquals(2500L, holder.statistics.value.totalBytes)

        holder.updateConnectionState(VpnConnectionState.Disconnected)
        assertNull(holder.activeProfileId.value)
        assertEquals(0L, holder.statistics.value.totalBytes)
    }

    @Test
    fun `DeleteProfileUseCase disconnects active VPN before removing profile`() = runTest {
        val profile = ServerProfile(
            id = "p1",
            name = "Active Server",
            protocol = ProxyProtocol.VLESS,
            serverAddress = "1.1.1.1",
            serverPort = 443,
            engineType = VpnEngineType.SING_BOX,
            rawConfig = "vless://...",
            isSelected = true,
        )
        val fakeProfiles = FakeProfileRepo(mutableListOf(profile))
        val fakeVpn = FakeVpnRepo(
            initialState = VpnConnectionState.Connected("p1", "Active Server", VpnEngineType.SING_BOX, 1L),
        )

        val useCase = DeleteProfileUseCase(fakeProfiles, fakeVpn)
        val res = useCase("p1")

        assertTrue(res.isSuccess)
        assertTrue(fakeVpn.disconnectCalled)
        assertEquals(0, fakeProfiles.getAllProfiles().size)
    }

    @Test
    fun `ToggleVpnUseCase connects when disconnected and disconnects when connected`() = runTest {
        val fakeVpn = FakeVpnRepo(VpnConnectionState.Disconnected)
        val toggle = ToggleVpnUseCase(fakeVpn)

        toggle("p1")
        assertEquals("p1", fakeVpn.lastConnectedProfileId)

        fakeVpn.stateFlow.value = VpnConnectionState.Connected("p1", "S1", VpnEngineType.XRAY, 10L)
        toggle()
        assertTrue(fakeVpn.disconnectCalled)
    }

    private class FakeProfileRepo(
        private val items: MutableList<ServerProfile>,
    ) : ProfileRepository {
        private val flow = MutableStateFlow(items.toList())
        override fun observeProfiles(): Flow<List<ServerProfile>> = flow
        override fun observeSelectedProfile(): Flow<ServerProfile?> = flow.map { it.firstOrNull { p -> p.isSelected } }
        override suspend fun getAllProfiles(): List<ServerProfile> = items.toList()
        override suspend fun getProfileById(profileId: String): ServerProfile? = items.firstOrNull { it.id == profileId }
        override suspend fun getSelectedProfile(): ServerProfile? = items.firstOrNull { it.isSelected }
        override suspend fun saveProfile(profile: ServerProfile) = AppResult.Success(profile)
        override suspend fun updateProfile(profile: ServerProfile) = AppResult.Success(profile)
        override suspend fun selectProfile(profileId: String) = AppResult.Success(Unit)
        override suspend fun updateLatency(profileId: String, latencyMs: Long) = AppResult.Success(Unit)
        override suspend fun deleteProfile(profileId: String): AppResult<Unit> {
            items.removeAll { it.id == profileId }
            flow.value = items.toList()
            return AppResult.Success(Unit)
        }

        override suspend fun deleteProfilesBySubscription(subscriptionId: String) = AppResult.Success(Unit)
        override suspend fun importFromText(rawText: String, subscriptionId: String?, fallbackName: String?) =
            AppResult.Success(ImportResult(emptyList()))

        override suspend fun replaceSubscriptionProfiles(subscriptionId: String, profiles: List<ServerProfile>) =
            AppResult.Success(profiles.size)

        override suspend fun exportProfile(profileId: String) = AppResult.Success("")
        override suspend fun clearAll() = AppResult.Success(Unit)
    }

    private class FakeVpnRepo(
        initialState: VpnConnectionState,
    ) : VpnRepository {
        val stateFlow = MutableStateFlow(initialState)
        var disconnectCalled = false
        var lastConnectedProfileId: String? = null

        override val connectionState: StateFlow<VpnConnectionState> = stateFlow
        override val statistics: StateFlow<VpnStatistics> = MutableStateFlow(VpnStatistics())
        override val logs: StateFlow<List<VoidRayLogEntry>> = MutableStateFlow(emptyList())
        override val activeFlavorEngine: VpnEngineType = VpnEngineType.SING_BOX

        override suspend fun connect(profileId: String?): AppResult<Unit> {
            lastConnectedProfileId = profileId
            return AppResult.Success(Unit)
        }

        override suspend fun disconnect(): AppResult<Unit> {
            disconnectCalled = true
            stateFlow.value = VpnConnectionState.Disconnected
            return AppResult.Success(Unit)
        }

        override suspend fun reconnect() = AppResult.Success(Unit)
        override suspend fun pingProfile(profileId: String) = AppResult.Success(PingResult(profileId, 50L, true))
        override suspend fun pingAllProfiles() = AppResult.Success(emptyList<PingResult>())
        override fun getEngineVersion(): String = "test"
        override fun clearLogs() = Unit
    }
}
