package app.latch.ui

import androidx.compose.ui.res.stringResource
import app.latch.R
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Ticket stock: rounded corners with a half-moon punched out of the left and, if [torn], a perforated right edge. */
private class StockShape(private val punchLeft: Boolean, private val torn: Boolean, private val stub: Boolean) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        val r = CornerRadius(10.dp.toPx())
        val small = CornerRadius(3.dp.toPx())
        val body = Path().apply {
            addRoundRect(RoundRect(Rect(Offset.Zero, size), if (stub) small else r, if (torn) small else r, if (torn) small else r, if (stub) small else r))
        }
        val cut = Path().apply {
            if (punchLeft) addOval(Rect(Offset(0f, size.height / 2), 7.dp.toPx()))
            val bite = 1.6.dp.toPx()
            val step = 7.dp.toPx()
            var y = step
            while (y < size.height - step / 2) {
                if (torn) addOval(Rect(Offset(size.width, y), bite))
                if (stub) addOval(Rect(Offset(0f, y), bite))
                y += step
            }
        }
        Outline.Generic(Path.combine(PathOperation.Difference, body, cut))
    }
}

/**
 * A printed ticket. With [onPull] it has a stub you tear off to use it; without, it is just the ticket.
 */
@Composable
fun Ticket(
    kind: String,
    title: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    corner: String? = null,
    kindColor: Color = Ink.OnStockMuted,
    pullLabel: String = stringResource(R.string.pull),
    pullDescription: String = pullLabel,
    footer: (@Composable RowScope.() -> Unit)? = null,
    onPull: (() -> Unit)? = null,
) {
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Column(
            Modifier.weight(1f).clip(StockShape(punchLeft = true, torn = onPull != null, stub = false)).background(Ink.Stock)
                .padding(start = 22.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(kind, Modifier.weight(1f), color = kindColor, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                corner?.let { Text(it, color = Ink.OnStockMuted, style = MaterialTheme.typography.labelMedium) }
            }
            Text(title, color = Ink.OnStock, style = MaterialTheme.typography.headlineLarge)
            detail?.let { Text(it, Modifier.padding(top = 2.dp), color = Ink.OnStockMuted, style = MaterialTheme.typography.bodySmall) }
            footer?.let { Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, content = it) }
        }
        if (onPull != null) Stub(pullLabel, pullDescription, onPull)
    }
}

@Composable
private fun Stub(label: String, description: String, onPull: () -> Unit) {
    val x = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val tearAt = with(density) { 56.dp.toPx() }
    val gone = with(density) { 220.dp.toPx() }
    var used by remember { mutableStateOf(false) }

    fun tear() {
        if (used) return
        used = true
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch { x.animateTo(gone, tween(220)); onPull() }
    }

    Column(
        Modifier.fillMaxHeight().width(84.dp)
            .offset { IntOffset(x.value.roundToInt(), 0) }
            .graphicsLayer { rotationZ = (x.value / tearAt).coerceAtMost(2f) * 3f; alpha = 1f - (x.value / gone).coerceIn(0f, 1f) }
            .clip(StockShape(punchLeft = false, torn = false, stub = true)).background(Ink.Stock)
            .draggable(
                rememberDraggableState { d -> if (!used) scope.launch { x.snapTo((x.value + d).coerceAtLeast(0f)) } },
                Orientation.Horizontal,
                onDragStopped = { if (x.value > tearAt) tear() else if (!used) x.animateTo(0f, spring(0.5f)) },
            )
            // A tap shows how it comes off. Screen readers get a plain button.
            .pointerInput(Unit) { detectTapGestures { if (!used) scope.launch { x.animateTo(tearAt * 0.4f, tween(140)); x.animateTo(0f, spring(0.4f)) } } }
            .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = description; onClick(description) { tear(); true } }
            .padding(8.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, color = Ink.OnStock, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
        Spacer(Modifier.height(6.dp))
        Box(Modifier.size(30.dp, 12.dp).drawBehind {
            val y = size.height / 2
            val s = 1.8.dp.toPx()
            drawLine(Ink.OnStock, Offset(0f, y), Offset(size.width, y), s, StrokeCap.Round)
            drawLine(Ink.OnStock, Offset(size.width - y, 0f), Offset(size.width, y), s, StrokeCap.Round)
            drawLine(Ink.OnStock, Offset(size.width - y, size.height), Offset(size.width, y), s, StrokeCap.Round)
        })
    }
}
