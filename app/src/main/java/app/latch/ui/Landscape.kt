package app.latch.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.sin

/** Sky colours for a time of day. [ink] is the text colour that reads on it. */
data class Sky(val top: Color, val low: Color, val sun: Color, val near: Color, val ink: Color)

val Dawn = Sky(Color(0xFF7FA8A6), Color(0xFFF3DDB8), Color(0xFFFFF0CF), Color(0xFF21402F), Color(0xFF16251D))
val Midday = Sky(Color(0xFF8DB7BE), Color(0xFFE6EBD6), Color(0xFFFFFBE8), Color(0xFF2B5139), Color(0xFF14241B))
val Dusk = Sky(Color(0xFF363A5E), Color(0xFFC4694F), Color(0xFFFFD9A0), Color(0xFF1C2A2B), Color(0xFFFFF6E6))
val Night = Sky(Color(0xFF0C1626), Color(0xFF2F4A5A), Color(0xFFF1EEDC), Color(0xFF081310), Color(0xFFECEFE4))

fun skyAt(hour: Int): Sky = when (hour) {
    in 5..9 -> Dawn
    in 10..16 -> Midday
    in 17..20 -> Dusk
    else -> Night
}

/** Hills under a slow sun. [progress] runs from 0 to 1 over the session and moves the sun across. */
@Composable
fun Landscape(sky: Sky, progress: Float, modifier: Modifier = Modifier) {
    val drift by rememberInfiniteTransition(label = "mist").animateFloat(0f, 1f, infiniteRepeatable(tween(48_000, easing = LinearEasing)), label = "drift")
    Canvas(modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(0f to sky.top, 0.62f to sky.low, 1f to sky.low))
        val x = size.width * (0.16f + 0.68f * progress)
        val y = size.height * (0.36f - 0.16f * sin(progress * PI.toFloat()))
        val r = size.minDimension * 0.075f
        drawCircle(Brush.radialGradient(listOf(sky.sun.copy(alpha = 0.55f), Color.Transparent), Offset(x, y), r * 4.5f), r * 4.5f, Offset(x, y))
        drawCircle(sky.sun, r, Offset(x, y))
        val layers = 5
        for (i in 0 until layers) {
            val depth = i / (layers - 1f)
            val base = size.height * (0.52f + 0.115f * i)
            hill(base, size.height * (0.075f - 0.008f * i), i * 1.7f + 0.6f, 1.1f + i * 0.35f, lerp(lerp(sky.low, sky.near, 0.28f), sky.near, depth * depth * 0.6f + depth * 0.4f))
            // Mist settles in the valleys and drifts.
            if (i < layers - 1) {
                val shift = sin((drift + i * 0.27f) * 2 * PI.toFloat()) * size.width * 0.12f
                val centre = Offset(size.width * (0.25f + 0.25f * (i % 3)) + shift, base + size.height * 0.1f)
                val radius = size.width * 0.8f
                // A flattened circle, so the mist fades out on every side.
                scale(1f, size.height * 0.085f / radius, centre) {
                    drawCircle(Brush.radialGradient(listOf(sky.low.copy(alpha = 0.55f), Color.Transparent), centre, radius), radius, centre)
                }
            }
        }
    }
}

private fun DrawScope.hill(base: Float, amp: Float, seed: Float, freq: Float, color: Color) {
    val path = Path().apply {
        moveTo(0f, size.height)
        var x = 0f
        val step = size.width / 60
        while (x <= size.width + step) {
            val t = x / size.width * 2 * PI.toFloat()
            lineTo(x, base - amp * (sin(t * freq * 0.5f + seed) + 0.45f * sin(t * freq * 1.3f + seed * 2.1f) + 0.12f * sin(t * freq * 4.1f + seed)))
            x += step
        }
        lineTo(size.width, size.height)
        close()
    }
    drawPath(path, color)
}
