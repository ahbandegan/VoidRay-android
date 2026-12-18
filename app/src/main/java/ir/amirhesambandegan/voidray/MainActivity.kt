package ir.amirhesambandegan.voidray

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import ir.amirhesambandegan.voidray.domain.repository.VpnRepository
import ir.amirhesambandegan.voidray.navigation.VoidRayNavHost
import ir.amirhesambandegan.voidray.services.VpnServiceController
import ir.amirhesambandegan.voidray.ui.theme.VoidRayTheme
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

class MainActivity : ComponentActivity() {

    private val vpnServiceController: VpnServiceController by inject()
    private val vpnRepository: VpnRepository by inject()

    private val vpnPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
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
                VoidRayNavHost()
            }
        }

        handleAutoConnectIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAutoConnectIntent(intent)
    }

    private fun handleAutoConnectIntent(launchIntent: Intent?) {
        if (launchIntent?.getBooleanExtra(EXTRA_AUTO_CONNECT, false) != true) return
        launchIntent.removeExtra(EXTRA_AUTO_CONNECT)

        val prepareIntent = vpnServiceController.prepare()
        if (prepareIntent != null) {
            vpnPermissionLauncher.launch(prepareIntent)
        } else {
            lifecycleScope.launch {
                vpnRepository.connect()
            }
        }
    }

    companion object {
        const val EXTRA_AUTO_CONNECT = "voidray_auto_connect"
    }
}
