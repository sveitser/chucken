package dev.canto

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import com.github.takahirom.roborazzi.captureRoboImage
import dev.canto.ui.CantoTheme
import dev.canto.ui.CardsScreen
import dev.canto.ui.EditScreen
import dev.canto.ui.BackupSection
import dev.canto.ui.SyncSection
import dev.canto.ui.CodeCard
import dev.canto.ui.HomeScreen
import dev.canto.ui.Lookup
import dev.canto.ui.RoadScreen
import dev.canto.ui.WordList
import dev.canto.ui.SettingsScreen
import dev.canto.ui.StatsScreen
import dev.canto.ui.StudyScreen
import dev.canto.ui.OneToneScreen
import dev.canto.ui.ToneScreen
import dev.canto.ui.ToneStatsScreen
import dev.canto.ui.TopicsScreen
import java.io.File
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** `gradle recordRoborazziDebug` writes the pictures to app/build/screens. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w427dp-h952dp-xhdpi")
class ScreenshotTest {
    private val deck = File("src/main/assets/${Deck.ASSET}").useLines { Deck.parse(it) }
    private val voices = listOf(
        VoiceOption("a", 1, network = false, installed = true),
        VoiceOption("b", 2, network = false, installed = true),
        VoiceOption("c", 3, network = true, installed = true),
    )
    private val speech = SpeechState(ready = true, voices = Lang.entries.associateWith { voices })

    private fun shoot(name: String, dark: Boolean = false, language: Interface = Interface.English, colors: ColorTheme = ColorTheme.Neon, content: @Composable () -> Unit) =
        captureRoboImage("build/screens/$name.png") { CantoTheme(dark, language, colors, content) }

    private fun card(id: String) = deck.single { it.key == "deck-$id" }

    /** Cards people add can be shorter than the deck's. */
    private val rain = Card("user-1", "It's raining", "下雨了", "下雨了", "xiàyǔ le", "落雨喇", "lok6 jyu5 laa3")
    private val umbrella = Card("user-2", "Umbrella", "伞", "傘", "sǎn", "遮", "ze1")

    private fun study(name: String, card: Card?, revealed: Boolean, settings: Settings = Settings(), dark: Boolean = false, speech: SpeechState = this.speech, recorded: Boolean = true, language: Interface = Interface.English, level: Int? = null) {
        val queue = listOfNotNull(card) + if (card == null) emptyList() else deck.take(6)
        val session = Session(100, settings.front, queue, emptyMap(), done = 3)
        val problems = if (card != null && revealed) mapOf(card.key to Problem(Source.Person)) else emptyMap()
        shoot(name, dark, language, settings.colors) {
            val faded = level?.let { knew -> Fading(settings.soundAfter, List(knew) { Answer(at = it.toLong(), day = 30_000, cardKey = card!!.key, front = Lang.Cantonese, knew = true, revealMillis = 0, totalMillis = 0, plays = 0) }).of(card!!, 5) }
            StudyScreen(StudyState(session, revealed, canUndo = true, moreNew = true, faded = faded, wait = 4), null, {}, speech, settings, recorded, Lookup({ emptyList() }, null, null), {}, {}, {}, { _, _ -> }, problems, {}, { _, _ -> }, {}, {}, {}, {}, {})
        }
    }

