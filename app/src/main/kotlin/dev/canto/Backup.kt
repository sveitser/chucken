package dev.canto

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Everything that is yours: progress, own cards, history and settings. */
data class Backup(
    val reviews: List<Review>,
    val cards: List<UserCard>,
    val answers: List<Answer>,
    /** Stored settings by name: Boolean, Int, Float, String or Set<String>. */
    val settings: Map<String, Any>,
) {
    fun toJson(): String = JSONObject()
        .put("app", APP)
        .put("version", VERSION)
        .put("reviews", reviews.toJson {
            put("card", it.cardKey).put("front", it.front.name).put("stability", it.stability).put("difficulty", it.difficulty)
                .put("last", it.lastDay).put("due", it.dueDay).put("introduced", it.introducedDay)
        })
        .put("cards", cards.toJson {
            put("id", it.id).put("english", it.english).put("simplified", it.simplified).put("traditional", it.traditional)
                .put("pinyin", it.pinyin).put("cantonese", it.cantonese).put("jyutping", it.jyutping)
        })
        .put("answers", answers.toJson {
            put("id", it.id).put("at", it.at).put("day", it.day).put("card", it.cardKey).put("front", it.front.name).put("knew", it.knew)
                .put("revealMillis", it.revealMillis).put("totalMillis", it.totalMillis).put("plays", it.plays).put("undone", it.undone)
        })
        .put("settings", settings.entries.sortedBy { it.key }.toJson { (name, value) ->
            put("name", name).put("type", value.typeName()).put("value", if (value is Set<*>) JSONArray(value.sortedBy { "$it" }) else "$value")
        })
        .toString()

    companion object {
        private const val APP = "canto"
        private const val VERSION = 1

        /** Throws [IllegalArgumentException] unless [text] is a complete backup, so nothing is replaced by half of one. */
        fun parse(text: String): Backup = try {
            val json = JSONObject(text)
            require(json.getString("app") == APP) { "Not a Canto backup" }
            require(json.getInt("version") <= VERSION) { "Made by a newer version of Canto" }
            Backup(
                reviews = json.list("reviews") {
                    Review(
                        getString("card"), Lang.valueOf(getString("front")), getDouble("stability"), getDouble("difficulty"),
                        getLong("last"), getLong("due"), getLong("introduced"),
                    )
                },
                cards = json.list("cards") {
                    UserCard(
                        getLong("id"), getString("english"), getString("simplified"), getString("traditional"),
                        getString("pinyin"), getString("cantonese"), getString("jyutping"),
                    )
                },
                answers = json.list("answers") {
                    Answer(
                        getLong("id"), getLong("at"), getLong("day"), getString("card"), Lang.valueOf(getString("front")), getBoolean("knew"),
                        getLong("revealMillis"), getLong("totalMillis"), getInt("plays"), getBoolean("undone"),
                    )
                },
                settings = json.list("settings") {
                    val value: Any = when (val type = getString("type")) {
                        "boolean" -> getString("value").toBooleanStrict()
                        "int" -> getString("value").toInt()
                        "float" -> getString("value").toFloat()
                        "string" -> getString("value")
                        "set" -> getJSONArray("value").let { all -> (0 until all.length()).map(all::getString).toSet() }
                        else -> throw IllegalArgumentException("Unknown setting type $type")
                    }
                    getString("name") to value
                }.toMap(),
            )
        } catch (e: JSONException) {
            throw IllegalArgumentException("Not a Canto backup", e)
        }

        private fun Any.typeName() = when (this) {
            is Boolean -> "boolean"
            is Int -> "int"
            is Float -> "float"
            is String -> "string"
            is Set<*> -> "set"
            else -> error("Cannot back up $this")
        }

        private fun <T> Collection<T>.toJson(fill: JSONObject.(T) -> Unit) = JSONArray(map { item -> JSONObject().apply { fill(item) } })

        private fun <T> JSONObject.list(name: String, read: JSONObject.() -> T): List<T> =
            getJSONArray(name).let { all -> (0 until all.length()).map { all.getJSONObject(it).read() } }
    }
}

/** The file kept up to date, and how the last write went. */
data class BackupFile(val uri: String, val savedAt: Long, val failed: Boolean)
