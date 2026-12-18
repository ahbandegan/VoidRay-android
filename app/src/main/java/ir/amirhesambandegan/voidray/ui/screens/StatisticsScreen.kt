package ir.amirhesambandegan.voidray.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.amirhesambandegan.voidray.data.viewModel.DailyTrafficBar
import ir.amirhesambandegan.voidray.data.viewModel.StatisticsViewModel
import ir.amirhesambandegan.voidray.domain.model.TrafficRecord
import ir.amirhesambandegan.voidray.domain.model.VpnConnectionState
import ir.amirhesambandegan.voidray.ui.components.StarRayCard
import ir.amirhesambandegan.voidray.ui.components.StarRayCircleIconButton
import ir.amirhesambandegan.voidray.ui.components.UiFormatters
import ir.amirhesambandegan.voidray.ui.theme.VoidRayTheme
import kotlinx.coroutines.delay
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun StatisticsScreen(
    onNavigateBack: () -> Unit,
    viewModel: StatisticsViewModel = koinViewModel(),
) {
    val vpnState by viewModel.vpnState.collectAsStateWithLifecycle()
    val liveStats by viewModel.liveStats.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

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

    val isConnected = vpnState is VpnConnectionState.Connected
    val currentDurationMs = if (isConnected) {
        maxOf(liveDurationMs, liveStats.connectedDurationMs)
    } else {
        0L
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = VoidRayTheme.spacing.pageMargin),
    ) {
        // Contextual Header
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
                StarRayCircleIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back to Home",
                    onClick = onNavigateBack,
                )
                Text(
                    text = "Statistics",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            Surface(
                onClick = viewModel::cycleRange,
                shape = VoidRayTheme.shapes.pill,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
            ) {
                Text(
                    text = uiState.range.chipLabel,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(
                        horizontal = VoidRayTheme.spacing.gutterMd,
                        vertical = VoidRayTheme.spacing.gutterXs + 2.dp,
                    ),
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = VoidRayTheme.spacing.gutterXl),
            verticalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterLg),
        ) {
            // Current Speeds
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterMd),
            ) {
                CurrentSpeedMetricCard(
                    title = "Current Download",
                    value = UiFormatters.formatLiveSpeed(
                        if (isConnected) liveStats.downloadSpeedBytesPerSec else 0L,
                    ),
                    icon = Icons.Rounded.ArrowDownward,
                    iconTint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
                CurrentSpeedMetricCard(
                    title = "Current Upload",
                    value = UiFormatters.formatLiveSpeed(
                        if (isConnected) liveStats.uploadSpeedBytesPerSec else 0L,
                    ),
                    icon = Icons.Rounded.ArrowUpward,
                    iconTint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }

            // Totals & Usage 2x2 Grid
            Column(verticalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterMd)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterMd),
                ) {
                    SummaryMetricCard(
                        title = "Total Download",
                        value = UiFormatters.formatBytes(uiState.totalDownloadBytes),
                        subtitle = uiState.range.subtitleLabel,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    SummaryMetricCard(
                        title = "Total Upload",
                        value = UiFormatters.formatBytes(uiState.totalUploadBytes),
                        subtitle = uiState.range.subtitleLabel,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterMd),
                ) {
                    SummaryMetricCard(
                        title = "Data Usage",
                        value = UiFormatters.formatBytes(uiState.combinedBytes),
                        subtitle = "Combined traffic",
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    SummaryMetricCard(
                        title = "Connection Duration",
                        value = UiFormatters.formatTimerHms(currentDurationMs),
                        subtitle = "${UiFormatters.formatCompactDuration(uiState.periodDurationMs)} total",
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
            }

            // 7-Day Traffic History Bar Chart
            TrafficHistoryChartCard(bars = uiState.dailyBars)

            // Recent Sessions (when history exists)
            if (uiState.recentSessions.isNotEmpty()) {
                RecentSessionsCard(
                    sessions = uiState.recentSessions,
                    onClearHistory = viewModel::clearHistory,
                )
            }
        }
    }
}

