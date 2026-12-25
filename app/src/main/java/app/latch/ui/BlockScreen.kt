package app.latch.ui

import androidx.compose.ui.res.stringResource
import app.latch.R
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.latch.core.*

enum class Stage { DOOR, CHAT, EMERGENCY }

data class BlockState(
    val pkg: String,
    val verdict: Verdict,
    val stage: Stage = Stage.DOOR,
    val keeper: String = "",
    val chat: CheckIn.State = CheckIn.State(),
    /** Set while the Gatekeeper can't be reached: when the short wait is over. */
    val waitUntil: Long? = null,
)

class BlockActions(
    val checkIn: () -> Unit = {},
    val notNow: () -> Unit = {},
    val back: () -> Unit = {},
    val emergency: () -> Unit = {},
    val send: (String) -> Unit = {},
    val retry: () -> Unit = {},
    val openSettings: () -> Unit = {},
    val takePass: (Int) -> Unit = {},
    val takeEmergency: (Int) -> Unit = {},
    val openApp: () -> Unit = {},
)

@Composable
fun BlockScreen(s: BlockState, on: BlockActions) {
    val now = rememberNow()
    val hold = (s.verdict as? Verdict.Blocked)?.holdUntil?.takeIf { it > now }
    Box(Modifier.fillMaxSize().background(Ink.Pine).safeDrawingPadding()) {
        AnimatedContent(s.stage, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "stage") { stage ->
            when {
                stage == Stage.EMERGENCY -> EmergencyPane(on)
                s.verdict is Verdict.Allowed -> OpenAgain(s.pkg, on)
                stage == Stage.CHAT && s.chat.outcome != Outcome.Held -> ChatPane(s, now, on)
                else -> Door(s, (s.verdict as? Verdict.Blocked)?.reason, hold, now, on)
            }
        }
    }
}

@Composable
private fun Door(s: BlockState, reason: Reason?, hold: Long?, now: Long, on: BlockActions) {
    val app = LocalAppNames.current.label(s.pkg)
    Column(Modifier.fillMaxSize().padding(bottom = 12.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
            Bolt(1f, stringResource(R.string.bolt_shut), Modifier.padding(start = 0.dp, end = 0.dp), height = 132.dp, startOpen = true)
            Spacer(Modifier.height(36.dp))
            Row(Modifier.padding(horizontal = Side), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(s.pkg, 40.dp)
                Spacer(Modifier.width(14.dp))
                Text(stringResource(R.string.app_closed, app), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
            }
            reason?.let { Text(reasonText(it), Modifier.padding(horizontal = Side).padding(top = 10.dp), color = Ink.Muted, style = MaterialTheme.typography.bodyLarge) }
            if (hold != null) {
                val last = s.chat.turns.lastOrNull { !it.fromUser }?.text?.takeIf { s.chat.outcome == Outcome.Held }
                Ticket(
                    kind = stringResource(R.string.kind_hold), kindColor = Ink.BrickDeep, title = formatClock(hold - now), corner = app,
                    detail = last ?: stringResource(R.string.hold_detail, s.keeper),
                    modifier = Modifier.padding(horizontal = Side).padding(top = 24.dp),
                )
            }
        }
        Column(Modifier.padding(horizontal = Side), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (hold == null) {
                PrimaryButton(stringResource(R.string.check_in), Modifier.fillMaxWidth(), onClick = on.checkIn)
                SecondaryButton(stringResource(R.string.not_now), Modifier.fillMaxWidth(), onClick = on.notNow)
            } else {
                PrimaryButton(stringResource(R.string.go_home), Modifier.fillMaxWidth(), onClick = on.notNow)
            }
            QuietButton(stringResource(R.string.real_emergency), Modifier.align(Alignment.CenterHorizontally), color = Ink.Brick, onClick = on.emergency)
        }
    }
}

@Composable
private fun reasonText(r: Reason): String = when (r) {
    is Reason.LimitReached -> stringResource(if (r.shared) R.string.reason_limit_shared else R.string.reason_limit, minutesText(r.minutes))
    is Reason.Hours -> stringResource(R.string.reason_hours, r.name.ifBlank { stringResource(R.string.blocked_hours) }, atTime(r.endsAt))
    is Reason.Focus -> r.phaseEndsAt?.let { stringResource(R.string.reason_focus, atTime(it)) } ?: stringResource(R.string.reason_focus_paused)
}

@Composable
private fun ChatPane(s: BlockState, now: Long, on: BlockActions) {
    val app = LocalAppNames.current.label(s.pkg)
    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Side, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(s.keeper, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                Note(stringResource(R.string.about_opening, app))
            }
            CloseButton(on.notNow, stringResource(R.string.not_now_home))
        }
        ChatLog(s.chat.turns, s.chat.thinking, s.keeper, Modifier.weight(1f)) {
            when (val o = s.chat.outcome) {
                is Outcome.Offered -> key(o, s.chat.turns.size) {
                    Ticket(
                        kind = stringResource(R.string.kind_pass), corner = app, title = minutesText(o.minutes), detail = stringResource(R.string.starts_on_pull),
                        modifier = Modifier.padding(top = 10.dp), pullDescription = stringResource(R.string.use_pass, app, minutesText(o.minutes)),
                    ) { on.takePass(o.minutes) }
                }
                is Outcome.Unreachable -> Unreachable(o.trouble, s, now, on)
                else -> Unit
            }
        }
        val offered = s.chat.outcome is Outcome.Offered
        MessageBox(stringResource(if (offered) R.string.ask_else else R.string.your_reason), enabled = !s.chat.thinking && s.chat.outcome !is Outcome.Unreachable, onSend = on.send)
    }
}

