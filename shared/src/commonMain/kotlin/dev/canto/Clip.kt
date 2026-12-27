package dev.canto

import kotlin.math.abs

/** Where one card's recording is in the dataset, which keeps its clips in big zip files, and how to cut it. */
data class Clip(
    val id: String,
    val zip: String,
    /** The clip's compressed bytes within [zip]. */
    val start: Long,
    val size: Int,
    /** The frames to keep, the last one not included. */
    val first: Int,
    val last: Int,
    /** Steps of 1.5 dB to make it louder by. */
    val steps: Int,
) {
    /** Changes with the cut, so that a corrected clip is fetched again. */
    val file = "$id-${hashCode().toUInt().toString(16).padStart(8, '0')}.mp3"

    /** How to play it as loud as the others. Not part of what a clip is, so that the recordings on phones stay good when it changes. */
    var level = Level()
        private set

    /** The recording, out of the dataset's [mp3]. Throws [IllegalArgumentException] if it is not in there. */
    fun cut(mp3: ByteArray): ByteArray {
        val frames = Mp3.frames(mp3)
        require(first in 0..<last && last <= frames.size) { "$id has only ${frames.size} frames" }
        val kept = frames.subList(first, last)
        kept.forEach { Mp3.louder(it, steps) }
        return Mp3.join(kept)
    }

    companion object {
        const val ASSET = "sources.tsv"

        fun parse(lines: Sequence<String>): List<Clip> = lines.filter { it.isNotBlank() }.map { line ->
            val f = line.split('\t')
            Clip(f[0], f[1], f[2].toLong(), f[3].toInt(), f[4].toInt(), f[5].toInt(), f[6].toInt()).apply { level = Level.parse(f[7], f[8]) }
        }.toList()
    }
}

/**
 * Makes a quiet recording louder although it has loud peaks, by turning it down for just those. tools/street/level.py finds out how, with
 * limits to both. All in steps of 1.5 dB.
 */
data class Level(
    val boost: Int = 0,
    /** Frames with how much less loud they get. From there it changes by one step a frame. */
    val dips: Map<Int, Int> = emptyMap(),
) {
    fun steps(frame: Int) = boost - (dips.maxOfOrNull { (at, depth) -> depth - abs(frame - at) } ?: 0).coerceAtLeast(0)

    /** What to play for a recording that was [cut]. One that is damaged stays as it is. */
    fun apply(cut: ByteArray): ByteArray {
        if (boost == 0) return cut
        val frames = try {
            Mp3.frames(cut)
        } catch (_: IllegalArgumentException) {
            return cut
        }
        frames.forEachIndexed { i, frame -> Mp3.louder(frame, steps(i)) }
        return Mp3.join(frames)
    }

    companion object {
        fun parse(boost: String, dips: String) =
            Level(boost.toInt(), dips.split(',').filter { it.isNotEmpty() }.associate { it.substringBefore(':').toInt() to it.substringAfter(':').toInt() })
    }
}

/**
 * Cuts an MP3 between its frames of 24 ms and changes its volume, without decoding it.
 * Only for what the dataset has: MPEG-2 Layer III, 24 kHz, mono, no checksums. tools/street/mp3.py does the same.
 */
object Mp3 {
    private val RATES = intArrayOf(0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160)

    fun frames(data: ByteArray): List<ByteArray> {
        val out = ArrayList<ByteArray>()
        var at = 0
        while (at + 4 <= data.size) {
            fun byte(i: Int) = data[at + i].toInt() and 0xFF
            val rate = byte(2) shr 4
            require(byte(0) == 0xFF && byte(1) == 0xF3 && byte(2) shr 2 and 3 == 1 && byte(3) shr 6 == 3 && rate in 1..14) { "No frame at $at" }
            val size = 3 * RATES[rate] + (byte(2) shr 1 and 1)
            if (at + size > data.size) break
            out += data.copyOfRange(at, at + size)
            at += size
        }
        // The first frame may only describe the rest, which is no longer true once cut.
        val tag = out.firstOrNull()?.takeIf { it.size >= 17 }?.decodeToString(13, 17)
        return if (tag == "Xing" || tag == "Info") out.drop(1) else out
    }

    fun join(frames: List<ByteArray>) = ByteArray(frames.sumOf { it.size }).also { out ->
        var at = 0
        for (frame in frames) {
            frame.copyInto(out, at)
            at += frame.size
        }
    }

    /** Adds to global_gain, the 8 bits that start 30 bits into the side information. */
    fun louder(frame: ByteArray, steps: Int) {
        val bits = (frame[7].toInt() and 0xFF shl 8) or (frame[8].toInt() and 0xFF)
        val gain = bits shr 2 and 0xFF
        // Zero is silence.
        if (gain == 0) return
        val new = bits and (0xFF shl 2).inv() or ((gain + steps).coerceIn(1, 255) shl 2)
        frame[7] = (new shr 8).toByte()
        frame[8] = new.toByte()
    }
}
