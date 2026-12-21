package ir.amirhesambandegan.voidray.ui.screens

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.amirhesambandegan.voidray.data.viewModel.HomeViewModel
import ir.amirhesambandegan.voidray.domain.model.ServerProfile
import ir.amirhesambandegan.voidray.domain.model.VpnConnectionState
import ir.amirhesambandegan.voidray.services.VpnPermissionManager
import ir.amirhesambandegan.voidray.ui.components.ConnectionStatusPill
import ir.amirhesambandegan.voidray.ui.components.LatencyPill
import ir.amirhesambandegan.voidray.ui.components.ServerFlagAvatar
import ir.amirhesambandegan.voidray.ui.components.StarRayCard
import ir.amirhesambandegan.voidray.ui.components.StarRayCircleIconButton
import ir.amirhesambandegan.voidray.ui.components.UiFormatters
import ir.amirhesambandegan.voidray.ui.components.VoidRayAppIcon
import ir.amirhesambandegan.voidray.ui.theme.VoidRayMotion
import ir.amirhesambandegan.voidray.ui.theme.VoidRayTheme
import kotlinx.coroutines.delay
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun HomeScreen(
    onNavigateToProfiles: () -> Unit = {},
    onNavigateToStatistics: () -> Unit = {},
    viewModel: HomeViewModel = koinViewModel(),
    permissionManager: VpnPermissionManager = koinInject(),
) {
    val vpnState by viewModel.vpnState.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val selectedProfile by viewModel.selectedProfile.collectAsStateWithLifecycle()
    val allProfilesCount by viewModel.allProfilesCount.collectAsStateWithLifecycle()
    val todayTrafficBytes by viewModel.todayTrafficBytes.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        viewModel.errorMessage.collect { errorMsg ->
            Toast.makeText(context, errorMsg, Toast.LENGTH_SHORT).show()
        }
    }

    var liveDurationMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(vpnState) {
        val connected = vpnState as? VpnConnectionState.Connected
        if (connected == null) {
            liveDurationMs = 0L
        } else {
            while (true) {
                liveDurationMs = (System.currentTimeMillis() - connected.connectedSinceMs).coerceAtLeast(0L)
                delay(1_000L)
            }
        }
    }

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.connect()
        } else {
            Toast.makeText(
                context,
                "VPN permission was denied. Please grant permission to connect.",
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ ->
        val vpnIntent = permissionManager.prepareVpnIntent()
        if (vpnIntent != null) {
            vpnPermissionLauncher.launch(vpnIntent)
        } else {
            viewModel.connect()
        }
    }

    fun onPowerButtonClick() {
        if (vpnState.isActive || vpnState is VpnConnectionState.Preparing) {
            viewModel.disconnect()
            return
        }

        if (selectedProfile == null) {
            Toast.makeText(
                context,
                if (allProfilesCount > 0) "Select a profile first" else "Import a profile to connect",
                Toast.LENGTH_SHORT,
            ).show()
            onNavigateToProfiles()
            return
        }

        val notifPermission = permissionManager.requiredNotificationPermissionOrNull()
        if (notifPermission != null) {
            notificationPermissionLauncher.launch(notifPermission)
            return
        }

        val vpnIntent = permissionManager.prepareVpnIntent()
        if (vpnIntent != null) {
            vpnPermissionLauncher.launch(vpnIntent)
        } else {
            viewModel.connect()
        }
    }

    val isConnected = vpnState is VpnConnectionState.Connected
    val displayDurationMs = if (isConnected) {
        maxOf(liveDurationMs, stats.connectedDurationMs)
    } else {
        0L
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = VoidRayTheme.spacing.pageMargin),
    ) {
        // Top App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    top = VoidRayTheme.spacing.gutterLg,
                    bottom = VoidRayTheme.spacing.gutterMd,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterMd),
            ) {
                VoidRayAppIcon(size = 36.dp)
                Text(
                    text = "VoidRay",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            StarRayCircleIconButton(
                icon = Icons.Rounded.BarChart,
                contentDescription = "Open Statistics",
                onClick = onNavigateToStatistics,
                tint = MaterialTheme.colorScheme.primary,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = VoidRayTheme.spacing.gutterXl),
            verticalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterLg),
        ) {
            // Central Connection Control
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = VoidRayTheme.spacing.gutterLg),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterLg),
            ) {
                ConnectionStatusPill(vpnState = vpnState)

                CentralPowerButton(
                    vpnState = vpnState,
                    onClick = ::onPowerButtonClick,
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterXs),
                ) {
                    Text(
                        text = "Connection Duration",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = UiFormatters.formatTimerHms(displayDurationMs),
                        style = VoidRayTheme.mono.monoLg,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }

                if (vpnState is VpnConnectionState.Error) {
                    Text(
                        text = (vpnState as VpnConnectionState.Error).message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Selected Profile Card
            SelectedServerQuickCard(
                profile = selectedProfile,
                hasAnyProfiles = allProfilesCount > 0,
                onClick = onNavigateToProfiles,
            )

            // Live Speed Cards (Download & Upload)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterMd),
            ) {
                LiveSpeedCard(
                    title = "Download",
                    speedText = UiFormatters.formatLiveSpeed(
                        if (isConnected) stats.downloadSpeedBytesPerSec else 0L,
                    ),
                    icon = Icons.Rounded.ArrowDownward,
                    iconTint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
                LiveSpeedCard(
                    title = "Upload",
                    speedText = UiFormatters.formatLiveSpeed(
                        if (isConnected) stats.uploadSpeedBytesPerSec else 0L,
                    ),
                    icon = Icons.Rounded.ArrowUpward,
                    iconTint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }

            // Session Traffic Summary Card -> Statistics
            StarRayCard(
                onClick = onNavigateToStatistics,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(VoidRayTheme.spacing.gutterLg),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterMd),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(VoidRayTheme.shapes.default)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DataUsage,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column {
                            Text(
                                text = "Session Traffic",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "${UiFormatters.formatBytes(todayTrafficBytes)} used today • View Statistics",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(VoidRayTheme.spacing.gutterSm))

                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CentralPowerButton(
    vpnState: VpnConnectionState,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = VoidRayMotion.stateChangeSpec(),
        label = "powerButtonScale",
    )

    val isConnected = vpnState is VpnConnectionState.Connected
    val isTransitioning = vpnState is VpnConnectionState.Connecting ||
        vpnState is VpnConnectionState.Preparing ||
        vpnState is VpnConnectionState.Reconnecting ||
        vpnState is VpnConnectionState.Disconnecting

    val successColor = VoidRayTheme.colors.success
    val successHighlight = VoidRayTheme.colors.onSuccessContainer

    val iconTint by animateColorAsState(
        targetValue = when {
            isConnected -> successColor
            isTransitioning -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = VoidRayMotion.stateChangeSpec(),
        label = "powerIconTint",
    )

    val labelColor by animateColorAsState(
        targetValue = if (isConnected) {
            successColor
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = VoidRayMotion.stateChangeSpec(),
        label = "powerLabelColor",
    )

    val ringStartColor by animateColorAsState(
        targetValue = if (isConnected) successHighlight else MaterialTheme.colorScheme.primary,
        animationSpec = VoidRayMotion.stateChangeSpec(),
        label = "powerRingStart",
    )

    val ringEndColor by animateColorAsState(
        targetValue = if (isConnected) successColor else MaterialTheme.colorScheme.secondary,
        animationSpec = VoidRayMotion.stateChangeSpec(),
        label = "powerRingEnd",
    )

    val innerColor by animateColorAsState(
        targetValue = if (isPressed) {
            MaterialTheme.colorScheme.surfaceContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        animationSpec = VoidRayMotion.stateChangeSpec(),
        label = "powerInnerBg",
    )

    val actionLabel = when (vpnState) {
        is VpnConnectionState.Connected -> "Disconnect"
        is VpnConnectionState.Connecting,
        is VpnConnectionState.Preparing -> "Connecting"
        is VpnConnectionState.Reconnecting -> "Reconnecting"
        is VpnConnectionState.Disconnecting -> "Disconnecting"
        is VpnConnectionState.Disconnected,
        is VpnConnectionState.Error -> "Connect"
    }

    val ringBrush = Brush.linearGradient(
        colors = listOf(ringStartColor, ringEndColor),
        start = Offset(0f, 0f),
        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
    )

    Box(
        modifier = Modifier
            .size(176.dp)
            .scale(scale)
            .clip(CircleShape)
            .background(ringBrush)
            .padding(4.dp)
            .clip(CircleShape)
            .background(innerColor)
            .semantics { contentDescription = "$actionLabel VPN" }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterSm),
        ) {
            if (isTransitioning) {
                CircularProgressIndicator(
                    modifier = Modifier.size(40.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    strokeWidth = 3.dp,
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.PowerSettingsNew,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(44.dp),
                )
            }
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelLarge,
                color = labelColor,
            )
        }
    }
}

@Composable
private fun SelectedServerQuickCard(
    profile: ServerProfile?,
    hasAnyProfiles: Boolean,
    onClick: () -> Unit,
) {
    StarRayCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(VoidRayTheme.spacing.gutterLg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterMd),
            ) {
                ServerFlagAvatar(
                    serverName = profile?.name.orEmpty(),
                    serverHost = profile?.serverAddress.orEmpty(),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = profile?.name ?: "No Profile Selected",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = when {
                            profile != null -> "${profile.protocol.displayName} • Tap to switch profile"
                            hasAnyProfiles -> "Tap to choose a profile"
                            else -> "Tap to import your first profile"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(modifier = Modifier.width(VoidRayTheme.spacing.gutterSm))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterSm),
            ) {
                if (profile != null) {
                    LatencyPill(latencyMs = profile.latencyMs)
                }
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun LiveSpeedCard(
    title: String,
    speedText: String,
    icon: ImageVector,
    iconTint: Color,
    modifier: Modifier = Modifier,
) {
    StarRayCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(VoidRayTheme.spacing.gutterLg),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(modifier = Modifier.height(VoidRayTheme.spacing.gutterSm))
            Text(
                text = speedText,
                style = VoidRayTheme.mono.monoLg,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
