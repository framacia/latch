package app.latch.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A sliding door bolt. At 0 it is drawn back; at 1 it is home in the keeper and the door is shut.
 * Set [startOpen] to see it slide shut when it appears.
 */
@Composable
fun Bolt(shut: Float, description: String, modifier: Modifier = Modifier, height: Dp = 72.dp, startOpen: Boolean = false) {
    var target by remember { mutableFloatStateOf(if (startOpen) 0f else shut) }
    LaunchedEffect(shut) { target = shut }
    val f by animateFloatAsState(target.coerceIn(0f, 1f), tween(if (startOpen) 650 else 900, delayMillis = if (startOpen) 150 else 0, easing = FastOutSlowInEasing), label = "bolt")
    Canvas(modifier.fillMaxWidth().height(height).semantics { contentDescription = description }) { drawBolt(f) }
}

private fun DrawScope.drawBolt(f: Float) {
    val h = size.height
    val w = size.width
    val unit = h / 72f
    val mid = h * 0.62f
    val rod = 20f * unit
    val plateW = w * 0.66f
    val keeperW = 34f * unit
    val plateTop = mid - 23f * unit
    val plateH = 46f * unit
    val corner = CornerRadius(5f * unit)

    fun screw(x: Float, y: Float) {
        drawCircle(Ink.BrassDark, 2.6f * unit, Offset(x, y))
        drawLine(Ink.Pine, Offset(x - 1.6f * unit, y - 1.6f * unit), Offset(x + 1.6f * unit, y + 1.6f * unit), 0.9f * unit)
    }

    // The two plates: one on the door, one on the frame.
    drawRoundRect(Ink.Fern, Offset(0f, plateTop), Size(plateW, plateH), corner)
    drawRoundRect(Ink.Fern, Offset(w - keeperW, plateTop), Size(keeperW, plateH), corner)
    drawRoundRect(Ink.Pine, Offset(w - keeperW, mid - rod / 2 - 2 * unit), Size(keeperW * 0.72f, rod + 4 * unit), CornerRadius(3f * unit))

    // The rod slides between them.
    val open = plateW + 2f * unit
    val home = w - keeperW * 0.36f
    val tip = open + (home - open) * f
    val length = plateW * 0.94f
    val left = tip - length
    val brass = Brush.verticalGradient(0f to Ink.BrassLight, 0.35f to Ink.Brass, 1f to Ink.BrassDark, startY = mid - rod / 2, endY = mid + rod / 2)
    drawRoundRect(brass, Offset(left, mid - rod / 2), Size(length, rod), CornerRadius(rod * 0.38f))

    // Its handle.
    val knob = left + length * 0.2f
    drawRect(Ink.BrassDark, Offset(knob - 3.5f * unit, mid - 26f * unit), Size(7f * unit, 20f * unit))
    drawCircle(Brush.radialGradient(listOf(Ink.BrassLight, Ink.Brass, Ink.BrassDark), Offset(knob - 3f * unit, mid - 34f * unit), 14f * unit), 9.5f * unit, Offset(knob, mid - 31f * unit))

    // Straps over the rod.
    for (x in listOf(plateW * 0.05f, plateW * 0.87f)) {
        drawRoundRect(Ink.Strap, Offset(x, plateTop), Size(12f * unit, plateH), CornerRadius(3f * unit))
        screw(x + 6f * unit, plateTop + 5f * unit)
        screw(x + 6f * unit, plateTop + plateH - 5f * unit)
    }
    screw(w - 6f * unit, plateTop + 6f * unit)
    screw(w - 6f * unit, plateTop + plateH - 6f * unit)
}

/** The same idea at list size: a brass bar running into a keeper. */
@Composable
fun BoltLine(shut: Float, modifier: Modifier = Modifier) {
    val f by animateFloatAsState(shut.coerceIn(0f, 1f), tween(700), label = "line")
    Canvas(modifier.fillMaxWidth().height(8.dp)) {
        val keeper = 5.dp.toPx()
        val r = CornerRadius(2.dp.toPx())
        drawRoundRect(Ink.Fern, Offset(0f, size.height * 0.3f), Size(size.width - keeper, size.height * 0.4f), r)
        if (f > 0f) drawRoundRect(Ink.Brass, Offset(0f, size.height * 0.15f), Size(((size.width - keeper) * f).coerceAtLeast(size.height), size.height * 0.7f), r)
        drawRoundRect(if (f >= 1f) Ink.Brass else Ink.Fern, Offset(size.width - keeper, 0f), Size(keeper, size.height), r)
    }
}
