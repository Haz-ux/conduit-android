package io.github.hasid111.conduit.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import kotlin.math.abs

enum class FaceAntenna { None, Pair, Ball, Nub }
enum class FaceHead { Square, Round, Wide }
enum class FaceEyes { Dots, Pills, WideDots, BigDots }

data class StarterFace(
    val hue: Float,
    val saturation: Float,
    val antenna: FaceAntenna,
    val bolts: Boolean,
    val head: FaceHead,
    val eyes: FaceEyes,
)

/**
 * Exact 12 official Hermes Conduit starter robot faces, ported from
 * `.reference/hermes-conduit-desktop/src/renderer/src/state/starterFaces.ts`
 * and `StarterFaceArt.tsx`.
 */
object StarterFaces {
    val ALL: List<StarterFace> = listOf(
        StarterFace(262f, 0.62f, FaceAntenna.Pair, true, FaceHead.Square, FaceEyes.Dots),
        StarterFace(205f, 0.58f, FaceAntenna.None, false, FaceHead.Square, FaceEyes.Dots),
        StarterFace(12f, 0.70f, FaceAntenna.Ball, true, FaceHead.Wide, FaceEyes.Pills),
        StarterFace(158f, 0.52f, FaceAntenna.None, true, FaceHead.Round, FaceEyes.Dots),
        StarterFace(40f, 0.78f, FaceAntenna.Nub, false, FaceHead.Square, FaceEyes.WideDots),
        StarterFace(318f, 0.58f, FaceAntenna.Pair, false, FaceHead.Round, FaceEyes.BigDots),
        StarterFace(225f, 0.60f, FaceAntenna.None, true, FaceHead.Wide, FaceEyes.Dots),
        StarterFace(180f, 0.55f, FaceAntenna.Ball, false, FaceHead.Square, FaceEyes.Pills),
        StarterFace(350f, 0.72f, FaceAntenna.None, false, FaceHead.Round, FaceEyes.WideDots),
        StarterFace(95f, 0.48f, FaceAntenna.Pair, true, FaceHead.Square, FaceEyes.BigDots),
        StarterFace(290f, 0.58f, FaceAntenna.Nub, true, FaceHead.Wide, FaceEyes.Dots),
        StarterFace(215f, 0.18f, FaceAntenna.Ball, false, FaceHead.Round, FaceEyes.Dots),
    )

    fun at(index: Int): StarterFace {
        val i = index.coerceAtLeast(0)
        if (i < ALL.size) return ALL[i]
        return StarterFace(
            hue = (262f + i * 137.508f) % 360f,
            saturation = 0.60f,
            antenna = FaceAntenna.entries[i % FaceAntenna.entries.size],
            bolts = i % 2 == 1,
            head = FaceHead.entries[(i / 2) % FaceHead.entries.size],
            eyes = FaceEyes.entries[(i / 3) % FaceEyes.entries.size],
        )
    }

    fun backgroundColor(face: StarterFace): Color =
        Color.hsl(face.hue, face.saturation, if (face.saturation < 0.30f) 0.50f else 0.58f)

    fun headColor(face: StarterFace): Color = Color.hsl(face.hue, 0.35f, 0.94f)

    fun inkColor(face: StarterFace): Color = Color.hsl(face.hue, 0.40f, 0.16f)

    fun hexString(face: StarterFace): String {
        val c = backgroundColor(face)
        val r = (c.red * 255).toInt().coerceIn(0, 255)
        val g = (c.green * 255).toInt().coerceIn(0, 255)
        val b = (c.blue * 255).toInt().coerceIn(0, 255)
        return "#%02X%02X%02X".format(r, g, b)
    }

    fun fallbackIndexForName(name: String): Int =
        if (name.equals("default", ignoreCase = true) || name.equals("hermes", ignoreCase = true)) {
            0
        } else {
            abs(name.hashCode()) % ALL.size
        }
}

