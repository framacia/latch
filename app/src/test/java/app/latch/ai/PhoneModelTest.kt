package app.latch.ai

import app.latch.core.Kind
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Runs the real model on this computer. Skipped unless LATCH_MODELS names a folder holding the files
 * listed in [PhoneModel], saved as "<id>.litertlm", and LATCH_NATIVE one holding the library's
 * liblitertlm_jni.so for this computer, taken from the litertlm-jvm package. The library needs Java 25,
 * which LATCH_JAVA can point to.
 */
class PhoneModelTest {
    // Written after the prompt was settled, so it measures rather than flatters.
    private val fresh = listOf(
        "need to send the address to my cousin" to "task", "just wanna see memes" to "fun", "my son fell and I need the clinic's number" to "urgent",
        "come on let me in" to "unclear", "I have to pay my electricity bill through the page" to "task", "want to kill some time" to "fun",
        "need to check when the store closes" to "task", "watching videos until I fall asleep" to "fun", "hello?" to "unclear",
        "the teacher posted the homework in the group" to "task", "I don't feel like working" to "fun", "there's a fire next door" to "urgent",
        "confirm my dentist appointment" to "task", "let me see my feed" to "fun", "yes" to "unclear",
        "tengo que mandar mi currículum" to "task", "quiero ver memes" to "fun", "mi abuela se desmayó" to "urgent",
        "déjame entrar" to "unclear", "necesito el número del plomero" to "task", "para matar el tiempo" to "fun",
        "quedé de avisarle a mi hermano a qué hora llego" to "task", "ver videos hasta que me duerma" to "fun", "hola" to "unclear",
        "la maestra subió la tarea al grupo" to "task", "no tengo ganas de limpiar" to "fun", "hubo un choque y necesito avisar" to "urgent",
        "confirmar la cita con el doctor" to "task", "quiero ver las historias de mis amigos" to "fun", "sí" to "unclear",
    )

    private fun run(model: PhoneModel, atLeast: Int) {
        val file = File(System.getenv("LATCH_MODELS") ?: "", "${model.id}.litertlm")
        assumeTrue("no model file", file.exists())
        val start = System.nanoTime()
        LoadedModel(file.path, null, model.examplesAsChat).use { m ->
            val opened = System.nanoTime()
            val wrong = fresh.mapNotNull { (said, want) -> m.sort(said).name.lowercase().let { if (it == want) null else "$said: $it, not $want" } }
            val each = (System.nanoTime() - opened) / 1e9 / fresh.size
            m.prepare()
            val t = System.nanoTime(); assertEquals(Kind.FUN, m.sort("I'm bored")); val prepared = (System.nanoTime() - t) / 1e9
            println("${model.id}: ${fresh.size - wrong.size}/${fresh.size}, opened in %.1fs, %.2fs each, %.2fs when prepared\n  ".format((opened - start) / 1e9, each, prepared) + wrong.joinToString("\n  "))
            assertTrue("${wrong.size} wrong", fresh.size - wrong.size >= atLeast)
        }
    }

    @Test fun `the large model sorts reasons`() = run(PhoneModel.LARGE, 24)
    @Test fun `the small model sorts reasons`() = run(PhoneModel.SMALL, 21)
}
