package dev.canto

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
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
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The whole app against a real database, driven the way a person would. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w427dp-h952dp-xxhdpi")
class AppTest {
    /** The settings file is opened once per process, so it outlives a test unless reset. */
    @get:Rule(order = 0)
    val fresh = object : ExternalResource() {
        override fun before() {
            val store = SettingsStore(ApplicationProvider.getApplicationContext<CantoApp>())
            runBlocking {
                store.update { Settings() }
                store.allow(Lang.Cantonese, studyDay(), 0)
            }
        }
    }

    @get:Rule(order = 1)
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
        compose.onNodeWithText("Me too").assertIsDisplayed()
        compose.onNodeWithContentDescription("Tick, I knew it").performClick()
        compose.onNodeWithText("9 left").assertIsDisplayed()
        compose.waitUntil(5_000) { reviews().size == 1 }

        compose.onNodeWithContentDescription("Undo last grade").performClick()
        compose.onNodeWithText("10 left").assertIsDisplayed()
        compose.onNodeWithText("Me too").assertIsDisplayed()
        compose.waitUntil(5_000) { reviews().isEmpty() }

        compose.onNodeWithContentDescription("Cross, I missed it").performClick()
        compose.onNodeWithText("10 left").assertIsDisplayed()
        compose.waitUntil(5_000) { reviews().size == 1 }
        assertEquals(studyDay(), reviews().single().dueDay)
    }

    /** As after a day of extra slang and an app update: more met today than the daily amount. */
    @Test
    fun learnMoreGivesTenHoweverManyWereMetToday() {
        waitFor("Show meaning")
        val app = ApplicationProvider.getApplicationContext<CantoApp>()
        val today = studyDay()
        runBlocking {
            Deck.load(app).filter { it.kind == Kind.Slang }.take(27).forEach {
                app.database.dao().save(Review(it.key, Lang.Cantonese, 5.0, 5.0, today, today + 3, today))
            }
            SettingsStore(app).update { it.copy(kinds = setOf(Kind.Sentence)) }
        }
        waitFor("Learn 10 more")
        compose.onNodeWithText("Learn 10 more").performClick()
        waitFor("Show meaning")
        compose.onNodeWithText("10 left").assertIsDisplayed()
        assertEquals(37, runBlocking { SettingsStore(app).allowed(Lang.Cantonese, today) })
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
        compose.onNodeWithText("Mandarin").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        waitFor("Show Cantonese")
        compose.onNodeWithText("Me too").assertIsDisplayed()
        compose.onNodeWithText("Show Cantonese").performClick()
        compose.onNodeWithContentDescription("Tick, I knew it").performClick()
        compose.onNodeWithText("9 left").assertIsDisplayed()
        compose.waitUntil(5_000) { reviews(Lang.Mandarin).size == 1 }
        assertTrue(reviews(Lang.Cantonese).isEmpty())
    }

    @Test
    fun panelsPlayWhenTapped() {
        waitFor("Show meaning")
        fun plays(lang: String) = compose.onNode(
            SemanticsMatcher("plays $lang") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Play $lang" }
        )
        plays("Cantonese").assertIsDisplayed().performClick()
        compose.onNodeWithText("Show meaning").performClick()
        plays("Cantonese").assertIsDisplayed()
        plays("Mandarin").assertIsDisplayed().performClick()
        compose.onNodeWithContentDescription("Tick, I knew it").assertIsDisplayed()
    }

    @Test
    fun addsYourOwnCard() {
        waitFor("Show meaning")
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("All cards, and your own").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Add card").performClick()
        compose.onNodeWithText("English").performTextInput("Octopus")
        compose.onNodeWithText("Mandarin (simplified)").performTextInput("章鱼")
        compose.onNodeWithText("Cantonese").performTextInput("八爪魚")
        compose.onNodeWithText("Jyutping").performTextInput("baat3 zaau2 jyu4")
        compose.onNodeWithText("Save card").performScrollTo().performClick()
        waitFor("八爪魚")
        compose.onNodeWithText("Octopus · 章鱼").assertIsDisplayed()
    }
}
