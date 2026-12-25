package dev.canto

import android.content.Context
import java.io.IOException
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream

// What the shared code needs from Android.

fun studyDay(now: LocalDateTime = LocalDateTime.now()): Long = studyDay(now.toEpochSecond(ZoneOffset.UTC))

fun Deck.load(context: Context): List<Card> = context.assets.open(ASSET).bufferedReader().useLines { parse(it) }

fun Frequency.Companion.load(context: Context) = context.assets.open(ASSET).bufferedReader().useLines { parse(it) }

fun Dictionary.Companion.load(context: Context, frequency: Frequency) =
    Dictionary(context.assets.open(ASSET).use { it.readBytes() }, frequency)

/** The recording, out of the clip's bytes in the zip. */
fun Clip.unpack(data: ByteArray): ByteArray {
    // Without a zlib header the inflater wants a byte more than there is.
    val mp3 = InflaterInputStream((data + 0).inputStream(), Inflater(true)).use { it.readBytes() }
    return try { cut(mp3) } catch (e: IllegalArgumentException) { throw IOException(e) }
}