@Composable
private fun CurrentSpeedMetricCard(
    title: String,
    value: String,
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
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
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
                text = value,
                style = VoidRayTheme.mono.monoLg,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SummaryMetricCard(
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    StarRayCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(VoidRayTheme.spacing.gutterLg),
            verticalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterXs),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = VoidRayTheme.mono.monoLg,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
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
}

@Composable
private fun TrafficHistoryChartCard(
    bars: List<DailyTrafficBar>,
) {
    val maxBytes = remember(bars) {
        bars.maxOfOrNull { maxOf(it.downloadBytes, it.uploadBytes) }?.coerceAtLeast(1L) ?: 1L
    }
    val hasAnyTraffic = remember(bars) {
        bars.any { it.downloadBytes > 0L || it.uploadBytes > 0L }
    }

    StarRayCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(VoidRayTheme.spacing.gutterLg),
            verticalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterMd),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Traffic History",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Daily download and upload volume",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterMd),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ChartLegendDot(color = MaterialTheme.colorScheme.primary, label = "Down")
                    ChartLegendDot(color = MaterialTheme.colorScheme.secondary, label = "Up")
                }
            }

            // 7-Day Bar Area
            val maxBarHeightDp = 112.dp
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(144.dp)
                    .padding(top = VoidRayTheme.spacing.gutterMd, bottom = VoidRayTheme.spacing.gutterSm),
                horizontalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterSm),
                verticalAlignment = Alignment.Bottom,
            ) {
                bars.forEach { bar ->
                    val downFraction = if (hasAnyTraffic) {
                        (bar.downloadBytes.toFloat() / maxBytes.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    val upFraction = if (hasAnyTraffic) {
                        (bar.uploadBytes.toFloat() / maxBytes.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }

                    val downHeight = if (bar.downloadBytes > 0L) {
                        (maxBarHeightDp * downFraction).coerceAtLeast(8.dp)
                    } else {
                        4.dp
                    }
                    val upHeight = if (bar.uploadBytes > 0L) {
                        (maxBarHeightDp * upFraction).coerceAtLeast(6.dp)
                    } else {
                        4.dp
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(10.dp)
                                .height(downHeight)
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    if (bar.downloadBytes > 0L) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                ),
                        )
                        Box(
                            modifier = Modifier
                                .width(10.dp)
                                .height(upHeight)
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    if (bar.uploadBytes > 0L) {
                                        MaterialTheme.colorScheme.secondary
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                ),
                        )
                    }
                }
            }

            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
            )

            // Day Labels
            Row(modifier = Modifier.fillMaxWidth()) {
                bars.forEach { bar ->
                    Text(
                        text = bar.dayLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (bar.isToday) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun ChartLegendDot(
    color: Color,
    label: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterXs),
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun RecentSessionsCard(
    sessions: List<TrafficRecord>,
    onClearHistory: () -> Unit,
) {
    StarRayCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(VoidRayTheme.spacing.gutterLg),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Recent Sessions",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Surface(
                    onClick = onClearHistory,
                    shape = VoidRayTheme.shapes.sm,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Clear",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            sessions.forEachIndexed { index, record ->
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = VoidRayTheme.spacing.gutterLg,
                            vertical = VoidRayTheme.spacing.gutterMd,
                        ),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = record.profileName,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${UiFormatters.formatCompactDuration(record.durationMs)} • ${record.engineType.configKey}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.width(VoidRayTheme.spacing.gutterSm))
                    Text(
                        text = UiFormatters.formatBytes(record.totalBytes),
                        style = VoidRayTheme.mono.monoSm,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (index == sessions.lastIndex) {
                    Spacer(modifier = Modifier.height(VoidRayTheme.spacing.gutterXs))
                }
            }
        }
    }
}
