package dev.canto

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TonesTest {
    private fun card(key: String, cantonese: String, jyutping: String) = Card(key, key, "", "", "", cantonese, jyutping)
    private val random = Random(1)
    private val cards = listOf(
        card("work", "我好想做返嘢。", "ngo5 hou2 soeng2 zou6 faan1 je5"),
        card("hungry", "好啦，你肚唔肚餓呀？", "hou2 laa1 nei5 tou5 m4 tou5 ngo6 aa3"),
        card("joke", "得啦，講下笑咋。", "dak1 laa1 gong2 haa5 siu3 zaa3"),
        card("tea", "幾耐冇飲茶呢，你哋？", "gei2 noi6 mou5 jam2 caa4 ne1 nei5 dei6"),
        card("look", "我哋即管入去望下。", "ngo5 dei6 zik1 gun2 jap6 heoi3 mong6 haa5"),
        card("effort", "咁你有冇俾啲心機呀？", "gam2 nei5 jau5 mou5 bei2 di1 sam1 gei1 aa3"),
        card("quiet", "收聲", "sau1 seng1"),
    )
    private fun start(reviews: List<Review> = emptyList(), settings: Settings = Settings(), cards: List<Card> = this.cards) =
        TonePractice.start(cards, reviews, settings, 100, random)

    private fun review(key: String, due: Long) = Review(key, Lang.Cantonese, 5.0, 5.0, lastDay = 90, dueDay = due, introducedDay = 90)

    @Test
    fun asksForCharactersThatAreThereOnce() {
        assertEquals("好啦你餓呀", ToneQuestion.of(cards[1]).joinToString("") { it.character })
        val hungry = ToneQuestion.of(cards[1]).single { it.character == "餓" }
        assertEquals(listOf<Any>(6, "ngo6", 6), listOf(hungry.at, hungry.reading, hungry.tone))
        // Letters have no tone, and a card typed by hand may have readings that do not fit.
        assertEquals(listOf("好"), ToneQuestion.of(card("a", "好cheap", "hou2")).map { it.character })
        assertTrue(ToneQuestion.of(card("b", "你好", "nei5")).isEmpty())
        assertEquals(listOf("好"), ToneQuestion.of(card("c", "你好", "nei hou2")).map { it.character })
    }

    @Test
    fun showsTheReadingWithoutItsTone() {
        val (ngo, hou) = ToneQuestion.of(cards[0])
        assertEquals("hou?", hou.open(yale = false))
        assertEquals("hou?", hou.open(yale = true))
        assertEquals(listOf("hou1", "hou2", "hou3", "hou4", "hou5", "hou6"), (1..6).map { hou.option(it, yale = false) })
        assertEquals(listOf("hōu", "hóu", "hou", "hòuh", "hóuh", "houh"), (1..6).map { hou.option(it, yale = true) })
        assertEquals("ngo?", ngo.open(yale = true))
    }

    @Test
    fun gradesByItself() {
        val asked = start()
        val question = asked.question!!
        assertNull(asked.review)
        val right = asked.pick(question.tone)
        assertTrue(right.knew)
        assertEquals(question.key, right.review?.cardKey)
        assertEquals(102, right.review?.dueDay)
        assertEquals(1 to 1, right.right to right.total)
        val wrong = asked.pick(question.another())
        assertFalse(wrong.knew)
        assertEquals(100, wrong.review?.dueDay)
        assertEquals(0 to 1, wrong.right to wrong.total)
        // A second tap changes nothing.
        assertEquals(wrong, wrong.pick(question.tone))
        assertNull(wrong.next(random).picked)
    }

    @Test
    fun asksOnlyForTonesThatTheSyllableCanHave() {
        val (ji, zou) = ToneQuestion.of(card("a", "易做", "ji6 zou6"))
        assertEquals((1..6).toList(), ji.choices.filter(ji::possible).flatten())
        assertEquals(listOf(1, 2, 6), zou.choices.filter(zou::possible).flatten())
        val asked = TonePractice(listOf(zou), 100, emptyMap(), question = zou)
        assertEquals(asked, asked.pick(4))
        assertEquals(listOf(1, 1), asked.pick(6).run { listOf(right, total) })
        // Of two that are one button, one is enough.
        val (_, four) = ToneQuestion.of(card("a", "易做", "ji6 zou6"), four = true)
        assertEquals(listOf(listOf(1), listOf(2, 5), listOf(3, 6)), four.choices.filter(four::possible))
        assertEquals(1, asked.copy(question = four).pick(3).right)
        // Nobody says it with another tone, so there is nothing to hear.
        assertTrue(ToneQuestion.of(card("b", "唔", "m4")).isEmpty())
    }

    @Test
    fun takesMergedTonesForOne() {
        fun ask(id: String, character: String, four: Boolean) = cards.single { it.key == id }.let { ToneQuestion.of(it, four).first { q -> q.character == character } }
        fun accepted(question: ToneQuestion) = (1..6).filter(question::accepts)
        val by = listOf("幾" to listOf(2, 5), "哋" to listOf(3, 6), "冇" to listOf(2, 5), "茶" to listOf(4))
        for ((character, tones) in by) {
            assertEquals(tones, accepted(ask("tea", character, four = true)))
            assertEquals(listOf(ask("tea", character, four = false).tone), accepted(ask("tea", character, four = false)))
        }
        assertEquals(listOf(3, 6), accepted(ask("joke", "笑", four = true)))
        assertEquals(listOf(1), accepted(ask("effort", "機", four = true)))
        assertEquals("mou2 / mou5", ask("tea", "冇", four = true).options(listOf(2, 5), yale = false))
        // Every tone is there once.
        for (four in listOf(true, false)) assertEquals((1..6).toList(), ask("tea", "冇", four).choices.flatten().sorted())
    }

    @Test
    fun tellingFourApartHasItsOwnProgress() {
        val four = Settings(fourTones = true)
        val question = start(settings = four).question!!
        val review = start(settings = four, cards = listOf(question.card)).let { it.pick(it.question!!.tone) }.review!!
        assertTrue(ToneQuestion.isTone(review.cardKey) && review.cardKey.startsWith("tone-4-"))
        // Due only where it was asked.
        val due = listOf(review("tone-4-下-haa5", due = 100))
        repeat(20) { assertEquals("下", start(due, four).question?.character) }
        assertTrue(List(20) { start(due).question!!.key }.toSet().size > 1)
        assertFalse(Stored().settings.fourTones)
        assertTrue(Stored.parse(Stored().with(four).toJson()).settings.fourTones)
    }

    private fun snippet(id: String, voice: Int, cantonese: String, jyutping: String, at: Int) =
        Snippet(voice, Card("voice-$id", "", "", "", "", cantonese, jyutping), at, Clip(id, "a.zip", 0, 1, 0, 40, 0), from = 5, to = 12, steps = 2)

    private val heard = listOf(
        snippet("d", 2, "佢食飯", "keoi5 sik6 faan6", 2), snippet("a", 1, "宏觀經濟", "wang4 gun1 ging1 zai3", 1), snippet("e", 2, "啲錢", "di1 cin2", 1),
        snippet("b", 1, "銀行平倉", "ngan4 hong4 ping4 cong1", 2), snippet("c", 1, "中港股市", "zung1 gong2 gu2 si5", 3),
    )

    @Test
    fun asksWhatIsHeard() {
        val question = heard[2].question(Drill.Sounds)!!
        assertEquals(listOf<Any>("錢", "cin2", 2, "tone-heard-e", "syllable-e"), listOf(question.character, question.reading, question.tone, question.key, question.sound(Settings(wholeWord = true)).key))
        assertNull(question.around(Settings(wholeWord = true)))
        assertEquals(listOf("1", "2", "4"), question.choices.map { question.options(it, yale = true) })
        assertTrue(question.accepts(2) && !question.accepts(4))
        assertTrue(ToneQuestion.isTone(question.key))
        // It is for nothing else.
        assertEquals(listOf(question), heard[2].questions)
        assertEquals(emptyList(), heard[2].copy(clear = false).questions)
    }

    /** A wrong one that can be chosen. */
    private fun ToneQuestion.another() = choices.first { possible(it) && tone !in it }[0]

    @Test
    fun tellsTheWholeWord() {
        fun asked(word: Snippet.Stretch) = snippet("a", 1, "佢係師傅", "keoi5 hai6 si1 fu2", 2).copy(word = word, words = ToneWord.choices(table, "si1", "師", 0)).question(Drill.Words)!!
        val first = asked(Snippet.Stretch(5, 20, 0, 1, "master worker"))
        assertEquals(listOf<Any>("師傅", "si1 fu2", 0, "師傅 sī fú", "master worker\n佢係師傅"), first.run { listOf(shown.card.cantonese, shown.card.jyutping, shown.at, answer(yale = true), under(Settings())) })
        // The one before is only there to hear.
        val single = asked(Snippet.Stretch(3, 12, 1, 0))
        assertEquals(listOf<Any>("師", "si1", 0, "師 si1", "佢係師傅"), single.run { listOf(shown.card.cantonese, shown.card.jyutping, shown.at, answer(yale = false), under(Settings(english = false))) })
        assertEquals("master\n佢係師傅", single.under(Settings()))
        assertEquals(single.card.key, single.shown.card.key)
    }

    private val table = ToneWord.parse(
        "maai4\t埋\tto gather\nmaai5\t買\tto buy\nmaai6\t賣\tto sell\nsi1\t師\tmaster\nsi1\t司\tto drive\nsi1\t思\tto think\nsi6\t事\tmatter\nsi6\t視\tto look at".lineSequence(),
    )

    private fun word(id: String, voice: Int, character: String, reading: String) =
        snippet(id, voice, "我$character", "ngo5 $reading", 1).copy(clear = false, word = Snippet.Stretch(4, 12, 1, 0), words = ToneWord.choices(table, reading, character, seed = id.hashCode()))

    @Test
    fun asksWhichWordItIs() {
        val question = word("a", 3, "買", "maai5").question(Drill.Words)!!
        assertEquals(listOf<Any>("tone-word-maai5", "maai", "買 maai5", listOf("埋", "買", "賣"), 3), question.run { listOf(key, toneless(yale = false), answer(yale = false), choices.map { word(it)!!.character }, columns) })
        assertEquals(listOf("màaih", "máaih", "maaih"), question.choices.map { question.options(it, yale = true) })
        assertEquals(listOf(null, 1 to 0), listOf(false, true).map { on -> question.around(Settings(wholeWord = on))?.let { it.before to it.after } })
        assertEquals(listOf("syllable-a", "word-a"), listOf(false, true).map { question.sound(Settings(wholeWord = it)).key })
        // What is said is there, and the others are not always the same.
        val asked = List(40) { ToneWord.choices(table, "si6", "視", it * 77) }
        assertTrue(asked.all { it.map(ToneWord::tone) == listOf(1, 6) && it[1].character == "視" })
        assertEquals(setOf("師", "司", "思"), asked.map { it[0].character }.toSet())
        assertEquals(emptyList(), ToneWord.choices(table, "si6", "是", 0))
        assertEquals(emptyList(), ToneWord.choices(table, "go3", "個", 0))
    }

    @Test
    fun asksForWordsInAllVoices() {
        val all = listOf("埋" to "maai4", "買" to "maai5", "賣" to "maai6", "師" to "si1", "事" to "si6").flatMap { (character, reading) -> (1..3).map { word("$reading$it", it, character, reading) } }
        var practice = TonePractice.listen(all + heard, Drill.Words, emptyList(), 100, random)
        val asked = List(60) { i ->
            practice.question!!.also {
                assertNull(practice.hello)
                practice = practice.pick(if (i == 0) it.another() else it.tone).next(random)
            }
        }
        assertEquals(setOf(1, 2, 3), asked.map { it.heard!!.voice }.toSet())
        // With only two syllables they have to come again at once sometimes, but all tones come at first.
        assertEquals(5, asked.take(12).map { it.key }.toSet().size)
        // Knowing it in one voice counts for all.
        val known = listOf("maai4", "maai5", "si1", "si6").map { review("tone-word-$it", due = 120) }
        repeat(10) { assertEquals("maai6", TonePractice.listen(all, Drill.Words, known, 100, random).question?.reading) }
        // One that is no good is left out, its word is not.
        val bad = all[0].question(Drill.Words)!!
        val rest = List(200) { practice = practice.without(bad).pick(practice.question!!.tone).next(random); practice.question!! }
        assertTrue(rest.any { it.key == bad.key } && rest.none { it.card.key == bad.card.key })
    }

    @Test
    fun staysWithAVoiceUntilItIsKnown() {
        repeat(10) {
            var practice = TonePractice.listen(heard, Drill.Sounds, emptyList(), 100, random)
            // Something else of the voice comes first, and nothing counts before the question does.
            assertEquals(1, practice.hello?.heard?.voice)
            assertNotEquals(practice.question?.key, practice.hello?.key)
            assertEquals(practice, practice.pick(1))
            val voices = List(6) {
                practice = practice.copy(hello = null)
                val voice = practice.question!!.heard!!.voice
                // One is missed at first, and comes again before the next voice.
                practice = practice.pick(if (it == 0) practice.question!!.tone.let { tone -> if (tone == 4) 1 else 4 } else practice.question!!.tone).next(random)
                assertEquals(practice.question!!.heard!!.voice != voice, practice.hello != null)
                voice
            }
            assertEquals(listOf(1, 1, 1, 1), voices.take(4))
            assertEquals(voices.sorted(), voices)
        }
        // All is known, and none is due.
        val all = heard.map { review(it.question(Drill.Sounds)!!.key, due = 120) }
        assertTrue(TonePractice.listen(heard, Drill.Sounds, all, 100, random).question != null)
        assertNull(TonePractice.listen(emptyList(), Drill.Sounds, all, 100, random).question)
    }

    @Test
    fun missedOneComesBackAfterOthers() {
        var practice = start()
        val missed = practice.question!!
        practice = practice.pick(missed.another())
        val others = List(5) {
            practice = practice.next(random)
            practice.question!!.key.also { practice = practice.pick(practice.question!!.tone) }
        }
        assertFalse(missed.key in others)
        assertEquals(5, others.toSet().size)
        assertEquals(missed.key, practice.next(random).question?.key)
    }

    @Test
    fun dueComesFirstInAnySentence() {
        val due = listOf(review("tone-下-haa5", due = 100), review("tone-茶-caa4", due = 101))
        assertEquals(setOf("joke", "look"), List(30) { start(due).question!! }.onEach { assertEquals("tone-下-haa5", it.key) }.map { it.card.key }.toSet())
        // Nothing new is left either.
        val all = cards.flatMap(ToneQuestion::of).map { review(it.key, due = 120) }
        assertTrue(start(all).question != null)
    }

    @Test
    fun startsWithCardsYouHaveMet() {
        // Enough of them to choose from.
        val many = (1..40).map { card("c$it", "好", "hou2") } + card("rice", "食飯", "sik6 faan6") + cards
        val met = listOf(review("rice", 200), review("quiet", 200), review("effort", 200), review("tea", 200), review("look", 200), review("joke", 200))
        repeat(20) { assertNotEquals("好", start(met, cards = many).question?.character) }
    }

    @Test
    fun keepsToTheTopic() {
        val topical = cards.map { if (it.key == "tea") it.copy(topics = setOf(Topic.Food)) else it }
        repeat(10) { assertEquals("tea", start(settings = Settings(topic = Topic.Food), cards = topical).question?.card?.key) }
        assertNull(start(settings = Settings(topic = Topic.Work), cards = topical).question)
        assertNull(start(settings = Settings(topic = Topic.Work), cards = topical).pick(1).review)
    }

    /** They share a table with the cards, but are not new cards of the day, nor the next to review. */
    @Test
    fun doesNotCountAsACard() {
        val tones = (1..9).map { Review("tone-$it", Lang.Cantonese, 5.0, 5.0, lastDay = 100, dueDay = 101, introducedDay = 100) }
        assertEquals(0, Session.introduced(tones, 100))
        val session = Session.build(cards, tones, Settings(newPerDay = 5), 100)
        assertEquals(5, session.queue.size)
        assertTrue(session.reviews.isEmpty())
    }

    @Test
    fun remembersTheSettings() {
        assertFalse(Stored().settings.mixTones)
        assertEquals(1000, Stored().settings.toneMillis)
        for ((seconds, millis) in listOf(0.2f to 200L, 0.7123f to 700L, 1f to 1000L, 2.96f to 3000L)) {
            val settings = Settings().withToneSeconds(seconds)
            assertEquals(millis, settings.toneMillis)
            assertEquals(millis, Stored.parse(Stored().with(settings).toJson()).settings.toneMillis)
        }
    }
}