    @Test fun front() = study("front", card("y81"), false)
    @Test fun back() = study("back", card("y81"), true)
    @Test fun frontDark() = study("front-dark", card("y4"), false, dark = true)
    @Test fun backDark() = study("back-dark", card("y4"), true, dark = true)
    @Test fun backInk() = study("back-ink", card("y81"), true, Settings(toneColors = false))
    @Test fun ownBack() = study("own-back", rain, true, dark = true)
    @Test fun oneCharacter() = study("one-character", umbrella, false, speech = SpeechState(ready = true), recorded = false)
    @Test fun oneCharacterBack() = study("one-character-back", umbrella, true)
    @Test fun mandarinFirst() = study("mandarin-first", card("y4"), true, Settings(front = Lang.Mandarin, font = CardFont.Kai, yale = true))
    @Test fun mandarinFirstFront() = study("mandarin-first-front", card("y31"), false, Settings(front = Lang.Mandarin, font = CardFont.Serif, traditionalMandarin = true), dark = true)
    @Test fun fadedNew() = study("faded-new", card("y81"), false, level = 0)
    @Test fun fadedSome() = study("faded-some", card("y81"), false, level = 1)
    @Test fun fadedMost() = study("faded-most", card("y4"), false, Settings(yale = true), dark = true, level = 2)
    @Test fun fadedBack() = study("faded-back", card("y81"), true, level = 1)
    @Test fun fadedBackDark() = study("faded-back-dark", card("y4"), true, dark = true, level = 2)
    @Test fun fadedLongest() = study("faded-longest", deck.maxBy { it.cantonese.length }, false, level = 2)
    @Test fun soundOnly() = study("sound-only", card("y81"), false, level = 3)
    @Test fun soundOnlyDark() = study("sound-only-dark", card("y81"), false, dark = true, level = 4, language = Interface.Traditional)
    @Test fun fadedNoVoice() = study("faded-no-voice", card("y81"), false, speech = SpeechState(ready = true), recorded = false, level = 3)
    @Test fun longestFront() = study("longest-front", deck.maxBy { it.cantonese.length }, false)
    @Test fun longestBack() = study("longest-back", deck.maxBy { it.cantonese.length }, true)
    @Test fun noteBack() = study("note-back", card("y5"), true)
    @Test fun latinBack() = study("latin-back", card("y69"), true)

    /** The phone in a report of text being cut off. */
    @Test @Config(qualifiers = "w448dp-h884dp-xhdpi") fun reported() = study("reported", card("y4"), true)
    @Test @Config(qualifiers = "w360dp-h690dp-xhdpi") fun small() = study("small", deck.maxBy { it.cantonese.length }, true)
    private fun road(name: String, card: Card, settings: Settings = Settings(), dark: Boolean = false, playing: Boolean = true) = shoot(name, dark) {
        RoadScreen(RoadState(card, playing, settings.road.first().takeIf { playing }), speech, settings, true, {}, {}, {}, {}, {}, {})
    }
    @Test fun road() = road("road", card("y4"))
    @Test fun roadDark() = road("road-dark", card("y19"), Settings(roadOrder = listOf(Lang.Mandarin, Lang.Cantonese, Lang.English)), dark = true, playing = false)
    @Test @Config(qualifiers = "w360dp-h690dp-xhdpi") fun roadEnglish() = road("road-english", card("y4"), Settings(roadPlays = Lang.entries.toSet(), roadOrder = Lang.entries.reversed()))
    @Test fun roadWithoutMandarin() = road("road-without-mandarin", card("y4"), Settings(roadPlays = setOf(Lang.Cantonese, Lang.English), mandarin = false))
    @Test @Config(qualifiers = "w360dp-h690dp-xhdpi") fun roadSmall() = road("road-small", card("y4"), Settings(roadPlays = setOf(Lang.Cantonese)))