@Composable
private fun Unreachable(t: Trouble, s: BlockState, now: Long, on: BlockActions) {
    val app = LocalAppNames.current.label(s.pkg)
    Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Panel {
            Text(troubleText(t, s.keeper), style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.padding(top = 6.dp)) {
                val unset = t == Trouble.NO_BRAIN || t == Trouble.NO_MODEL || t == Trouble.NO_KEY
                if (unset || t == Trouble.BAD_KEY) QuietButton(stringResource(R.string.key_settings), onClick = on.openSettings)
                if (!unset) QuietButton(stringResource(R.string.try_again), onClick = on.retry)
            }
        }
        val left = (s.waitUntil ?: now) - now
        if (left > 0) {
            Ticket(kind = stringResource(R.string.kind_wait), corner = app, title = formatClock(left), detail = stringResource(R.string.then_you_get, minutesText(OFFLINE_PASS_MINUTES)))
        } else {
            Ticket(kind = stringResource(R.string.kind_pass), corner = app, title = minutesText(OFFLINE_PASS_MINUTES), detail = stringResource(R.string.starts_on_pull), pullDescription = stringResource(R.string.use_pass, app, minutesText(OFFLINE_PASS_MINUTES))) { on.takePass(OFFLINE_PASS_MINUTES) }
        }
    }
}

@Composable
fun troubleText(t: Trouble, keeper: String): String = when (t) {
    Trouble.NO_BRAIN -> stringResource(R.string.trouble_no_brain, keeper)
    Trouble.NO_MODEL -> stringResource(R.string.trouble_no_model, keeper)
    Trouble.NO_KEY -> stringResource(R.string.trouble_no_key, keeper)
    Trouble.BAD_KEY -> stringResource(R.string.trouble_bad_key)
    Trouble.BILLING -> stringResource(R.string.trouble_billing)
    Trouble.BUSY -> stringResource(R.string.trouble_busy)
    Trouble.NO_CONNECTION -> stringResource(R.string.trouble_no_connection, keeper)
    Trouble.OTHER -> stringResource(R.string.trouble_other, keeper)
}

