package dev.canto

import android.content.Context
import androidx.room3.AutoMigration
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Delete
import androidx.room3.Entity
import androidx.room3.Insert
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.Transaction
import androidx.room3.Upsert
import androidx.sqlite.driver.AndroidSQLiteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow

/** Progress on one card in one direction. Days are epoch days, see [studyDay]. */
@Entity(primaryKeys = ["cardKey", "front"])
data class Review(
    val cardKey: String,
    val front: Lang,
    val stability: Double,
    val difficulty: Double,
    val lastDay: Long,
    val dueDay: Long,
    val introducedDay: Long,
) {
    val memory get() = Memory(stability, difficulty)
}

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
    val key get() = "user-$id"

    fun toCard() = Card(key, english, simplified, traditional, pinyin, cantonese, jyutping)
}

/**
 * One answer, exactly as it happened and never changed, so that statistics can be worked out any way
 * later. Kept from version 1.4 on.
 */
@Entity
data class Answer(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Epoch milliseconds. */
    val at: Long,
    val day: Long,
    val cardKey: String,
    val front: Lang,
    val knew: Boolean,
    /** From the card appearing, or the app coming back, to seeing the answer, and to grading. Not capped. */
    val revealMillis: Long,
    val totalMillis: Long,
    /** Times a panel or button was tapped to hear it. */
    val plays: Int,
    /** Taken back. What replaced it is a row of its own. */
    val undone: Boolean = false,
)

@Dao
interface CantoDao {
    @Query("SELECT * FROM Review WHERE front = :front")
    suspend fun reviews(front: Lang): List<Review>

    @Query("SELECT * FROM Review")
    suspend fun reviews(): List<Review>

    @Query("SELECT * FROM Answer ORDER BY id")
    suspend fun answers(): List<Answer>

    @Insert
    suspend fun log(answer: Answer)

    @Query(
        "UPDATE Answer SET undone = 1 WHERE id = " +
            "(SELECT MAX(id) FROM Answer WHERE cardKey = :key AND front = :front AND undone = 0)"
    )
    suspend fun undoLast(key: String, front: Lang)

    @Upsert
    suspend fun save(review: Review)

    @Query("DELETE FROM Review WHERE cardKey = :key AND front = :front")
    suspend fun forget(key: String, front: Lang)

    @Query("DELETE FROM Review WHERE cardKey = :key")
    suspend fun forget(key: String)

    @Query("SELECT * FROM UserCard ORDER BY id DESC")
    fun userCards(): Flow<List<UserCard>>

    @Query("SELECT * FROM UserCard ORDER BY id")
    suspend fun allUserCards(): List<UserCard>

    @Query("DELETE FROM Review")
    suspend fun clearReviews()

    @Query("DELETE FROM UserCard")
    suspend fun clearUserCards()

    @Query("DELETE FROM Answer")
    suspend fun clearAnswers()

    @Insert
    suspend fun insert(reviews: List<Review>, cards: List<UserCard>, answers: List<Answer>)

    /** All or nothing. */
    @Transaction
    suspend fun replaceAll(backup: Backup) {
        clearReviews()
        clearUserCards()
        clearAnswers()
        insert(backup.reviews, backup.cards, backup.answers)
    }

    @Upsert
    suspend fun save(card: UserCard)

    @Delete
    suspend fun delete(card: UserCard)
}

@Database(
    entities = [Review::class, UserCard::class, Answer::class],
    version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class CantoDatabase : RoomDatabase() {
    abstract fun dao(): CantoDao

    companion object {
        fun open(context: Context): CantoDatabase =
            Room.databaseBuilder<CantoDatabase>(context, "canto.db")
                .setDriver(AndroidSQLiteDriver())
                .setQueryCoroutineContext(Dispatchers.IO)
                .build()
    }
}