    /** [picked] is null for the question. [mixed] is between the cards. */
    private fun tones(name: String, id: String, character: String, picked: Int? = null, settings: Settings = Settings(), dark: Boolean = false, mixed: Boolean = false, language: Interface = Interface.English) {
        val question = ToneQuestion.of(card(id), settings.fourTones).first { it.character == character }
        val asked = TonePractice(listOf(question), 100, emptyMap(), question = question, right = 6, total = 8)
        val practice = if (picked == null) asked else asked.pick(picked)
        shoot(name, dark, language, settings.colors) {
            if (mixed) {
                val session = Session(100, settings.front, deck.take(7), emptyMap(), done = 3)
                StudyScreen(StudyState(session, canUndo = true, asking = true), practice, {}, speech, settings, true, Lookup({ emptyList() }, null, null), {}, {}, {}, { _, _ -> }, emptyMap(), {}, { _, _ -> }, {}, {}, {}, {}, {})
            } else ToneScreen(practice, settings, speech, { _, _ -> }, {}, {})
        }
    }
    @Test fun tones() = tones("tones", "y4", "開")
    @Test fun tonesRight() = tones("tones-right", "y4", "開", right("y4", "開"))
    @Test fun tonesWrong() = tones("tones-wrong", "y4", "開", right("y4", "開") % 6 + 1, dark = true)
    @Test fun tonesMixed() = tones("tones-mixed", "y4", "開", mixed = true)
    @Test fun tonesYale() = tones("tones-yale", "y4", "開", settings = Settings(yale = true, toneColors = false), dark = true)
    @Test @Config(fontScale = 1.5f, qualifiers = "w360dp-h700dp-xhdpi") fun tonesCramped() = tones("tones-cramped", "y4", "開", right("y4", "開") % 6 + 1, language = Interface.Traditional)
    private fun heard(name: String, picked: Int? = null, hello: Boolean = false, settings: Settings = Settings(), dark: Boolean = false, language: Interface = Interface.English, recordings: RecordingsState = RecordingsState(), back: Boolean = false, flagged: Boolean = false) {
        fun snippet(id: String, cantonese: String, jyutping: String, at: Int) =
            Snippet(1, Card("voice-$id", "", "", "", "", cantonese, jyutping), at, Clip(id, "a.zip", 0, 1, 0, 40, 0), 5, 12, 0)
        val (asked, other) = snippet("a", "賺到錢獲利嘅前景", "zaan6 dou2 cin2 wok6 lei6 ge3 cin4 ging2", 2).question(Drill.Sounds)!! to snippet("b", "全世界所有人", "cyun4 sai3 gaai3 so2 jau5 jan4", 0).question(Drill.Sounds)!!
        val none = recordings.missing > 0
        val practice = TonePractice(listOf(asked), 0, emptyMap(), question = asked.takeIf { !none }, picked = picked, right = if (picked == 2) 13 else 12, total = 15, hello = other.takeIf { hello }, back = back)
        shoot(name, dark, language) { ToneScreen(practice, settings.copy(drill = Drill.Sounds), speech, { _, _ -> }, {}, {}, recordings = recordings, onLookBack = if (picked != null) { {} } else null, flagged = flagged) }
    }

    /** [words] have one for each tone, the one that is said having tone 1. */
    private fun word(name: String, words: List<ToneWord>, picked: Int? = null, settings: Settings = Settings(), dark: Boolean = false, language: Interface = Interface.English, back: Boolean = false, around: Snippet.Stretch = Snippet.Stretch(3, 12, 1, 0, "teacher"), phrase: Pair<String, String> = "一位老師" to "jat1 wai2 lou5 si1") {
        val snippet = Snippet(1, Card("voice-c", "", "", "", "", phrase.first, phrase.second), phrase.first.indexOf('師'), Clip("c", "a.zip", 0, 1, 0, 40, 0), 5, 12, 0, word = around, words = words)
        val asked = snippet.question(Drill.Words)!!
        val practice = TonePractice(listOf(asked), 0, emptyMap(), question = asked, picked = picked, right = 7, total = 11, back = back)
        shoot(name, dark, language) { ToneScreen(practice, settings.copy(drill = Drill.Words), speech, { _, _ -> }, {}, {}, onLookBack = if (picked != null) { {} } else null) }
    }

    private val six = listOf("師" to "master", "史" to "history", "試" to "to try", "時" to "time", "市" to "market", "事" to "matter").mapIndexed { i, (character, meaning) -> ToneWord("si${i + 1}", character, meaning) }
    @Test fun word() = word("word", six.slice(listOf(0, 2, 3, 5)))
    @Test fun wordWhole() = word("word-whole", six.slice(listOf(0, 1, 3)), settings = Settings(wholeWord = true), dark = true)
    @Test fun wordStart() = word("word-start", six.slice(listOf(0, 1, 3, 5)), settings = Settings(wholeWord = true), around = Snippet.Stretch(5, 20, 0, 1, "master worker"), phrase = "佢係師傅" to "keoi5 hai6 si1 fu2")
    @Test fun wordStartRight() = word("word-start-right", six.slice(listOf(0, 1, 3, 5)), picked = 1, settings = Settings(wholeWord = true), around = Snippet.Stretch(5, 20, 0, 1, "master worker"), phrase = "佢係師傅" to "keoi5 hai6 si1 fu2")
    @Test fun wordRight() = word("word-right", six.take(5), picked = 1)
    @Test fun wordWrong() = word("word-wrong", six.slice(listOf(0, 1)), picked = 2, dark = true)
    @Test fun wordBack() = word("word-back", six.slice(listOf(0, 2, 3)), picked = 3, back = true)
    @Test @Config(fontScale = 1.5f, qualifiers = "w360dp-h700dp-xhdpi") fun wordCramped() = word("word-cramped", six, settings = Settings(wholeWord = true), language = Interface.Traditional)
    @Test @Config(fontScale = 1.5f, qualifiers = "w360dp-h700dp-xhdpi") fun wordCrampedEnglish() = word("word-cramped-english", six, settings = Settings(wholeWord = true, yale = true), around = Snippet.Stretch(3, 20, 1, 2))

