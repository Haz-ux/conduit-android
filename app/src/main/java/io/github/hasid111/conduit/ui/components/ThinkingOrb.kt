package io.github.hasid111.conduit.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.hasid111.conduit.ui.theme.LocalConduitPalette
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

enum class ThinkingOrbMode {
    Working,    // 3D orbiting particle sphere (default when prompted)
    Searching,  // 3D rotating meridian-scan dot globe (web/search tools)
    Reasoning,  // 3D undulating wave dot sphere (reasoning/thinking)
    Braid,      // 3D triple-helix braided dot sphere (running tools)
}

private data class OrbDot(
    val x: Float,
    val y: Float,
    val z: Float,
    val r: Float,
    val white: Float,
    val alpha: Float,
)

/**
 * Native Jetpack Compose port of `thinking-orbs` (MIT License, Jakub Antalik) used by
 * Hermes Conduit Desktop & iOS. Renders a 60fps 3D dotted orb tinted in Conduit's working blue.
 */
@Composable
fun ThinkingOrb(
    mode: ThinkingOrbMode = ThinkingOrbMode.Working,
    size: Dp = 24.dp,
    tint: Color = LocalConduitPalette.current.working,
    modifier: Modifier = Modifier,
) {
    val palette = LocalConduitPalette.current
    val isDark = palette.isDark
    var elapsedSec by remember { mutableFloatStateOf(0.6f) }

    LaunchedEffect(mode) {
        var startNanos = -1L
        while (true) {
            withFrameNanos { frameNanos ->
                if (startNanos < 0L) startNanos = frameNanos
                elapsedSec = ((frameNanos - startNanos) / 1_000_000_000.0).toFloat()
            }
        }
    }

    Canvas(modifier = modifier.size(size)) {
        val side = min(this.size.width, this.size.height)
        if (side <= 0f) return@Canvas

        val dots = when (mode) {
            ThinkingOrbMode.Working -> buildOrbitsDots(side, elapsedSec * 2.9f)
            ThinkingOrbMode.Searching -> buildGlobeDots(side, elapsedSec * 2.4f)
            ThinkingOrbMode.Reasoning -> buildWaveDots(side, elapsedSec * 4.1f)
            ThinkingOrbMode.Braid -> buildBraidDots(side, elapsedSec * 2.2f)
        }

        dots.sortBy { it.z }
        for (d in dots) {
            if (d.alpha < 0.02f) continue
            val color = orbInkColor(d.white.coerceIn(0f, 1f), d.alpha.coerceIn(0f, 1f), isDark, tint)
            drawCircle(
                color = color,
                radius = max(0.5f, d.r),
                center = Offset(d.x, d.y),
            )
        }
    }
}

private fun orbInkColor(w: Float, alpha: Float, isDark: Boolean, tint: Color): Color {
    val r = if (isDark) tint.red * (1f - w) else tint.red + (1f - tint.red) * w
    val g = if (isDark) tint.green * (1f - w) else tint.green + (1f - tint.green) * w
    val b = if (isDark) tint.blue * (1f - w) else tint.blue + (1f - tint.blue) * w
    return Color(r.coerceIn(0f, 1f), g.coerceIn(0f, 1f), b.coerceIn(0f, 1f), alpha)
}

private fun hashD(a: Double, b: Double): Double {
    val h = sin(a * 12.9898 + b * 78.233) * 43758.5453
    return h - floor(h)
}

private fun frac(x: Double): Double = x - floor(x)

private fun angleDelta(a: Double, b: Double): Double = atan2(sin(a - b), cos(a - b))

private inline fun project3D(
    x: Double,
    y: Double,
    z: Double,
    cyw: Double,
    sy: Double,
    ct: Double,
    st: Double,
    cx: Double,
    cy: Double,
    scale: Double,
    out: (Float, Float, Float) -> Unit,
) {
    val x1 = x * cyw + z * sy
    val z1 = -x * sy + z * cyw
    val y1 = y * ct - z1 * st
    val z2 = y * st + z1 * ct
    out((cx + x1 * scale).toFloat(), (cy - y1 * scale).toFloat(), z2.toFloat())
}

