package ir.amirhesambandegan.voidray

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.lifecycleScope
import ir.amirhesambandegan.voidray.data.viewModel.ProfilesViewModel
import ir.amirhesambandegan.voidray.domain.repository.VpnRepository
import ir.amirhesambandegan.voidray.navigation.TopLevelTab
import ir.amirhesambandegan.voidray.navigation.VoidRayNavHost
import ir.amirhesambandegan.voidray.navigation.VoidRayRoute
import ir.amirhesambandegan.voidray.navigation.rememberVoidRayNavigator
import ir.amirhesambandegan.voidray.services.VpnServiceController
import ir.amirhesambandegan.voidray.ui.screens.ProfilesScreen
import ir.amirhesambandegan.voidray.ui.theme.VoidRayTheme
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel
import androidx.core.net.toUri


sealed interface VoidRayDeepLink {
    data class ImportConfig(val url: String) : VoidRayDeepLink
    data class AddSubscription(val url: String) : VoidRayDeepLink
    data object Settings : VoidRayDeepLink
    data object Connect : VoidRayDeepLink
}

class MainActivity : ComponentActivity() {

    private val vpnServiceController: VpnServiceController by inject()
    private val vpnRepository: VpnRepository by inject()
    private val profilesViewModel: ProfilesViewModel by viewModel()

    private var pendingDeepLink by mutableStateOf<VoidRayDeepLink?>(null)

    private val vpnPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            lifecycleScope.launch {
                vpnRepository.connect()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )

        setContent {
            VoidRayTheme {
                val navigator = rememberVoidRayNavigator(VoidRayRoute.Home)
                LaunchedEffect(pendingDeepLink) {
                    val deepLink = pendingDeepLink ?: return@LaunchedEffect
                    when (deepLink) {
                        is VoidRayDeepLink.Connect -> {
                            triggerVpnConnect()
                        }
                        is VoidRayDeepLink.ImportConfig -> {
                            navigator.selectTab(TopLevelTab.PROFILES)
                            withFrameNanos {}
                            withFrameNanos {}
                            profilesViewModel.importSmart(deepLink.url)
                        }
                        is VoidRayDeepLink.AddSubscription -> {
                            navigator.selectTab(TopLevelTab.PROFILES)
                            withFrameNanos {}
                            withFrameNanos {}
                            val inferredName = deepLink.url.toUri().fragment?.trim().orEmpty()
                            profilesViewModel.addSubscription(
                                name = inferredName,
                                url = deepLink.url,
                                autoUpdate = true,
                            )
                        }
                        is VoidRayDeepLink.Settings -> {
                            navigator.navigateTo(VoidRayRoute.Settings)
                        }
                    }
                    pendingDeepLink = null
                }
                VoidRayNavHost(
                    navigator = navigator,
                    profilesContent = {
                        ProfilesScreen(viewModel = profilesViewModel)
                    },
                )
            }
        }

        handleAutoConnectIntent(intent)
        if (savedInstanceState == null) {
            handleDeepLinkIntent(intent)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAutoConnectIntent(intent)
        handleDeepLinkIntent(intent)
    }

    private fun handleAutoConnectIntent(launchIntent: Intent?) {
        if (launchIntent?.getBooleanExtra(EXTRA_AUTO_CONNECT, false) != true) return
        launchIntent.removeExtra(EXTRA_AUTO_CONNECT)
        triggerVpnConnect()
    }

    private fun triggerVpnConnect() {
        val prepareIntent = vpnServiceController.prepare()
        if (prepareIntent != null) {
            vpnPermissionLauncher.launch(prepareIntent)
        } else {
            lifecycleScope.launch {
                vpnRepository.connect()
            }
        }
    }

    private fun handleDeepLinkIntent(launchIntent: Intent?) {
        val data: Uri = launchIntent?.data ?: return
        if (launchIntent.action != Intent.ACTION_VIEW || data.scheme != SCHEME_VOIDRAY) return

        pendingDeepLink = when (data.host?.lowercase()) {
            "settings" -> VoidRayDeepLink.Settings
            "connect" -> VoidRayDeepLink.Connect
            "import" -> {
                val url = data.getQueryParameter("url") ?: data.encodedPath?.removePrefix("/")
                if (!url.isNullOrBlank()) VoidRayDeepLink.ImportConfig(url) else null
            }
            "sub" -> {
                val url = data.getQueryParameter("url") ?: data.encodedPath?.removePrefix("/")
                if (!url.isNullOrBlank()) VoidRayDeepLink.AddSubscription(url) else null
            }
            else -> null
        }

        launchIntent.data = null
    }

    companion object {
        const val EXTRA_AUTO_CONNECT = "voidray_auto_connect"
        const val SCHEME_VOIDRAY = "voidray"
    }
}
