package dev.canto

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The whole app against a real database, driven the way a person would. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w427dp-h952dp-xxhdpi")
class AppTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun reviews(front: Lang = Lang.Cantonese) = runBlocking {
        ApplicationProvider.getApplicationContext<CantoApp>().database.dao().reviews(front)
    }

    private fun waitFor(text: String) = compose.waitUntil(10_000) {
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun gradesUndoesAndRemembers() {
        waitFor("Show meaning")
        compose.onNodeWithText("10 left").assertIsDisplayed()
        compose.onNodeWithText("Show meaning").performClick()
        compose.onNodeWithText("To be").assertIsDisplayed()
        compose.onNodeWithContentDescription("Tick, I knew it").performClick()
        compose.onNodeWithText("9 left").assertIsDisplayed()
        compose.waitUntil(5_000) { reviews().size == 1 }

        compose.onNodeWithContentDescription("Undo last grade").performClick()
        compose.onNodeWithText("10 left").assertIsDisplayed()
        compose.onNodeWithText("To be").assertIsDisplayed()
        compose.waitUntil(5_000) { reviews().isEmpty() }

        compose.onNodeWithContentDescription("Cross, I missed it").performClick()
        compose.onNodeWithText("10 left").assertIsDisplayed()
        compose.waitUntil(5_000) { reviews().size == 1 }
        assertEquals(studyDay(), reviews().single().dueDay)
    }

    @Test
    fun finishesTheDayAndOffersMore() {
        waitFor("Show meaning")
        repeat(10) {
            compose.onNodeWithText("Show meaning").performClick()
            compose.onNodeWithContentDescription("Tick, I knew it").performClick()
        }
        compose.onNodeWithText("Done for today").assertIsDisplayed()
        compose.waitUntil(5_000) { reviews().size == 10 }
        compose.onNodeWithText("Learn 10 more").performClick()
        waitFor("Show meaning")
        compose.onNodeWithText("10 left").assertIsDisplayed()
    }

    @Test
    fun turnsTheCardAround() {
        waitFor("Show meaning")
        compose.onNodeWithContentDescription("Settings").performClick()
        // Listed twice: the voice section names both languages differently, the choice does not.
        compose.onNodeWithText("Mandarin").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        waitFor("Show Cantonese")
        compose.onNodeWithText("To be").assertIsDisplayed()
        compose.onNodeWithText("Show Cantonese").performClick()
        compose.onNodeWithContentDescription("Tick, I knew it").performClick()
        compose.waitUntil(5_000) { reviews(Lang.Mandarin).size == 1 }
        assertTrue(reviews(Lang.Cantonese).isEmpty())
    }

    @Test
    fun addsYourOwnCard() {
        waitFor("Show meaning")
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("All cards, and your own").performScrollTo().performClick()
        compose.onNodeWithText("Add card").performClick()
        compose.onNodeWithText("English").performTextInput("Octopus")
        compose.onNodeWithText("Mandarin (simplified)").performTextInput("章鱼")
        compose.onNodeWithText("Cantonese").performTextInput("八爪魚")
        compose.onNodeWithText("Jyutping").performTextInput("baat3 zaau2 jyu4")
        compose.onNodeWithText("Save card").performScrollTo().performClick()
        waitFor("八爪魚")
        compose.onNodeWithText("Octopus · 章鱼").assertIsDisplayed()
    }
}
