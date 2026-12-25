package dev.canto

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.IBinder
import android.os.PowerManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Lets [Road] play while the phone is locked, with the controls Android shows for media, on the lock screen and on headphones.
 * Start it from the screen: Android 17 mutes a service that was started in the background.
 */
class RoadService : Service() {
    private val road get() = (application as CantoApp).road
    private val scope = MainScope()
    private lateinit var session: MediaSession
    private lateinit var audio: AudioManager
    private lateinit var awake: PowerManager.WakeLock
    private var idle: Job? = null
    private var focused = false

    /** Stopped on purpose. By the time this is destroyed, the next one may be playing. */
    private var over = false

    /** Something else needed the speaker for a moment, like a call or the navigation. */
    private var interrupted = false

    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(Speaker.AUDIO)
        .setWillPauseWhenDucked(true)
        .setOnAudioFocusChangeListener(::onFocus)
        .build()

    /** The headphones were pulled out. */
    private val unplugged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = road.pause()
    }

    override fun onCreate() {
        super.onCreate()
        audio = getSystemService(AudioManager::class.java)
        awake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "canto:road").apply { setReferenceCounted(false) }
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.road), NotificationManager.IMPORTANCE_LOW))
        session = MediaSession(this, "Chucken").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = road.play()
                override fun onPause() = road.pause()
                override fun onSkipToNext() = road.next()
                override fun onSkipToPrevious() = road.previous()
                override fun onStop() = road.stop()
            })
            isActive = true
        }
        registerReceiver(unplugged, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), RECEIVER_NOT_EXPORTED)
        toForeground()
        scope.launch { road.state.collect(::show) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        toForeground()
        return START_NOT_STICKY
    }

    /** Android insists on this soon after every start, even if there is nothing left to play. */
    private fun toForeground() =
        startForeground(NOTIFICATION, notification(road.state.value), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)

    private fun show(state: RoadState) {
        val card = state.card
        if (card == null) {
            over = true
            return stopSelf()
        }
        if (state.playing) {
            interrupted = false
            if (!focused) focused = audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            // During a call, for example.
            if (!focused) return road.pause()
            idle?.cancel()
            idle = null
            // Renewed with every side of a card. The pauses between them would otherwise let the phone doze off.
            awake.acquire(AWAKE)
        } else {
            if (!interrupted) dropFocus()
            awake.release()
            if (idle == null) idle = scope.launch { delay(IDLE); road.stop() }
        }
        session.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, card.cantonese)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, card.english)
                .build()
        )
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
                        PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_STOP
                )
                .setState(if (state.playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
                .build()
        )
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION, notification(state))
    }

    private fun notification(state: RoadState) = Notification.Builder(this, CHANNEL)
        .setSmallIcon(R.drawable.ic_road)
        .setContentTitle(state.card?.cantonese)
        .setContentText(state.card?.english)
        .setContentIntent(PendingIntent.getActivity(this, 0, packageManager.getLaunchIntentForPackage(packageName), PendingIntent.FLAG_IMMUTABLE))
        .setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken))
        .setOngoing(state.playing)
        .build()

    private fun onFocus(change: Int) {
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> if (interrupted) road.play()
            AudioManager.AUDIOFOCUS_LOSS -> {
                // Another app plays now. Android has taken the focus away for good.
                focused = false
                interrupted = false
                road.pause()
            }
            else -> if (road.state.value.playing) {
                interrupted = true
                road.pause()
            }
        }
    }

    private fun dropFocus() {
        if (focused) audio.abandonAudioFocusRequest(focus)
        focused = false
    }

    /** Swiping the app away ends it. */
    override fun onTaskRemoved(rootIntent: Intent?) = road.stop()

    override fun onDestroy() {
        scope.cancel()
        if (!over) road.stop()
        dropFocus()
        awake.release()
        unregisterReceiver(unplugged)
        session.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private companion object {
        const val CHANNEL = "road"
        const val NOTIFICATION = 1
        const val AWAKE = 60_000L

        /** Paused for this long, it is over. */
        const val IDLE = 10 * 60_000L
    }
}
