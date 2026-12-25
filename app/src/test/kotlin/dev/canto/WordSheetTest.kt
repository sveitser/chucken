package dev.canto

import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureScreenRoboImage
import dev.canto.ui.CantoTheme
import dev.canto.ui.Lookup
import dev.canto.ui.WordSheet
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w427dp-h952dp-xhdpi")
class WordSheetTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun showsAllOfTheLastWord() {
        val card = File("src/main/assets/${Deck.ASSET}").useLines { Deck.parse(it) }.single { it.cantonese == "幾耐冇飲茶呢，你哋？" }
        val words = Dictionary(File("src/main/assets/${Dictionary.ASSET}").readBytes(), File("src/main/assets/frequency.tsv").useLines { Frequency.parse(it) }).words(card)
        compose.setContent { CantoTheme(dark = false) { WordSheet(card, words.last().from, Lookup({ words }, {}, {}), Settings()) {} } }
        compose.waitForIdle()
        captureScreenRoboImage("build/screens/word-sheet.png")
        // The list ends with 24 dp of space, so more means that the sheet goes on below the screen.
        val bottom = compose.onNodeWithText(words.last().meanings.joinToString("; ")).getUnclippedBoundsInRoot().bottom
        assertTrue("$bottom", bottom <= 928.5.dp)
    }
}
