package app.latch.ui

import androidx.compose.ui.res.stringResource
import app.latch.R
import android.icu.text.ListFormatter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

val Side = 22.dp

/** The current time, refreshed every second. Tests pass a fixed clock. */
val LocalClock = staticCompositionLocalOf<() -> Long> { System::currentTimeMillis }

@Composable
fun rememberNow(): Long {
    val clock = LocalClock.current
    var now by remember { mutableLongStateOf(clock()) }
    LaunchedEffect(clock) {
        while (true) {
            now = clock()
            delay(1000 - now % 1000)
        }
    }
    return now
}

@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 20.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
        action?.invoke()
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.padding(top = 28.dp, bottom = 10.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)

@Composable
fun Note(text: String, modifier: Modifier = Modifier, color: Color = Ink.Muted) =
    Text(text, modifier, color = color, style = MaterialTheme.typography.bodyMedium)

@Composable
fun Panel(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Ink.Moss)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(16.dp),
        content = content,
    )
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick, modifier.heightIn(min = 54.dp), enabled = enabled, shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(Ink.Lichen, Ink.Pine, Ink.Moss, Ink.Muted)) { Text(text, style = MaterialTheme.typography.labelLarge) }
}

@Composable
fun SecondaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, color: Color = Ink.Text, onClick: () -> Unit) {
    OutlinedButton(onClick, modifier.heightIn(min = 50.dp), enabled = enabled, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Ink.Fern),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = color)) { Text(text, style = MaterialTheme.typography.labelLarge) }
}

@Composable
fun QuietButton(text: String, modifier: Modifier = Modifier, color: Color = Ink.Lichen, onClick: () -> Unit) {
    TextButton(onClick, modifier.heightIn(min = 48.dp), colors = ButtonDefaults.textButtonColors(contentColor = color)) { Text(text, style = MaterialTheme.typography.labelLarge) }
}

@Composable
fun AppIcon(pkg: String, size: Dp = 36.dp) {
    val names = LocalAppNames.current
    val still = LocalInspectionMode.current
    val image by produceState<ImageBitmap?>(null, pkg) { if (!still) value = withContext(Dispatchers.IO) { names.bitmap(pkg) } }
    val bmp = image
    if (bmp != null) {
        Image(bmp, null, Modifier.size(size).clip(RoundedCornerShape(size * 0.24f)))
    } else {
        Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.24f)).background(Ink.Fern), Alignment.Center) {
            Text(names.label(pkg).take(1).uppercase(), color = Ink.Lichen, style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** "Instagram", "Instagram and TikTok", "Instagram, TikTok and 3 more", in the phone's language. */
@Composable
fun appNames(pkgs: List<String>): String {
    val names = LocalAppNames.current
    if (pkgs.isEmpty()) return stringResource(R.string.no_apps)
    val shown = if (pkgs.size <= 3) pkgs.map(names::label) else pkgs.take(2).map(names::label) + stringResource(R.string.more_apps, pkgs.size - 2)
    return ListFormatter.getInstance().format(shown)
}

@Composable
fun <T> Choice(options: List<Pair<T, String>>, selected: T, modifier: Modifier = Modifier, onPick: (T) -> Unit) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Ink.Moss).padding(4.dp)) {
        options.forEach { (value, label) ->
            val on = value == selected
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(9.dp)).background(if (on) Ink.Fern else Color.Transparent)
                    .selectable(on, role = Role.RadioButton) { onPick(value) }.heightIn(min = 44.dp).padding(horizontal = 6.dp),
                Alignment.Center,
            ) { Text(label, color = if (on) Ink.Text else Ink.Muted, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center) }
        }
    }
}

@Composable
fun Stepper(value: String, label: String, onLess: () -> Unit, onMore: () -> Unit, modifier: Modifier = Modifier, canLess: Boolean = true, canMore: Boolean = true) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(value, Modifier.weight(1f), style = MaterialTheme.typography.displayMedium)
        RoundButton(stringResource(R.string.less_of, label), canLess, onLess) { drawMinus() }
        Spacer(Modifier.width(10.dp))
        RoundButton(stringResource(R.string.more_of, label), canMore, onMore) { drawMinus(); drawPlusBar() }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawMinus() =
    drawLine(Ink.Text, Offset(size.width * 0.32f, size.height / 2), Offset(size.width * 0.68f, size.height / 2), 2.5.dp.toPx(), StrokeCap.Round)

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPlusBar() =
    drawLine(Ink.Text, Offset(size.width / 2, size.height * 0.32f), Offset(size.width / 2, size.height * 0.68f), 2.5.dp.toPx(), StrokeCap.Round)

