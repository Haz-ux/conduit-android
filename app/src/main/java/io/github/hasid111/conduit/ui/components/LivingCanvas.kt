package io.github.hasid111.conduit.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import io.github.hasid111.conduit.ui.theme.LocalConduitPalette

/**
 * Conduit's signature living ambient canvas: deep obsidian (#0B0D12) or soft cool alabaster (#F0F2FA)
 * layered with a warm radial accent glow top-right and a cool blue aura (#6194FA) bottom-right.
 */
@Composable
fun LivingCanvas(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = LocalConduitPalette.current
    val warmAlpha = if (palette.isDark) 0.18f else 0.14f
    val blueAlpha = if (palette.isDark) 0.13f else 0.09f

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.backdrop)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.accent.copy(alpha = warmAlpha),
                        Color.Transparent,
                    ),
                    center = Offset(w * 0.58f, h * 0.16f),
                    radius = maxOf(w, h) * 0.65f,
                )
            )

            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.auraGlow.copy(alpha = blueAlpha),
                        Color.Transparent,
                    ),
                    center = Offset(w * 0.86f, h * 0.88f),
                    radius = maxOf(w, h) * 0.58f,
                )
            )
        }
        content()
    }
}
