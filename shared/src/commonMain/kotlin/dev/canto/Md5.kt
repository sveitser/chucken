package dev.canto

import kotlin.math.abs
import kotlin.math.sin

private val SHIFTS = listOf(7, 12, 17, 22, 5, 9, 14, 20, 4, 11, 16, 23, 6, 10, 15, 21)
private val SINES = IntArray(64) { (abs(sin(it + 1.0)) * 4_294_967_296.0).toLong().toInt() }

/** Of the text in UTF-8, as Drive says it of a file. RFC 1321. Only to tell whether something changed. */
internal fun md5(text: String): String {
    val bytes = text.encodeToByteArray()
    val padded = bytes.copyOf((bytes.size + 8) / 64 * 64 + 64)
    padded[bytes.size] = 0x80.toByte()
    for (i in 0..7) padded[padded.size - 8 + i] = (bytes.size * 8L ushr 8 * i).toByte()
    var a0 = 0x67452301
    var b0 = 0xefcdab89.toInt()
    var c0 = 0x98badcfe.toInt()
    var d0 = 0x10325476
    val words = IntArray(16)
    for (block in padded.indices step 64) {
        for (i in 0..15) words[i] = (3 downTo 0).fold(0) { word, k -> word shl 8 or (padded[block + 4 * i + k].toInt() and 0xff) }
        var a = a0
        var b = b0
        var c = c0
        var d = d0
        for (i in 0..63) {
            val f: Int
            val g: Int
            when (i / 16) {
                0 -> { f = b and c or (b.inv() and d); g = i }
                1 -> { f = d and b or (d.inv() and c); g = (5 * i + 1) % 16 }
                2 -> { f = b xor c xor d; g = (3 * i + 5) % 16 }
                else -> { f = c xor (b or d.inv()); g = 7 * i % 16 }
            }
            val sum = a + f + SINES[i] + words[g]
            a = d
            d = c
            c = b
            b += sum.rotateLeft(SHIFTS[i / 16 * 4 + i % 4])
        }
        a0 += a
        b0 += b
        c0 += c
        d0 += d
    }
    return listOf(a0, b0, c0, d0).joinToString("") { word -> (0..3).joinToString("") { (word ushr 8 * it and 0xff).toString(16).padStart(2, '0') } }
}
