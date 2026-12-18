package ir.amirhesambandegan.voidray.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.amirhesambandegan.voidray.core.common.Constants
import ir.amirhesambandegan.voidray.core.util.VoidRayLogEntry
import ir.amirhesambandegan.voidray.core.util.VoidRayLogLevel
import ir.amirhesambandegan.voidray.data.viewModel.SettingsViewModel
import ir.amirhesambandegan.voidray.domain.model.AppSettings
import ir.amirhesambandegan.voidray.domain.model.LogLevelPreference
import ir.amirhesambandegan.voidray.domain.model.RoutingMode
import ir.amirhesambandegan.voidray.domain.model.SplitTunnelMode
import ir.amirhesambandegan.voidray.domain.model.VpnEngineType
import ir.amirhesambandegan.voidray.platform.DeviceInfo
import ir.amirhesambandegan.voidray.platform.InstalledAppInfo
import ir.amirhesambandegan.voidray.ui.components.StarRayCard
import ir.amirhesambandegan.voidray.ui.components.StarRaySwitch
import ir.amirhesambandegan.voidray.ui.components.VoidRayAppIcon
import ir.amirhesambandegan.voidray.ui.theme.VoidRayMotion
import ir.amirhesambandegan.voidray.ui.theme.VoidRayTheme
import org.koin.compose.viewmodel.koinViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = koinViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val logs by viewModel.logs.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val isLoadingApps by viewModel.isLoadingApps.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var showSplitTunnelSheet by remember { mutableStateOf(false) }
    var showDnsSheet by remember { mutableStateOf(false) }
    var showLogsSheet by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf<Pair<String, String>?>(null) }

    LaunchedEffect(Unit) {
        viewModel.message.collect { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    val splitTunnelBadge = when (settings.splitTunnelMode) {
        SplitTunnelMode.DISABLED -> "Off"
        SplitTunnelMode.EXCLUDE_APPS,
        SplitTunnelMode.INCLUDE_APPS -> {
            val count = settings.splitTunnelPackages.size
            if (count == 1) "1 app" else "$count apps"
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = VoidRayTheme.spacing.pageMargin),
    ) {
        // Top Header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    top = VoidRayTheme.spacing.gutterLg,
                    bottom = VoidRayTheme.spacing.gutterMd,
                ),
        ) {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = "Connection engine and app preferences",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = VoidRayTheme.spacing.gutterXl),
            verticalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterLg),
        ) {
            // Connection Settings Group
            SettingsGroup(title = "Connection") {
                // VPN Engine row (sing-box / Xray segmented pill)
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
                        Icon(
                            imageVector = Icons.Rounded.Memory,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Column {
                            Text(
                                text = "VPN Engine",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Core routing backend",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(VoidRayTheme.spacing.gutterSm))

                    EngineSegmentedControl(
                        selectedEngine = viewModel.activeFlavorEngine,
                        onSelectEngine = viewModel::selectEngine,
                    )
                }

                SettingsRowDivider()

                SettingsToggleRow(
                    icon = Icons.Rounded.Bolt,
                    title = "Auto Connect",
                    subtitle = "Connect automatically on device boot",
                    checked = settings.autoConnectOnBoot,
                    onCheckedChange = viewModel::setAutoConnectOnBoot,
                )

                SettingsRowDivider()

                SettingsToggleRow(
                    icon = Icons.Rounded.Autorenew,
                    title = "Automatic Reconnection",
                    subtitle = "Reconnect if your network drops",
                    checked = settings.reconnectOnNetworkChange,
                    onCheckedChange = viewModel::setReconnectOnNetworkChange,
                )
            }

            // Network Settings Group
            SettingsGroup(title = "Network") {
                SettingsActionRow(
                    icon = Icons.AutoMirrored.Rounded.CallSplit,
                    title = "Split Tunneling",
                    subtitle = "Choose apps that bypass or use the VPN",
                    trailingText = splitTunnelBadge,
                    onClick = {
                        viewModel.loadInstalledApps(includeSystemApps = false)
                        showSplitTunnelSheet = true
                    },
                )

                SettingsRowDivider()

                SettingsActionRow(
                    icon = Icons.Rounded.Dns,
                    title = "DNS & Routing",
                    subtitle = formatDnsSubtitle(settings.dnsPrimary),
                    onClick = { showDnsSheet = true },
                )
            }

            // Application Settings Group
            SettingsGroup(title = "Application") {
                SettingsActionRow(
                    icon = Icons.Rounded.Language,
                    title = "Language",
                    subtitle = "English",
                    onClick = {
                        showInfoDialog = "Language" to "VoidRay currently uses English for clear, consistent technical labels across all engines."
                    },
                )

                SettingsRowDivider()

                SettingsActionRow(
                    icon = Icons.Rounded.DarkMode,
                    title = "Theme",
                    subtitle = "Dark",
                    onClick = {
                        showInfoDialog = "StarRay Dark System" to "VoidRay uses the obsidian dark palette (#090D16) designed for low-glare readability and high contrast."
                    },
                )

                SettingsRowDivider()

                SettingsActionRow(
                    icon = Icons.Rounded.Terminal,
                    title = "Connection Logs",
                    subtitle = "${logs.size} sanitized entries • Level: ${settings.logLevel.name}",
                    onClick = { showLogsSheet = true },
                )

                SettingsRowDivider()

                // About VoidRay row with App Icon
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showAboutDialog = true }
                        .padding(VoidRayTheme.spacing.gutterLg),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterMd),
                    ) {
                        VoidRayAppIcon(size = 24.dp, shape = VoidRayTheme.shapes.sm)
                        Column {
                            Text(
                                text = "About VoidRay",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Version ${viewModel.deviceInfo.appVersionName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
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

    // Split Tunneling Sheet
    if (showSplitTunnelSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSplitTunnelSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            SplitTunnelSheetContent(
                settings = settings,
                apps = installedApps,
                isLoading = isLoadingApps,
                onModeChange = viewModel::setSplitTunnelMode,
                onTogglePackage = viewModel::toggleSplitTunnelPackage,
            )
        }
    }

    // DNS & Routing Sheet
    if (showDnsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showDnsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            DnsAndRoutingSheetContent(
                settings = settings,
                onSave = { primary, secondary, routing, mtu, ipv6, sniffing, fakeDns ->
                    showDnsSheet = false
                    viewModel.updateDnsAndRouting(
                        dnsPrimary = primary,
                        dnsSecondary = secondary,
                        routingMode = routing,
                        mtu = mtu,
                        ipv6Enabled = ipv6,
                        enableSniffing = sniffing,
                        enableFakeDns = fakeDns,
                    )
                },
            )
        }
    }

    // Logs Sheet
    if (showLogsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showLogsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            LogsSheetContent(
                logs = logs,
                currentLevel = settings.logLevel,
                onSelectLevel = viewModel::setLogLevel,
                onClearLogs = viewModel::clearLogs,
            )
        }
    }

    // About Dialog
    if (showAboutDialog) {
        AboutVoidRayDialog(
            deviceInfo = viewModel.deviceInfo,
            nativeEngineVersion = viewModel.nativeEngineVersion,
            onDismiss = { showAboutDialog = false },
            onResetDefaults = {
                showAboutDialog = false
                viewModel.resetDefaults()
            },
        )
    }

    showInfoDialog?.let { (title, body) ->
        AlertDialog(
            onDismissRequest = { showInfoDialog = null },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            shape = VoidRayTheme.shapes.lg,
            title = { Text(title, style = MaterialTheme.typography.titleLarge) },
            text = { Text(body, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = { showInfoDialog = null }) {
                    Text("OK", color = MaterialTheme.colorScheme.primary)
                }
            },
        )
    }
}

@Composable
private fun SettingsGroup(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterSm)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = VoidRayTheme.spacing.gutterXs),
        )
        StarRayCard(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

@Composable
private fun SettingsRowDivider() {
    HorizontalDivider(
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

@Composable
private fun EngineSegmentedControl(
    selectedEngine: VpnEngineType,
    onSelectEngine: (VpnEngineType) -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EnginePillOption(
            label = "sing-box",
            selected = selectedEngine == VpnEngineType.SING_BOX,
            onClick = { onSelectEngine(VpnEngineType.SING_BOX) },
        )
        EnginePillOption(
            label = "Xray",
            selected = selectedEngine == VpnEngineType.XRAY,
            onClick = { onSelectEngine(VpnEngineType.XRAY) },
        )
    }
}

@Composable
private fun EnginePillOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        animationSpec = VoidRayMotion.stateChangeSpec(),
        label = "engineBg",
    )
    val fg by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = VoidRayMotion.stateChangeSpec(),
        label = "engineFg",
    )

    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(VoidRayTheme.spacing.gutterLg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterMd),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(modifier = Modifier.width(VoidRayTheme.spacing.gutterMd))
        StarRaySwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    trailingText: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(VoidRayTheme.spacing.gutterLg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterMd),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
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
            horizontalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterXs),
        ) {
            if (trailingText != null) {
                Text(
                    text = trailingText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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

@Composable
private fun SplitTunnelSheetContent(
    settings: AppSettings,
    apps: List<InstalledAppInfo>,
    isLoading: Boolean,
    onModeChange: (SplitTunnelMode) -> Unit,
    onTogglePackage: (String) -> Unit,
) {
    var filter by remember { mutableStateOf("") }
    val filteredApps = remember(apps, filter) {
        val q = filter.trim().lowercase(Locale.US)
        if (q.isEmpty()) apps else apps.filter {
            it.appName.lowercase(Locale.US).contains(q) || it.packageName.lowercase(Locale.US).contains(q)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = VoidRayTheme.spacing.pageMargin)
            .padding(bottom = VoidRayTheme.spacing.gutterLg),
        verticalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterMd),
    ) {
        Text("Split Tunneling", style = MaterialTheme.typography.titleLarge)
        Text(
            text = "Control which installed apps bypass or route through the VPN tunnel.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterSm),
        ) {
            SelectableChip(
                label = "Disabled",
                selected = settings.splitTunnelMode == SplitTunnelMode.DISABLED,
                onClick = { onModeChange(SplitTunnelMode.DISABLED) },
            )
            SelectableChip(
                label = "Exclude Selected",
                selected = settings.splitTunnelMode == SplitTunnelMode.EXCLUDE_APPS,
                onClick = { onModeChange(SplitTunnelMode.EXCLUDE_APPS) },
            )
            SelectableChip(
                label = "Only Selected",
                selected = settings.splitTunnelMode == SplitTunnelMode.INCLUDE_APPS,
                onClick = { onModeChange(SplitTunnelMode.INCLUDE_APPS) },
            )
        }

        OutlinedTextField(
            value = filter,
            onValueChange = { filter = it },
            placeholder = { Text("Filter apps...") },
            singleLine = true,
            colors = starRayTextFieldColors(),
            shape = VoidRayTheme.shapes.default,
            modifier = Modifier.fillMaxWidth(),
        )

        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(items = filteredApps, key = { it.packageName }) { app ->
                    val checked = app.packageName in settings.splitTunnelPackages
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(VoidRayTheme.shapes.default)
                            .clickable { onTogglePackage(app.packageName) }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = app.appName,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = app.packageName,
                                style = VoidRayTheme.mono.monoSm,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { onTogglePackage(app.packageName) },
                            colors = CheckboxDefaults.colors(
                                checkedColor = MaterialTheme.colorScheme.primary,
                                checkmarkColor = MaterialTheme.colorScheme.onPrimary,
                                uncheckedColor = MaterialTheme.colorScheme.outline,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DnsAndRoutingSheetContent(
    settings: AppSettings,
    onSave: (
        dnsPrimary: String,
        dnsSecondary: String,
        routingMode: RoutingMode,
        mtu: Int,
        ipv6Enabled: Boolean,
        enableSniffing: Boolean,
        enableFakeDns: Boolean,
    ) -> Unit,
) {
    var primaryDns by remember(settings) { mutableStateOf(settings.dnsPrimary) }
    var secondaryDns by remember(settings) { mutableStateOf(settings.dnsSecondary) }
    var routingMode by remember(settings) { mutableStateOf(settings.routingMode) }
    var mtuText by remember(settings) { mutableStateOf(settings.mtu.toString()) }
    var ipv6Enabled by remember(settings) { mutableStateOf(settings.ipv6Enabled) }
    var enableSniffing by remember(settings) { mutableStateOf(settings.enableSniffing) }
    var enableFakeDns by remember(settings) { mutableStateOf(settings.enableFakeDns) }

    val presets = listOf(
        Triple("Cloudflare", "1.1.1.1", "1.0.0.1"),
        Triple("Google", "8.8.8.8", "8.8.4.4"),
        Triple("Quad9", "9.9.9.9", "149.112.112.112"),
        Triple("AdGuard", "94.140.14.14", "94.140.15.15"),
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = VoidRayTheme.spacing.pageMargin)
            .padding(bottom = VoidRayTheme.spacing.gutterLg),
        verticalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterMd),
    ) {
        Text("DNS & Routing", style = MaterialTheme.typography.titleLarge)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterSm),
        ) {
            presets.forEach { (label, p, s) ->
                SelectableChip(
                    label = label,
                    selected = primaryDns == p,
                    onClick = {
                        primaryDns = p
                        secondaryDns = s
                    },
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterSm),
        ) {
            OutlinedTextField(
                value = primaryDns,
                onValueChange = { primaryDns = it },
                label = { Text("Primary DNS") },
                singleLine = true,
                colors = starRayTextFieldColors(),
                shape = VoidRayTheme.shapes.default,
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = secondaryDns,
                onValueChange = { secondaryDns = it },
                label = { Text("Secondary DNS") },
                singleLine = true,
                colors = starRayTextFieldColors(),
                shape = VoidRayTheme.shapes.default,
                modifier = Modifier.weight(1f),
            )
        }

        Text(
            text = "Routing Mode",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterSm),
        ) {
            SelectableChip(
                label = "Bypass LAN",
                selected = routingMode == RoutingMode.BYPASS_LAN,
                onClick = { routingMode = RoutingMode.BYPASS_LAN },
            )
            SelectableChip(
                label = "Global",
                selected = routingMode == RoutingMode.GLOBAL,
                onClick = { routingMode = RoutingMode.GLOBAL },
            )
            SelectableChip(
                label = "Bypass LAN & Local",
                selected = routingMode == RoutingMode.BYPASS_LAN_AND_LOCAL_DOMAINS,
                onClick = { routingMode = RoutingMode.BYPASS_LAN_AND_LOCAL_DOMAINS },
            )
        }

        OutlinedTextField(
            value = mtuText,
            onValueChange = { input -> mtuText = input.filter { it.isDigit() } },
            label = { Text("TUN MTU (${Constants.MIN_MTU}–${Constants.MAX_MTU})") },
            singleLine = true,
            colors = starRayTextFieldColors(),
            shape = VoidRayTheme.shapes.default,
            modifier = Modifier.fillMaxWidth(),
        )

        CompactSheetSwitchRow(
            title = "IPv6 Routing",
            subtitle = "Enable IPv6 addresses inside the tunnel",
            checked = ipv6Enabled,
            onCheckedChange = { ipv6Enabled = it },
        )
        CompactSheetSwitchRow(
            title = "Traffic Sniffing",
            subtitle = "Detect destination domains for accurate routing",
            checked = enableSniffing,
            onCheckedChange = { enableSniffing = it },
        )
        CompactSheetSwitchRow(
            title = "FakeDNS",
            subtitle = "Reduce DNS round-trips for proxied domains",
            checked = enableFakeDns,
            onCheckedChange = { enableFakeDns = it },
        )

        Button(
            onClick = {
                val parsedMtu = (mtuText.toIntOrNull() ?: Constants.DEFAULT_MTU)
                    .coerceIn(Constants.MIN_MTU, Constants.MAX_MTU)
                onSave(
                    primaryDns.ifBlank { Constants.DEFAULT_DNS_PRIMARY },
                    secondaryDns.ifBlank { Constants.DEFAULT_DNS_SECONDARY },
                    routingMode,
                    parsedMtu,
                    ipv6Enabled,
                    enableSniffing,
                    enableFakeDns,
                )
            },
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            shape = VoidRayTheme.shapes.default,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
        ) {
            Text("Save Settings", style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun LogsSheetContent(
    logs: List<VoidRayLogEntry>,
    currentLevel: LogLevelPreference,
    onSelectLevel: (LogLevelPreference) -> Unit,
    onClearLogs: () -> Unit,
) {
    val context = LocalContext.current
    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = VoidRayTheme.spacing.pageMargin)
            .padding(bottom = VoidRayTheme.spacing.gutterLg),
        verticalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterMd),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Connection Logs", style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterSm)) {
                TextButton(
                    onClick = {
                        val text = logs.joinToString("\n") { entry ->
                            "[${timeFormatter.format(Date(entry.timestampMs))}] ${entry.level.name}/${entry.tag}: ${entry.message}"
                        }
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("VoidRay Logs", text))
                        Toast.makeText(context, "Copied ${logs.size} log lines", Toast.LENGTH_SHORT).show()
                    },
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Copy")
                }
                TextButton(onClick = onClearLogs) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Clear")
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterSm),
        ) {
            LogLevelPreference.entries.forEach { level ->
                SelectableChip(
                    label = level.name,
                    selected = currentLevel == level,
                    onClick = { onSelectLevel(level) },
                )
            }
        }

        if (logs.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "No log entries recorded yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .clip(VoidRayTheme.shapes.default)
                    .background(MaterialTheme.colorScheme.background)
                    .padding(VoidRayTheme.spacing.gutterMd),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(logs.asReversed()) { entry ->
                    val levelColor = when (entry.level) {
                        VoidRayLogLevel.ERROR -> MaterialTheme.colorScheme.error
                        VoidRayLogLevel.WARN -> VoidRayTheme.colors.warning
                        VoidRayLogLevel.INFO -> MaterialTheme.colorScheme.primary
                        VoidRayLogLevel.DEBUG -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Text(
                        text = "${timeFormatter.format(Date(entry.timestampMs))} [${entry.level.name}] ${entry.tag}: ${entry.message}",
                        style = VoidRayTheme.mono.monoSm,
                        color = levelColor,
                    )
                }
            }
        }
    }
}

