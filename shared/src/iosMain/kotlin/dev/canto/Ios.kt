package dev.canto

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.create

// The shared code with Swift's types: text instead of lines, Data instead of ByteArray.

fun parseDeck(text: String): List<Card> = Deck.parse(text.lineSequence())

fun parseClips(text: String): List<Clip> = Clip.parse(text.lineSequence())

fun parseSnippets(text: String, words: String): List<Snippet> = Snippet.parse(text.lineSequence(), words.lineSequence())

fun parseFrequency(text: String): Frequency = Frequency.parse(text.lineSequence().filter { it.isNotEmpty() })

fun openDictionary(file: NSData, frequency: Frequency) = Dictionary(file.toByteArray(), frequency)

/** [Clip.cut], from and to Data. */
@Throws(IllegalArgumentException::class)
fun cutClip(clip: Clip, mp3: NSData): NSData = clip.cut(mp3.toByteArray()).toData()

/** [Sounds.play], from and to Data. */
fun playable(sounds: Sounds, key: String, cut: NSData): NSData = sounds.play(key, cut.toByteArray()).toData()

@OptIn(ExperimentalForeignApi::class)
private fun NSData.toByteArray(): ByteArray = bytes?.readBytes(length.toInt()) ?: ByteArray(0)

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private fun ByteArray.toData(): NSData = usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) }
