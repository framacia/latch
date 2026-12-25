package app.latch.ui

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.latch.Tab
import app.latch.TabBar
import app.latch.ai.Fetch
import app.latch.ai.PhoneModel
import app.latch.core.*
import app.latch.system.InstalledApp
import app.latch.system.Permissions
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneId

/** Draws every screen with made-up data into app/build/screens, to look at rather than to compare. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi", application = Application::class)
open class ScreenshotTest {
    protected open val folder = "screens"

    @get:Rule val rule = createComposeRule()

    private val day = LocalDate.of(2026, 12, 23)
    private val now = day.atTime(17, 41).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private fun min(n: Int) = n * 60_000L
    private val apps = listOf("Instagram", "TikTok", "YouTube", "Reddit", "X", "Chrome", "Messages", "Maps").map { InstalledApp(it, it) }

    private val limits = listOf(AppLimit("1", listOf("Instagram", "TikTok"), 30), AppLimit("2", listOf("YouTube", "Reddit", "X"), 60, shared = true))
    private val hours = listOf(BlockedHours("3", "Wind down", listOf("Instagram", "TikTok", "YouTube"), 22 * 60, 7 * 60))
    private val config = AppConfig(limits, hours, GatekeeperSettings("Jules", Personality.WITTY, 3, "Read before bed"), FocusSettings(listOf("Instagram", "TikTok")), true)
    private val usage = mapOf("Instagram" to min(30), "TikTok" to min(11), "YouTube" to min(24), "Reddit" to min(8), "Chrome" to min(41), "Messages" to min(19))
    private val history = History(
        usage = (1..45).associate { i -> day.minusDays(i.toLong()).toString() to usage.mapValues { (k, v) -> v * (3 + (i * 7 + k.length * 3) % 9) / 6 } },
        log = listOf(LogEntry(now - min(400), LogKind.CHECK_IN, "TikTok"), LogEntry(now - min(399), LogKind.HOLD, "TikTok"), LogEntry(now - min(3000), LogKind.PASS, "TikTok", 10), LogEntry(now - min(3100), LogKind.SESSION, null, 50)),
        since = day.minusDays(30).toString(),
    )
    private val names = object : AppNames {
        override fun label(pkg: String) = pkg
        override fun bitmap(pkg: String): ImageBitmap? = null
    }

    private fun shot(name: String, content: @Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalClock provides { now }) { LatchTheme(names) { Box(Modifier.fillMaxSize().background(Ink.Pine)) { content() } } }
        }
        rule.mainClock.advanceTimeBy(1500)
        rule.onRoot().captureRoboImage("build/$folder/$name.png")
    }

    @Composable private fun Tabbed(tab: Tab, content: @Composable () -> Unit) = Column { Box(Modifier.weight(1f)) { content() }; TabBar(tab) {} }
    private val blocked = Verdict.Blocked(Reason.LimitReached("1", 30, false), null)
    private val talk = listOf(Turn(false, OPENING_LINE), Turn(true, "I just want to reply to a friend's story"), Turn(false, "One story, noble cause. Ten minutes enough?"), Turn(true, "yes that's plenty"), Turn(false, "Ten it is. Say hi from me."))

    @Test fun door() = shot("01-door") { BlockScreen(BlockState("TikTok", blocked, keeper = "Jules"), BlockActions()) }
    @Test fun offer() = shot("02-offer") { BlockScreen(BlockState("TikTok", blocked, Stage.CHAT, "Jules", CheckIn.State(talk, outcome = Outcome.Offered(10))), BlockActions()) }
    @Test fun hold() = shot("03-hold") { BlockScreen(BlockState("TikTok", blocked.copy(holdUntil = now + 272_000), Stage.CHAT, "Jules", CheckIn.State(talk.take(2) + Turn(false, "You came here to avoid the dishes. Do the dishes."), outcome = Outcome.Held)), BlockActions()) }
    @Test fun offline() = shot("04-offline") { BlockScreen(BlockState("TikTok", blocked, Stage.CHAT, "Jules", CheckIn.State(talk.take(2), outcome = Outcome.Unreachable(Trouble.NO_CONNECTION)), now + 41_000), BlockActions()) }
    @Test fun emergency() = shot("05-emergency") { BlockScreen(BlockState("TikTok", blocked, Stage.EMERGENCY, "Jules"), BlockActions()) }
    @Test fun today() = shot("06-today") { Tabbed(Tab.TODAY) { TodayScreen(TodayState(config, LiveState(), usage, 2, true), TodayActions()) } }
    @Test fun todayPass() = shot("07-today-pass") { Tabbed(Tab.TODAY) { TodayScreen(TodayState(config, LiveState(passes = mapOf("Instagram" to Pass(now, now + 512_000))), usage, 0, false), TodayActions()) } }
    @Test fun todayEmpty() = shot("08-today-empty") { Tabbed(Tab.TODAY) { TodayScreen(TodayState(AppConfig(), LiveState(), emptyMap(), 0, true), TodayActions()) } }
    @Test fun limits() = shot("09-limits") { Tabbed(Tab.LIMITS) { LimitsScreen(config, usage, LimitsActions()) } }
    @Test fun limitEditor() = shot("10-limit-editor") { LimitEditor(limits[1], apps, false, {}, {}, {}) }
    @Test fun hoursEditor() = shot("11-hours-editor") { HoursEditor(hours[0], apps, false, {}, {}, {}) }
    @Test fun picker() = shot("12-picker") { AppPicker(apps, listOf("TikTok"), {}, {}) }
    @Test fun insights() = shot("13-insights") { Tabbed(Tab.INSIGHTS) { InsightsScreen(history, usage, day, 2) } }
    @Test fun keeper() = shot("14-keeper") { Tabbed(Tab.KEEPER) { GatekeeperScreen(config.gatekeeper.copy(brain = Brain.CLAUDE), true, null, GatekeeperActions()) } }
    @Test fun key() = shot("15-key") { BrainPage(BrainState(config.gatekeeper.copy(brain = Brain.CLAUDE), true, KeyCheck.Works), BrainActions()) }
    private fun phone(name: String, ram: Long, d: Fetch, trial: Trial = Trial.Idle, metered: Boolean = false) = shot(name) {
        BrainPage(BrainState(config.gatekeeper.copy(brain = Brain.PHONE), ram = ram, downloads = PhoneModel.entries.associateWith { d }, trial = trial, metered = metered), BrainActions())
    }
    @Test fun phoneOffer() = phone("20-phone-offer", 5_700_000_000, Fetch.Absent(), metered = true)
    @Test fun phoneLoading() = phone("21-phone-loading", 3_700_000_000, Fetch.Loading(212_000_000))
    @Test fun phoneReady() = phone("22-phone-ready", 7_700_000_000, Fetch.Ready, Trial.Works(6))
    @Test fun phoneFailed() = phone("23-phone-failed", 7_700_000_000, Fetch.Failed(Fetch.Why.SPACE))
    @Test fun keeperPhone() = shot("24-keeper-phone") { Tabbed(Tab.KEEPER) { GatekeeperScreen(config.gatekeeper.copy(brain = Brain.PHONE), false, "Qwen3 1.7B", GatekeeperActions()) } }
    @Test fun focusSetup() = shot("16-focus-setup") { FocusSetup(config.focus, apps, {}, {}, {}) }
    @Test fun focusRunning() = shot("17-focus-running") { FocusRunning(Session(listOf("Instagram", "TikTok"), false, 25, 1, now - min(9)), {}, {}, {}, {}) }
    @Test fun setupPoco() = shot("19-setup-poco") { SetupScreen(Permissions(true, true, true, true, xiaomi = true, popups = false), false, SetupActions()) }
    @Test fun setup() = shot("18-setup") { SetupScreen(Permissions(true, false, false, false), true, SetupActions()) }
}

/** The same screens on a phone set to Spanish. */
@Config(qualifiers = "es-w411dp-h891dp-xhdpi")
class SpanishScreenshotTest : ScreenshotTest() {
    override val folder = "screens-es"
}
