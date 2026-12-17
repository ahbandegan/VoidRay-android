package ir.amirhesambandegan.voidray.engine.api

import android.content.Context
import ir.amirhesambandegan.voidray.core.common.AppError
import ir.amirhesambandegan.voidray.core.common.AppResult
import ir.amirhesambandegan.voidray.data.remote.ping.LatencyTester
import ir.amirhesambandegan.voidray.domain.model.AppSettings
import ir.amirhesambandegan.voidray.domain.model.ProxyProtocol
import ir.amirhesambandegan.voidray.domain.model.ServerProfile
import ir.amirhesambandegan.voidray.domain.model.VpnEngineType
import ir.amirhesambandegan.voidray.domain.model.VpnStatistics
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket

class VpnEngineFactoryAndNetworkingTest {

    private fun stubProvider(type: VpnEngineType): EngineProvider = object : EngineProvider {
        override val supportedEngineType = type
        override fun createEngine(): VpnEngine = object : VpnEngine {
            override val engineType = type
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
            override fun getVersion() = "1.0-test"
            override suspend fun release() = Unit
        }

        override fun getNativeVersion() = "1.0-test"
    }

    @Test
    fun `VpnEngineFactory returns engine for matching flavor and UnsupportedEngine for other flavor`() {
        val factory = VpnEngineFactory(stubProvider(VpnEngineType.SING_BOX))
        assertTrue(factory.create(VpnEngineType.SING_BOX).isSuccess)

        val mismatch = factory.create(VpnEngineType.XRAY)
        assertTrue(mismatch is AppResult.Failure)
        assertTrue((mismatch as AppResult.Failure).error is AppError.UnsupportedEngine)
    }

    @Test
    fun `CidrAddress parses valid IPv4 and IPv6 CIDRs and rejects malformed input`() {
        assertEquals(CidrAddress("10.111.0.1", 30), CidrAddress.parse("10.111.0.1/30"))
        assertEquals(CidrAddress("fd00:111::1", 126), CidrAddress.parse("fd00:111::1/126"))
        assertNull(CidrAddress.parse("10.0.0.1"))
        assertNull(CidrAddress.parse("/24"))
        assertNull(CidrAddress.parse("10.0.0.1/abc"))
    }

    @Test
    fun `AppSettings validatedMtu clamps out-of-range values`() {
        assertEquals(1280, AppSettings(mtu = 500).validatedMtu())
        assertEquals(9000, AppSettings(mtu = 99999).validatedMtu())
        assertEquals(1420, AppSettings(mtu = 1420).validatedMtu())
    }

    @Test
    fun `LatencyTester measures real TCP RTT to loopback socket and marks unreachable server`() = runTest {
        val tester = LatencyTester(timeoutMs = 1_000)

        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { serverSocket ->
            val reachableProfile = ServerProfile(
                id = "ok",
                name = "Loopback",
                protocol = ProxyProtocol.VLESS,
                serverAddress = "127.0.0.1",
                serverPort = serverSocket.localPort,
                engineType = VpnEngineType.SING_BOX,
                rawConfig = "",
            )
            val invalidProfile = ServerProfile(
                id = "bad",
                name = "Invalid",
                protocol = ProxyProtocol.VLESS,
                serverAddress = "",
                serverPort = 0,
                engineType = VpnEngineType.SING_BOX,
                rawConfig = "",
            )

            val results = tester.measureAll(listOf(reachableProfile, invalidProfile))
            val okRes = results.first { it.profileId == "ok" }
            val badRes = results.first { it.profileId == "bad" }

            assertTrue(okRes.isReachable)
            assertTrue(okRes.latencyMs >= 1L)
            assertFalse(badRes.isReachable)
            assertEquals(-1L, badRes.latencyMs)
        }
    }
}
