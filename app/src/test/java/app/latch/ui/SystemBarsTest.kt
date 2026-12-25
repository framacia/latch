package app.latch.ui

import android.app.Application
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.latch.Tab
import app.latch.TabBar
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h760dp-xhdpi", application = Application::class)
class SystemBarsTest {
    @get:Rule val rule = createComposeRule()

    @Test fun `tabs stay above the phone's back and home buttons`() {
        val bar = 96
        lateinit var view: View
        rule.setContent { view = LocalView.current; LatchTheme(names) { Box(Modifier.fillMaxSize(), Alignment.BottomCenter) { TabBar(Tab.TODAY) {} } } }
        rule.runOnIdle {
            val insets = WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, bar)).build()
            ViewCompat.dispatchApplyWindowInsets(view, insets)
        }
        val screen = rule.onRoot().fetchSemanticsNode().size.height
        val label = rule.onNodeWithText("Gatekeeper", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue("label ends at ${label.bottom} of $screen", label.bottom <= screen - bar)
    }

    private val names = object : AppNames {
        override fun label(pkg: String) = pkg
        override fun bitmap(pkg: String) = null
    }
}
