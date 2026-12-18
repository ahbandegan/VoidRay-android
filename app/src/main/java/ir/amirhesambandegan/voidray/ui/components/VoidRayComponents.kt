package ir.amirhesambandegan.voidray.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import ir.amirhesambandegan.voidray.R
import ir.amirhesambandegan.voidray.domain.model.ProxyProtocol
import ir.amirhesambandegan.voidray.domain.model.VpnConnectionState
import ir.amirhesambandegan.voidray.ui.theme.VoidRayMotion
import ir.amirhesambandegan.voidray.ui.theme.VoidRayTheme

/**
 * Safely renders the app's adaptive launcher icon on all Android API levels (24–37)
 * without triggering Compose's `painterResource` restriction on `<adaptive-icon>` XML.
 */
@Composable
fun VoidRayAppIcon(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    shape: Shape = VoidRayTheme.shapes.default,
) {
    val context = LocalContext.current
    val sizePx = with(LocalDensity.current) { size.roundToPx().coerceAtLeast(1) }
    val bitmap = remember(context, sizePx) {
        runCatching {
            ContextCompat.getDrawable(context, R.mipmap.ic_launcher)
                ?.toBitmap(width = sizePx, height = sizePx)
                ?.asImageBitmap()
        }.getOrNull()
    }

    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = "VoidRay",
            modifier = modifier
                .size(size)
                .clip(shape),
        )
    } else {
        Box(
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = "VoidRay",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(size * 0.6f),
            )
        }
    }
}

/**
 * Canonical StarRay Dark System card: tonal surface stepping + subtle 1dp hairline border.
 */
@Composable
fun StarRayCard(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    containerColor: Color = if (highlighted) {
        MaterialTheme.colorScheme.surfaceContainer
    } else {
        MaterialTheme.colorScheme.surface
    },
    borderColor: Color = if (highlighted) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    },
    shape: Shape = VoidRayTheme.shapes.md,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val animatedBorder by animateColorAsState(
        targetValue = borderColor,
        animationSpec = VoidRayMotion.stateChangeSpec(),
        label = "cardBorder",
    )
    val animatedContainer by animateColorAsState(
        targetValue = containerColor,
        animationSpec = VoidRayMotion.stateChangeSpec(),
        label = "cardContainer",
    )

    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            color = animatedContainer,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, animatedBorder),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
        ) {
            Column(content = content)
        }
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = animatedContainer,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, animatedBorder),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
        ) {
            Column(content = content)
        }
    }
}

/**
 * Circular 40dp icon button used in screen headers (Statistics, Back, Refresh).
 */
@Composable
fun StarRayCircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    containerColor: Color = MaterialTheme.colorScheme.surface,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.size(size),
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 0.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

/**
 * Pill status chip matching Stitch's `chip-with-icon` for every [VpnConnectionState].
 */
@Composable
fun ConnectionStatusPill(
    vpnState: VpnConnectionState,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val extended = VoidRayTheme.colors
    val scheme = MaterialTheme.colorScheme

    val (bg, fg, icon, label) = when (vpnState) {
        is VpnConnectionState.Connected -> StatusStyle(
            bg = extended.successContainer,
            fg = extended.onSuccessContainer,
            icon = if (compact) Icons.Rounded.CheckCircle else Icons.Rounded.VerifiedUser,
            label = "Connected",
        )

        is VpnConnectionState.Connecting,
        is VpnConnectionState.Preparing -> StatusStyle(
            bg = scheme.primaryContainer,
            fg = scheme.onPrimaryContainer,
            icon = Icons.Rounded.Sync,
            label = "Connecting",
        )

        is VpnConnectionState.Reconnecting -> StatusStyle(
            bg = scheme.primaryContainer,
            fg = scheme.onPrimaryContainer,
            icon = Icons.Rounded.Sync,
            label = "Reconnecting",
        )

        is VpnConnectionState.Disconnecting -> StatusStyle(
            bg = scheme.surfaceContainerHigh,
            fg = scheme.onSurfaceVariant,
            icon = Icons.Rounded.Sync,
            label = "Disconnecting",
        )

        is VpnConnectionState.Error -> StatusStyle(
            bg = scheme.errorContainer,
            fg = scheme.onErrorContainer,
            icon = Icons.Rounded.ErrorOutline,
            label = "Error",
        )

        is VpnConnectionState.Disconnected -> StatusStyle(
            bg = scheme.surfaceContainerHigh,
            fg = scheme.onSurfaceVariant,
            icon = Icons.Rounded.GppMaybe,
            label = "Disconnected",
        )
    }

    val animatedBg by animateColorAsState(bg, VoidRayMotion.stateChangeSpec(), label = "pillBg")
    val animatedFg by animateColorAsState(fg, VoidRayMotion.stateChangeSpec(), label = "pillFg")

    Row(
        modifier = modifier
            .clip(VoidRayTheme.shapes.pill)
            .background(animatedBg)
            .padding(
                horizontal = VoidRayTheme.spacing.gutterMd,
                vertical = VoidRayTheme.spacing.gutterXs + 2.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterXs),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = animatedFg,
            modifier = Modifier.size(if (compact) 14.dp else 16.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = animatedFg,
            maxLines = 1,
        )
    }
}

