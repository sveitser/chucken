package dev.canto

import androidx.compose.runtime.Composable
import com.github.takahirom.roborazzi.captureRoboImage
import dev.canto.ui.CantoTheme
import dev.canto.ui.CardsScreen
import dev.canto.ui.EditScreen
import dev.canto.ui.BackupSection
import dev.canto.ui.HomeScreen
import dev.canto.ui.SettingsScreen
import dev.canto.ui.StatsScreen
import dev.canto.ui.StudyScreen
import java.io.File
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** `gradle recordRoborazziDebug` writes the pictures to app/build/screens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w427dp-h952dp-xhdpi")
class ScreenshotTest {
    private val deck = File("src/main/assets/${Deck.ASSET}").useLines { Deck.parse(it, model = File("src/main/assets/${Deck.MODEL}").list()!!.toSet()) }
    private val voices = listOf(
        VoiceOption("a", "Voice 1", network = false, installed = true),
        VoiceOption("b", "Voice 2", network = false, installed = true),
        VoiceOption("c", "Voice 3", network = true, installed = true),
    )
    private val speech = SpeechState(ready = true, voices = Lang.entries.associateWith { voices })

    private fun shoot(name: String, dark: Boolean = false, content: @Composable () -> Unit) =
        captureRoboImage("build/screens/$name.png") { CantoTheme(dark, content) }

    private fun card(cantonese: String) = deck.single { it.cantonese == cantonese }

    private fun study(name: String, card: Card?, revealed: Boolean, settings: Settings = Settings(), dark: Boolean = false, speech: SpeechState = this.speech, person: Boolean = true) {
        val queue = listOfNotNull(card?.copy(person = "person.ogg".takeIf { person })) + if (card == null) emptyList() else deck.take(6)
        val session = Session(100, settings.front, queue, emptyMap(), done = 3)
        val problems = if (card != null && revealed) mapOf(card.key to Problem(Source.Person)) else emptyMap()
        shoot(name, dark) {
            StudyScreen(StudyState(session, revealed, canUndo = true, moreNew = true), speech, settings, {}, {}, {}, { _, _ -> }, {}, problems, {}, { _, _ -> }, {}, {}, {}, {}, {})
        }
    }

    @Test fun front() = study("front", card("邊度？"), false)
    @Test fun back() = study("back", card("落雨喇"), true)
    @Test fun frontDark() = study("front-dark", card("落雨喇"), false, dark = true)
    @Test fun backDark() = study("back-dark", card("落雨喇"), true, dark = true)
    @Test fun longFront() = study("long-front", card("我學緊講廣東話"), false)
    @Test fun longBack() = study("long-back", card("唔該再講一次"), true)
    @Test fun slangBack() = study("slang-back", card("好dope"), true, dark = true, person = false)
    @Test fun slangLongBack() = study("slang-long-back", card("感建分"), true)
    @Test fun mandarinFirst() = study("mandarin-first", card("跌嘢唔好搵"), true, Settings(front = Lang.Mandarin, font = CardFont.Kai, yale = true))
    @Test fun mandarinFirstFront() = study("mandarin-first-front", card("你做緊乜嘢？"), false, Settings(front = Lang.Mandarin, font = CardFont.Serif, traditionalMandarin = true), dark = true)
    @Test fun oneCharacter() = study("one-character", card("遮"), false, Settings(recordings = false), speech = SpeechState(ready = true))
    @Test fun longestFront() = study("longest-front", deck.maxBy { it.cantonese.length }, false)
    @Test fun longestBack() = study("longest-back", deck.maxBy { it.cantonese.length }, true)
    @Test fun longNoteBack() = study("long-note-back", deck.first { it.key == "deck-y5" }, true)
    @Test fun longDark() = study("long-dark", deck.first { it.key == "deck-y11" }, true, dark = true)
    @Test fun latinBack() = study("latin-back", card("到咗send個message俾我"), true, dark = true)
    @Test fun sentenceBack() = study("sentence-back", card("點解你唔話我知呀？"), true)
    @Test fun done() = study("done", null, false)
    @Test fun doneDark() = study("done-dark", null, false, dark = true)

    @Test
    @Config(fontScale = 1.5f, qualifiers = "w360dp-h700dp-xhdpi")
    fun cramped() = study("cramped", card("唔該再講一次"), true)

    @Test @Config(qualifiers = "w427dp-h1700dp-xxhdpi") fun settings() = shoot("settings") { SettingsScreen(Settings(), speech, {}, { _, _ -> }, {}, 3, {}, {}, {}, { BackupSection(BackupFile("", 1_798_000_000_000, false), {}, {}, { null }, {}) }) }
    @Test fun settingsDark() = shoot("settings-dark", dark = true) { SettingsScreen(Settings(), speech, {}, { _, _ -> }, {}, 3, {}, {}, {}, { BackupSection(BackupFile("", 1_798_000_000_000, false), {}, {}, { null }, {}) }) }
    private val stats = Stats(
        words = 143, speech = 0.41, studied = 87, solid = 12, dueTomorrow = 9, streak = 6, millis = 4_320_000, reviews = 312, ticks = 281,
        kinds = mapOf(Kind.Sentence to (45 to 386), Kind.Word to (30 to 738), Kind.Slang to (12 to 61)),
        days = listOf(0, 0, 12, 18, 0, 0, 0, 25, 31, 22, 40, 64, 58, 42).mapIndexed { i, n -> DayStats(20_798L + i, n, n * 14_000L) },
    )
    private fun home(name: String, left: Int, dark: Boolean = false) = shoot(name, dark) {
        val queue = deck.take(left)
        val known = queue.take(left / 2).associate { it.key to Review(it.key, Lang.Cantonese, 3.0, 5.0, 97, 100, 90) }
        HomeScreen(StudyState(Session(100, Lang.Cantonese, queue, known), moreNew = true), stats, {}, {}, {}, {})
    }
    @Test fun home() = home("home", 18)
    @Test fun homeDark() = home("home-dark", 18, dark = true)
    @Test fun homeDone() = home("home-done", 0)
    @Test fun homeDoneDark() = home("home-done-dark", 0, dark = true)
    @Test @Config(fontScale = 1.5f, qualifiers = "w360dp-h700dp-xhdpi") fun homeCramped() = home("home-cramped", 18)
    @Test fun stats() = shoot("stats") { StatsScreen(stats, {}) }
    @Test fun statsDark() = shoot("stats-dark", dark = true) { StatsScreen(stats, {}) }
    @Test fun cards() = shoot("cards") { CardsScreen(deck.takeLast(12), emptyList(), setOf(deck.last().key), Settings(), { _, _ -> }, {}, {}, {}) }
    @Test fun edit() = shoot("edit") { EditScreen(UserCard(id = 1, english = "Octopus", simplified = "章鱼"), {}, {}, {}) }
}