@Composable
fun StarterFaceCanvas(
    faceIndex: Int,
    modifier: Modifier = Modifier,
) {
    val face = StarterFaces.at(faceIndex)
    val bg = StarterFaces.backgroundColor(face)
    val head = StarterFaces.headColor(face)
    val ink = StarterFaces.inkColor(face)

    Canvas(modifier = modifier.fillMaxSize()) {
        val s = size.minDimension / 100f
        val ox = (size.width - 100f * s) / 2f
        val oy = (size.height - 100f * s) / 2f

        fun px(v: Float) = ox + v * s
        fun py(v: Float) = oy + v * s

        drawRect(color = bg)

        val width = if (face.head == FaceHead.Wide) 54f else 46f
        val height = 40f
        val x = 50f - width / 2f
        val y = 34f
        val eyeY = y + height / 2f + 1f
        val gap = if (face.eyes == FaceEyes.WideDots) 11f else 8.5f

        when (face.antenna) {
            FaceAntenna.Pair -> {
                drawLine(
                    color = head,
                    start = Offset(px(43f), py(y + 1f)),
                    end = Offset(px(38f), py(y - 10f)),
                    strokeWidth = 3.4f * s,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = head,
                    start = Offset(px(57f), py(y + 1f)),
                    end = Offset(px(62f), py(y - 10f)),
                    strokeWidth = 3.4f * s,
                    cap = StrokeCap.Round,
                )
            }

            FaceAntenna.Ball -> {
                drawLine(
                    color = head,
                    start = Offset(px(50f), py(y)),
                    end = Offset(px(50f), py(y - 9f)),
                    strokeWidth = 3.2f * s,
                    cap = StrokeCap.Round,
                )
                drawCircle(
                    color = head,
                    radius = 4f * s,
                    center = Offset(px(50f), py(y - 12f)),
                )
            }

            FaceAntenna.Nub -> {
                drawRoundRect(
                    color = head,
                    topLeft = Offset(px(46f), py(y - 6f)),
                    size = Size(8f * s, 8f * s),
                    cornerRadius = CornerRadius(2.5f * s, 2.5f * s),
                )
            }

            FaceAntenna.None -> Unit
        }

        if (face.bolts) {
            drawRoundRect(
                color = ink,
                topLeft = Offset(px(x - 5f), py(y + 12f)),
                size = Size(8f * s, 16f * s),
                cornerRadius = CornerRadius(3.5f * s, 3.5f * s),
            )
            drawRoundRect(
                color = ink,
                topLeft = Offset(px(x + width - 3f), py(y + 12f)),
                size = Size(8f * s, 16f * s),
                cornerRadius = CornerRadius(3.5f * s, 3.5f * s),
            )
        }

        val headRx = if (face.head == FaceHead.Round) 18f else 13f
        drawRoundRect(
            color = head,
            topLeft = Offset(px(x), py(y)),
            size = Size(width * s, height * s),
            cornerRadius = CornerRadius(headRx * s, headRx * s),
        )

        when (face.eyes) {
            FaceEyes.Pills -> {
                drawRoundRect(
                    color = ink,
                    topLeft = Offset(px(50f - gap - 3.6f), py(eyeY - 6f)),
                    size = Size(7.2f * s, 12f * s),
                    cornerRadius = CornerRadius(3.6f * s, 3.6f * s),
                )
                drawRoundRect(
                    color = ink,
                    topLeft = Offset(px(50f + gap - 3.6f), py(eyeY - 6f)),
                    size = Size(7.2f * s, 12f * s),
                    cornerRadius = CornerRadius(3.6f * s, 3.6f * s),
                )
            }

            FaceEyes.BigDots -> {
                drawCircle(color = ink, radius = 6f * s, center = Offset(px(50f - gap - 0.5f), py(eyeY)))
                drawCircle(color = ink, radius = 6f * s, center = Offset(px(50f + gap + 0.5f), py(eyeY)))
                drawCircle(color = Color.White, radius = 1.7f * s, center = Offset(px(50f - gap + 1.5f), py(eyeY - 2f)))
                drawCircle(color = Color.White, radius = 1.7f * s, center = Offset(px(50f + gap + 2.5f), py(eyeY - 2f)))
            }

            FaceEyes.Dots, FaceEyes.WideDots -> {
                drawCircle(color = ink, radius = 4.6f * s, center = Offset(px(50f - gap), py(eyeY)))
                drawCircle(color = ink, radius = 4.6f * s, center = Offset(px(50f + gap), py(eyeY)))
            }
        }
    }
}
