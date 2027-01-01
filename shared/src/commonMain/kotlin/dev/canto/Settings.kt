package dev.canto

import kotlin.math.roundToInt
import kotlin.math.roundToLong

enum class CardFont { Sans, Serif, Kai }
/** What to practise tones with: single sounds, telling apart words that only differ in their tone, or characters in a sentence. Only the last shows what is said. */
enum class Drill { Sounds, Words, Sentences }

enum class ThemeMode { System, Light, Dark }
enum class ColorTheme { Neon, Phone, Catppuccin, RosePine, Gruvbox, Solarized }

/** The language of the Android app itself. On iOS the system asks for it. */
enum class Interface(val label: String) { English("English"), Simplified("简体"), Traditional("繁體") }

data class Settings(
    val front: Lang = Lang.Cantonese,
    val newPerDay: Int = 10,
    /** The only one to study and to hear on the road. Null means every card. */
    val topic: Topic? = null,
    /** After so many right answers only the sound of a card is left, from 0, which is always, to [NEVER]. */
    val soundAfter: Int = 3,
    /** Asks for a tone now and then while studying. */
    val mixTones: Boolean = false,
    /** Takes tones 2 and 5 for one, and 3 and 6, when asking for them. */
    val fourTones: Boolean = false,
    /** For the page with tones. */
    val drill: Drill = Drill.Sentences,
    /** With [Drill.Words], plays all of the word that the syllable is in, as next to another a pitch is clearer. */
    val wholeWord: Boolean = false,
    /** For how many seconds a tone shows as right or wrong, before the next one comes by itself. */
    val toneSeconds: Float = 1f,
    val yale: Boolean = false,
    val font: CardFont = CardFont.Sans,
    val toneColors: Boolean = true,
    val traditionalMandarin: Boolean = false,
    /** What says the meaning. At least one does. */
    val english: Boolean = true,
    val mandarin: Boolean = true,
    /** Not the phone's language, so that it only changes when asked to. */
    val language: Interface = Interface.English,
    val theme: ThemeMode = ThemeMode.System,
    val colors: ColorTheme = ColorTheme.Neon,
    val autoSpeak: Boolean = true,
    val speed: Float = 0.8f,
    /** Play the deck's recordings rather than the phone's Cantonese voice. */
    val recordings: Boolean = true,
    /** The languages played on the road, at least one, and the order of all of them. */
    val roadPlays: Set<Lang> = Lang.sides.toSet(),
    val roadOrder: List<Lang> = Lang.entries,
    /** Null means the phone's preferred speech engine. */
    val engine: String? = null,
    /** Null means the best installed voice. */
    val cantoneseVoice: String? = null,
    val mandarinVoice: String? = null,
) {
    /** The day a new card is learned on, the first being 1, if you always know it. Null if everything always shows. */
    val learnedOn: Int? get() = Fading.learnedOn(soundAfter)

    val toneMillis get() = (toneSeconds * 1000).roundToLong()

    /** Whether [card] is wanted now. */
    fun studies(card: Card) = topic == null || topic in card.topics

    fun withTopic(topic: Topic?) = copy(topic = topic)

    /** The languages to play on the road, in order. */
    val road get() = roadOrder.filter { it in roadPlays && speaks(it) }.ifEmpty { listOf(Lang.Cantonese) }

    /** Plays it on the road or not, unless there would be nothing left to hear. */
    fun toggleRoad(lang: Lang): Settings {
        val plays = if (lang in road) roadPlays - lang else roadPlays + lang
        return if (plays.none(::speaks)) this else copy(roadPlays = plays)
    }

    /** [order] has the languages that are on the cards. The others keep their places. */
    fun orderRoad(order: List<Lang>): Settings {
        val next = order.iterator()
        return copy(roadOrder = roadOrder.map { if (it in order) next.next() else it })
    }

    /** What is not on the cards is not spoken either. */
    fun speaks(lang: Lang) = when (lang) {
        Lang.Cantonese -> true
        Lang.Mandarin -> mandarin
        Lang.English -> english
    }

    /** English is spoken with the voice set on the phone. */
    fun voice(lang: Lang) = when (lang) {
        Lang.Cantonese -> cantoneseVoice
        Lang.Mandarin -> mandarinVoice
        Lang.English -> null
    }

    fun withVoice(lang: Lang, name: String?) =
        if (lang == Lang.Cantonese) copy(cantoneseVoice = name) else copy(mandarinVoice = name)

    /** To the tenth of a second. */
    fun withToneSeconds(seconds: Float) = copy(toneSeconds = (seconds * 10).roundToInt() / 10f)

    companion object {
        /** The last stop of the slider for [soundAfter], after 10. */
        const val NEVER = 11

        /** What the slider for [toneSeconds] goes from and to. */
        const val TONE_SECONDS_LEAST = 0.2f
        const val TONE_SECONDS_MOST = 3f
    }
}
