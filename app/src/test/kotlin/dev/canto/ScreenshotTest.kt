package dev.canto

import androidx.compose.runtime.Composable
import com.github.takahirom.roborazzi.captureRoboImage
import dev.canto.ui.CantoTheme
import dev.canto.ui.CardsScreen
import dev.canto.ui.EditScreen
import dev.canto.ui.BackupSection
import dev.canto.ui.HomeScreen
import dev.canto.ui.RoadScreen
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
    private val deck = File("src/main/assets/${Deck.ASSET}").useLines { Deck.parse(it) }
    private val voices = listOf(
        VoiceOption("a", "Voice 1", network = false, installed = true),
        VoiceOption("b", "Voice 2", network = false, installed = true),
        VoiceOption("c", "Voice 3", network = true, installed = true),
    )
    private val speech = SpeechState(ready = true, voices = Lang.entries.associateWith { voices })

    private fun shoot(name: String, dark: Boolean = false, content: @Composable () -> Unit) =
        captureRoboImage("build/screens/$name.png") { CantoTheme(dark, content) }

    private fun card(id: String) = deck.single { it.key == "deck-$id" }

    /** Cards people add can be shorter than the deck's. */
    private val rain = Card("user-1", "It's raining", "下雨了", "下雨了", "xiàyǔ le", "落雨喇", "lok6 jyu5 laa3")
    private val umbrella = Card("user-2", "Umbrella", "伞", "傘", "sǎn", "遮", "ze1")

    private fun study(name: String, card: Card?, revealed: Boolean, settings: Settings = Settings(), dark: Boolean = false, speech: SpeechState = this.speech) {
        val queue = listOfNotNull(card) + if (card == null) emptyList() else deck.take(6)
        val session = Session(100, settings.front, queue, emptyMap(), done = 3)
        val problems = if (card != null && revealed) mapOf(card.key to Problem(Source.Person)) else emptyMap()
        shoot(name, dark) {
            StudyScreen(StudyState(session, revealed, canUndo = true, moreNew = true), speech, settings, {}, {}, {}, { _, _ -> }, problems, {}, { _, _ -> }, {}, {}, {}, {}, {})
        }
    }

    @Test fun front() = study("front", card("y81"), false)
    @Test fun back() = study("back", card("y81"), true)
    @Test fun frontDark() = study("front-dark", card("y4"), false, dark = true)
    @Test fun backDark() = study("back-dark", card("y4"), true, dark = true)
    @Test fun ownBack() = study("own-back", rain, true, dark = true)
    @Test fun oneCharacter() = study("one-character", umbrella, false, Settings(recordings = false), speech = SpeechState(ready = true))
    @Test fun oneCharacterBack() = study("one-character-back", umbrella, true)
    @Test fun mandarinFirst() = study("mandarin-first", card("y4"), true, Settings(front = Lang.Mandarin, font = CardFont.Kai, yale = true))
    @Test fun mandarinFirstFront() = study("mandarin-first-front", card("y31"), false, Settings(front = Lang.Mandarin, font = CardFont.Serif, traditionalMandarin = true), dark = true)
    @Test fun longestFront() = study("longest-front", deck.maxBy { it.cantonese.length }, false)
    @Test fun longestBack() = study("longest-back", deck.maxBy { it.cantonese.length }, true)
    @Test fun noteBack() = study("note-back", card("y5"), true)
    @Test fun latinBack() = study("latin-back", card("y69"), true)

    /** The phone in a report of text being cut off. */
    @Test @Config(qualifiers = "w448dp-h884dp-xhdpi") fun reported() = study("reported", card("y4"), true)
    @Test @Config(qualifiers = "w360dp-h690dp-xhdpi") fun small() = study("small", deck.maxBy { it.cantonese.length }, true)
    private fun road(name: String, card: Card, settings: Settings = Settings(), dark: Boolean = false, playing: Boolean = true) = shoot(name, dark) {
        RoadScreen(RoadState(card, playing, settings.road.first().takeIf { playing }), speech, settings, {}, {}, {}, {}, {}, {})
    }
    @Test fun road() = road("road", card("y4"))
    @Test fun roadDark() = road("road-dark", card("y19"), Settings(roadFirst = Lang.Mandarin), dark = true, playing = false)
    @Test @Config(qualifiers = "w360dp-h690dp-xhdpi") fun roadSmall() = road("road-small", card("y4"), Settings(roadPlays = setOf(Lang.Cantonese)))

    @Test fun done() = study("done", null, false)
    @Test fun doneDark() = study("done-dark", null, false, dark = true)

    @Test
    @Config(fontScale = 1.5f, qualifiers = "w360dp-h700dp-xhdpi")
    fun cramped() = study("cramped", card("y4"), true)

    @Test @Config(qualifiers = "w427dp-h1700dp-xxhdpi") fun settings() = shoot("settings") { SettingsScreen(Settings(), speech, {}, { _, _ -> }, {}, 3, {}, {}, {}, { BackupSection(BackupFile("", 1_798_000_000_000, false), {}, {}, { null }, {}) }) }
    @Test fun settingsDark() = shoot("settings-dark", dark = true) { SettingsScreen(Settings(), speech, {}, { _, _ -> }, {}, 3, {}, {}, {}, { BackupSection(BackupFile("", 1_798_000_000_000, false), {}, {}, { null }, {}) }) }
    private val stats = Stats(
        words = 143, speech = 0.41, studied = 87, cards = 100, solid = 12, dueTomorrow = 9, streak = 6, millis = 4_320_000, reviews = 312, ticks = 281,
        days = listOf(0, 0, 12, 18, 0, 0, 0, 25, 31, 22, 40, 64, 58, 42).mapIndexed { i, n -> DayStats(20_798L + i, n, n * 14_000L) },
    )
    private fun home(name: String, left: Int, dark: Boolean = false) = shoot(name, dark) {
        val queue = deck.take(left)
        val known = queue.take(left / 2).associate { it.key to Review(it.key, Lang.Cantonese, 3.0, 5.0, 97, 100, 90) }
        HomeScreen(StudyState(Session(100, Lang.Cantonese, queue, known), moreNew = true), stats, {}, {}, {}, {}, {})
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
