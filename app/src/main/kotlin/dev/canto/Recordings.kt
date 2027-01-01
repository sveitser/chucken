package dev.canto

import android.content.Context
import android.util.Log
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RecordingsState(
    /** Keys of the cards whose recording is on the phone. */
    val have: Set<String> = emptySet(),
    val all: Int = 0,
    /** Size of the download that is left. */
    val missingBytes: Long = 0,
    val busy: Boolean = false,
    val failed: Boolean = false,
) {
    val missing get() = all - have.size
    /** Rounded up, so that a small rest is not 0. */
    val missingMegabytes get() = ((missingBytes + 999_999) / 1_000_000).toInt()
}

/** The deck's recordings. They are not part of the app, which fetches them from the dataset they come from when asked to. */
class Recordings(
    private val dir: File,
    private val sounds: Sounds,
    private val scope: CoroutineScope,
    private val fetch: suspend (Clip) -> ByteArray = ::fetchClip,
) {
    private val clips = sounds.clips
    private val _state = MutableStateFlow(RecordingsState().have(dir.list().orEmpty().toSet().let { files -> this.clips.filterValues { it.file in files }.keys }))
    val state: StateFlow<RecordingsState> = _state.asStateFlow()

    private fun RecordingsState.have(have: Set<String>) =
        copy(have = have, all = clips.size, missingBytes = clips.entries.sumOf { (key, clip) -> if (key in have) 0L else clip.size.toLong() })

    /** The recording of a card, or that it is a part of, if it is on the phone. */
    fun file(card: Card): File? = sounds.source(card.key)?.takeIf { it in state.value.have }?.let { File(dir, clips.getValue(it).file) }

    /** [settings] with recordings, if [card] is nothing without. */
    fun settings(card: Card, settings: Settings) = if (sounds.onlyRecorded(card.key)) settings.copy(recordings = true) else settings

    val allSnippets get() = sounds.snippets

    /** The syllables that are on the phone. */
    val snippets get() = state.value.have.let { have -> sounds.snippets.filter { it.phrase.key in have } }

    /** What to play for a card, as loud as the others, if it is on the phone. */
    fun sound(card: Card): ByteArray? = file(card)?.let { file ->
        try {
            sounds.play(card.key, file.readBytes())
        } catch (e: IOException) {
            Log.w("Canto", "Cannot read $file", e)
            null
        }
    }

    /** Fetches what is missing. What arrived stays, so trying again carries on from there. */
    fun download() {
        if (state.value.busy || state.value.missing == 0) return
        _state.update { it.copy(busy = true, failed = false) }
        scope.launch(Dispatchers.IO.limitedParallelism(PARALLEL)) {
            val failures = AtomicInteger()
            try {
                dir.mkdirs()
                val current = clips.values.mapTo(HashSet()) { it.file }
                dir.listFiles().orEmpty().filter { it.name !in current }.forEach { it.delete() }
                coroutineScope {
                    for ((key, clip) in clips.filterKeys { it !in state.value.have }) launch {
                        // Without a connection there is no point in trying them all.
                        if (failures.get() >= GIVE_UP) return@launch
                        try {
                            val part = File(dir, "${clip.file}.part")
                            part.writeBytes(clip.unpack(fetch(clip)))
                            if (!part.renameTo(File(dir, clip.file))) throw IOException("Cannot rename $part")
                            _state.update { it.have(it.have + key) }
                        } catch (e: IOException) {
                            Log.w("Canto", "No recording for $key", e)
                            failures.incrementAndGet()
                        }
                    }
                }
            } finally {
                _state.update { it.copy(busy = false, failed = it.missing > 0) }
            }
        }
    }

    companion object {
        private const val PARALLEL = 4
        private const val GIVE_UP = 5
        private const val TRIES = 4

        /** Pinned, as the table of clips points into these files. */
        private const val FILES =
            "https://huggingface.co/datasets/Scicom-intl/YouTube-Cantonese-Emilia/resolve/085f1b282aa046b904851bf02c7c95d0e7a8d6d2/"

        fun open(context: Context, scope: CoroutineScope) =
            Recordings(File(context.filesDir, "recordings"), Sounds(context.lines(Clip.ASSET, Clip::parse), context.lines(Snippet.ASSET) { lines -> context.lines(ToneWord.ASSET) { Snippet.parse(lines, it) } }), scope)

        private fun <T> Context.lines(asset: String, parse: (Sequence<String>) -> T) = assets.open(asset).bufferedReader().useLines(parse)

        suspend fun fetchClip(clip: Clip): ByteArray {
            var tries = 1
            while (true) {
                val wait = try {
                    val connection = URL(FILES + clip.zip).openConnection() as HttpURLConnection
                    try {
                        connection.connectTimeout = 15_000
                        connection.readTimeout = 30_000
                        connection.setRequestProperty("Range", "bytes=${clip.start}-${clip.start + clip.size - 1}")
                        val status = connection.responseCode
                        if (status == HttpURLConnection.HTTP_PARTIAL) {
                            val data = connection.inputStream.use { it.readBytes() }
                            if (data.size == clip.size) return data
                            throw IOException("${data.size} bytes instead of ${clip.size}")
                        }
                        // Too many requests, or trouble on their side. Anything else will not get better.
                        if (tries == TRIES || status != 429 && status < 500) throw NoClip("Status $status")
                        connection.getHeaderField("Retry-After")?.toLongOrNull()?.coerceIn(1, 60)
                    } finally {
                        connection.disconnect()
                    }
                } catch (e: NoClip) {
                    throw e
                } catch (e: IOException) {
                    if (tries == TRIES) throw e
                    null
                }
                delay(1_000 * (wait ?: (2L * tries)))
                tries++
            }
        }

        private class NoClip(message: String) : IOException(message)
    }
}
