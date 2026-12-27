package dev.canto

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaDataSource
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

data class VoiceOption(val name: String, val number: Int, val network: Boolean, val installed: Boolean, val taiwan: Boolean = false)

data class EngineOption(val name: String, val label: String)

data class SpeechState(
    val ready: Boolean = false,
    val engines: List<EngineOption> = emptyList(),
    val voices: Map<Lang, List<VoiceOption>> = emptyMap(),
    val speaking: Lang? = null,
) {
    /** True once the engine has loaded and turned out to have no voice for [lang]. */
    fun lacks(lang: Lang) = ready && voices[lang].orEmpty().none { it.installed }
}

/** Sound to play from memory. */
private class Bytes(private val data: ByteArray) : MediaDataSource() {
    override fun getSize() = data.size.toLong()

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (position >= data.size) return -1
        val count = minOf(size, data.size - position.toInt())
        data.copyInto(buffer, offset, position.toInt(), position.toInt() + count)
        return count
    }

    override fun close() {}
}

/** Plays the recordings, and Android's text to speech, narrowed to the languages of the cards, for the rest. */
class Speaker(private val context: Context) {
    private val _state = MutableStateFlow(SpeechState())
    val state: StateFlow<SpeechState> = _state.asStateFlow()

    private var tts: TextToSpeech? = null
    private var engine: String? = null
    private var pending: (() -> Unit)? = null
    private var player: MediaPlayer? = null

    /** The speech being written to a file, by its utterance id. */
    private var rendering: Pair<String, CompletableDeferred<Boolean>>? = null
    private var renderings = 0

    fun start(engine: String?) {
        if (tts != null && this.engine == engine) return
        shutdown()
        this.engine = engine
        lateinit var created: TextToSpeech
        created = TextToSpeech(context, { status ->
            // A slow engine may answer after another one was picked.
            context.mainExecutor.execute { if (tts === created) onReady(created, status) }
        }, engine)
        tts = created
    }

