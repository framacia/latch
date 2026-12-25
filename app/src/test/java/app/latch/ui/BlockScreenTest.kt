package app.latch.ui

import android.app.Application
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.latch.core.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi", application = Application::class)
class BlockScreenTest {
    @get:Rule val rule = createComposeRule()
    private val names = object : AppNames {
        override fun label(pkg: String) = pkg
        override fun bitmap(pkg: String): ImageBitmap? = null
    }
    private val blocked = Verdict.Blocked(Reason.LimitReached("1", 30, false), null)
    private val offer = BlockState("TikTok", blocked, Stage.CHAT, chat = CheckIn.State(listOf(Turn(false, "OK"), Turn(true, "x"), Turn(false, "Ten.")), outcome = Outcome.Offered(10)))
    private var taken = mutableListOf<Int>()
    private val actions = BlockActions(takePass = { taken += it }, takeEmergency = { taken += it })

    private fun show(s: BlockState) = rule.setContent { LatchTheme(names) { BlockScreen(s, actions) } }

    @Test fun `an offered pass does nothing until it is pulled`() {
        show(offer)
        rule.waitForIdle(); assertTrue(taken.isEmpty())
        rule.onNodeWithContentDescription("Use this Pass", substring = true).performTouchInput { swipeRight(startX = centerX, endX = centerX + 300f) }
        rule.waitForIdle(); assertEquals(listOf(10), taken)
    }

    @Test fun `a short tug springs back`() {
        show(offer)
        rule.onNodeWithContentDescription("Use this Pass", substring = true).performTouchInput { swipeRight(startX = centerX, endX = centerX + 40f) }
        rule.waitForIdle(); assertTrue(taken.isEmpty())
    }

    @Test fun `screen readers can use a pass with a normal click`() {
        show(offer)
        rule.onNodeWithContentDescription("Use this Pass", substring = true).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        rule.waitForIdle(); assertEquals(listOf(10), taken)
    }

    @Test fun `emergency needs a pull too`() {
        show(offer.copy(stage = Stage.EMERGENCY))
        rule.onNodeWithText("5 h").performClick()
        rule.waitForIdle(); assertTrue(taken.isEmpty())
        rule.onNodeWithContentDescription("Use Emergency Pass", substring = true).performTouchInput { swipeRight(startX = centerX, endX = centerX + 300f) }
        rule.waitForIdle(); assertEquals(listOf(300), taken)
    }

    @Test fun `a hold hides the check-in button`() {
        show(offer.copy(verdict = blocked.copy(holdUntil = System.currentTimeMillis() + 100_000), stage = Stage.DOOR))
        rule.onNodeWithText("Check in").assertDoesNotExist(); rule.onNodeWithText("Back to home screen").assertExists()
    }
}
