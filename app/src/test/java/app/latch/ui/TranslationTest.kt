package app.latch.ui

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.latch.ai.LineKind
import app.latch.core.Personality
import app.latch.linesFor
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import javax.xml.parsers.DocumentBuilderFactory

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class TranslationTest {
    @get:Rule val rule = createComposeRule()

    private fun texts(folder: String): Map<String, String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/$folder/strings.xml"))
        return listOf("string", "plurals").flatMap { tag ->
            doc.getElementsByTagName(tag).let { l -> (0 until l.length).map { l.item(it) } }
        }.filter { it.attributes.getNamedItem("translatable")?.nodeValue != "false" }.associate { it.attributes.getNamedItem("name").nodeValue to it.textContent }
    }
    private fun placeholders(s: String) = Regex("%(\\d\\$)?[sd]").findAll(s).map { it.value }.toSortedSet().toList()

    @Test fun `every text has a Spanish version with the same blanks to fill`() {
        val en = texts("values"); val es = texts("values-es")
        assertEquals(en.keys, es.keys)
        en.forEach { (k, v) -> assertEquals(k, placeholders(v), placeholders(es.getValue(k))) }
    }

    @Test fun `every ready-made line has a Spanish version`() {
        fun counts(folder: String) = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/$folder/lines.xml")).getElementsByTagName("string-array")
            .let { l -> (0 until l.length).associate { l.item(it).attributes.getNamedItem("name").nodeValue to l.item(it).textContent.trim().lines().size } }
        assertEquals(counts("values"), counts("values-es"))
        Personality.entries.forEach { p -> LineKind.entries.forEach { assertTrue(app.resources.getStringArray(linesFor(p, it)).isNotEmpty()) } }
    }

    private fun <T> read(block: @Composable () -> T): T {
        var out: T? = null
        val names = object : AppNames {
            override fun label(pkg: String) = pkg
            override fun bitmap(pkg: String): ImageBitmap? = null
        }
        rule.setContent { CompositionLocalProvider(LocalAppNames provides names) { out = block() } }
        rule.waitForIdle(); return out!!
    }
    private fun at(hour: Int) = LocalDate.of(2026, 12, 23).atTime(hour, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val app get() = ApplicationProvider.getApplicationContext<Application>()

    @Test fun english() {
        assertEquals("2h 41m", durationText(161 * 60_000L)); assertEquals("0m", durationText(0))
        assertEquals("1 minute", minutesText(1)); assertEquals("30 minutes", minutesText(30)); assertEquals("24 hours", minutesText(1440))
    }

    @Test @Config(qualifiers = "es") fun spanish() {
        assertEquals("2 h 41 min", durationText(161 * 60_000L)); assertEquals("47 min", durationText(47 * 60_000L)); assertEquals("0 min", durationText(0))
        assertEquals("30 minutos", minutesText(30)); assertEquals("1 hora", minutesText(60))
        assertEquals("miércoles, 23 de diciembre", dayText(LocalDate.of(2026, 12, 23)))
        assertEquals("la 1:00", app.atTime(at(1))); assertEquals("las 22:00", app.atTime(at(22)))
        assertEquals("TikTok e Instagram", read { appNames(listOf("TikTok", "Instagram")) })
    }

    @Test @Config(qualifiers = "es") fun `long lists are shortened`() =
        assertEquals("a, b y 2 más", read { appNames(listOf("a", "b", "c", "d")) })
}
