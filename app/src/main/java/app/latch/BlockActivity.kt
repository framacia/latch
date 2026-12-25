package app.latch

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import app.latch.core.*
import app.latch.system.GuardService
import app.latch.ui.BlockActions
import app.latch.ui.BlockScreen
import app.latch.ui.BlockState
import app.latch.ui.LatchTheme
import app.latch.ui.PhoneAppNames
import app.latch.ui.Stage
import app.latch.ui.keeperName
import app.latch.ui.rememberNow
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The closed door. Opened by the guard on top of a blocked app. */
class BlockActivity : ComponentActivity() {
    private var app by mutableStateOf("")
    private var stage by mutableStateOf(Stage.DOOR)
    private var checkIn by mutableStateOf<CheckIn?>(null)
    private var waitUntil by mutableStateOf<Long?>(null)
    private var touchedAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        show(intent)
        setContent {
            LatchTheme(remember { PhoneAppNames(latch.catalog) }) {
                val config by latch.repo.config.collectAsStateWithLifecycle()
                val live by latch.repo.live.collectAsStateWithLifecycle()
                val usage by latch.repo.usageToday.collectAsStateWithLifecycle()
                val now = rememberNow()
                val verdict = remember(app, config, live, usage, now) { latch.repo.verdictFor(app) }
                val chat = checkIn?.state?.collectAsStateWithLifecycle()?.value ?: CheckIn.State()

                LaunchedEffect(chat.outcome) {
                    when (chat.outcome) {
                        Outcome.Held -> latch.repo.startHold(app)
                        is Outcome.Unreachable -> if (waitUntil == null) waitUntil = System.currentTimeMillis() + OFFLINE_WAIT_MS
                        else -> Unit
                    }
                }
                BackHandler { if (stage == Stage.EMERGENCY) stage = Stage.DOOR else goHome() }
                BlockScreen(BlockState(app, verdict, stage, keeperName(config.gatekeeper), chat, waitUntil), actions)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        show(intent)
    }

    private val actions = BlockActions(
        checkIn = ::startCheckIn,
        notNow = ::goHome,
        back = { stage = Stage.DOOR },
        emergency = { stage = Stage.EMERGENCY },
        send = { text -> touchedAt = System.currentTimeMillis(); checkIn?.let { lifecycleScope.launch { it.send(text) } } },
        retry = { checkIn?.let { lifecycleScope.launch { it.retry() } } },
        openSettings = { startActivity(MainActivity.keySettings(this)) },
        takePass = { minutes -> latch.repo.startPass(app, minutes); openApp() },
        takeEmergency = { minutes -> latch.repo.startEmergency(minutes); openApp() },
        openApp = ::openApp,
    )

    private fun show(intent: Intent) {
        val next = intent.getStringExtra(APP).orEmpty()
        // Coming straight back to the same app picks up the conversation. Otherwise start fresh.
        val stale = System.currentTimeMillis() - touchedAt > 2 * 60_000
        if (next != app || stale || checkIn?.state?.value?.outcome == Outcome.Held) {
            stage = Stage.DOOR
            checkIn = null
            waitUntil = null
        }
        app = next
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) latch.brain.close()
    }

    private fun startCheckIn() {
        // Get ready while the reason is being typed.
        when (keeper().brain) {
            Brain.PHONE -> latch.brain.open()
            Brain.CLAUDE -> lifecycleScope.launch { latch.claude.warmUp(keeper()) }
            Brain.NONE -> Unit
        }
        if (checkIn == null || checkIn?.state?.value?.outcome == Outcome.Held) {
            val repo = latch.repo
            val reason = (repo.verdictFor(app) as? Verdict.Blocked)?.reason ?: return
            repo.logCheckIn(app)
            waitUntil = null
            checkIn = CheckIn(
                latch.gatekeeper,
                CheckInContext(
                    app = latch.catalog.label(app), reason = reason, settings = keeper(),
                    localTime = DateTimeFormatter.ofPattern("EEEE HH:mm", Locale.ENGLISH).format(repo.now()),
                    passesToday = repo.countToday(app, LogKind.PASS), holdsToday = repo.countToday(app, LogKind.HOLD),
                    opening = getString(R.string.opening_line), language = resources.configuration.locales[0].getDisplayLanguage(Locale.ENGLISH),
                ),
            )
        }
        touchedAt = System.currentTimeMillis()
        stage = Stage.CHAT
    }

    private fun openApp() {
        latch.catalog.open(this, app)
        finishAndRemoveTask()
    }

    private fun goHome() {
        startActivity(GuardService.home())
        finishAndRemoveTask()
    }

    companion object {
        private const val APP = "app"
        fun intent(context: Context, app: String): Intent = Intent(context, BlockActivity::class.java).putExtra(APP, app)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
    }
}