    @Test fun heardBack() = heard("heard-back", picked = 4, back = true)
    @Test fun heardBackFlagged() = heard("heard-back-flagged", picked = 2, back = true, flagged = true, dark = true, language = Interface.Traditional)
    @Test @Config(fontScale = 1.5f, qualifiers = "w360dp-h700dp-xhdpi") fun heardBackCramped() = heard("heard-back-cramped", picked = 4, back = true)
    @Test fun heard() = heard("heard")
    @Test fun heardRight() = heard("heard-right", picked = 2)
    @Test fun heardWrong() = heard("heard-wrong", picked = 4, dark = true)
    @Test fun heardHello() = heard("heard-hello", hello = true)
    @Test fun heardMissing() = heard("heard-missing", recordings = RecordingsState(emptySet(), 1240, missingBytes = 21_000_000))
    @Test @Config(fontScale = 1.5f, qualifiers = "w360dp-h700dp-xhdpi") fun heardCramped() = heard("heard-cramped", language = Interface.Traditional)
    @Test @Config(fontScale = 1.5f, qualifiers = "w360dp-h700dp-xhdpi") fun heardHelloCramped() = heard("heard-hello-cramped", hello = true, language = Interface.Simplified)
    @Test fun fourTones() = tones("four-tones", "y4", "開", settings = Settings(fourTones = true))
    @Test fun fourTonesRight() = tones("four-tones-right", "y4", "我", 2, settings = Settings(fourTones = true))
    @Test fun fourTonesWrong() = tones("four-tones-wrong", "y4", "開", 3, settings = Settings(fourTones = true, yale = true), dark = true)
    @Test @Config(fontScale = 1.5f, qualifiers = "w360dp-h700dp-xhdpi") fun fourTonesCramped() = tones("four-tones-cramped", "y4", "開", settings = Settings(fourTones = true), language = Interface.Traditional)
    private fun right(id: String, character: String) = ToneQuestion.of(card(id)).first { it.character == character }.tone

    @Test fun done() = study("done", null, false)
    @Test fun doneDark() = study("done-dark", null, false, dark = true)

    @Test
    @Config(fontScale = 1.5f, qualifiers = "w360dp-h700dp-xhdpi")
    fun cramped() = study("cramped", card("y4"), true)

