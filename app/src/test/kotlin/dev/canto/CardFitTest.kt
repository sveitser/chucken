package dev.canto

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import dev.canto.ui.CantoTheme
import dev.canto.ui.Lookup
import dev.canto.ui.StudyScreen
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Cards show whole, without scrolling: those of the deck that need the most room, or with CARDS=all in the environment every one, which is worth it after changing the deck or the look. The heights are what the status and navigation bars leave. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
abstract class CardFit {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val deck = File("src/main/assets/${Deck.ASSET}").useLines { Deck.parse(it) }
    /** On screens too short for the deck, the tightest card of every set-up was one of the first six. */
    private val longest = listOf<(Card) -> Int>(
        { it.cantonese.length }, { it.english.length }, { it.simplified.length }, { it.note.length },
        { 3 * it.cantonese.length + it.english.length + it.note.length }, { it.english.length + 3 * it.simplified.length + it.note.length },
    ).flatMap { length -> deck.sortedByDescending(length).take(6) }.distinct()
    private val cards = (if (System.getenv("CARDS") == "all") deck else longest) + listOf(
        Card("user-1", "Umbrella", "伞", "傘", "sǎn", "遮", "ze1"),
        Card("user-2", "It's raining", "下雨了", "下雨了", "xiàyǔ le", "落雨喇", "lok6 jyu5 laa3"),
        Card("user-3", "Can you help me?", "你可以帮我吗？", "你可以幫我嗎？", "nǐ kěyǐ bāng wǒ ma?", "你可唔可以幫我呀？", "nei5 ho2 m4 ho2 ji5 bong1 ngo5 aa3"),
        // Readings that do not fit the characters.
        Card("user-4", "Octopus", "章鱼", "章魚", "zhāngyú", "八爪魚", "baat3"),
    )

    private fun cutOff(settings: Settings): List<String> {
        val front = settings.front
        var shown by mutableStateOf(cards[0] to false)
        val speech = SpeechState(ready = true, voices = Lang.entries.associateWith { listOf(VoiceOption("a", 1, false, true)) })
        compose.setContent {
            val (card, revealed) = shown
            // All of it shows at first, with a line below that says so.
            val faded = if (front == Lang.Cantonese) Fading(settings.soundAfter).of(card, 1) else null
            CantoTheme(false) {
                StudyScreen(
                    StudyState(Session(100, front, listOf(card), emptyMap(), done = 3), revealed, faded = faded), null, {}, speech, settings, true, Lookup({ emptyList() }, null, null),
                    {}, {}, {}, { _, _ -> }, emptyMap(), {}, { _, _ -> }, {}, {}, {}, {}, {},
                )
            }
        }
        val scrolls = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
        return cards.flatMap { card ->
            listOf(false, true).mapNotNull { revealed ->
                shown = card to revealed
                compose.waitForIdle()
                val hidden = compose.onAllNodes(scrolls).fetchSemanticsNodes().maxOf { it.config[SemanticsProperties.VerticalScrollAxisRange].maxValue() }
                "${card.key} ${if (revealed) "back" else "front"}: $hidden px of ${card.cantonese}".takeIf { hidden > 0 }
            }
        }
    }

    protected fun check(front: Lang = Lang.Cantonese, english: Boolean = true, mandarin: Boolean = true) =
        assertEquals("", cutOff(Settings(front = front, english = english, mandarin = mandarin, autoSpeak = false)).joinToString("\n"))
}

class CardFitTest : CardFit() {
    @Test @Config(qualifiers = "w448dp-h884dp-xhdpi") fun largePhone() = check()
    @Test @Config(qualifiers = "w411dp-h800dp-xhdpi") fun phone() = check()
    @Test @Config(qualifiers = "w360dp-h690dp-xhdpi") fun smallPhone() = check()
}

class CardFitLargeTextTest : CardFit() {
    @Test @Config(qualifiers = "w411dp-h800dp-xhdpi", fontScale = 1.3f) fun largeText() = check()
    @Test @Config(qualifiers = "w360dp-h690dp-xhdpi", fontScale = 1.5f) fun smallPhoneLargeText() = check()
}

class CardFitChoicesTest : CardFit() {
    @Test @Config(qualifiers = "w448dp-h884dp-xhdpi") fun mandarinFirst() = check(Lang.Mandarin)
    @Test @Config(qualifiers = "w360dp-h690dp-xhdpi") fun onlyEnglish() = check(mandarin = false)
    @Test @Config(qualifiers = "w360dp-h690dp-xhdpi") fun onlyMandarin() = check(Lang.Mandarin, english = false)
}
