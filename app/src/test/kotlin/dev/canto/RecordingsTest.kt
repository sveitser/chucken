package dev.canto

import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class RecordingsTest {
    @get:Rule val temporary = TemporaryFolder()
    private val dir get() = File(temporary.root, "recordings")
    private val data = deflate(mp3(9))
    private val clips = (1..20).map { Clip("y$it", "a.zip", 0, 1_000_000, 1, 4, 0) }

    private fun open(clips: List<Clip> = this.clips, fetch: suspend (Clip) -> ByteArray = { data }) =
        Recordings(dir, Sounds(clips, emptyList()), CoroutineScope(Dispatchers.Default), fetch)

    private fun Recordings.finish() = runBlocking {
        download()
        withTimeout(10_000) { state.first { !it.busy } }
    }

    private fun card(id: String) = Card("deck-$id", "", "", "", "", "", "")

    @Test
    fun fetchesThemAllOnce() {
        val recordings = open()
        assertEquals(20, recordings.state.value.missing)
        assertEquals(20, recordings.state.value.missingMegabytes)
        assertNull(recordings.file(card("y3")))

        val state = recordings.finish()
        assertFalse(state.failed)
        assertEquals(0, state.missing)
        assertArrayEquals(frame(1) + frame(2) + frame(3), recordings.file(card("y3"))!!.readBytes())
        assertNull(recordings.file(card("y21")))

        // Another start of the app finds them.
        assertEquals(0, open { throw AssertionError("Fetched again") }.finish().missing)
    }

    @Test
    fun carriesOnAfterAFailure() {
        val first = open { if (it.id in listOf("y2", "y7")) throw IOException("lost") else data }.finish()
        assertTrue(first.failed)
        assertEquals(2, first.missing)
        val asked = AtomicInteger()
        val second = open { asked.incrementAndGet(); data }.finish()
        assertEquals(0, second.missing)
        assertEquals(2, asked.get())
    }

    @Test
    fun givesUpWithoutAConnection() {
        val asked = AtomicInteger()
        assertTrue(open { asked.incrementAndGet(); throw IOException("offline") }.finish().failed)
        assertTrue("${asked.get()}", asked.get() < 20)
    }

    @Test
    fun aDamagedClipIsNotKept() {
        val recordings = open(clips.take(1)) { ByteArray(20) }
        assertTrue(recordings.finish().failed)
        assertNull(recordings.file(card("y1")))
    }

    @Test
    fun replacesARecordingThatIsCutAnew() {
        open().finish()
        val corrected = open(clips.map { if (it.id == "y4") it.copy(last = 3) else it })
        assertEquals(1, corrected.state.value.missing)
        corrected.finish()
        assertArrayEquals(frame(1) + frame(2), corrected.file(card("y4"))!!.readBytes())
        assertEquals(20, dir.list()!!.size)
    }
}
