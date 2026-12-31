package dev.canto.web

import dev.canto.Card
import dev.canto.Clip
import dev.canto.Lang
import dev.canto.Settings
import dev.canto.Sounds
import kotlin.coroutines.resume
import kotlin.js.Promise
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.await
import kotlinx.coroutines.suspendCancellableCoroutine
import org.khronos.webgl.ArrayBuffer
import org.khronos.webgl.Int8Array
import org.w3c.dom.HTMLAudioElement
import org.w3c.dom.url.URL
import org.w3c.fetch.RequestInit
import org.w3c.files.Blob
import org.w3c.files.BlobPropertyBag

/** Plays the recordings, straight from the dataset they are in, and the browser's voices for the rest. */
class Sound(private val scope: CoroutineScope, private val sounds: Sounds, private val onSpeaking: (Lang?) -> Unit) {
    /** Addresses of recordings that are here or on their way. Null for those that did not come. */
    private val recordings = HashMap<String, Deferred<String?>>()
    private val audio = document.createElement("audio") as HTMLAudioElement
    private val synthesis: dynamic = window.asDynamic().speechSynthesis
    private var caller: CancellableContinuation<Boolean>? = null

    /** Browsers let a page make sound once it has done so on a click. Later sounds may then come by themselves. */
    fun unlock() {
        if (caller != null) return
        audio.src = SILENCE
        audio.play().catch { }
    }

    /** Fetches the card's recording, so that it is there when it is needed. */
    fun prepare(card: Card): Deferred<String?>? {
        val clip = sounds.source(card.key)?.let(sounds.clips::getValue) ?: return null
        return recordings.getOrPut(card.key) {
            scope.async {
                try {
                    fetch(card.key, clip)
                } catch (e: Throwable) {
                    console.warn("No recording for ${card.key}: ${e.message}")
                    // To be tried again next time.
                    recordings.remove(card.key)
                    null
                }
            }
        }
    }

    private suspend fun fetch(key: String, clip: Clip): String {
        val headers = js("({})")
        headers["Range"] = "bytes=${clip.start}-${clip.start + clip.size - 1}"
        val response = window.fetch(FILES + clip.zip, RequestInit(headers = headers)).await()
        check(response.status.toInt() == 206) { "Status ${response.status}" }
        val packed = response.arrayBuffer().await()
        check(packed.byteLength == clip.size) { "${packed.byteLength} bytes instead of ${clip.size}" }
        return URL.createObjectURL(Blob(arrayOf(sounds.play(key, clip.cut(unpack(packed).await().bytes())).unsafeCast<Int8Array>()), BlobPropertyBag("audio/mpeg")))
    }

    /** Whether a person says it, and not the browser. */
    fun isRecorded(card: Card, settings: Settings) = settings.recordings && sounds.source(card.key) != null

    fun canSay(lang: Lang, card: Card, settings: Settings) =
        lang == Lang.Cantonese && (settings.recordings || sounds.onlyRecorded(card.key)) && sounds.source(card.key) != null || voice(lang) != null

    /** Returns once it has been said, or false if there was nothing to hear. */
    suspend fun say(card: Card, lang: Lang, settings: Settings): Boolean {
        val recording = if (lang == Lang.Cantonese && (settings.recordings || sounds.onlyRecorded(card.key))) prepare(card)?.await() else null
        if (recording != null) return play(lang) {
            audio.src = recording
            audio.playbackRate = settings.speed.toDouble()
            audio.onended = { finish(true) }
            audio.onerror = { _, _, _, _, _ -> finish(false) }
            audio.play().catch { finish(false) }
        }
        return speak(card.spoken(lang), lang, settings)
    }

    suspend fun speak(text: String, lang: Lang, settings: Settings): Boolean {
        val voice = voice(lang) ?: return false
        return play(lang) {
            val utterance = newUtterance(text)
            utterance.voice = voice
            utterance.lang = voice.lang
            utterance.rate = settings.speed
            utterance.onend = { finish(true) }
            utterance.onerror = { finish(false) }
            synthesis.speak(utterance)
        }
    }

    private suspend fun play(lang: Lang, start: () -> Unit): Boolean {
        stop()
        return suspendCancellableCoroutine {
            caller = it
            it.invokeOnCancellation { _ -> if (caller === it) stop() }
            onSpeaking(lang)
            start()
        }
    }

    private fun finish(heard: Boolean) {
        val waiting = caller ?: return
        caller = null
        onSpeaking(null)
        if (waiting.isActive) waiting.resume(heard)
    }

    fun stop() {
        audio.onended = null
        audio.onerror = null
        audio.pause()
        if (synthesis != null) synthesis.cancel()
        finish(false)
    }

    /** The browser's voice for a language. Many have none for Cantonese. */
    private fun voice(lang: Lang): dynamic {
        if (synthesis == null) return null
        val voices = synthesis.getVoices().unsafeCast<Array<dynamic>>()
        return TAGS.getValue(lang).firstNotNullOfOrNull { tag -> voices.find { voice -> (voice.lang as String).replace('_', '-').startsWith(tag, ignoreCase = true) } }
    }

    private companion object {
        /** Pinned, as the table of clips points into these files. */
        const val FILES =
            "https://huggingface.co/datasets/Scicom-intl/YouTube-Cantonese-Emilia/resolve/085f1b282aa046b904851bf02c7c95d0e7a8d6d2/"
        const val SILENCE = "data:audio/wav;base64,UklGRiQAAABXQVZFZm10IBAAAAABAAEAQB8AAIA+AAACABAAZGF0YQAAAAA="
        val TAGS = mapOf(Lang.Cantonese to listOf("zh-HK", "yue"), Lang.Mandarin to listOf("zh-CN", "cmn"), Lang.English to listOf("en-US", "en"))
    }
}

@Suppress("UNUSED_PARAMETER")
private fun newUtterance(text: String): dynamic = js("new SpeechSynthesisUtterance(text)")

/** The way files are packed in a zip. */
@Suppress("UNUSED_PARAMETER")
private fun unpack(data: ArrayBuffer): Promise<ArrayBuffer> =
    js("new Response(new Blob([data]).stream().pipeThrough(new DecompressionStream('deflate-raw'))).arrayBuffer()")

/** Kotlin's bytes are the browser's. */
fun ArrayBuffer.bytes(): ByteArray = Int8Array(this).unsafeCast<ByteArray>()