@Composable
private fun EmergencyPane(on: BlockActions) {
    var minutes by remember { mutableIntStateOf(30) }
    Column(Modifier.fillMaxSize().padding(horizontal = Side)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.End) { CloseButton(on.back, stringResource(R.string.back)) }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text(stringResource(R.string.emergency_pass), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
            Text(stringResource(R.string.emergency_note), Modifier.padding(top = 10.dp, bottom = 24.dp), color = Ink.Muted, style = MaterialTheme.typography.bodyLarge)
            Choice(listOf(30 to "30 min", 60 to "1 h", 300 to "5 h", 1440 to "24 h"), minutes) { minutes = it }
            Spacer(Modifier.height(24.dp))
            key(minutes) {
                Ticket(kind = stringResource(R.string.kind_emergency), kindColor = Ink.BrickDeep, title = minutesText(minutes), detail = stringResource(R.string.emergency_detail), pullDescription = stringResource(R.string.use_emergency, minutesText(minutes))) { on.takeEmergency(minutes) }
            }
        }
    }
}

@Composable
private fun OpenAgain(pkg: String, on: BlockActions) {
    val app = LocalAppNames.current.label(pkg)
    Column(Modifier.fillMaxSize().padding(bottom = 12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            Bolt(0f, stringResource(R.string.bolt_open), height = 132.dp)
            Text(stringResource(R.string.app_open, app), Modifier.padding(horizontal = Side).padding(top = 36.dp), style = MaterialTheme.typography.headlineLarge)
        }
        Column(Modifier.padding(horizontal = Side), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton(stringResource(R.string.open_app, app), Modifier.fillMaxWidth(), onClick = on.openApp)
            SecondaryButton(stringResource(R.string.not_now), Modifier.fillMaxWidth(), onClick = on.notNow)
        }
    }
}

// Chat pieces, also used by the Gatekeeper tab.

@Composable
fun ChatLog(turns: List<Turn>, thinking: Boolean, keeper: String, modifier: Modifier = Modifier, end: @Composable () -> Unit = {}) {
    val list = rememberLazyListState()
    LaunchedEffect(turns.size, thinking) { list.animateScrollToItem(turns.size + 1) }
    LazyColumn(modifier.fillMaxWidth(), list, PaddingValues(horizontal = Side, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom)) {
        items(turns) { Bubble(it) }
        item { if (thinking) Text(stringResource(R.string.thinking, keeper), Modifier.semantics { liveRegion = LiveRegionMode.Polite }.padding(vertical = 8.dp), color = Ink.Muted, style = MaterialTheme.typography.bodyMedium) }
        item { end() }
    }
}

@Composable
private fun Bubble(t: Turn) {
    Box(Modifier.fillMaxWidth(), if (t.fromUser) Alignment.CenterEnd else Alignment.CenterStart) {
        val shape = RoundedCornerShape(18.dp, 18.dp, if (t.fromUser) 4.dp else 18.dp, if (t.fromUser) 18.dp else 4.dp)
        Text(
            t.text,
            Modifier.widthIn(max = 300.dp).clip(shape).background(if (t.fromUser) Ink.Lichen else Ink.Moss).padding(horizontal = 16.dp, vertical = 11.dp)
                .semantics { if (!t.fromUser) liveRegion = LiveRegionMode.Polite },
            color = if (t.fromUser) Ink.Pine else Ink.Text, style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Composable
fun MessageBox(hint: String, enabled: Boolean, onSend: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    fun send() { if (enabled && text.isNotBlank()) { onSend(text); text = "" } }
    Row(Modifier.fillMaxWidth().padding(start = Side, end = 14.dp, top = 6.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        TextField(
            text, { text = it }, Modifier.weight(1f), placeholder = { Text(hint) }, maxLines = 4, shape = RoundedCornerShape(24.dp), textStyle = MaterialTheme.typography.bodyLarge,
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { send() }),
            colors = TextFieldDefaults.colors(focusedContainerColor = Ink.Moss, unfocusedContainerColor = Ink.Moss, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, cursorColor = Ink.Lichen),
        )
        TextButton({ send() }, Modifier.heightIn(min = 48.dp), enabled = enabled && text.isNotBlank()) { Text(stringResource(R.string.send), style = MaterialTheme.typography.labelLarge) }
    }
}
