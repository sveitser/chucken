package dev.canto

import kotlin.io.encoding.Base64
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

/** What relays keep, as NIP-01 says. */
@Serializable
internal data class Note(
    val id: String, val pubkey: String, /** Seconds. */ @SerialName("created_at") val at: Long, val kind: Int, val tags: List<List<String>>, val content: String, val sig: String,
) {
    /** Of a [FILE]: a later one with the same name replaces it. */
    val name get() = tags.firstOrNull { it.size > 1 && it[0] == "d" }?.get(1).orEmpty()

    companion object {
        /** NIP-78: data of an app that nobody else can use. */
        const val FILE = 30078

        /** NIP-42: only says that [pubkey] is who is asking. */
        const val AUTH = 22242
    }
}

internal val RELAY_JSON = Json { ignoreUnknownKeys = true }

/**
 * Made from the one [key] that all devices of a person have, and nobody else. No other key ever goes over the network, so there is none
 * to be worked out from what does, not even by a quantum computer: AES-256 and HMAC-SHA-256 stand up to those. Only Nostr's signature
 * does not. With a forged one somebody could replace files on a relay, but neither read them nor make any that [open] takes.
 */
internal class Keys(val key: String) {
    private val root = key.hexToByteArray()
    private val encryption = derived("encryption")
    private val names = derived("names")
    private val secret = derived("nostr")
    val author = publicKey(secret).toHexString()

    private fun derived(purpose: String) = hmacSha256(root, "chucken $purpose".encodeToByteArray())

    /** What a relay sees in place of the name of a file. */
    fun hidden(file: String) = hmacSha256(names, file.encodeToByteArray()).toHexString().take(32)

    private fun about(name: String, at: Long) = "$name $at".encodeToByteArray()

    /** For others who come with this key: that there is another one now. */
    val notices = hidden("notices")

    fun seal(file: String, text: String, at: Long, isNotice: Boolean = false): Note {
        val name = hidden(file)
        val nonce = randomBytes(NONCE)
        val content = nonce + encrypt(encryption, nonce, deflate("$file\n$text".encodeToByteArray()), about(name, at))
        return signed(Note.FILE, listOfNotNull(listOf("d", name), listOf("t", notices).takeIf { isNotice }), Base64.encode(content), at)
    }

    /** The file and what is in it, or null unless a device with this key made it, with this name at this time. */
    fun open(event: Note): Pair<String, String>? = try {
        val bytes = Base64.decode(event.content)
        decrypt(encryption, bytes.copyOf(NONCE), bytes.copyOfRange(NONCE, bytes.size), about(event.name, event.at))
            ?.let { inflate(it).decodeToString() }?.let { it.substringBefore('\n') to it.substringAfter('\n') }?.takeIf { hidden(it.first) == event.name }
    } catch (_: Throwable) {
        null
    }

    fun signed(kind: Int, tags: List<List<String>>, content: String, at: Long): Note {
        // Nothing in it needs to be escaped but in the ways that are the same everywhere.
        val all = JsonArray(listOf(JsonPrimitive(0), JsonPrimitive(author), JsonPrimitive(at), JsonPrimitive(kind), RELAY_JSON.encodeToJsonElement(TAGS, tags), JsonPrimitive(content)))
        val id = sha256("$all".encodeToByteArray())
        return Note(id.toHexString(), author, at, kind, tags, content, sign(id, secret).toHexString())
    }

    companion object {
        private const val NONCE = 12
        private val TAGS = kotlinx.serialization.serializer<List<List<String>>>()
        private val KEY = Regex("[0-9a-f]{64}")

        fun random() = randomBytes(32).toHexString()
        fun isKey(text: String) = KEY.matches(text)
    }
}
