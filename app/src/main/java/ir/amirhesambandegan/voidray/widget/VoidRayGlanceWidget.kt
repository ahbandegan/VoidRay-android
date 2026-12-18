package ir.amirhesambandegan.voidray.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import ir.amirhesambandegan.voidray.MainActivity
import ir.amirhesambandegan.voidray.R
import ir.amirhesambandegan.voidray.domain.model.ServerProfile
import ir.amirhesambandegan.voidray.domain.model.VpnConnectionState
import ir.amirhesambandegan.voidray.domain.model.VpnStatistics
import ir.amirhesambandegan.voidray.domain.repository.ProfileRepository
import ir.amirhesambandegan.voidray.services.VpnStateHolder
import kotlinx.coroutines.flow.MutableStateFlow
import org.koin.core.context.GlobalContext

/**
 * Snapshot of live VPN state rendered by [VoidRayGlanceWidget].
 */
internal data class VoidRayWidgetSnapshot(
    val connectionState: VpnConnectionState,
    val selectedProfile: ServerProfile?,
    val statistics: VpnStatistics,
)

/**
 * Jetpack Glance home-screen widget styled in VoidRay's StarRay Dark System.
 *
 * Observes live Koin [VpnStateHolder] & [ProfileRepository] flows INSIDE [provideContent] AND
 * reads [PreferencesGlanceStateDefinition] state updated by [ir.amirhesambandegan.voidray.services.VoidRaySystemUiSync]
 * so both active Glance sessions and cold widget refreshes recompose immediately on every connect/disconnect.
 */
class VoidRayGlanceWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(COMPACT_SIZE, WIDE_SIZE, FULL_SIZE),
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val koin = GlobalContext.getOrNull()
        val stateHolder = runCatching { koin?.get<VpnStateHolder>() }.getOrNull()
        val profileRepo = runCatching { koin?.get<ProfileRepository>() }.getOrNull()

        val initialProfile = runCatching { profileRepo?.getSelectedProfile() }.getOrNull()
        val connectionFlow = stateHolder?.connectionState
            ?: MutableStateFlow<VpnConnectionState>(VpnConnectionState.Disconnected)
        val statisticsFlow = stateHolder?.statistics
            ?: MutableStateFlow(VpnStatistics())
        val selectedProfileFlow = profileRepo?.observeSelectedProfile()
            ?: MutableStateFlow(initialProfile)

        provideContent {
            // Reading Glance Preferences forces guaranteed recomposition whenever updateAppWidgetState runs
            val prefs = currentState<Preferences>()
            @Suppress("UNUSED_VARIABLE")
            val revision = prefs[KEY_REVISION] ?: 0L

            // Collecting live StateFlows inside provideContent makes active sessions react instantaneously
            val liveState by connectionFlow.collectAsState()
            val liveStats by statisticsFlow.collectAsState()
            val liveProfile by selectedProfileFlow.collectAsState(initial = initialProfile)

            VoidRayWidgetContent(
                context = context,
                snapshot = VoidRayWidgetSnapshot(
                    connectionState = liveState,
                    selectedProfile = liveProfile,
                    statistics = liveStats,
                ),
            )
        }
    }

    companion object {
        val KEY_STATUS = stringPreferencesKey("voidray_widget_status")
        val KEY_SERVER_NAME = stringPreferencesKey("voidray_widget_server_name")
        val KEY_SUBTITLE = stringPreferencesKey("voidray_widget_subtitle")
        val KEY_REVISION = longPreferencesKey("voidray_widget_revision")

        private val COMPACT_SIZE = DpSize(140.dp, 64.dp)
        private val WIDE_SIZE = DpSize(240.dp, 72.dp)
        private val FULL_SIZE = DpSize(260.dp, 118.dp)
    }
}

