package dev.canto.ui

import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CodeTest {
    private val link = "https://sveitser.github.io/chucken/#join=" + "aB3-".repeat(10) + "xyz"

    /** As a camera gives it: larger than the code, on any side, with rows that are longer than the picture, and the last one not. */
    @Test
    fun readsWhatAnotherDeviceShows() {
        val code = Encoder.encode(link, ErrorCorrectionLevel.M).matrix
        val (width, height, row) = Triple(640, 480, 704)
        for (turn in 0..3) {
            val picture = ByteArray(row * (height - 1) + width) { i ->
                var x = (i % row - 150) / 6
                var y = (i / row - 100) / 6
                repeat(turn) { x = y.also { y = code.width - 1 - x } }
                val inside = i % row >= 150 && i / row >= 100 && x in 0..<code.width && y in 0..<code.height
                if (inside && code.get(x, y).toInt() == 1) 40 else 200.toByte()
            }
            assertEquals(link, readCode(picture, row, width, height))
        }
        assertNull(readCode(ByteArray(row * height), row, width, height))
    }
}
