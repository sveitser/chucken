package dev.canto

import android.app.Notification
import android.content.Intent
import android.media.AudioManager
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowMediaPlayer

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoadServiceTest {
    @get:Rule
    val limit = TimeLimit()

    private val app = ApplicationProvider.getApplicationContext<CantoApp>()
    private val road get() = app.road
    private val audio = shadowOf(app.getSystemService(AudioManager::class.java))
    private val service = Robolectric.buildService(RoadService::class.java)
    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    @Before
    fun start() {
        ShadowMediaPlayer.setMediaInfoProvider { ShadowMediaPlayer.MediaInfo(60_000, 0) }
        road.start(Deck.load(app))
        service.create().startCommand(0, 1)
        idle()
    }

    @After
    fun stop() {
        road.stop()
        idle()
    }

    private fun focus(change: Int) {
        val request = audio.lastAudioFocusRequest.audioFocusRequest
        val listener = request.javaClass.getMethod("getOnAudioFocusChangeListener").invoke(request) as AudioManager.OnAudioFocusChangeListener
        listener.onAudioFocusChange(change)
        idle()
    }

    @Test
    fun showsTheCardAsMedia() {
        val shown = shadowOf(service.get()).lastForegroundNotification
        assertEquals(road.state.value.card!!.cantonese, shown.extras.getString(Notification.EXTRA_TITLE))
        assertNotNull(shown.extras.get(Notification.EXTRA_MEDIA_SESSION))
        assertTrue(road.state.value.playing)
    }

    @Test
    fun waitsForACallAndGoesOn() {
        focus(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        assertFalse(road.state.value.playing)
        focus(AudioManager.AUDIOFOCUS_GAIN)
        assertTrue(road.state.value.playing)
        // Another app's music is not a short interruption.
        focus(AudioManager.AUDIOFOCUS_LOSS)
        focus(AudioManager.AUDIOFOCUS_GAIN)
        assertFalse(road.state.value.playing)
    }

    @Test
    fun pausesWhenTheHeadphonesAreUnplugged() {
        app.sendBroadcast(Intent(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        idle()
        assertFalse(road.state.value.playing)
    }

    @Test
    fun endsWithTheAppAndLeavesTheNextOneAlone() {
        service.get().onTaskRemoved(null)
        idle()
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
        road.start(Deck.load(app))
        service.destroy()
        assertTrue(road.state.value.playing)
    }
}