private fun buildOrbitsDots(size: Float, t: Float): MutableList<OrbDot> {
    val cx = size / 2.0
    val cy = size / 2.0
    val rSphere = size / 2.0 * 0.84
    val yaw = t * 0.12
    val tilt = 0.3
    val cyw = cos(yaw)
    val sy = sin(yaw)
    val ct = cos(tilt)
    val st = sin(tilt)
    val rs = (size / 300.0).pow(0.6) * 1.65

    val dots = ArrayList<OrbDot>(120)
    val orbitN = 6
    val ghostN = 14
    val particles = 3

    for (orb in 0 until orbitN) {
        val h1 = hashD(orb.toDouble(), 1.7)
        val h2 = hashD(orb.toDouble(), 5.2)
        val h3 = hashD(orb.toDouble(), 8.9)
        val ro = rSphere * (0.45 + 0.52 * h1)
        val th = h1 * 2.0 * Math.PI
        val phi = acos(2.0 * h2 - 1.0)
        val nx = sin(phi) * cos(th)
        val ny = cos(phi)
        val nz = sin(phi) * sin(th)
        var ux = -ny
        var uy = nx
        val ul = max(1e-6, sqrt(ux * ux + uy * uy))
        ux /= ul
        uy /= ul
        val vx = -nz * uy
        val vy = nz * ux
        val vz = nx * uy - ny * ux
        val speed = (0.25 + 0.55 * h3) * if (h3 > 0.5) 1.0 else -1.0

        for (k in 0 until ghostN) {
            val a = k.toDouble() / ghostN * 2.0 * Math.PI
            val ca = cos(a)
            val sa = sin(a)
            project3D(
                (ux * ca + vx * sa) * ro,
                (uy * ca + vy * sa) * ro,
                (vz * sa) * ro,
                cyw, sy, ct, st, cx, cy, 1.0,
            ) { px, py, z ->
                val depth = ((z / ro) + 1.0) / 2.0
                dots.add(
                    OrbDot(
                        x = px,
                        y = py,
                        z = z,
                        r = (0.9 * rs).toFloat(),
                        white = 0.72f,
                        alpha = (0.48 * (0.4 + 0.6 * depth)).toFloat(),
                    )
                )
            }
        }

        for (m in 0 until particles) {
            val a = t * speed + m.toDouble() / particles * 2.0 * Math.PI + h2 * 6.0
            val ca = cos(a)
            val sa = sin(a)
            project3D(
                (ux * ca + vx * sa) * ro,
                (uy * ca + vy * sa) * ro,
                (vz * sa) * ro,
                cyw, sy, ct, st, cx, cy, 1.0,
            ) { px, py, z ->
                val depth = ((z / ro) + 1.0) / 2.0
                dots.add(
                    OrbDot(
                        x = px,
                        y = py,
                        z = z,
                        r = ((1.2 + 1.6 * depth) * rs).toFloat(),
                        white = (0.30 - 0.22 * depth).toFloat(),
                        alpha = 1f,
                    )
                )
            }
        }
    }
    return dots
}

private fun buildGlobeDots(size: Float, t: Float): MutableList<OrbDot> {
    val spin = 0.5
    val cx = size / 2.0
    val cy = size / 2.0
    val radius = size / 2.0 * 0.82
    val yaw = t * spin
    val tilt = 0.4 + 0.06 * sin(t * 0.35)
    val cyw = cos(yaw)
    val sy = sin(yaw)
    val ct = cos(tilt)
    val st = sin(tilt)
    val scan = t * (spin + (1.7 - spin) * 4.2)
    val rs = (size / 300.0).pow(0.6) * 1.48

    val dots = ArrayList<OrbDot>(120)
    val latRings = 7
    val lonDensity = 18
    for (li in 0..latRings) {
        val lat = -Math.PI / 2.0 + li.toDouble() / latRings * Math.PI
        val cosLat = cos(lat)
        val sinLat = sin(lat)
        val lonCount = max(1, (abs(cosLat) * lonDensity).roundToInt())
        for (lj in 0 until lonCount) {
            val lon = lj.toDouble() / lonCount * 2.0 * Math.PI
            project3D(
                cosLat * cos(lon),
                sinLat,
                cosLat * sin(lon),
                cyw, sy, ct, st, cx, cy, radius,
            ) { px, py, z ->
                val depth = (z + 1.0) / 2.0
                val d = angleDelta(lon + t * spin, scan)
                val boost = exp(-(d * d) / 0.18) * max(0.0, z.toDouble())
                dots.add(
                    OrbDot(
                        x = px,
                        y = py,
                        z = z,
                        r = ((0.6 + 1.7 * depth + boost) * rs).toFloat(),
                        white = (0.62 - 0.54 * depth).toFloat(),
                        alpha = (0.45 + 0.55 * min(1.0, boost)).toFloat(),
                    )
                )
            }
        }
    }
    return dots
}

