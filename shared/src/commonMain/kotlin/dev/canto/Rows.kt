package dev.canto

import androidx.room3.Entity
import androidx.room3.PrimaryKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// What is stored about you. The names in the backup file are the serial ones.

/** Progress on one card in one direction, or on a [ToneQuestion]. Days are epoch days, see [studyDay]. */
@Serializable
@Entity(primaryKeys = ["cardKey", "front"])
data class Review(
    @SerialName("card") val cardKey: String,
    val front: Lang,
    val stability: Double,
    val difficulty: Double,
    @SerialName("last") val lastDay: Long,
    @SerialName("due") val dueDay: Long,
    @SerialName("introduced") val introducedDay: Long,
) {
    val memory get() = Memory(stability, difficulty)
}

@Serializable
@Entity
data class UserCard(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val english: String = "",
    val simplified: String = "",
    val traditional: String = "",
    val pinyin: String = "",
    val cantonese: String = "",
    val jyutping: String = "",
) {
    val key get() = "$PREFIX$id"

    fun toCard() = Card(key, english, simplified, traditional, pinyin, cantonese, jyutping)

    companion object {
        private const val PREFIX = "user-"

        /** Whether a [Card.key] is that of a card of your own. */
        fun isKey(key: String) = key.startsWith(PREFIX)
    }
}

/**
 * One answer, exactly as it happened and never changed, so that statistics can be worked out any way
 * later. Kept from version 1.4 on.
 */
@Serializable
@Entity
data class Answer(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Epoch milliseconds. */
    val at: Long,
    val day: Long,
    @SerialName("card") val cardKey: String,
    val front: Lang,
    val knew: Boolean,
    /**
     * From the card appearing, or the app coming back, to seeing the answer, and to grading. Not capped.
     * A tone has no answer to see, so since 1.23 the first is the tone that was [picked], as a negative number. A field of its own would get lost
     * on devices with older versions, and what they send back would count as another answer.
     */
    val revealMillis: Long,
    val totalMillis: Long,
    /** Times a panel or button was tapped to hear it. */
    val plays: Int,
    /** Taken back. What replaced it is a row of its own. */
    val undone: Boolean = false,
) {
    /** The tone that was chosen, or the first of those on the button. Null for cards, and for tones answered before 1.23. */
    val picked: Int? get() = if (revealMillis < 0 && ToneQuestion.isTone(cardKey)) (-revealMillis).toInt() else null
}