@Composable
private fun AboutVoidRayDialog(
    deviceInfo: DeviceInfo,
    nativeEngineVersion: String,
    onDismiss: () -> Unit,
    onResetDefaults: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        shape = VoidRayTheme.shapes.lg,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterMd),
            ) {
                VoidRayAppIcon(size = 32.dp, shape = VoidRayTheme.shapes.sm)
                Text("VoidRay", style = MaterialTheme.typography.titleLarge)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AboutInfoLine("App Version", "${deviceInfo.appVersionName} (${deviceInfo.appVersionCode})")
                AboutInfoLine("Engine Flavor", deviceInfo.flavorEngine)
                AboutInfoLine("Core Version", nativeEngineVersion)
                AboutInfoLine("Android", "${deviceInfo.androidVersion} (API ${deviceInfo.apiLevel})")
                AboutInfoLine("Device", deviceInfo.deviceModel)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = {
            TextButton(onClick = onResetDefaults) {
                Text("Reset Defaults", color = MaterialTheme.colorScheme.error)
            }
        },
    )
}

@Composable
private fun AboutInfoLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = VoidRayTheme.mono.monoSm,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun CompactSheetSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(VoidRayTheme.spacing.gutterMd))
        StarRaySwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SelectableChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = VoidRayTheme.shapes.pill,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        contentColor = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

private fun formatDnsSubtitle(dnsPrimary: String): String {
    return when (dnsPrimary.trim()) {
        "1.1.1.1" -> "Cloudflare (1.1.1.1)"
        "8.8.8.8" -> "Google (8.8.8.8)"
        "9.9.9.9" -> "Quad9 (9.9.9.9)"
        "94.140.14.14" -> "AdGuard (94.140.14.14)"
        else -> dnsPrimary
    }
}
