package app.latch

import androidx.compose.ui.res.stringResource
import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import app.latch.ai.Fetch
import app.latch.ai.workspace
import app.latch.core.*
import app.latch.system.FocusAlarm
import app.latch.system.GuardService
import app.latch.system.InstalledApp
import app.latch.system.Permissions
import app.latch.system.Xiaomi
import app.latch.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZoneId

enum class Tab(@StringRes val label: Int, val icon: Int) {
    TODAY(R.string.today, R.drawable.ic_today),
    LIMITS(R.string.limits, R.drawable.ic_limits),
    FOCUS(R.string.focus, R.drawable.ic_focus),
    INSIGHTS(R.string.insights, R.drawable.ic_insights),
    KEEPER(R.string.keeper, R.drawable.ic_keeper),
}

/** Full-screen pages that open on top of the tabs. */
private sealed interface Route {
    data class Limit(val limit: AppLimit?) : Route
    data class Hours(val hours: BlockedHours?) : Route
    data object Focus : Route
    data object Key : Route
    data object Chat : Route
    data object Setup : Route
}

class MainActivity : ComponentActivity() {
    private var tab by mutableStateOf(Tab.TODAY)
    private var route by mutableStateOf<Route?>(null)
    private var permissions by mutableStateOf(Permissions(false, false, false, false))
    private var installed by mutableStateOf<List<InstalledApp>?>(null)
    private var hasKey by mutableStateOf(false)
    private var keyCheck by mutableStateOf<KeyCheck>(KeyCheck.Idle)
    private var trial by mutableStateOf<Trial>(Trial.Idle)

