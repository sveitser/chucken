package dev.canto

import android.content.Context
import androidx.room3.AutoMigration
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Delete
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.Transaction
import androidx.room3.Upsert
import androidx.sqlite.driver.AndroidSQLiteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow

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

    @Query("UPDATE Answer SET undone = 1 WHERE cardKey = :key AND front = :front AND at = :at")
    suspend fun undo(key: String, front: Lang, at: Long)

    @Query("UPDATE Answer SET undone = 1 WHERE id IN (:ids)")
    suspend fun undo(ids: List<Long>)

    @Upsert
    suspend fun save(reviews: List<Review>, cards: List<UserCard>)

    @Delete
    suspend fun delete(reviews: List<Review>, cards: List<UserCard>)

    /** All or nothing. */
    @Transaction
    suspend fun change(it: Changes) {
        delete(it.noReviews, it.noCards)
        save(it.reviews, it.cards)
        insert(emptyList(), emptyList(), it.answers)
        // SQLite takes only so many at once.
        it.undone.map { answer -> answer.id }.chunked(500).forEach { ids -> undo(ids) }
    }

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
