package dev.canto

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Opens a database as version 1 of the app left it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class UpgradeTest {
    @Test
    fun keepsProgress() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = context.getDatabasePath("canto.db").apply { parentFile!!.mkdirs() }
        val schema = JSONObject(File("schemas/dev.canto.CantoDatabase/1.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", entity.getString("tableName")))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.execSQL("INSERT INTO Review (cardKey, front, stability, difficulty, lastDay, dueDay, introducedDay) VALUES ('deck-p1', 'Cantonese', 2.3, 5.1, 100, 102, 100)")
            db.execSQL("INSERT INTO UserCard (id, english, simplified, traditional, pinyin, cantonese, jyutping) VALUES (4, 'Octopus', '', '', '', '八達通', '')")
            db.version = 1
        }
        val database = CantoDatabase.open(context)
        runBlocking {
            val dao = database.dao()
            assertEquals(listOf(Review("deck-p1", Lang.Cantonese, 2.3, 5.1, 100, 102, 100)), dao.reviews())
            assertEquals(emptyList<Answer>(), dao.answers())
            val answer = Answer(1, 5, 100, "deck-p1", Lang.Cantonese, false, 1_000, 2_000, 0)
            dao.log(answer.copy(id = 0))
            dao.log(answer.copy(id = 0, at = 6, knew = true))
            dao.log(answer.copy(id = 0, front = Lang.Mandarin))
            dao.undo("deck-p1", Lang.Cantonese, 6)
            assertEquals(listOf(answer, answer.copy(id = 2, at = 6, knew = true, undone = true), answer.copy(id = 3, front = Lang.Mandarin)), dao.answers())
        }
        database.close()
    }
}