    private var chat by mutableStateOf(emptyList<Turn>())
    private var chatThinking by mutableStateOf(false)
    private var chatTrouble by mutableStateOf<Trouble?>(null)

    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) permissions = Permissions.of(this) else launch(Permissions.appInfoIntent(this))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        chat = listOf(Turn(false, getString(R.string.chat_opening)))
        follow(intent)
        setContent { LatchTheme(remember { PhoneAppNames(latch.catalog) }) { Root() } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        follow(intent)
    }

    override fun onResume() {
        super.onResume()
        permissions = Permissions.of(this)
        hasKey = latch.vault.hasKey()
        if (permissions.canGuard) GuardService.start(this, visible = true)
        lifecycleScope.launch { installed = withContext(Dispatchers.IO) { latch.catalog.blockable() } }
    }

    private fun follow(intent: Intent) {
        if (intent.getBooleanExtra(KEY_SETTINGS, false)) route = Route.Key
    }

    @Composable
    private fun Root() {
        val repo = latch.repo
        val config by repo.config.collectAsStateWithLifecycle()
        val live by repo.live.collectAsStateWithLifecycle()
        val history by repo.history.collectAsStateWithLifecycle()
        val usage by repo.usageToday.collectAsStateWithLifecycle()
        val now = rememberNow()
        val today = remember(now / 60_000) { repo.today() }
        val streak = remember(history, today) { streak(history, today, ZoneId.systemDefault()) }

        LaunchedEffect(now, live.session) { if (live.session != null) FocusAlarm.announceIfDone(this@MainActivity) }

        if (!config.setupDone) return SetupScreen(permissions, true, setupActions { repo.finishSetup() })

        BackHandler(route != null || tab != Tab.TODAY) { if (route != null) route = null else tab = Tab.TODAY }
        when (val r = route) {
            is Route.Limit -> LimitEditor(
                r.limit, installed, locked = r.limit != null && isLocked(r.limit, repo.now(), usage),
                onSave = { l -> if (r.limit == null || !isLocked(r.limit, repo.now(), repo.usageToday.value)) repo.saveLimit(l); route = null },
                onDelete = { r.limit?.let { if (!isLocked(it, repo.now(), repo.usageToday.value)) repo.deleteLimit(it.id) }; route = null },
                onClose = { route = null },
            )
            is Route.Hours -> HoursEditor(
                r.hours, installed, locked = r.hours != null && isLocked(r.hours, repo.now()),
                onSave = { h -> if (r.hours == null || !isLocked(r.hours, repo.now())) repo.saveHours(h); route = null },
                onDelete = { r.hours?.let { if (!isLocked(it, repo.now())) repo.deleteHours(it.id) }; route = null },
                onClose = { route = null },
            )
            Route.Focus -> live.session.let { session ->
                if (session != null) FocusRunning(
                    session,
                    onPause = { repo.pauseSession(); FocusAlarm.sync(this) }, onResume = { repo.resumeSession(); FocusAlarm.sync(this) },
                    onEnd = { repo.endSession(); FocusAlarm.sync(this); route = null }, onMinimise = { route = null },
                ) else FocusSetup(config.focus, installed, repo::updateFocus, onStart = { repo.startSession(); FocusAlarm.sync(this) }, onClose = { route = null })
            }
            Route.Key -> {
                val downloads by latch.models.state.collectAsStateWithLifecycle()
                val chosen = remember(config.gatekeeper.phoneModel) { latch.phoneModel() }
                // Straight after a download, find out whether this phone can run the model and how fast.
                val fetch = downloads[chosen]
                var before by remember(chosen) { mutableStateOf(fetch) }
                LaunchedEffect(fetch) { if (fetch == Fetch.Ready && before != Fetch.Ready) tryModel(); before = fetch }
                BrainPage(
                    BrainState(config.gatekeeper, hasKey, keyCheck, latch.ram, downloads, trial, metered()),
                    BrainActions(
                        brain = { b -> repo.updateGatekeeper { it.copy(brain = b) } }, saveKey = ::saveKey,
                        removeKey = { latch.vault.clear(); hasKey = false; keyCheck = KeyCheck.Idle },
                        claudeModel = { m -> repo.updateGatekeeper { it.copy(model = m) } },
                        phoneModel = { m -> trial = Trial.Idle; latch.brain.close(); repo.updateGatekeeper { it.copy(phoneModel = m.id) } },
                        download = latch.models::start, pause = latch.models::stop,
                        delete = { m -> trial = Trial.Idle; latch.brain.close(); latch.models.delete(m); workspace(this).deleteRecursively() },
                        tryIt = ::tryModel, close = { keyCheck = KeyCheck.Idle; route = null },
                    ),
                )
            }
            Route.Chat -> ChatPage(keeperName(config.gatekeeper), chat, chatThinking, chatTrouble, ::say, ::answer) { route = null }
            Route.Setup -> SetupScreen(permissions, false, setupActions { route = null })
            null -> Column(Modifier.fillMaxSize().background(Ink.Pine).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
                Box(Modifier.weight(1f)) {
                    when (tab) {
                        Tab.TODAY -> TodayScreen(
                            TodayState(config, live, usage, streak, permissions.canGuard),
                            TodayActions(
                                fixPermissions = { route = Route.Setup }, addLimit = { route = Route.Limit(null) }, openLimit = { route = Route.Limit(it) }, openHours = { route = Route.Hours(it) },
                                endPass = repo::endPass, endEmergency = repo::endEmergency, openFocus = { route = Route.Focus },
                            ),
                        )
                        Tab.LIMITS -> LimitsScreen(config, usage, LimitsActions({ route = Route.Limit(null) }, { route = Route.Hours(null) }, { route = Route.Limit(it) }, { route = Route.Hours(it) }))
                        Tab.INSIGHTS -> InsightsScreen(history, usage, today, streak)
                        Tab.KEEPER -> GatekeeperScreen(config.gatekeeper, brainReady(config.gatekeeper), latch.phoneModel()?.label, GatekeeperActions(repo::updateGatekeeper, { route = Route.Chat }, { route = Route.Key }, { route = Route.Setup }))
                        Tab.FOCUS -> Unit
                    }
                }
                TabBar(tab) { if (it == Tab.FOCUS) route = Route.Focus else tab = it }
            }
        }
    }

    private fun setupActions(done: () -> Unit) = SetupActions(
        usage = { launch(Permissions.usageIntent(this), Permissions.usageListIntent()) },
        overlay = { launch(Permissions.overlayIntent(this)) },
        notifications = { if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) },
        battery = { launch(Permissions.batteryIntent(this)) },
        popups = { launch(Xiaomi.popupsIntent(this)) },
        autostart = { launch(Xiaomi.autostartIntent()) },
        appInfo = { launch(Permissions.appInfoIntent(this)) },
        done = done,
    )

    /** Phones differ in which settings pages they have, so try them in order. */
    private fun launch(vararg options: Intent) {
        for (i in options.toList() + Permissions.appInfoIntent(this)) {
            try {
                return startActivity(i)
            } catch (e: ActivityNotFoundException) {
                continue
            } catch (e: SecurityException) {
                continue // The page exists but this phone keeps it to itself.
            }
        }
    }

    private fun brainReady(s: GatekeeperSettings) = when (s.brain) {
        Brain.NONE -> false
        Brain.PHONE -> latch.phoneModel()?.let(latch.models::file) != null
        Brain.CLAUDE -> hasKey
    }

    private fun metered() = getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered

    private fun tryModel() {
        if (trial == Trial.Running) return
        trial = Trial.Running
        lifecycleScope.launch {
            trial = try {
                latch.brain.sort("hola") // Opens the model and settles it.
                val start = SystemClock.elapsedRealtime()
                latch.brain.sort(getString(R.string.trial_reason))
                Trial.Works(((SystemClock.elapsedRealtime() - start + 999) / 1000).toInt())
            } catch (e: GatekeeperException) {
                Trial.Failed
            } finally {
                latch.brain.close()
            }
        }
    }

    private fun saveKey(key: String) {
        latch.vault.save(key)
        hasKey = true
        keyCheck = KeyCheck.Checking
        lifecycleScope.launch {
            keyCheck = try {
                latch.claude.chat(keeper(), listOf(Turn(true, "Hello! Just testing that you can hear me.")))
                KeyCheck.Works
            } catch (e: GatekeeperException) {
                KeyCheck.Failed(e.trouble)
            }
        }
    }

    private fun say(text: String) {
        chat = chat + Turn(true, text.trim())
        answer()
    }

    private fun answer() {
        if (chatThinking) return
        chatTrouble = null
        chatThinking = true
        lifecycleScope.launch {
            try {
                chat = chat + Turn(false, latch.claude.chat(keeper(), chat))
            } catch (e: GatekeeperException) {
                chatTrouble = e.trouble
            } finally {
                chatThinking = false
            }
        }
    }

    companion object {
        private const val KEY_SETTINGS = "key"
        fun keySettings(context: Context): Intent = Intent(context, MainActivity::class.java).putExtra(KEY_SETTINGS, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

@Composable
fun TabBar(tab: Tab, onPick: (Tab) -> Unit) {
    Row(Modifier.fillMaxWidth().background(Ink.Moss).navigationBarsPadding()) {
        Tab.entries.forEach { t ->
            val on = t == tab
            Column(Modifier.weight(1f).selectable(on, role = Role.Tab) { onPick(t) }.padding(top = 10.dp, bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(painterResource(t.icon), null, Modifier.size(24.dp), tint = if (on) Ink.Brass else Ink.Muted)
                Text(stringResource(t.label), Modifier.padding(top = 3.dp), color = if (on) Ink.Text else Ink.Muted, style = MaterialTheme.typography.labelMedium.copy(fontSize = androidx.compose.ui.unit.TextUnit(12f, androidx.compose.ui.unit.TextUnitType.Sp)), softWrap = false)
            }
        }
    }
}
