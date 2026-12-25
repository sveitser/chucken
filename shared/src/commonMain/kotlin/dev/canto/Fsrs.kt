package dev.canto

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** How well a card is remembered: [stability] is the days until recall drops to 90%. */
data class Memory(val stability: Double, val difficulty: Double)

/**
 * The FSRS-6 scheduler with its published default weights, reduced to the two grades the app
 * offers: cross is "Again", tick is "Good".
 */
object Fsrs {
    private val W = doubleArrayOf(
        0.212, 1.2931, 2.3065, 8.2956, 6.4133, 0.8334, 3.0194, 0.001, 1.8722, 0.1666, 0.796,
        1.4835, 0.0614, 0.2629, 1.6483, 0.6014, 1.8729, 0.5425, 0.0912, 0.0658, 0.1542,
    )
    private const val AGAIN = 1
    private const val GOOD = 3
    private const val EASY = 4
    private const val MIN_STABILITY = 0.001
    private const val MAX_INTERVAL = 3650

    fun review(memory: Memory?, elapsedDays: Long, knew: Boolean): Memory {
        val grade = if (knew) GOOD else AGAIN
        if (memory == null) {
            return Memory(W[grade - 1], initialDifficulty(grade).coerceIn(1.0, 10.0))
        }
        val (s, d) = memory
        val stability = when {
            elapsedDays < 1 -> sameDay(s, grade)
            knew -> recalled(s, d, retrievability(s, elapsedDays))
            else -> forgotten(s, d, retrievability(s, elapsedDays))
        }
        return Memory(max(stability, MIN_STABILITY), nextDifficulty(d, grade))
    }

    /** Whole days until the next review, at 90% target recall. */
    fun intervalDays(memory: Memory): Int = memory.stability.roundToInt().coerceIn(1, MAX_INTERVAL)

    private fun initialDifficulty(grade: Int) = W[4] - exp(W[5] * (grade - 1)) + 1

    private fun nextDifficulty(d: Double, grade: Int): Double {
        val moved = d - W[6] * (grade - 3) * (10 - d) / 9
        return (W[7] * initialDifficulty(EASY) + (1 - W[7]) * moved).coerceIn(1.0, 10.0)
    }

    /** The chance of still knowing a card after [days]. */
    fun retrievability(s: Double, days: Long): Double {
        val factor = 0.9.pow(-1 / W[20]) - 1
        return (1 + factor * days / s).pow(-W[20])
    }

    private fun recalled(s: Double, d: Double, r: Double) =
        s * (1 + exp(W[8]) * (11 - d) * s.pow(-W[9]) * (exp(W[10] * (1 - r)) - 1))

    private fun forgotten(s: Double, d: Double, r: Double) = min(
        W[11] * d.pow(-W[12]) * ((s + 1).pow(W[13]) - 1) * exp(W[14] * (1 - r)),
        s / exp(W[17] * W[18]),
    )

    private fun sameDay(s: Double, grade: Int): Double {
        val growth = exp(W[17] * (grade - 3 + W[18])) * s.pow(-W[19])
        return s * if (grade >= GOOD) max(growth, 1.0) else growth
    }
}
