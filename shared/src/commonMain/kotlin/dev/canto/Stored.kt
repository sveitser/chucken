package dev.canto

import kotlin.time.Clock
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

/** Everything kept by name, each a Boolean, Int, Float, String or Set<String>: settings, reports and removed cards. */
data class Stored(val values: Map<String, Any> = emptyMap()) {
    private fun with(vararg changes: Pair<String, Any?>) = Stored(
        values.toMutableMap().apply { for ((name, value) in changes) if (value == null) remove(name) else put(name, value) }
    )

    val settings: Settings
        get() {
            val default = Settings()
            return Settings(
                front = enum("front", default.front),
                newPerDay = values["newPerDay"] as? Int ?: default.newPerDay,
                topic = Topic.entries.find { it.name == values["topic"] },
                soundAfter = (values["soundAfter"] as? Int)?.coerceIn(0, Settings.NEVER) ?: default.soundAfter,
                mixTones = values["mixTones"] as? Boolean ?: default.mixTones,
                fourTones = values["fourTones"] as? Boolean ?: default.fourTones,
                // Up to 1.24 there were only two.
                drill = enum("drill", if (values["listening"] == true) Drill.Sounds else default.drill),
                // It was only the syllable before at first.
                wholeWord = values["withBefore"] as? Boolean ?: default.wholeWord,
                toneSeconds = (values["toneSeconds"] as? Number)?.toFloat() ?: default.toneSeconds,
                yale = values["yale"] as? Boolean ?: default.yale,
                font = enum("font", default.font),
                toneColors = values["toneColors"] as? Boolean ?: default.toneColors,
                traditionalMandarin = values["traditionalMandarin"] as? Boolean ?: default.traditionalMandarin,
                english = values["english"] as? Boolean ?: default.english,
                mandarin = values["mandarin"] as? Boolean ?: default.mandarin,
                language = enum("language", default.language),
                theme = enum("theme", default.theme),
                colors = enum("colors", default.colors),
                autoSpeak = values["autoSpeak"] as? Boolean ?: default.autoSpeak,
                speed = (values["speed"] as? Number)?.toFloat() ?: default.speed,
                recordings = values["recordings"] as? Boolean ?: default.recordings,
                roadPlays = strings("roadPlays").let { names -> Lang.entries.filter { it.name in names }.toSet() }.ifEmpty { default.roadPlays },
                // Up to 1.10 there was only a choice of which comes first.
                roadOrder = ((values["roadOrder"] ?: values["roadFirst"]) as? String).orEmpty().split(",").let { names ->
                    (names.mapNotNull { name -> Lang.entries.find { it.name == name } } + default.roadOrder).distinct()
                },
                engine = values["engine"] as? String,
                cantoneseVoice = values["cantoneseVoice"] as? String,
                mandarinVoice = values["mandarinVoice"] as? String,
            )
        }

    fun with(settings: Settings): Stored = with(
        "front" to settings.front.name,
        "newPerDay" to settings.newPerDay,
        "topic" to settings.topic?.name,
        "soundAfter" to settings.soundAfter,
        "mixTones" to settings.mixTones,
        "fourTones" to settings.fourTones,
        "drill" to settings.drill.name,
        "withBefore" to settings.wholeWord,
        "toneSeconds" to settings.toneSeconds,
        "yale" to settings.yale,
        "font" to settings.font.name,
        "toneColors" to settings.toneColors,
        "traditionalMandarin" to settings.traditionalMandarin,
        "english" to settings.english,
        "mandarin" to settings.mandarin,
        "language" to settings.language.name,
        "theme" to settings.theme.name,
        "colors" to settings.colors.name,
        "autoSpeak" to settings.autoSpeak,
        "speed" to settings.speed,
        "recordings" to settings.recordings,
        "roadPlays" to settings.roadPlays.map { it.name }.toSet(),
        "roadOrder" to settings.roadOrder.joinToString(",") { it.name },
        "engine" to settings.engine,
        "cantoneseVoice" to settings.cantoneseVoice,
        "mandarinVoice" to settings.mandarinVoice,
    )

    /** Cards reported as wrong, oldest first. */
    val problems: Map<String, Problem>
        get() = (values["problems"] as? String).orEmpty().lines().filter { it.isNotEmpty() }
            .associate { it.substringBefore(' ') to Problem.parse(it.substringAfter(' ')) }

    /** With this report on a card, null being none. */
    fun report(key: String, problem: Problem?): Stored =
        with("problems" to (if (problem == null) problems - key else problems + (key to problem)).map { "${it.key} ${it.value}" }.joinToString("\n"))

    fun clearProblems(): Stored = with("problems" to null)

