package dev.canto

import kotlin.test.Test
import kotlin.test.assertEquals

class ProblemsTest {
    /** Reports made before parts could be marked have only the voice. */
    @Test
    fun readsOldReports() {
        assertEquals(Problem(Source.Model), Problem.parse("Model"))
        assertEquals("deck-p1\tmodel", Problems.export(mapOf("deck-p1" to Problem(Source.Model)), emptyList(), "1").lines().last())
        val problem = Problem(Source.Person, setOf(Part(Field.Cantonese, 12), Part(Field.Note)))
        assertEquals(problem, Problem.parse("$problem"))
    }

    @Test
    fun marksParts() {
        val (english, voice) = listOf(Part(Field.English), Part(Field.Voice))
        val report = Problem(Source.Person)
        // The voice that is wrong is the one just heard.
        assertEquals(Problem(Source.Person, setOf(english)), report.mark(english, Source.Phone))
        assertEquals(Problem(Source.Phone, setOf(english, voice)), report.mark(english, Source.Phone).mark(voice, Source.Phone))
        assertEquals(report, report.mark(english, Source.Phone).mark(english, Source.Phone))
        assertEquals(Problem(Source.Phone), Problem(Source.Phone, setOf(voice)).mark(voice, Source.Person))
    }
}
