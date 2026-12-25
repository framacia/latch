package app.latch.core

import org.junit.Assert.*
import org.junit.Test

class PhoneJudgeTest {
    private fun ask(kind: Kind, strictness: Int = 3, passes: Int = 0, minutes: Int? = null, replies: Int = 1) = judge(kind, strictness, passes, minutes, replies)

    @Test fun `something urgent opens at every strictness`() =
        (1..5).forEach { assertEquals(Decision.Pass(longestPass(it)), ask(Kind.URGENT, it, passes = 9)) }

    @Test fun `a task gets what it asks for, within the limit`() {
        assertEquals(Decision.Pass(10), ask(Kind.TASK)); assertEquals(Decision.Pass(20), ask(Kind.TASK, minutes = 20))
        assertEquals(Decision.Pass(30), ask(Kind.TASK, minutes = 120)); assertEquals(Decision.Pass(10), ask(Kind.TASK, 5, minutes = 45))
    }

    @Test fun `strict settings ration good reasons`() {
        assertEquals(Decision.Pass(10), ask(Kind.TASK, 4, passes = 2)); assertEquals(Decision.Hold, ask(Kind.TASK, 4, passes = 3))
        assertEquals(Decision.Pass(10), ask(Kind.TASK, 5)); assertEquals(Decision.Hold, ask(Kind.TASK, 5, passes = 1))
    }

    @Test fun `passing time is refused unless the setting is lenient`() {
        assertEquals(Decision.Pass(10), ask(Kind.FUN, 1)); assertEquals(Decision.Pass(5), ask(Kind.FUN, 2, minutes = 40))
        assertEquals(Decision.Hold, ask(Kind.FUN, 2, passes = 1)); (3..5).forEach { assertEquals(Decision.Hold, ask(Kind.FUN, it)) }
    }

    @Test fun `no reason is questioned twice, then refused`() {
        assertEquals(Decision.Ask, ask(Kind.UNCLEAR)); assertEquals(Decision.Ask, ask(Kind.UNCLEAR, replies = 2)); assertEquals(Decision.Hold, ask(Kind.UNCLEAR, replies = 3))
    }

    @Test fun `finds the time asked for`() {
        mapOf("15 minutes" to 15, "just 5min" to 5, "dame diez minutitos" to 10, "media hora" to 30, "2 horas" to 120, "for an hour" to 60,
            "1h" to 60, "a tutorial, 20 min please" to 20, "0 min" to null, "answer my 3 sisters" to null, "ver el capítulo 12" to null, "mañana" to null,
        ).forEach { (text, want) -> assertEquals(text, want, minutesIn(text)) }
    }

    @Test fun `some words are always urgent`() {
        listOf("My mom is in the hospital", "me duele el pecho", "Hubo un accidente", "there's a fire next door", "mi abuela se desmayó").forEach { assertTrue(it, soundsUrgent(it)) }
        listOf("firefox isn't working", "I'm bored", "ver la receta", "campfire songs").forEach { assertFalse(it, soundsUrgent(it)) }
    }
}