    /** Keys of the deck's cards taken out of study for good. */
    val removed: Set<String> get() = strings("removed")

    fun setRemoved(key: String, removed: Boolean): Stored = setRemoved(key, removed, now())

    internal fun setRemoved(key: String, removed: Boolean, now: Long): Stored =
        with(if (removed) this.removed + key else this.removed - key, removedTimes.touched(key, now), cardTimes)

    // What merging with other devices needs, see Merge.kt.

    /** Progress from before answers were logged, or null if nobody has looked yet. */
    internal val bases: List<Base>? get() = (values["bases"] as? String)?.let { Json.decodeFromString(it) }

    internal fun with(bases: List<Base>) = with("bases" to Json.encodeToString(bases))

    /** When cards were last removed or put back. */
    internal val removedTimes: Map<String, Long> get() = times("removedTimes")

    /** When your own cards were last saved or deleted. */
    internal val cardTimes: Map<String, Long> get() = times("cardTimes")

    /** To call when a card of your own is saved or deleted. */
    fun touch(key: String): Stored = touch(key, now())

    internal fun touch(key: String, now: Long) = with(removed, removedTimes, cardTimes.touched(key, now))

    internal fun with(removed: Set<String>, removedTimes: Map<String, Long>, cardTimes: Map<String, Long>) =
        with("removed" to removed, "removedTimes" to removedTimes.toText(), "cardTimes" to cardTimes.toText())

    /** With the keys of cards changed. */
    internal fun renamed(new: (String) -> String): Stored {
        val stored = with(removed.map(new).toSet(), removedTimes.mapKeys { new(it.key) }, cardTimes.mapKeys { new(it.key) })
        return if ("problems" !in values) stored else stored.with("problems" to problems.map { "${new(it.key)} ${it.value}" }.joinToString("\n"))
    }

    /** Always later than the change before it, however wrong the clocks of your devices are. */
    private fun Map<String, Long>.touched(key: String, now: Long) = this + (key to maxOf(now, (this[key] ?: 0) + 1))

    private fun now() = Clock.System.now().toEpochMilliseconds()

    private fun times(name: String) = (values[name] as? String).orEmpty().lines().filter { it.isNotEmpty() }
        .associate { it.substringBefore(' ') to it.substringAfter(' ').toLong() }

    private fun Map<String, Long>.toText() = entries.sortedBy { it.key }.joinToString("\n") { "${it.key} ${it.value}" }.ifEmpty { null }

    /** New cards allowed on [day] after asking for more, or 0. Kept here so that a restart does not forget it. */
    fun allowed(front: Lang, day: Long): Int =
        (values["allowed"] as? String)?.split(' ')?.takeIf { it[0] == front.name && it[1] == "$day" }?.get(2)?.toInt() ?: 0

    fun allow(front: Lang, day: Long, total: Int): Stored = with("allowed" to "${front.name} $day $total")

    private fun strings(name: String) = (values[name] as? Set<*>).orEmpty().map { "$it" }.toSet()

    private inline fun <reified T : Enum<T>> enum(name: String, default: T): T =
        enumValues<T>().find { it.name == values[name] } ?: default

    fun toJson(): String = Json.encodeToString(values.toItems())

    companion object {
        /** Reads what [toJson] wrote. */
        @Throws(IllegalArgumentException::class)
        fun parse(json: String) = Stored(Json.decodeFromString<List<Item>>(json).toValues())
    }
}

/** One value with its type, which JSON alone would lose. */
@Serializable
internal class Item(val name: String, val type: String, val value: JsonElement)

internal fun Map<String, Any>.toItems() = entries.sortedBy { it.key }.map { (name, value) ->
    val type = when (value) {
        is Boolean -> "boolean"
        // In a browser every number is both an Int and a Float.
        is Int -> if (value.toDouble() % 1 == 0.0) "int" else "float"
        is Float -> "float"
        is String -> "string"
        is Set<*> -> "set"
        else -> error("Cannot store $value")
    }
    Item(name, type, if (value is Set<*>) JsonArray(value.map { "$it" }.sorted().map(::JsonPrimitive)) else JsonPrimitive("$value"))
}

internal fun List<Item>.toValues(): Map<String, Any> = associate { item ->
    val text by lazy { item.value.jsonPrimitive.content }
    item.name to when (item.type) {
        "boolean" -> text.toBooleanStrict()
        "int" -> text.toInt()
        "float" -> text.toFloat()
        "string" -> text
        "set" -> item.value.jsonArray.map { it.jsonPrimitive.content }.toSet()
        else -> throw SerializationException("Unknown type ${item.type}")
    }
}
