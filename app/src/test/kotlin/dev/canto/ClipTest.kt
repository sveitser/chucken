package dev.canto

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** A frame as the dataset has them, at 64 kbps, with [gain] in its side information and [mark] in its sound. */
fun frame(mark: Int, gain: Int = 150) = ByteArray(192).also {
    it[0] = 0xFF.toByte(); it[1] = 0xF3.toByte(); it[2] = 0x84.toByte(); it[3] = 0xC4.toByte()
    it[7] = (4 or (gain shr 6)).toByte(); it[8] = (gain shl 2 or 3).toByte()
    it[191] = mark.toByte()
}

fun mp3(frames: Int) = (listOf(frame(0).also { "Xing".toByteArray().copyInto(it, 13) }) + (0..<frames).map(::frame)).reduce(ByteArray::plus)

fun deflate(data: ByteArray): ByteArray =
    ByteArrayOutputStream().also { out -> DeflaterOutputStream(out, Deflater(9, true)).use { it.write(data) } }.toByteArray()

class ClipTest {
    private fun clip(first: Int, last: Int, steps: Int = 0) = Clip("y1", "a.zip", 0, 1, first, last, steps)

    @Test
    fun keepsOnlyTheChosenFrames() {
        val cut = clip(2, 5).unpack(deflate(mp3(9)))
        assertArrayEquals(frame(2) + frame(3) + frame(4), cut)
    }

    @Test
    fun changesOnlyTheVolume() {
        assertArrayEquals(frame(1, 154), clip(1, 2, 4).unpack(deflate(mp3(3))))
        assertArrayEquals(frame(1, 141), clip(1, 2, -9).unpack(deflate(mp3(3))))
        val loud = frame(1, 254).also { Mp3.louder(it, 9) }
        assertArrayEquals(frame(1, 255), loud)
        assertArrayEquals(frame(1, 0), frame(1, 0).also { Mp3.louder(it, 9) })
    }

    @Test
    fun turnsDownOnlyThePeaks() {
        val level = Level.parse("3", "4:4,6:1")
        assertEquals(listOf(3, 2, 1, 0, -1, 0, 1, 2, 3, 3), (0..9).map(level::steps))
        val cut = (0..9).map { frame(it) }.reduce(ByteArray::plus)
        assertArrayEquals((0..9).map { frame(it, 150 + level.steps(it)) }.reduce(ByteArray::plus), level.apply(cut))
        assertArrayEquals(cut, (0..9).map { frame(it) }.reduce(ByteArray::plus))
        assertArrayEquals(cut, Level().apply(cut))
        assertArrayEquals(ByteArray(9), level.apply(ByteArray(9)))
    }

    @Test
    fun leavesOnlyTheSyllableToHear() {
        val line = "9-4\t2\t啲錢\tdi1 cin2\t1\t5\t8\t2\ta.zip\t7\t99\t20\t30\t-1\t1\t3\t9\t1\t0\tbit of money"
        val words = sequenceOf("cin1\t千\tthousand", "cin2\t錢\tmoney")
        val snippet = Snippet.parse(sequenceOf(line), words).single()
        assertEquals(listOf<Any>("voice-9-4", "錢", 2, Clip("9-4", "a.zip", 7, 99, 20, 30, -1)), snippet.run { listOf(phrase.key, question(Drill.Sounds)!!.character, voice, clip) })
        val phrase = (0..9).map { frame(it) }.reduce(ByteArray::plus)
        val frames = List(8) { 2 } + listOf(2, 3, 4) + listOf(5, 6, 7) + 8 + List(8) { 2 }
        assertArrayEquals(frames.mapIndexed { i, at -> frame(at, if (i in 11..13) 152 else 1) }.reduce(ByteArray::plus), snippet.cut(phrase))
        assertArrayEquals((0..9).map { frame(it) }.reduce(ByteArray::plus), phrase)
        // Also its whole word, or only for one of the two exercises.
        val both = List(8) { 0 } + listOf(0, 1, 2) + (3..8) + 9 + List(8) { 0 }
        assertArrayEquals(both.mapIndexed { i, at -> frame(at, if (i in 11..16) 152 else 1) }.reduce(ByteArray::plus), snippet.cut(phrase, 3, 9))
        assertEquals(Snippet.Stretch(3, 9, 1, 0, "bit of money"), snippet.word)
        assertEquals(listOf(Drill.Sounds, Drill.Words), snippet.questions.map { it.drill })
        assertEquals(listOf(Drill.Words), Snippet.parse(sequenceOf(line.replace("\t1\t3\t", "\t0\t3\t")), words).single().questions.map { it.drill })
        assertEquals(listOf(Drill.Sounds), Snippet.parse(sequenceOf(line.removeSuffix("3\t9\t1\t0\tbit of money") + "\t\t\t\t"), words).single().questions.map { it.drill })

        val sounds = Sounds(listOf(Clip("y1", "a.zip", 0, 1, 0, 9, 0)), listOf(snippet))
        assertEquals(setOf("deck-y1", "voice-9-4"), sounds.clips.keys)
        assertEquals(listOf("deck-y1", "voice-9-4", "voice-9-4", null), listOf("deck-y1", "voice-9-4", "syllable-9-4", "own-1").map(sounds::source))
        assertEquals(listOf(false, true, true, false), listOf("deck-y1", "voice-9-4", "syllable-9-4", "own-1").map(sounds::onlyRecorded))
        assertArrayEquals(snippet.cut(phrase), sounds.play("syllable-9-4", phrase))
        assertArrayEquals(snippet.cut(phrase, 3, 9), sounds.play("word-9-4", phrase))
        assertEquals("voice-9-4" to true, sounds.source("word-9-4") to sounds.onlyRecorded("word-9-4"))
        assertArrayEquals(phrase, sounds.play("voice-9-4", phrase))
    }

    /** What phones have by now would otherwise all be fetched again. */
    @Test
    fun keepsTheNamesOfTheFiles() {
        assertEquals("y847-7a8b3806.mp3", Clip.parse(sequenceOf("y847\toutput-audio-a-20260728-180110-0.zip\t1695006968\t27656\t0\t160\t0\t2\t5:1")).single().file)
    }

    @Test
    fun refusesWhatItCannotCut() {
        assertThrows(IOException::class.java) { clip(2, 12).unpack(deflate(mp3(9))) }
        assertThrows(IOException::class.java) { clip(0, 1).unpack(deflate(ByteArray(500))) }
        assertThrows(IOException::class.java) { clip(0, 1).unpack(byteArrayOf(1, 2, 3)) }
    }

    @Test
    fun aNewCutIsANewFile() = assertEquals(3, listOf(clip(1, 2), clip(1, 3), clip(1, 2, 1), clip(1, 2)).map { it.file }.toSet().size)
}