@Composable
private fun VoidRayWidgetContent(
    context: Context,
    snapshot: VoidRayWidgetSnapshot,
) {
    val size = LocalSize.current
    val isTall = size.height >= 108.dp
    val isCompactWidth = size.width < 200.dp

    val state = snapshot.connectionState
    val isConnected = state is VpnConnectionState.Connected
    val isBusy = state is VpnConnectionState.Connecting ||
        state is VpnConnectionState.Reconnecting ||
        state is VpnConnectionState.Preparing ||
        state is VpnConnectionState.Disconnecting
    val isError = state is VpnConnectionState.Error

    val cardBgRes = if (isConnected) R.drawable.widget_bg_connected else R.drawable.widget_bg_dark
    val buttonBgRes = when {
        isConnected -> R.drawable.widget_btn_disconnect
        isBusy -> R.drawable.widget_btn_busy
        else -> R.drawable.widget_btn_connect
    }
    val pillBgRes = when {
        isConnected -> R.drawable.widget_pill_connected
        isBusy -> R.drawable.widget_pill_connecting
        isError -> R.drawable.widget_pill_error
        else -> R.drawable.widget_pill_disconnected
    }
    val statusTextColor = when {
        isConnected -> Color(0xFF34D399)
        isBusy -> Color(0xFF38BDF8)
        isError -> Color(0xFFF87171)
        else -> Color(0xFF94A3B8)
    }
    val statusLabel = when (state) {
        is VpnConnectionState.Connected -> "Connected"
        is VpnConnectionState.Connecting,
        is VpnConnectionState.Preparing,
        -> "Connecting…"
        is VpnConnectionState.Reconnecting -> "Reconnecting…"
        is VpnConnectionState.Disconnecting -> "Stopping…"
        is VpnConnectionState.Error -> "Error"
        is VpnConnectionState.Disconnected -> "Disconnected"
    }

    val serverTitle = when (state) {
        is VpnConnectionState.Connected -> state.serverName
        is VpnConnectionState.Connecting -> state.serverName
        is VpnConnectionState.Reconnecting -> state.serverName
        else -> snapshot.selectedProfile?.name ?: "No server selected"
    }

    val subtitle = buildSubtitle(snapshot)
    val openAppIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ImageProvider(cardBgRes))
            .clickable(actionStartActivity(openAppIntent))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = GlanceModifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = GlanceModifier.defaultWeight(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_vpn_notification),
                        contentDescription = "VoidRay",
                        modifier = GlanceModifier.size(16.dp),
                    )
                    Spacer(modifier = GlanceModifier.width(6.dp))
                    Text(
                        text = "VoidRay",
                        style = TextStyle(
                            color = ColorProvider(Color(0xFFF8FAFC)),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                    )
                    if (!isCompactWidth) {
                        Spacer(modifier = GlanceModifier.width(8.dp))
                        Box(
                            modifier = GlanceModifier
                                .background(ImageProvider(pillBgRes))
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = statusLabel,
                                style = TextStyle(
                                    color = ColorProvider(statusTextColor),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                maxLines = 1,
                            )
                        }
                    }
                }

                Spacer(modifier = GlanceModifier.height(if (isTall) 8.dp else 4.dp))

                Text(
                    text = serverTitle,
                    style = TextStyle(
                        color = ColorProvider(Color(0xFFE2E8F0)),
                        fontSize = if (isTall) 14.sp else 12.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                )

                if (isTall) {
                    Spacer(modifier = GlanceModifier.height(4.dp))
                    Text(
                        text = subtitle,
                        style = TextStyle(
                            color = ColorProvider(Color(0xFF94A3B8)),
                            fontSize = 11.sp,
                        ),
                        maxLines = 1,
                    )
                } else if (isCompactWidth) {
                    Spacer(modifier = GlanceModifier.height(2.dp))
                    Text(
                        text = statusLabel,
                        style = TextStyle(
                            color = ColorProvider(statusTextColor),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        maxLines = 1,
                    )
                }
            }

            Spacer(modifier = GlanceModifier.width(12.dp))

            Box(
                modifier = GlanceModifier
                    .size(if (isTall) 52.dp else 44.dp)
                    .background(ImageProvider(buttonBgRes))
                    .clickable(actionRunCallback<ToggleVpnWidgetAction>()),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_power_widget),
                    contentDescription = if (isConnected) "Disconnect VPN" else "Connect VPN",
                    modifier = GlanceModifier.size(if (isTall) 26.dp else 22.dp),
                )
            }
        }
    }
}

private fun buildSubtitle(snapshot: VoidRayWidgetSnapshot): String {
    val state = snapshot.connectionState
    if (state is VpnConnectionState.Connected) {
        val down = formatWidgetBytes(snapshot.statistics.downloadBytes)
        val up = formatWidgetBytes(snapshot.statistics.uploadBytes)
        return "↓ $down  •  ↑ $up"
    }
    if (state is VpnConnectionState.Error) {
        return state.message.take(42)
    }
    val profile = snapshot.selectedProfile ?: return "Tap to import a profile"
    val protocol = profile.protocol.displayName
    val ping = profile.latencyMs?.let { ms ->
        if (ms >= 0L) "$ms ms" else "Timeout"
    }
    return if (ping != null) "$protocol • $ping" else protocol
}

private fun formatWidgetBytes(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    return when {
        safe < 1_024L -> "$safe B"
        safe < 1_048_576L -> "%.1f KB".format(safe / 1_024.0)
        safe < 1_073_741_824L -> "%.1f MB".format(safe / 1_048_576.0)
        else -> "%.2f GB".format(safe / 1_073_741_824.0)
    }
}
