package dev.canto

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class VoiceOption(val name: String, val label: String, val network: Boolean, val installed: Boolean)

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

/** Plays the deck's recordings, and Android's text to speech, narrowed to Cantonese and Mandarin, for the rest. */
class Speaker(private val context: Context) {
    private val _state = MutableStateFlow(SpeechState())
    val state: StateFlow<SpeechState> = _state.asStateFlow()

    private var tts: TextToSpeech? = null
    private var engine: String? = null
    private var pending: (() -> Unit)? = null
    private var player: MediaPlayer? = null
    private val audio = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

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
        tts.setAudioAttributes(audio)
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String) = speaking(Lang.valueOf(id))
            override fun onDone(id: String) = speaking(null)
            override fun onStop(id: String, interrupted: Boolean) = speaking(null)
            override fun onError(id: String, code: Int) = speaking(null)
            @Deprecated("Required by the base class")
            override fun onError(id: String) = speaking(null)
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

    private fun speaking(lang: Lang?) {
        _state.value = _state.value.copy(speaking = lang)
    }

    /** [recording] is an asset to play instead, if the settings allow it and it can be played. */
    fun speak(text: String, lang: Lang, settings: Settings, recording: String? = null) {
        stop()
        if (settings.recordings && recording != null && play(recording, lang, settings.speed)) return
        val tts = tts
        if (tts == null || !_state.value.ready) {
            pending = { speak(text, lang, settings) }
            return
        }
        val chosen = pick(_state.value.voices[lang].orEmpty(), settings.voice(lang))
        val voice = chosen?.let { c -> tts.voices.orEmpty().find { it.name == c.name } }
        if (voice != null) tts.voice = voice else if (tts.setLanguage(lang.locale) < 0) return
        tts.setSpeechRate(settings.speed)
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, lang.name)
    }

    private fun play(asset: String, lang: Lang, speed: Float): Boolean {
        val player = MediaPlayer()
        try {
            player.setAudioAttributes(audio)
            context.assets.openFd(asset).use { player.setDataSource(it) }
            player.prepare()
            player.playbackParams = PlaybackParams().setSpeed(speed)
            player.setOnCompletionListener { if (this.player === it) silence() }
            player.start()
        } catch (e: Exception) {
            Log.w("Canto", "Cannot play $asset", e)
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
        /**
         * Played when choosing a voice. The Cantonese one is full of sounds that Hong Kong speakers
         * vary: initial ng (我, 牛), n (你, 腩), and final ng and k (香港, 旺角).
         */
        fun sample(lang: Lang) = when (lang) {
            Lang.Cantonese -> "你好呀！我係香港人，最鍾意食牛腩麵。你今晚得唔得閒，我哋一齊去旺角吖？"
            Lang.Mandarin -> "你好！今天天气真热，我们一会儿去吃牛肉面，好不好？"
        }

        private val Lang.locale: Locale
            get() = if (this == Lang.Cantonese) Locale.forLanguageTag("yue-HK") else Locale.SIMPLIFIED_CHINESE

        /** Engines disagree on codes: Cantonese is yue or zh-HK, Mandarin is cmn or zh. */
        fun langOf(locale: Locale): Lang? {
            val cantonese = locale.country in setOf("HK", "MO", "HKG", "MAC")
            return when (locale.language) {
                "yue" -> Lang.Cantonese
                "zh", "zho", "chi" -> if (cantonese) Lang.Cantonese else Lang.Mandarin
                "cmn" -> Lang.Mandarin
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
                    val region = if (lang == Lang.Mandarin && voice.locale.country in setOf("TW", "TWN")) " (Taiwan)" else ""
                    VoiceOption(
                        name = voice.name,
                        label = "Voice ${i + 1}$region",
                        network = voice.isNetworkConnectionRequired,
                        installed = TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in voice.features.orEmpty(),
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
