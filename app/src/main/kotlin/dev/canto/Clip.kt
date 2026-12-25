package dev.canto

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream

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
    val file = "%s-%08x.mp3".format(id, hashCode())

    /** The recording, out of the clip's bytes in the zip. */
    fun unpack(data: ByteArray): ByteArray {
        // Without a zlib header the inflater wants a byte more than there is.
        val mp3 = InflaterInputStream((data + 0).inputStream(), Inflater(true)).use { it.readBytes() }
        val frames = Mp3.frames(mp3)
        if (first !in 0..<last || last > frames.size) throw IOException("$id has only ${frames.size} frames")
        val out = frames.subList(first, last)
        out.forEach { Mp3.louder(it, steps) }
        return ByteArrayOutputStream().also { all -> out.forEach(all::write) }.toByteArray()
    }

    companion object {
        const val ASSET = "sources.tsv"

        fun parse(lines: Sequence<String>): List<Clip> = lines.filter { it.isNotBlank() }.map { line ->
            val f = line.split('\t')
            Clip(f[0], f[1], f[2].toLong(), f[3].toInt(), f[4].toInt(), f[5].toInt(), f[6].toInt())
        }.toList()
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
            if (byte(0) != 0xFF || byte(1) != 0xF3 || byte(2) shr 2 and 3 != 1 || byte(3) shr 6 != 3 || rate !in 1..14) {
                throw IOException("No frame at $at")
            }
            val size = 3 * RATES[rate] + (byte(2) shr 1 and 1)
            if (at + size > data.size) break
            out += data.copyOfRange(at, at + size)
            at += size
        }
        // The first frame may only describe the rest, which is no longer true once cut.
        val tag = out.firstOrNull()?.takeIf { it.size >= 17 }?.decodeToString(13, 17)
        return if (tag == "Xing" || tag == "Info") out.drop(1) else out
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
