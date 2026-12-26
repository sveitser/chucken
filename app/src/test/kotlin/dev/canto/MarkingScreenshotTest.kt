package dev.canto

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import dev.canto.ui.CantoTheme
import dev.canto.ui.Lookup
import dev.canto.ui.StudyScreen
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The study screen after the flag was tapped. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w427dp-h952dp-xhdpi")
class MarkingScreenshotTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val deck = File("src/main/assets/${Deck.ASSET}").useLines { Deck.parse(it) }

    private fun mark(name: String, card: Card, revealed: Boolean, vararg wrong: Part, front: Lang = Lang.Cantonese, dark: Boolean = false) {
        val session = Session(100, front, listOf(card) + deck.take(6), emptyMap(), done = 3)
        compose.setContent {
            CantoTheme(dark) {
                StudyScreen(
                    StudyState(session, revealed, canUndo = true), null, {}, SpeechState(ready = true, voices = Lang.entries.associateWith { listOf(VoiceOption("a", 1, false, true)) }),
                    Settings(front = front), true, Lookup({ emptyList() }, null, null), {}, {}, {}, { _, _ -> }, mapOf(card.key to Problem(Source.Person, wrong.toSet())), {}, { _, _ -> }, {}, {}, {}, {}, {},
                )
            }
        }
        compose.onNodeWithContentDescription("Mark what is wrong").performClick()
        compose.onRoot().captureRoboImage("build/screens/$name.png")
    }

    private fun card(key: String) = deck.single { it.key == key }

    @Test fun back() = mark("marking", card("deck-y19"), true, Part(Field.Cantonese, 4), Part(Field.Jyutping, 9), Part(Field.English))
    @Test fun front() = mark("marking-front", card("deck-y31"), false, Part(Field.Cantonese, 2), Part(Field.Voice))
    @Test fun dark() = mark("marking-dark", card("deck-y5"), true, Part(Field.Cantonese, 3), Part(Field.Mandarin), Part(Field.Note), dark = true)

    @Test @Config(fontScale = 1.5f, qualifiers = "w360dp-h700dp-xhdpi")
    fun cramped() = mark("marking-cramped", card("deck-y31"), true, Part(Field.Pinyin), front = Lang.Mandarin)
}