@Composable
fun RoundButton(description: String, enabled: Boolean = true, onClick: () -> Unit, draw: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(if (enabled) Ink.Fern else Ink.Moss)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).drawBehind(draw).semantics { contentDescription = description },
    )
}

@Composable
fun AddButton(description: String, onClick: () -> Unit) = RoundButton(description, true, onClick) { drawMinus(); drawPlusBar() }

@Composable
fun CloseButton(onClick: () -> Unit, description: String = stringResource(R.string.close)) = RoundButton(description, true, onClick) {
    val a = size.width * 0.37f
    val b = size.width * 0.63f
    drawLine(Ink.Text, Offset(a, a), Offset(b, b), 2.2.dp.toPx(), StrokeCap.Round)
    drawLine(Ink.Text, Offset(a, b), Offset(b, a), 2.2.dp.toPx(), StrokeCap.Round)
}

@Composable
fun DayPicker(days: Set<Int>, onChange: (Set<Int>) -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        java.time.DayOfWeek.entries.forEach { day ->
            val on = day.value in days
            val full = day.getDisplayName(java.time.format.TextStyle.FULL_STANDALONE, java.util.Locale.getDefault())
            Box(
                Modifier.size(43.dp).clip(CircleShape).background(if (on) Ink.Lichen else Ink.Moss)
                    .toggleable(on, role = Role.Checkbox) { if (it) onChange(days + day.value) else if (days.size > 1) onChange(days - day.value) },
                Alignment.Center,
            ) { Text(full.take(2).replaceFirstChar(Char::uppercase), Modifier.semantics { contentDescription = full }, color = if (on) Ink.Pine else Ink.Muted, style = MaterialTheme.typography.labelMedium) }
        }
    }
}

@Composable
fun SwitchRow(title: String, note: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Note(note)
        }
        Switch(on, null, colors = SwitchDefaults.colors(checkedThumbColor = Ink.Pine, checkedTrackColor = Ink.Lichen, uncheckedThumbColor = Ink.Muted, uncheckedTrackColor = Ink.Moss, uncheckedBorderColor = Ink.Fern))
    }
}

@Composable
fun Field(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, placeholder: String = "", lines: Int = 1,
          visual: androidx.compose.ui.text.input.VisualTransformation = androidx.compose.ui.text.input.VisualTransformation.None,
          keyboard: androidx.compose.foundation.text.KeyboardOptions = androidx.compose.foundation.text.KeyboardOptions.Default) {
    OutlinedTextField(value, onChange, modifier.fillMaxWidth(), label = { Text(label) }, placeholder = { Text(placeholder, color = Ink.Muted) },
        minLines = lines, singleLine = lines == 1, shape = RoundedCornerShape(14.dp), visualTransformation = visual, keyboardOptions = keyboard,
        textStyle = MaterialTheme.typography.bodyLarge,
        colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Ink.Fern, focusedBorderColor = Ink.Lichen, focusedLabelColor = Ink.Lichen, unfocusedLabelColor = Ink.Muted, cursorColor = Ink.Lichen))
}

/** Digits in fixed cells, so a running clock doesn't jitter. */
@Composable
fun ClockText(text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = Ink.Text) {
    val digit = with(androidx.compose.ui.platform.LocalDensity.current) { (style.fontSize * 0.58f).toDp() }
    Row(modifier.semantics(mergeDescendants = true) { contentDescription = text }) {
        text.forEach { c -> Text(c.toString(), if (c.isDigit()) Modifier.width(digit) else Modifier, color = color, style = style, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Visible, softWrap = false) }
    }
}

/** A text field that saves itself shortly after you stop typing. */
@Composable
fun SavedField(value: String, onSave: (String) -> Unit, label: String, placeholder: String = "", lines: Int = 1) {
    var text by remember { mutableStateOf(value) }
    val save by rememberUpdatedState(onSave)
    LaunchedEffect(text) { delay(400); save(text) }
    DisposableEffect(Unit) { onDispose { save(text) } }
    Field(text, { text = it }, label, placeholder = placeholder, lines = lines)
}

/** A page that covers the tabs, with a close button and an optional button pinned to the bottom. */
@Composable
fun Page(title: String, onClose: () -> Unit, bottom: (@Composable ColumnScope.() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(Ink.Pine).safeDrawingPadding()) {
        ScreenTitle(title, Modifier.padding(horizontal = Side)) { CloseButton(onClose) }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Side).padding(bottom = 24.dp), content = content)
        bottom?.let { Column(Modifier.padding(horizontal = Side, vertical = 12.dp), Arrangement.spacedBy(8.dp), content = it) }
    }
}
