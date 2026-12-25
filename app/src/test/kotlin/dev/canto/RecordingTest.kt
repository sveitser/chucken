package dev.canto

import android.app.Application
import android.media.MediaPlayer
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowMediaPlayer

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class RecordingTest {
    private val speaker = Speaker(ApplicationProvider.getApplicationContext())
    private val recording = File("y1.mp3")

    private fun speak(settings: Settings = Settings(), file: File? = recording): MediaPlayer? {
        var started: MediaPlayer? = null
        ShadowMediaPlayer.setMediaInfoProvider { ShadowMediaPlayer.MediaInfo(1000, 0) }
        ShadowMediaPlayer.setCreateListener { player, _ -> started = player }
        speaker.speak("你好", Lang.Cantonese, settings, file)
        return started
    }

    @Test
    fun playsTheRecordingWithoutWaitingForTheEngine() {
        val player = speak()!!
        assertEquals(Lang.Cantonese, speaker.state.value.speaking)
        org.robolectric.Shadows.shadowOf(player).invokeCompletionListener()
        assertNull(speaker.state.value.speaking)
    }

    @Test
    fun stopsWhenAsked() {
        speak()
        speaker.stop()
        assertNull(speaker.state.value.speaking)
    }

    @Test
    fun leavesItToThePhoneWhenSwitchedOffOrMissing() {
        assertNull(speak(Settings(recordings = false)))
        speak(file = null)
        assertNull(speaker.state.value.speaking)
    }
}
