package dev.canto

import org.junit.Assert.assertEquals
import org.junit.Test

/** Expected values come from the reference scheduler, py-fsrs, with learning steps and fuzz off. */
class FsrsTest {
    private data class Step(val days: Long, val knew: Boolean, val stability: Double, val difficulty: Double)

    private fun check(vararg steps: Step) {
        var memory: Memory? = null
        for (step in steps) {
            memory = Fsrs.review(memory, step.days, step.knew)
            assertEquals("$step", step.stability, memory.stability, 1e-5)
            assertEquals("$step", step.difficulty, memory.difficulty, 1e-5)
        }
    }

    @Test
    fun matchesReferenceWhenLearnedAtOnce() = check(
        Step(0, true, 2.3065, 2.118104),
        Step(3, true, 13.826904, 2.111214),
        Step(8, true, 42.06296, 2.104331),
        Step(20, false, 2.630971, 7.389976),
        Step(1, true, 4.66378, 7.377814),
    )

    @Test
    fun matchesReferenceWhenMissedFirst() = check(
        Step(0, false, 0.212, 6.4133),
        Step(0, true, 0.246689, 6.402115),
        Step(1, true, 2.021477, 6.390941),
        Step(4, false, 0.574895, 8.798955),
        Step(0, true, 0.626462, 8.785385),
        Step(2, true, 2.277022, 8.771828),
    )

    @Test
    fun intervalsAreAtLeastADay() {
        assertEquals(1, Fsrs.intervalDays(Memory(0.2, 5.0)))
        assertEquals(42, Fsrs.intervalDays(Memory(42.06, 5.0)))
    }
}