    @Test @Config(qualifiers = "w427dp-h1900dp-xxhdpi") fun settings() = settings("settings", Interface.English)
    private fun settings(name: String, language: Interface, dark: Boolean = false, colors: ColorTheme = ColorTheme.Neon) = shoot(name, dark, language, colors) { SettingsScreen(Settings(colors = colors), speech, if (dark) none else all, {}, {}, { _, _ -> }, {}, 3, {}, {}, {}, { SyncSection(if (dark) null else SyncState(done = true, others = 1), { "" }, { true }, {}) }, { BackupSection(BackupFile("", 1_798_000_000_000, false), {}, {}, { null }, {}) }) }
    @Test fun syncCode() = shoot("sync-code") { Surface { CodeCard("https://sveitser.github.io/chucken/#join=" + "aB3-".repeat(10) + "xyz", false) } }
    @Test fun syncConnected() = shoot("sync-connected", dark = true) { Surface { CodeCard("https://sveitser.github.io/chucken/#join=" + "aB3-".repeat(10) + "xyz", true) } }
    @Test fun settingsDark() = settings("settings-dark", Interface.English, dark = true)
    private fun themes(shoot: (String, ColorTheme, Boolean) -> Unit) = ColorTheme.entries.forEach { colors ->
        for (dark in listOf(false, true)) shoot("theme-${colors.name.lowercase()}" + if (dark) "-dark" else "", colors, dark)
    }
    @Test fun themes() = themes { name, colors, dark -> study(name, card("y4"), true, Settings(colors = colors), dark) }
    @Test @Config(qualifiers = "w427dp-h1900dp-xhdpi") fun themesOfSettings() = themes { name, colors, dark ->
        settings(name.replace("theme-", "theme-settings-"), Interface.English, dark, colors)
    }
    private val stats = Stats(
        words = 143, speech = 0.41, studied = 87, cards = 100, solid = 12, dueTomorrow = 9, streak = 6, millis = 4_320_000, reviews = 312, ticks = 281,
        days = listOf(0, 0, 12, 18, 0, 0, 0, 25, 31, 22, 40, 64, 58, 42).mapIndexed { i, n -> DayStats(20_798L + i, n, n * 14_000L) },
        growth = listOf(0, 9, 21, 20, 34, 41, 40, 39, 55, 70, 68, 85, 97, 110, 128, 143).mapIndexed { i, n -> 20_796L + i to n },
    )
    private val all = RecordingsState(deck.mapTo(HashSet()) { it.key }, deck.size)
    private val none = RecordingsState(emptySet(), 100, 2_950_000)
    private fun home(name: String, left: Int, dark: Boolean = false, recordings: RecordingsState = all, language: Interface = Interface.English, topic: Topic? = null) = shoot(name, dark, language) {
        val queue = deck.take(left)
        val known = queue.take(left / 2).associate { it.key to Review(it.key, Lang.Cantonese, 3.0, 5.0, 97, 100, 90) }
        HomeScreen(StudyState(Session(100, Lang.Cantonese, queue, known), moreNew = true), stats, topic, recordings, {}, {}, {}, {}, {}, {}, {}, {})
    }
    @Test fun home() = home("home", 18)
    @Test fun homeDark() = home("home-dark", 18, dark = true)
    @Test fun homeTopic() = home("home-topic", 18, topic = Topic.Swearing)
    private fun topics(name: String, dark: Boolean = false, language: Interface = Interface.English) = shoot(name, dark, language) { TopicsScreen(deck, Topic.Food, {}, {}) }
    @Test @Config(qualifiers = "w427dp-h1400dp-xhdpi") fun topics() = topics("topics")
    @Test fun topicsTraditional() = topics("topics-traditional", dark = true, language = Interface.Traditional)
    @Test fun homeDone() = home("home-done", 0)
    @Test fun homeDoneDark() = home("home-done-dark", 0, dark = true)
    @Test @Config(fontScale = 1.5f, qualifiers = "w360dp-h700dp-xhdpi") fun homeCramped() = home("home-cramped", 18, recordings = none)
    @Test fun homeDownload() = home("home-download", 18, recordings = none)
    @Test fun homeDownloading() = home("home-downloading", 18, dark = true, recordings = none.copy(have = deck.take(40).mapTo(HashSet()) { it.key }, busy = true))
    @Test fun homeSimplified() = home("home-simplified", 18, recordings = none.copy(failed = true), language = Interface.Simplified)
    @Test fun homeTraditional() = home("home-traditional", 18, dark = true, language = Interface.Traditional)
    @Test fun statsTraditional() = shoot("stats-traditional", language = Interface.Traditional) { StatsScreen(stats, {}) }
    @Test fun studySimplified() = study("back-simplified", card("y81"), true, language = Interface.Simplified)
    @Test fun doneTraditional() = study("done-traditional", null, false, language = Interface.Traditional)
    @Test fun editSimplified() = shoot("edit-simplified", language = Interface.Simplified) { EditScreen(UserCard(id = 1, english = "Octopus", simplified = "章鱼"), {}, {}, {}) }
    @Test @Config(qualifiers = "w427dp-h1900dp-xxhdpi") fun settingsSimplified() = settings("settings-simplified", Interface.Simplified)
    @Test @Config(qualifiers = "w360dp-h1900dp-xxhdpi") fun settingsTraditional() = settings("settings-traditional", Interface.Traditional)
    @Test fun englishOnly() = study("english-only", card("y5"), true, Settings(mandarin = false))
    @Test fun mandarinOnly() = study("mandarin-only", card("y5"), true, Settings(english = false))
    @Test fun englishFirst() = study("english-first", card("y4"), false, Settings(mandarin = false, front = Lang.Mandarin))
    @Test fun statsFirstDay() = shoot("stats-first-day") { StatsScreen(stats.copy(words = 12, speech = 0.11, growth = stats.growth.takeLast(1)), {}) }
    @Test fun stats() = shoot("stats") { StatsScreen(stats, {}) }
    private fun trend(from: Int, to: Int, days: Int = 14, count: Int = 30) = Trend(List(days) { i -> 20_800L + 4 * (i + 14 - days) to from + (to - from) * i / (days - 1) + if (i == days - 1) 0 else i % 3 * 3 - 3 }, count)
    private fun picked(tone: Int, vararg its: Pair<List<Int>, Int>) = List(6) { i -> if (i + 1 == tone) its.mapIndexed { at, (tones, percent) -> Picked(tones, percent, at == 0) } else emptyList() }
    private val toneStats = ToneStats(
        Hearing(trend(41, 72, count = 100), listOf(trend(62, 93), trend(48, 78), Trend(), trend(55, 85), Trend(), Trend()), 33, picked(2, listOf(2) to 78, listOf(4) to 14, listOf(1) to 8)),
        Hearing(trend(28, 55, count = 100), listOf(trend(50, 80), trend(33, 55), trend(20, 44), trend(30, 63), trend(20, 31, 6), trend(24, 41)), 27, picked(2, listOf(2) to 55, listOf(5) to 25, listOf(3) to 12, listOf(6) to 8)),
        Hearing(trend(22, 48, count = 100), listOf(trend(40, 71), trend(30, 52), trend(20, 38), trend(30, 61), trend(15, 33), trend(12, 38, 9)), 17, picked(2, listOf(2) to 52, listOf(5) to 34, listOf(3) to 14)),
    )
    private fun toneStats(name: String, stats: ToneStats = toneStats, dark: Boolean = false, language: Interface = Interface.English, settings: Settings = Settings(drill = Drill.Sounds)) = shoot(name, dark, language, settings.colors) { ToneStatsScreen(stats, settings, {}, {}) }
    private fun oneTone(name: String, tone: Int, stats: ToneStats = toneStats, dark: Boolean = false, language: Interface = Interface.English, settings: Settings = Settings()) = shoot(name, dark, language, settings.colors) { OneToneScreen(stats, tone, settings, {}) }
    @Test fun toneStats() = toneStats("tone-stats")
    @Test fun toneStatsDark() = toneStats("tone-stats-dark", dark = true, language = Interface.Traditional)
    @Test fun toneStatsNone() = toneStats("tone-stats-none", ToneStats())
    @Test fun toneStatsFirstDay() = toneStats("tone-stats-first-day", ToneStats(Hearing(Trend(listOf(20_852L to 40), 10), List(6) { if (it == 1) Trend(listOf(20_852L to 60), 5) else Trend() }, 25)), settings = Settings(drill = Drill.Sounds, toneColors = false, colors = ColorTheme.Gruvbox))
    @Test fun oneTone() = oneTone("one-tone", 2)
    @Test fun oneToneDark() = oneTone("one-tone-dark", 2, dark = true)
    @Test fun oneToneSounds() = oneTone("one-tone-later", 5, language = Interface.Simplified)
    @Test @Config(fontScale = 1.5f, qualifiers = "w360dp-h1500dp-xhdpi") fun oneToneCramped() = oneTone("one-tone-cramped", 2, settings = Settings(colors = ColorTheme.Solarized))
    @Test @Config(fontScale = 1.5f, qualifiers = "w360dp-h1500dp-xhdpi") fun toneStatsCramped() = toneStats("tone-stats-cramped")
    @Test fun statsDark() = shoot("stats-dark", dark = true) { StatsScreen(stats, {}) }
    private val dictionary = Dictionary(File("src/main/assets/${Dictionary.ASSET}").readBytes(), File("src/main/assets/frequency.tsv").useLines { Frequency.parse(it) })
    private fun words(name: String, id: String, at: Int, dark: Boolean = false, settings: Settings = Settings()) = shoot(name, dark) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) { WordList(dictionary.words(card(id)), at, Lookup({ emptyList() }, {}, {}), settings) }
    }
    @Test fun words() = words("words", "y4", 9)
    @Test fun wordsDark() = words("words-dark", "y5", 14, dark = true, Settings(yale = true, font = CardFont.Kai))
    @Test fun cards() = shoot("cards") { CardsScreen(deck.takeLast(12), emptyList(), setOf(deck.last().key), Settings(), { _, _ -> }, {}, {}, {}) }
    @Test fun edit() = shoot("edit") { EditScreen(UserCard(id = 1, english = "Octopus", simplified = "章鱼"), {}, {}, {}) }
}
