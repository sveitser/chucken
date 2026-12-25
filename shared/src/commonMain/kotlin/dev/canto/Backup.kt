package dev.canto

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Everything that is yours: progress, own cards, history and settings. Android and iOS read each other's. */
data class Backup(
    val reviews: List<Review>,
    val cards: List<UserCard>,
    val answers: List<Answer>,
    /** See [Stored.values]. */
    val settings: Map<String, Any>,
) {
    fun toJson(): String = JSON.encodeToString(File(APP, VERSION, reviews, cards, answers, settings.toItems()))

    @Serializable
    private class File(
        val app: String,
        val version: Int,
        val reviews: List<Review>,
        val cards: List<UserCard>,
        val answers: List<Answer>,
        val settings: List<Item>,
    )

    @Serializable
    private class Header(val app: String, val version: Int)

    companion object {
        /** The app's first name, kept so that old and new backups can be read. */
        private const val APP = "canto"
        private const val VERSION = 1
        private val JSON = Json { encodeDefaults = true; ignoreUnknownKeys = true }

        /** Throws [IllegalArgumentException] unless [text] is a complete backup, so nothing is replaced by half of one. */
        @Throws(IllegalArgumentException::class)
        fun parse(text: String): Backup {
            val header = JSON.decodeFromString<Header>(text)
            require(header.app == APP) { "Not a Chucken backup" }
            require(header.version <= VERSION) { "Made by a newer version of Chucken" }
            val file = JSON.decodeFromString<File>(text)
            return Backup(file.reviews, file.cards, file.answers, file.settings.toValues())
        }
    }
}
