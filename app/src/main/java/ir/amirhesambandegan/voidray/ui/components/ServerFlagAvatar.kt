package ir.amirhesambandegan.voidray.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Circular 40dp vector flag badge matching the Stitch StarRay server list & dashboard cards.
 * Falls back cleanly to a subtle globe icon when the server name/host has no recognized country.
 */
@Composable
fun ServerFlagAvatar(
    serverName: String,
    serverHost: String,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
) {
    val country = CountryCode.detect(serverName, serverHost)

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (country != null) {
            CountryFlagCanvas(
                country = country,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Public,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(size * 0.52f),
            )
        }
    }
}

@Composable
private fun CountryFlagCanvas(
    country: CountryCode,
    modifier: Modifier = Modifier,
) {
    val flagBlack = Color(0xFF111827)
    val flagRed = Color(0xFFDC2626)
    val flagGold = Color(0xFFF59E0B)
    val flagWhite = Color(0xFFF8FAFC)
    val flagBlue = Color(0xFF2563EB)
    val flagNavy = Color(0xFF1E3A8A)
    val flagGreen = Color(0xFF10B981)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val thirdH = h / 3f
        val thirdW = w / 3f

        when (country) {
            CountryCode.DE -> {
                drawRect(flagBlack, Offset(0f, 0f), Size(w, thirdH))
                drawRect(flagRed, Offset(0f, thirdH), Size(w, thirdH))
                drawRect(flagGold, Offset(0f, thirdH * 2f), Size(w, h - thirdH * 2f))
            }

            CountryCode.NL -> {
                drawRect(flagRed, Offset(0f, 0f), Size(w, thirdH))
                drawRect(flagWhite, Offset(0f, thirdH), Size(w, thirdH))
                drawRect(flagBlue, Offset(0f, thirdH * 2f), Size(w, h - thirdH * 2f))
            }

            CountryCode.GB -> {
                drawRect(flagNavy, Offset.Zero, size)
                drawLine(flagWhite, Offset(0f, 0f), Offset(w, h), strokeWidth = w * 0.16f)
                drawLine(flagWhite, Offset(w, 0f), Offset(0f, h), strokeWidth = w * 0.16f)
                drawLine(flagWhite, Offset(w / 2f, 0f), Offset(w / 2f, h), strokeWidth = w * 0.26f)
                drawLine(flagWhite, Offset(0f, h / 2f), Offset(w, h / 2f), strokeWidth = h * 0.26f)
                drawLine(flagRed, Offset(w / 2f, 0f), Offset(w / 2f, h), strokeWidth = w * 0.14f)
                drawLine(flagRed, Offset(0f, h / 2f), Offset(w, h / 2f), strokeWidth = h * 0.14f)
            }

            CountryCode.US -> {
                drawRect(flagWhite, Offset.Zero, size)
                val stripeH = h / 7f
                for (i in 0 until 7 step 2) {
                    drawRect(flagRed, Offset(0f, i * stripeH), Size(w, stripeH))
                }
                drawRect(flagNavy, Offset.Zero, Size(w * 0.52f, h * 0.54f))
            }

            CountryCode.SG -> {
                drawRect(flagRed, Offset.Zero, Size(w, h / 2f))
                drawRect(flagWhite, Offset(0f, h / 2f), Size(w, h / 2f))
                drawCircle(flagWhite, radius = w * 0.13f, center = Offset(w * 0.32f, h * 0.26f))
            }

            CountryCode.JP -> {
                drawRect(flagWhite, Offset.Zero, size)
                drawCircle(flagRed, radius = w * 0.23f, center = Offset(w / 2f, h / 2f))
            }

            CountryCode.FR -> {
                drawRect(flagNavy, Offset(0f, 0f), Size(thirdW, h))
                drawRect(flagWhite, Offset(thirdW, 0f), Size(thirdW, h))
                drawRect(flagRed, Offset(thirdW * 2f, 0f), Size(w - thirdW * 2f, h))
            }

            CountryCode.CA -> {
                drawRect(flagRed, Offset(0f, 0f), Size(w * 0.26f, h))
                drawRect(flagWhite, Offset(w * 0.26f, 0f), Size(w * 0.48f, h))
                drawRect(flagRed, Offset(w * 0.74f, 0f), Size(w * 0.26f, h))
                drawCircle(flagRed, radius = w * 0.14f, center = Offset(w / 2f, h / 2f))
            }

            CountryCode.TR -> {
                drawRect(flagRed, Offset.Zero, size)
                drawCircle(flagWhite, radius = w * 0.21f, center = Offset(w * 0.44f, h / 2f))
                drawCircle(flagRed, radius = w * 0.17f, center = Offset(w * 0.49f, h / 2f))
                drawCircle(flagWhite, radius = w * 0.07f, center = Offset(w * 0.67f, h / 2f))
            }

            CountryCode.FI -> {
                drawRect(flagWhite, Offset.Zero, size)
                drawRect(flagNavy, Offset(w * 0.30f, 0f), Size(w * 0.20f, h))
                drawRect(flagNavy, Offset(0f, h * 0.40f), Size(w, h * 0.20f))
            }

            CountryCode.SE -> {
                drawRect(flagBlue, Offset.Zero, size)
                drawRect(flagGold, Offset(w * 0.30f, 0f), Size(w * 0.18f, h))
                drawRect(flagGold, Offset(0f, h * 0.41f), Size(w, h * 0.18f))
            }

            CountryCode.CH -> {
                drawRect(flagRed, Offset.Zero, size)
                drawRect(flagWhite, Offset(w * 0.41f, h * 0.22f), Size(w * 0.18f, h * 0.56f))
                drawRect(flagWhite, Offset(w * 0.22f, h * 0.41f), Size(w * 0.56f, h * 0.18f))
            }

            CountryCode.AE -> {
                drawRect(flagGreen, Offset(w * 0.28f, 0f), Size(w * 0.72f, thirdH))
                drawRect(flagWhite, Offset(w * 0.28f, thirdH), Size(w * 0.72f, thirdH))
                drawRect(flagBlack, Offset(w * 0.28f, thirdH * 2f), Size(w * 0.72f, h - thirdH * 2f))
                drawRect(flagRed, Offset.Zero, Size(w * 0.28f, h))
            }

            CountryCode.AU -> {
                drawRect(flagNavy, Offset.Zero, size)
                drawRect(flagRed, Offset(0f, 0f), Size(w * 0.45f, h * 0.45f))
                drawCircle(flagWhite, radius = w * 0.08f, center = Offset(w * 0.72f, h * 0.36f))
                drawCircle(flagWhite, radius = w * 0.06f, center = Offset(w * 0.66f, h * 0.66f))
            }

            CountryCode.HK -> {
                drawRect(flagRed, Offset.Zero, size)
                drawCircle(flagWhite, radius = w * 0.20f, center = Offset(w / 2f, h / 2f))
            }

            CountryCode.KR -> {
                drawRect(flagWhite, Offset.Zero, size)
                drawCircle(flagRed, radius = w * 0.22f, center = Offset(w / 2f, h * 0.45f))
                drawCircle(flagBlue, radius = w * 0.18f, center = Offset(w / 2f, h * 0.57f))
            }

            CountryCode.IR -> {
                drawRect(flagGreen, Offset(0f, 0f), Size(w, thirdH))
                drawRect(flagWhite, Offset(0f, thirdH), Size(w, thirdH))
                drawRect(flagRed, Offset(0f, thirdH * 2f), Size(w, h - thirdH * 2f))
                drawCircle(flagRed, radius = w * 0.09f, center = Offset(w / 2f, h / 2f))
            }
        }
    }
}
