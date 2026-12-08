package io.github.hasid111.conduit.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.hasid111.conduit.data.network.GatewayConnectionState
import io.github.hasid111.conduit.ui.theme.ConduitRadii
import io.github.hasid111.conduit.ui.theme.LocalConduitPalette
import kotlin.math.abs

private val BOT_HUE_SWATCHES = listOf(
    Color(0xFF8B5CF6),
    Color(0xFFE0AB47),
    Color(0xFF5494FA),
    Color(0xFF4DB878),
    Color(0xFF38B3BF),
    Color(0xFFED6BA3),
)

@Composable
fun BotSquircleAvatar(
    name: String,
    size: Dp = 44.dp,
    isHighlighted: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val palette = LocalConduitPalette.current
    val corner = size * ConduitRadii.BotSquircleFraction
    val swatch = if (name.equals("default", ignoreCase = true) || name.equals("hermes", ignoreCase = true)) {
        palette.defaultBotViolet
    } else {
        BOT_HUE_SWATCHES[abs(name.hashCode()) % BOT_HUE_SWATCHES.size]
    }
    val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "H"

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(corner))
            .background(swatch.copy(alpha = 0.22f))
            .border(
                width = if (isHighlighted) 2.dp else 1.dp,
                color = if (isHighlighted) palette.accent else swatch.copy(alpha = 0.45f),
                shape = RoundedCornerShape(corner),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initial,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = (size.value * 0.42f).sp,
                fontWeight = FontWeight.Bold,
            ),
            color = swatch,
        )
    }
}

@Composable
fun AttentionCountBadge(
    count: Int,
    modifier: Modifier = Modifier,
) {
    if (count <= 0) return
    val palette = LocalConduitPalette.current
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
            .clip(CircleShape)
            .background(palette.warning)
            .padding(horizontal = 5.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (count > 99) "99+" else count.toString(),
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
            ),
            color = Color(0xFF1A1408),
        )
    }
}

@Composable
fun ConnectionStatusPill(
    state: GatewayConnectionState,
    modifier: Modifier = Modifier,
) {
    val palette = LocalConduitPalette.current
    val (dotColor, label) = when (state) {
        GatewayConnectionState.Connected -> palette.success to "Connected"
        GatewayConnectionState.Connecting -> palette.working to "Connecting"
        GatewayConnectionState.Reconnecting -> palette.warning to "Reconnecting"
        GatewayConnectionState.Disconnected -> palette.danger to "Offline"
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(palette.cardSurface)
            .border(1.dp, palette.line, RoundedCornerShape(999.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = "● $label",
            style = MaterialTheme.typography.labelMedium,
            color = dotColor,
        )
    }
}
