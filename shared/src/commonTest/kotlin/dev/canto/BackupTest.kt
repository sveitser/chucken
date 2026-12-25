package dev.canto

import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.Test

class BackupTest {
    private val backup = Backup(
        listOf(Review("deck-p1", Lang.Cantonese, 2.3065, 0.1 + 0.2, 100, 102, 99), Review("user-4", Lang.Mandarin, 1.0, 5.0, 100, 100, 100)),
        listOf(UserCard(4, "Quote \" and\nline", "章鱼", "章魚", "zhāngyú", "八爪魚", "baat3 zaau2 jyu4")),
        listOf(Answer(7, 1_798_000_000_123, 100, "deck-p1", Lang.Cantonese, true, 1_500, 95_000, 2, undone = true)),
        mapOf("speed" to 0.8f, "newPerDay" to 20, "yale" to true, "front" to "Mandarin", "kinds" to setOf("Sentence", "Slang")),
    )

    @Test
    fun comesBackTheSame() = assertEquals(backup, Backup.parse(backup.toJson()))

    @Test
    fun speedComesBackAlsoFromABrowser() {
        for (speed in listOf(0.6f, 0.8f, 1f)) assertEquals(speed, Stored.parse(Stored().with(Settings(speed = speed)).toJson()).settings.speed)
        // What a browser writes for 1.
        assertEquals(1f, Stored.parse("""[{"name": "speed", "type": "int", "value": "1"}]""").settings.speed)
    }

    @Test
    fun refusesAnythingElse() {
        val json = backup.toJson()
        val bad = listOf("", "hello", "{}", json.dropLast(200), json.replace("\"canto\"", "\"other\""), json.replace("\"version\":1", "\"version\":9"), json.replace("Cantonese", "Klingon"))
        for (text in bad) assertFailsWith<IllegalArgumentException>(text.take(40)) { Backup.parse(text) }
    }
}