    private fun onReady(tts: TextToSpeech, status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            _state.value = SpeechState(ready = true)
            return
        }
        tts.setAudioAttributes(AUDIO)
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String) = Lang.entries.find { it.name == id }?.let(::speaking) ?: Unit
            override fun onDone(id: String) = ended(id, true)
            override fun onStop(id: String, interrupted: Boolean) = ended(id, false)
            override fun onError(id: String, code: Int) = ended(id, false)
            @Deprecated("Required by the base class")
            override fun onError(id: String) = ended(id, false)
        })
        refreshVoices()
        pending?.invoke()
        pending = null
    }

    /** Call when returning to the app: voices may have been installed meanwhile. */
    fun refreshVoices() {
        val tts = tts ?: return
        val all = runCatching { tts.voices }.getOrNull().orEmpty()
        _state.value = _state.value.copy(
            ready = true,
            engines = tts.engines.map { EngineOption(it.name, it.label) },
            voices = Lang.entries.associateWith { lang -> options(all, lang) },
        )
    }

    private fun ended(id: String, well: Boolean) {
        if (Lang.entries.any { it.name == id }) speaking(null) else rendering?.takeIf { it.first == id }?.second?.complete(well)
    }

    private fun speaking(lang: Lang?) {
        _state.value = _state.value.copy(speaking = lang)
    }

    /** [recording] is an MP3 to play instead, if the settings allow it and it can be played. */
    fun speak(text: String, lang: Lang, settings: Settings, recording: ByteArray? = null) {
        stop()
        if (settings.recordings && recording != null && play(lang, settings.speed, { setDataSource(Bytes(recording)) })) return
        val tts = tts
        if (tts == null || !_state.value.ready) {
            pending = { speak(text, lang, settings) }
            return
        }
        if (tts.choose(lang, settings)) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, lang.name)
    }

    /** Sets the voice and speed, or returns false if there is no voice. */
    private fun TextToSpeech.choose(lang: Lang, settings: Settings): Boolean {
        val chosen = if (lang == Lang.English) null else pick(_state.value.voices[lang].orEmpty(), settings.voice(lang))
        val found = chosen?.let { c -> voices.orEmpty().find { it.name == c.name } }
        if (found != null) voice = found else if (setLanguage(lang.locale) < 0) return false
        setSpeechRate(settings.speed)
        return true
    }

    /**
     * Like [speak], but returns once it has been said, and whether it could be. The speech engine only writes a file here, as
     * Android may silence sound that comes from another app's process while this one is not on screen.
     */
    suspend fun say(text: String, lang: Lang, settings: Settings, recording: ByteArray? = null): Boolean {
        stop()
        if (settings.recordings && recording != null && playToEnd(lang, settings.speed) { setDataSource(Bytes(recording)) }) return true
        if (text.isBlank()) return false
        val file = File(context.cacheDir, "speech.wav")
        val rendered = withTimeoutOrNull(RENDER_TIMEOUT) {
            _state.first { it.ready }
            val tts = tts?.takeIf { it.choose(lang, settings) } ?: return@withTimeoutOrNull false
            val id = "file ${renderings++}"
            val done = CompletableDeferred<Boolean>()
            rendering = id to done
            tts.synthesizeToFile(text, null, file, id) == TextToSpeech.SUCCESS && done.await()
        }
        return rendered == true && playToEnd(lang, 1f) { setDataSource(file.path) }
    }

    private suspend fun playToEnd(lang: Lang, speed: Float, source: MediaPlayer.() -> Unit): Boolean = suspendCancellableCoroutine { caller ->
        caller.invokeOnCancellation { silence() }
        if (!play(lang, speed, source) { caller.resume(true) }) caller.resume(false)
    }

    private fun play(lang: Lang, speed: Float, source: MediaPlayer.() -> Unit, onEnd: () -> Unit = {}): Boolean {
        val player = MediaPlayer()
        try {
            player.setAudioAttributes(AUDIO)
            player.source()
            player.prepare()
            player.playbackParams = PlaybackParams().setSpeed(speed)
            player.setOnCompletionListener {
                if (this.player === it) {
                    silence()
                    onEnd()
                }
            }
            player.start()
        } catch (e: Exception) {
            Log.w("Canto", "Cannot play", e)
            player.release()
            return false
        }
        this.player = player
        speaking(lang)
        return true
    }

    private fun silence() {
        val player = player ?: return
        this.player = null
        player.release()
        speaking(null)
    }

    fun stop() {
        pending = null
        silence()
        tts?.stop()
    }

    fun shutdown() {
        pending = null
        silence()
        tts?.shutdown()
        tts = null
        _state.value = SpeechState()
    }

    companion object {
        val AUDIO: AudioAttributes by lazy {
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        }

        /** For an engine that never answers. Starting one up can take a few seconds. */
        private const val RENDER_TIMEOUT = 20_000L

        /**
         * Played when choosing a voice. The Cantonese one is full of sounds that Hong Kong speakers
         * vary: initial ng (我, 牛), n (你, 腩), and final ng and k (香港, 旺角).
         */
        fun sample(lang: Lang) = when (lang) {
            Lang.Cantonese -> "你好呀！我係香港人，最鍾意食牛腩麵。你今晚得唔得閒，我哋一齊去旺角吖？"
            Lang.Mandarin -> "你好！今天天气真热，我们一会儿去吃牛肉面，好不好？"
            Lang.English -> "Hello! It's really hot today. Shall we go and have beef noodles?"
        }

        private val Lang.locale: Locale
            get() = when (this) {
                Lang.Cantonese -> Locale.forLanguageTag("yue-HK")
                Lang.Mandarin -> Locale.SIMPLIFIED_CHINESE
                Lang.English -> Locale.getDefault().takeIf { it.language == "en" } ?: Locale.US
            }

        /** Engines disagree on codes: Cantonese is yue or zh-HK, Mandarin is cmn or zh. */
        fun langOf(locale: Locale): Lang? {
            val cantonese = locale.country in setOf("HK", "MO", "HKG", "MAC")
            return when (locale.language) {
                "yue" -> Lang.Cantonese
                "zh", "zho", "chi" -> if (cantonese) Lang.Cantonese else Lang.Mandarin
                "cmn" -> Lang.Mandarin
                "en", "eng" -> Lang.English
                else -> null
            }
        }

        fun options(voices: Collection<Voice>, lang: Lang): List<VoiceOption> {
            val matching = voices.filter { langOf(it.locale) == lang }
            // Google lists a "-language" alias next to the real voices.
            val real = matching.filterNot { it.name.endsWith("-language") }.ifEmpty { matching }
            return real
                .sortedWith(compareBy({ it.isNetworkConnectionRequired }, { it.locale.country in setOf("TW", "TWN") }, { it.name }))
                .mapIndexed { i, voice ->
                    VoiceOption(
                        name = voice.name,
                        number = i + 1,
                        network = voice.isNetworkConnectionRequired,
                        installed = TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in voice.features.orEmpty(),
                        taiwan = lang == Lang.Mandarin && voice.locale.country in setOf("TW", "TWN"),
                    )
                }
        }

        /** The chosen voice if it is still there, else the first installed one. */
        fun pick(options: List<VoiceOption>, chosen: String?): VoiceOption? {
            val installed = options.filter { it.installed }
            return installed.find { it.name == chosen } ?: installed.firstOrNull()
        }
    }
}