private data class StatusStyle(
    val bg: Color,
    val fg: Color,
    val icon: ImageVector,
    val label: String,
)

@Composable
fun latencyColor(latencyMs: Long?): Color {
    return when {
        latencyMs == null -> MaterialTheme.colorScheme.onSurfaceVariant
        latencyMs < 0L -> MaterialTheme.colorScheme.error
        latencyMs < 500L -> VoidRayTheme.colors.success
        latencyMs <= 1_100L -> VoidRayTheme.colors.warning
        else -> MaterialTheme.colorScheme.error
    }
}

@Composable
fun LatencyPill(
    latencyMs: Long?,
    modifier: Modifier = Modifier,
) {
    val isGood = latencyMs != null && latencyMs in 0L..499L
    val isWarn = latencyMs != null && latencyMs in 500L..1_100L
    val isBad = latencyMs != null && (latencyMs < 0L || latencyMs > 1_100L)

    val bg = when {
        isGood -> VoidRayTheme.colors.successContainer
        isWarn -> VoidRayTheme.colors.warning.copy(alpha = 0.18f)
        isBad -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val fg = when {
        isGood -> VoidRayTheme.colors.onSuccessContainer
        isWarn -> VoidRayTheme.colors.warning
        isBad -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = modifier
            .clip(VoidRayTheme.shapes.pill)
            .background(bg)
            .padding(horizontal = VoidRayTheme.spacing.gutterSm, vertical = VoidRayTheme.spacing.gutterXs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterXs),
    ) {
        Icon(
            imageVector = Icons.Rounded.SignalCellularAlt,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = UiFormatters.formatLatency(latencyMs),
            style = VoidRayTheme.mono.monoSm,
            color = fg,
            maxLines = 1,
        )
    }
}

/**
 * Protocol badge pill matching Stitch's VLESS / VMess / Trojan / Shadowsocks chips.
 */
@Composable
fun ProtocolBadge(
    protocol: ProxyProtocol,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val (bg, fg) = when (protocol) {
        ProxyProtocol.VLESS -> scheme.primaryContainer to scheme.onPrimaryContainer
        ProxyProtocol.VMESS -> scheme.secondaryContainer to scheme.onSecondaryContainer
        ProxyProtocol.HYSTERIA2,
        ProxyProtocol.TUIC -> VoidRayTheme.colors.successContainer to VoidRayTheme.colors.onSuccessContainer
        else -> scheme.surfaceContainerHigh to scheme.onSurface
    }

    Box(
        modifier = modifier
            .clip(VoidRayTheme.shapes.pill)
            .background(bg)
            .padding(horizontal = VoidRayTheme.spacing.gutterSm, vertical = VoidRayTheme.spacing.gutterXs),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = protocol.displayName,
            style = MaterialTheme.typography.labelMedium,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * StarRay cyan-to-blue gradient pill switch matching Stitch `settings/code.html`.
 */
@Composable
fun StarRaySwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 24.dp else 4.dp,
        animationSpec = VoidRayMotion.stateChangeSpec(),
        label = "switchThumbOffset",
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = VoidRayMotion.stateChangeSpec(),
        label = "switchThumbColor",
    )

    val interactionSource = remember { MutableInteractionSource() }
    val trackModifier = if (checked) {
        Modifier.background(VoidRayTheme.colors.accentGradient, CircleShape)
    } else {
        Modifier
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)
            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
    }

    Box(
        modifier = modifier
            .size(width = 48.dp, height = 28.dp)
            .clip(CircleShape)
            .then(trackModifier)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) },
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(20.dp)
                .clip(CircleShape)
                .background(thumbColor),
        )
    }
}

@Composable
fun StarRaySectionHeader(
    title: String,
    trailing: String? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (trailing != null) {
            Text(
                text = trailing,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun StarRayEmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    StarRayCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(VoidRayTheme.spacing.gutterXl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(VoidRayTheme.spacing.gutterSm),
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(modifier = Modifier.height(VoidRayTheme.spacing.gutterXs))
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
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(VoidRayTheme.spacing.gutterSm))
                Surface(
                    onClick = onAction,
                    shape = VoidRayTheme.shapes.default,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}
