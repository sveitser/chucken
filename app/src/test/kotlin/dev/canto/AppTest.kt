package dev.canto

import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.net.Uri
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.core.content.IntentCompat
import androidx.core.graphics.createBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowMediaPlayer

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
                store.clearProblems()
                store.removed.first().forEach { store.setRemoved(it, false) }
                store.setBackupFile(null)
                store.allow(Lang.Cantonese, studyDay(), 0)
            }
            // As if they had been downloaded.
            val app = ApplicationProvider.getApplicationContext<CantoApp>()
            val dir = File(app.filesDir, "recordings").also { it.mkdirs() }
            app.assets.open(Clip.ASSET).bufferedReader().useLines { Clip.parse(it) }.forEach { File(dir, it.file).writeText("") }
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val order by lazy { Deck.load(ApplicationProvider.getApplicationContext()) }
    private val first get() = order[0]

    private fun reviews(front: Lang = Lang.Cantonese) = runBlocking {
        ApplicationProvider.getApplicationContext<CantoApp>().database.dao().reviews(front)
    }

    private fun answers() = runBlocking { ApplicationProvider.getApplicationContext<CantoApp>().database.dao().answers() }

    private fun waitFor(text: String) = compose.waitUntil(10_000) {
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun startStudy() {
        waitFor("Study")
        compose.onNodeWithText("Study").performClick()
        waitFor("Show meaning")
    }

    private fun back() = compose.onNodeWithContentDescription("Back").performClick()

    @Test
    fun homeCountsDownAndUp() {
        waitFor("answers today")
        compose.onNodeWithText("10").assertIsDisplayed()
        compose.onNodeWithText("10 new").assertIsDisplayed()
        compose.onNodeWithText("0").assertIsDisplayed()
        startStudy()
        compose.onNodeWithText("Show meaning").performClick()
        compose.onNodeWithContentDescription("Tick, I knew it").performClick()
        waitFor("9 left")
        back()
        waitFor("answer today")
        compose.onNodeWithText("9 new").assertIsDisplayed()
        compose.onNodeWithText("Stats").performClick()
        waitFor("of 1 answers")
        back()
        startStudy()
        repeat(9) {
            compose.onNodeWithText("Show meaning").performClick()
            compose.onNodeWithContentDescription("Tick, I knew it").performClick()
        }
        back()
        waitFor("Done for today")
        compose.onNodeWithText("Learn 10 more").performClick()
        waitFor("10 left")
    }

    @Test
    fun studiesATopic() {
        waitFor("Study")
        compose.onNodeWithText("All topics").performClick()
        compose.onNodeWithText("Swearing").performClick()
        val swearing = order.first { Topic.Swearing in it.topics }
        waitFor("10 new")
        waitFor("Swearing")
        startStudy()
        compose.onNodeWithText("Show meaning").performClick()
        compose.onNodeWithText(swearing.english).assertIsDisplayed()
        back()
        waitFor("On the road")
        compose.onNodeWithText("On the road").performClick()
        waitFor("On the road · Swearing")
        val app = ApplicationProvider.getApplicationContext<CantoApp>()
        compose.waitUntil(5_000) { app.road.state.value.card != null }
        assertEquals(swearing.key, app.road.state.value.card?.key)
        back()
        waitFor("Swearing")
        compose.onNodeWithText("Swearing").performClick()
        compose.onNodeWithText("All topics").performClick()
        waitFor("All topics")
    }

    private val model get() = ViewModelProvider(compose.activity)[CantoViewModel::class.java]

    private fun changeSettings(change: (Settings) -> Settings) {
        runBlocking { SettingsStore(ApplicationProvider.getApplicationContext<CantoApp>()).update(change) }
        compose.waitUntil(5_000) { model.settings.value == runBlocking { SettingsStore(ApplicationProvider.getApplicationContext<CantoApp>()).settings.first() } }
    }

    /** Chooses a tone for the question on screen, the right one or another, and says which question it was. */
    private fun answerTone(knew: Boolean): ToneQuestion {
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("Which tone is", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        val question = model.tones.value!!.question!!
        compose.onNodeWithText("Which tone is ${question.character}?").assertIsDisplayed()
        compose.onNodeWithText(question.option(if (knew) question.tone else question.tone % 6 + 1, false)).performClick()
        return question
    }

    @Test
    fun asksForTonesAndGoesOnByItself() {
        changeSettings { it.copy(toneSeconds = 0.5f) }
        waitFor("Tones")
        compose.onNodeWithText("Tones").performClick()
        val one = answerTone(knew = true)
        waitFor("1 of 1 right")
        val two = answerTone(knew = false)
        waitFor("1 of 2 right")
        assertTrue(one.key != two.key)
        compose.waitUntil(5_000) { reviews().size == 2 && answers().size == 2 }
        assertEquals(mapOf(one.key to true, two.key to false), answers().associate { it.cardKey to it.knew })
        assertEquals(studyDay(), reviews().single { it.cardKey == two.key }.dueDay)
        back()
        // None of today's new cards are used up.
        waitFor("answers today")
        compose.onNodeWithText("10 new").assertIsDisplayed()
        assertEquals(null, model.tones.value)
    }

    @Test
    fun mixesTonesIntoStudying() {
        changeSettings { it.copy(mixTones = true, toneSeconds = 0.5f) }
        startStudy()
        repeat(2) {
            repeat(3) {
                compose.waitUntil(5_000) { !model.study.value.asking }
                compose.onNodeWithText("Show meaning").performClick()
                compose.onNodeWithContentDescription("Tick, I knew it").performClick()
            }
            waitFor("${7 - 3 * it} left")
            answerTone(knew = true)
            waitFor("Show meaning")
        }
        compose.waitUntil(5_000) { answers().size == 8 }
        assertEquals(2, answers().count { ToneQuestion.isTone(it.cardKey) })
        // Undo takes back the card, not the tone.
        compose.onNodeWithContentDescription("Undo last grade").performClick()
        compose.waitForIdle()
        compose.waitUntil(5_000) { answers().filter { it.undone }.map { it.cardKey } == listOf(order[5].key) }
    }

    @Test
    fun gradesUndoesAndRemembers() {
        startStudy()
        compose.onNodeWithText("10 left").assertIsDisplayed()
        compose.onNodeWithText("Show meaning").performClick()
        compose.onNodeWithText(first.english).assertIsDisplayed()
        compose.onNodeWithContentDescription("Tick, I knew it").performClick()
        compose.onNodeWithText("9 left").assertIsDisplayed()
        compose.waitUntil(5_000) { reviews().size == 1 }

        compose.onNodeWithContentDescription("Undo last grade").performClick()
        compose.onNodeWithText("10 left").assertIsDisplayed()
        compose.onNodeWithText(first.english).assertIsDisplayed()
        compose.waitUntil(5_000) { reviews().isEmpty() }

        compose.onNodeWithContentDescription("Cross, I missed it").performClick()
        compose.onNodeWithText("10 left").assertIsDisplayed()
        compose.waitUntil(5_000) { reviews().size == 1 && answers().size == 2 }
        assertEquals(studyDay(), reviews().single().dueDay)
        // The answer taken back stays in the log, marked.
        assertEquals(listOf(true to true, false to false), answers().map { it.knew to it.undone })
        assertTrue(answers().all { it.at > 0 && it.totalMillis >= it.revealMillis })
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun sharesTheAnswerAsAPicture() {
        startStudy()
        compose.onNodeWithContentDescription("Share as a picture").assertIsNotEnabled()
        compose.onNodeWithText("Show meaning").performClick()
        // The picture is of what was drawn, and nothing draws here by itself.
        compose.waitForIdle()
        compose.runOnUiThread { compose.activity.window.decorView.let { it.draw(Canvas(createBitmap(it.width, it.height))) } }
        compose.onNodeWithContentDescription("Share as a picture").performClick()
        val app = ApplicationProvider.getApplicationContext<CantoApp>()
        var chooser: Intent? = null
        compose.waitUntil(10_000) { chooser = shadowOf(app).nextStartedActivity ?: chooser; chooser != null }
        val send = IntentCompat.getParcelableExtra(chooser!!, Intent.EXTRA_INTENT, Intent::class.java)!!
        assertEquals("image/png", send.type)
        val picture = IntentCompat.getParcelableExtra(send, Intent.EXTRA_STREAM, Uri::class.java)!!
        val bytes = app.contentResolver.openInputStream(picture)!!.use { it.readBytes() }
        File("build/screens").mkdirs()
        File("build/screens/shared.png").writeBytes(bytes)
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        // Pink at the top and cyan at the bottom.
        val colors = listOf(0.15f, 0.8f).map { bitmap.getPixel(bitmap.width / 12, (bitmap.height * it).toInt()) }
        assertEquals(listOf(0xFFFFC4EA.toInt(), 0xFFA8F4FF.toInt()), colors)
    }

    /** As after a day of many cards and an app update that dropped them: more met today than the daily amount. */
    @Test
    fun learnMoreGivesTenHoweverManyWereMetToday() {
        startStudy()
        val app = ApplicationProvider.getApplicationContext<CantoApp>()
        val today = studyDay()
        runBlocking {
            repeat(27) {
                app.database.dao().save(Review("deck-w$it", Lang.Cantonese, 5.0, 5.0, today, today + 3, today))
            }
            SettingsStore(app).update { it.copy(newPerDay = 5) }
        }
        waitFor("Learn 10 more")
        compose.onNodeWithText("Learn 10 more").performClick()
        waitFor("Show meaning")
        compose.onNodeWithText("10 left").assertIsDisplayed()
        assertEquals(37, runBlocking { SettingsStore(app).allowed(Lang.Cantonese, today) })
    }

    @Test
    fun reportsWithOneTapAndExports() {
        startStudy()
        val store = SettingsStore(ApplicationProvider.getApplicationContext<CantoApp>())
        fun problems() = runBlocking { store.problems.first() }
        // Saving needs the main thread, so let it run between looks at the store.
        fun waitForParts(vararg parts: Part) = compose.waitUntil(5_000) { compose.waitForIdle(); problems()[first.key]?.parts == parts.toSet() }
        fun export() = Problems.export(problems(), Deck.load(ApplicationProvider.getApplicationContext()), "1").lines().last()
        compose.onNodeWithContentDescription("Report a problem").performClick()
        waitForParts()
        assertTrue(export(), export().startsWith("${first.key}\tperson\t\t${first.cantonese}\t${first.jyutping}\t"))

        // The second syllable and its reading, then the English once it shows.
        val (text, reading) = Romanization.align(first.cantonese, first.jyutping, yale = false)!![1]
        compose.onNodeWithText(text).performClick()
        compose.onNodeWithText(reading).performClick()
        compose.onNodeWithText("Show meaning").performClick()
        compose.onNodeWithText(first.english).performClick()
        compose.onNodeWithText("Voice").performClick()
        waitForParts(Part(Field.Cantonese, 1), Part(Field.Jyutping, 1), Part(Field.English), Part(Field.Voice))
        assertTrue(export(), export().startsWith("${first.key}\tperson\tcantonese 2 $text, jyutping 2 $reading, english, voice\t"))
        compose.onNodeWithText(reading).performClick()
        waitForParts(Part(Field.Cantonese, 1), Part(Field.English), Part(Field.Voice))

        // The next card starts without marks, and coming back keeps them.
        compose.onNodeWithContentDescription("Tick, I knew it").performClick()
        compose.onNodeWithText("Tap what's wrong").assertDoesNotExist()
        compose.onNodeWithContentDescription("Undo last grade").performClick()
        compose.onNodeWithContentDescription("Mark what is wrong").performClick()
        compose.onNodeWithText("Voice").assertIsSelected()
        assertEquals(3, problems().getValue(first.key).parts.size)
        compose.onNodeWithText("Unflag").performClick()
        compose.waitUntil(5_000) { compose.waitForIdle(); problems().isEmpty() }
        compose.onNodeWithContentDescription("Report a problem").assertIsDisplayed()
        compose.onNodeWithText("Tap what's wrong").assertDoesNotExist()
    }

    /** Reports made before parts could be marked have only the voice. */
    @Test
    fun readsOldReports() {
        assertEquals(Problem(Source.Model), Problem.parse("Model"))
        assertEquals("deck-p1\tmodel", Problems.export(mapOf("deck-p1" to Problem(Source.Model)), emptyList(), "1").lines().last())
        val problem = Problem(Source.Person, setOf(Part(Field.Cantonese, 12), Part(Field.Note)))
        assertEquals(problem, Problem.parse("$problem"))
    }

    @Test
    fun removesACardUndoesAndPutsItBack() {
        startStudy()
        val store = SettingsStore(ApplicationProvider.getApplicationContext<CantoApp>())
        fun removed() = runBlocking { store.removed.first() }
        compose.onNodeWithContentDescription("Remove from deck").performClick()
        waitFor("9 left")
        compose.onNodeWithContentDescription(order[1].cantonese).assertIsDisplayed()
        compose.waitUntil(5_000) { compose.waitForIdle(); removed() == setOf(first.key) }

        compose.onNodeWithContentDescription("Undo last grade").performClick()
        waitFor("10 left")
        compose.onNodeWithContentDescription(first.cantonese).assertIsDisplayed()
        compose.onNodeWithText("Show meaning").assertIsDisplayed()
        compose.waitUntil(5_000) { compose.waitForIdle(); removed().isEmpty() }

        compose.onNodeWithContentDescription("Remove from deck").performClick()
        waitFor("9 left")
        // Another direction builds the day anew, still without it.
        compose.waitUntil(5_000) { compose.waitForIdle(); removed().isNotEmpty() }
        runBlocking { store.update { it.copy(front = Lang.Mandarin) } }
        waitFor("Show Cantonese")
        compose.onNodeWithText("10 left").assertIsDisplayed()
        compose.onNodeWithText(order[1].english).assertIsDisplayed()
        assertTrue(reviews().isEmpty() && answers().isEmpty())

        back()
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("All cards, and your own").performScrollTo().performClick()
        waitFor("Put back")
        compose.onNodeWithText("Put back").performClick()
        compose.waitUntil(5_000) { compose.waitForIdle(); removed().isEmpty() }
        compose.onNodeWithText("Put back").assertDoesNotExist()
    }

    @Test
    fun backsUpWhenLeftAndAddsAFile() {
        startStudy()
        compose.onNodeWithText("Show meaning").performClick()
        compose.onNodeWithContentDescription("Tick, I knew it").performClick()
        waitFor("9 left")
        val model = ViewModelProvider(compose.activity)[CantoViewModel::class.java]
        val file = java.io.File(compose.activity.cacheDir, "backup.json")
        model.chooseBackupFile(android.net.Uri.fromFile(file))
        fun saved() = runCatching { Backup.parse(file.readText()) }.getOrNull()?.reviews?.size
        compose.waitUntil(10_000) { compose.waitForIdle(); saved() == 1 }

        compose.onNodeWithText("Show meaning").performClick()
        compose.onNodeWithContentDescription("Tick, I knew it").performClick()
        waitFor("8 left")
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        // The answer is written on the main thread, which only runs here when told to.
        compose.waitUntil(10_000) { shadowOf(android.os.Looper.getMainLooper()).idle(); saved() == 2 }
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)

        compose.onNodeWithText("Show meaning").performClick()
        compose.onNodeWithContentDescription("Tick, I knew it").performClick()
        waitFor("7 left")
        // The file has two of the three answers, and one of another phone.
        val backup = Backup.parse(file.readText())
        val there = backup.answers.last().copy(at = 5, cardKey = order[9].key)
        file.writeText(backup.copy(answers = backup.answers + there.copy(id = 9), reviews = backup.reviews + Session.grade(there.cardKey, there.front, null, there.day, there.knew)).toJson())
        repeat(2) {
            compose.activity.lifecycleScope.launch { model.merge(model.readBackup(android.net.Uri.fromFile(file))!!) }
            waitFor("6 left")
            assertEquals(order.take(3).map { it.key }.toSet() + order[9].key, reviews().map { it.cardKey }.toSet())
            assertEquals(4, answers().size)
        }
    }

    @Test
    fun holdingAPanelCopiesItsText() {
        startStudy()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)).performSemanticsAction(SemanticsActions.OnLongClick)
        waitFor("Copy  ${first.cantonese}")
        compose.onNodeWithText("Copy  ${first.cantonese}").performClick()
        val clipboard = ApplicationProvider.getApplicationContext<CantoApp>().getSystemService(android.content.ClipboardManager::class.java)
        compose.waitUntil(5_000) { clipboard.primaryClip?.getItemAt(0)?.text == first.cantonese }
    }

    @Test
    fun finishesTheDayAndOffersMore() {
        startStudy()
        repeat(10) {
            compose.onNodeWithText("Show meaning").performClick()
            compose.onNodeWithContentDescription("Tick, I knew it").performClick()
        }
        compose.onNodeWithText("Done for today").assertIsDisplayed()
        compose.waitUntil(5_000) { reviews().size == 10 }
        compose.onNodeWithText("See your stats").performClick()
        waitFor("of 10 answers")
        compose.onNodeWithText("100%").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        waitFor("Learn 10 more")
        compose.onNodeWithText("Learn 10 more").performClick()
        waitFor("Show meaning")
        compose.onNodeWithText("10 left").assertIsDisplayed()
    }

    @Test
    fun turnsTheCardAround() {
        waitFor("Study")
        compose.onNodeWithContentDescription("Settings").performClick()
        // The first is for the front of the card, the second for the meaning.
        compose.onAllNodes(hasText("Mandarin"))[0].performScrollTo().performClick()
        back()
        waitFor("Study")
        compose.onNodeWithText("Study").performClick()
        waitFor("Show Cantonese")
        compose.onNodeWithText(first.english).assertIsDisplayed()
        compose.onNodeWithText("Show Cantonese").performClick()
        compose.onNodeWithContentDescription("Tick, I knew it").performClick()
        compose.onNodeWithText("9 left").assertIsDisplayed()
        compose.waitUntil(5_000) { reviews(Lang.Mandarin).size == 1 }
        assertTrue(reviews(Lang.Cantonese).isEmpty())
    }

    @Test
    fun panelsPlayWhenTapped() {
        startStudy()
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
    fun playsOnTheRoadUntilLeft() {
        ShadowMediaPlayer.setMediaInfoProvider { ShadowMediaPlayer.MediaInfo(60_000, 0) }
        val app = ApplicationProvider.getApplicationContext<CantoApp>()
        fun settings() = runBlocking { SettingsStore(app).settings.first() }
        fun waitForRoad(vararg langs: Lang) = compose.waitUntil(5_000) { compose.waitForIdle(); settings().road == langs.toList() }
        waitFor("On the road")
        compose.onNodeWithText("On the road").performClick()
        compose.waitUntil(5_000) { compose.waitForIdle(); app.road.state.value.speaking == Lang.Cantonese }
        assertEquals(RoadService::class.java.name, shadowOf(app).nextStartedService.component?.className)
        compose.onNodeWithContentDescription(first.cantonese).assertIsDisplayed()
        compose.onNodeWithText(first.english).assertIsDisplayed()
        compose.onNodeWithContentDescription("Next card").performClick()
        compose.onNodeWithContentDescription(order[1].cantonese).assertIsDisplayed()
        compose.onNodeWithContentDescription("Pause").performClick()
        compose.onNodeWithContentDescription("Play").assertIsDisplayed()

        waitForRoad(Lang.Cantonese, Lang.Mandarin)
        fun drag(name: String, places: Int) = compose.onNodeWithText(name).performTouchInput { swipe(center, center + Offset(places * width * 1.05f, 0f), 300) }
        drag("Mandarin", -1)
        waitForRoad(Lang.Mandarin, Lang.Cantonese)
        compose.onNodeWithText("English").performClick()
        waitForRoad(Lang.Mandarin, Lang.Cantonese, Lang.English)
        drag("Mandarin", 2)
        waitForRoad(Lang.Cantonese, Lang.English, Lang.Mandarin)
        compose.onNodeWithText("Mandarin").performClick()
        compose.onNodeWithText("English").performClick()
        waitForRoad(Lang.Cantonese)
        // One always stays on.
        compose.onNodeWithText("Cantonese").performClick()
        waitForRoad(Lang.Cantonese)

        back()
        waitFor("On the road")
        assertEquals(RoadState(), app.road.state.value)
    }

    @Test
    fun looksUpAWord() {
        startStudy()
        fun lookUps() = compose.onAllNodes(SemanticsMatcher("looks up") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Look up" })
        // It would give the answer away.
        lookUps().assertCountEquals(0)
        compose.onNodeWithText("Show meaning").performClick()
        val app = ApplicationProvider.getApplicationContext<CantoApp>()
        val word = Dictionary.load(app, Frequency.load(app)).words(first).last()
        lookUps()[word.from].performClick()
        waitFor(word.meanings.joinToString("; "))
        compose.onNodeWithText("Pleco").assertDoesNotExist()
    }

    @Test
    fun changesTheLanguageOfTheApp() {
        waitFor("Study")
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onAllNodes(hasText("繁體"))[1].performScrollTo().performClick()
        waitFor("設定")
        compose.onNodeWithContentDescription("返回").performClick()
        waitFor("開始學習")
        compose.onNodeWithText("開始學習").performClick()
        waitFor("顯示意思")
        // The cards stay as they are.
        compose.onNodeWithText("顯示意思").performClick()
        compose.onNodeWithText(first.english).assertIsDisplayed()
        // Which may be broken into lines between its clauses.
        compose.onNode(SemanticsMatcher("simplified") { node ->
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text.replace("\n", "") == first.simplified }
        }).assertExists()
    }

    @Test
    fun remembersThatTonesHaveNoColor() {
        val store = SettingsStore(ApplicationProvider.getApplicationContext<CantoApp>())
        waitFor("Study")
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Colour characters by tone").performScrollTo().performClick()
        compose.waitUntil(5_000) { compose.waitForIdle(); !runBlocking { store.settings.first() }.toneColors }
    }

    @Test
    fun remembersTheColors() {
        val store = SettingsStore(ApplicationProvider.getApplicationContext<CantoApp>())
        waitFor("Study")
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithContentDescription("Neon").performScrollTo().assertIsSelected()
        compose.onNodeWithContentDescription("Rosé Pine").performClick()
        waitFor("Rosé Pine")
        compose.onNodeWithContentDescription("Rosé Pine").assertIsSelected()
        assertEquals("RosePine", runBlocking { store.export() }["colors"])
    }

    @Test
    fun showsOnlyTheMeaningYouWant() {
        val store = SettingsStore(ApplicationProvider.getApplicationContext<CantoApp>())
        fun waitForMeaning(english: Boolean, mandarin: Boolean) =
            compose.waitUntil(5_000) { compose.waitForIdle(); runBlocking { store.settings.first() }.let { it.english == english && it.mandarin == mandarin } }
        waitFor("Study")
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onAllNodes(hasText("Mandarin"))[1].performScrollTo().performClick()
        waitForMeaning(english = true, mandarin = false)
        // One always stays on. Without Mandarin the card's other side is called English too.
        compose.onAllNodes(hasText("English"))[1].performScrollTo().performClick()
        waitForMeaning(english = true, mandarin = false)
        back()
        startStudy()
        compose.onNodeWithText("Show meaning").performClick()
        compose.onNodeWithText(first.english).assertIsDisplayed()
        compose.onNodeWithText(first.pinyin).assertDoesNotExist()

        back()
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Mandarin").performScrollTo().performClick()
        waitForMeaning(english = true, mandarin = true)
        compose.onAllNodes(hasText("English"))[0].performScrollTo().performClick()
        waitForMeaning(english = false, mandarin = true)
        back()
        waitFor("Study")
        compose.onNodeWithText("Study").performClick()
        waitFor(first.pinyin)
        compose.onNodeWithText(first.english).assertDoesNotExist()
    }

    @Test
    fun addsYourOwnCard() {
        waitFor("Study")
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