private fun buildWaveDots(size: Float, t: Float): MutableList<OrbDot> {
    val cx = size / 2.0
    val cy = size / 2.0
    val rSphere = size / 2.0 * 0.87
    val yaw = t * 0.18
    val tilt = 0.38
    val cyw = cos(yaw)
    val sy = sin(yaw)
    val ct = cos(tilt)
    val st = sin(tilt)
    val rs = (size / 300.0).pow(0.6) * 1.35

    val dots = ArrayList<OrbDot>(110)
    val rings = 7
    val lonDensity = 16
    for (ri in 0..rings) {
        val lat = -Math.PI / 2.0 + ri.toDouble() / rings * Math.PI
        val cosLat = cos(lat)
        val sinLat = sin(lat)
        val w = 0.62 * sin(t * 2.1 - ri * 0.52) + 0.38 * sin(t * 1.27 + ri * 0.83)
        val rr = rSphere * (0.88 + 0.105 * w)
        val lonCount = max(1, (abs(cosLat) * lonDensity).roundToInt())
        for (lj in 0 until lonCount) {
            val lon = lj.toDouble() / lonCount * 2.0 * Math.PI
            project3D(
                cosLat * cos(lon) * rr,
                sinLat * rr,
                cosLat * sin(lon) * rr,
                cyw, sy, ct, st, cx, cy, 1.0,
            ) { px, py, z ->
                val depth = (z / rSphere + 1.0) / 2.0
                val crest = max(0.0, w)
                dots.add(
                    OrbDot(
                        x = px,
                        y = py,
                        z = z,
                        r = ((0.6 + 1.7 * depth) * (1.0 + 0.4 * crest) * rs).toFloat(),
                        white = (0.66 - 0.56 * depth - 0.1 * crest).toFloat(),
                        alpha = 1f,
                    )
                )
            }
        }
    }
    return dots
}

private fun buildBraidDots(size: Float, t: Float): MutableList<OrbDot> {
    val cx = size / 2.0
    val cy = size / 2.0
    val rSphere = size / 2.0 * 0.78
    val yaw = t * 0.4
    val tilt = 0.3
    val cyw = cos(yaw)
    val sy = sin(yaw)
    val ct = cos(tilt)
    val st = sin(tilt)
    val rs = (size / 300.0).pow(0.6) * 1.25

    val dots = ArrayList<OrbDot>(120)
    val strandN = 22
    val turns = 3.0
    for (s in 0 until 3) {
        val phase = s / 3.0 * 2.0 * Math.PI
        for (i in 0 until strandN) {
            val u = (frac(i.toDouble() / strandN + t * 0.045) * 2.0 - 1.0) * 0.96
            val surf = sqrt(max(0.0, 1.0 - u * u))
            val endFade = min(1.0, (1.0 - abs(u)) / 0.1)
            val a = u * Math.PI * turns + phase
            val weave = 1.0 + 0.075 * sin(u * Math.PI * turns * 2.0 + phase * 2.0 + t * 0.8)
            val rr = surf * rSphere * weave
            project3D(
                cos(a) * rr,
                u * rSphere * weave,
                sin(a) * rr,
                cyw, sy, ct, st, cx, cy, 1.0,
            ) { px, py, z ->
                val depth = (z / rSphere + 1.0) / 2.0
                dots.add(
                    OrbDot(
                        x = px,
                        y = py,
                        z = z,
                        r = ((1.2 + 1.8 * depth) * rs).toFloat(),
                        white = (0.55 - 0.45 * depth).toFloat(),
                        alpha = (endFade * (0.45 + 0.55 * depth)).toFloat(),
                    )
                )
            }
        }
    }
    return dots
}
