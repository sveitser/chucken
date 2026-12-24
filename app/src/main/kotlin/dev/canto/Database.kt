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

/** What was done on one day, in both directions. Kept from version 1.4 on. */
@Entity
data class StudyDay(@PrimaryKey val day: Long, val reviews: Int, val ticks: Int, val millis: Long)

@Dao
interface CantoDao {
    @Query("SELECT * FROM Review WHERE front = :front")
    suspend fun reviews(front: Lang): List<Review>

    @Query("SELECT * FROM Review")
    suspend fun reviews(): List<Review>

    @Query("SELECT * FROM StudyDay ORDER BY day")
    suspend fun studyDays(): List<StudyDay>

    /** Adds to the day's totals. Undo passes negative numbers. */
    @Query(
        "INSERT INTO StudyDay (day, reviews, ticks, millis) VALUES (:day, :reviews, :ticks, :millis) " +
            "ON CONFLICT (day) DO UPDATE SET reviews = reviews + :reviews, ticks = ticks + :ticks, millis = millis + :millis"
    )
    suspend fun log(day: Long, reviews: Int, ticks: Int, millis: Long)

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

    @Query("DELETE FROM StudyDay")
    suspend fun clearStudyDays()

    @Insert
    suspend fun insert(reviews: List<Review>, cards: List<UserCard>, days: List<StudyDay>)

    /** All or nothing. */
    @Transaction
    suspend fun replaceAll(backup: Backup) {
        clearReviews()
        clearUserCards()
        clearStudyDays()
        insert(backup.reviews, backup.cards, backup.days)
    }

    @Upsert
    suspend fun save(card: UserCard)

    @Delete
    suspend fun delete(card: UserCard)
}

@Database(
    entities = [Review::class, UserCard::class, StudyDay::class],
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
