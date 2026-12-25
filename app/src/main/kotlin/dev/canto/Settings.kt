package dev.canto

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class CardFont { Sans, Serif, Kai }
enum class ThemeMode { System, Light, Dark }
enum class ColorTheme { Neon, Phone, Catppuccin, RosePine, Gruvbox, Solarized }

data class Settings(
    val front: Lang = Lang.Cantonese,
    val newPerDay: Int = 10,
    val yale: Boolean = false,
    val font: CardFont = CardFont.Sans,
    val toneColors: Boolean = true,
    val traditionalMandarin: Boolean = false,
    /** What says the meaning. At least one does. */
    val english: Boolean = true,
    val mandarin: Boolean = true,
    /** Not the phone's language, so that it only changes when asked to. */
    val language: Interface = Interface.English,
    val theme: ThemeMode = ThemeMode.System,
    val colors: ColorTheme = ColorTheme.Neon,
    val autoSpeak: Boolean = true,
    val speed: Float = 0.8f,
    /** Play the deck's recordings rather than the phone's Cantonese voice. */
    val recordings: Boolean = true,
    /** The languages played on the road, at least one, and the order of all of them. */
    val roadPlays: Set<Lang> = Lang.sides.toSet(),
    val roadOrder: List<Lang> = Lang.entries,
    /** Null means the phone's preferred speech engine. */
    val engine: String? = null,
    /** Null means the best installed voice. */
    val cantoneseVoice: String? = null,
    val mandarinVoice: String? = null,
) {
    /** The languages to play on the road, in order. */
    val road get() = roadOrder.filter { it in roadPlays && speaks(it) }.ifEmpty { listOf(Lang.Cantonese) }

    /** Plays it on the road or not, unless there would be nothing left to hear. */
    fun toggleRoad(lang: Lang): Settings {
        val plays = if (lang in road) roadPlays - lang else roadPlays + lang
        return if (plays.none(::speaks)) this else copy(roadPlays = plays)
    }

    /** [order] has the languages that are on the cards. The others keep their places. */
    fun orderRoad(order: List<Lang>): Settings {
        val next = order.iterator()
        return copy(roadOrder = roadOrder.map { if (it in order) next.next() else it })
    }

    /** What is not on the cards is not spoken either. */
    fun speaks(lang: Lang) = when (lang) {
        Lang.Cantonese -> true
        Lang.Mandarin -> mandarin
        Lang.English -> english
    }

    /** English is spoken with the voice set on the phone. */
    fun voice(lang: Lang) = when (lang) {
        Lang.Cantonese -> cantoneseVoice
        Lang.Mandarin -> mandarinVoice
        Lang.English -> null
    }

    fun withVoice(lang: Lang, name: String?) =
        if (lang == Lang.Cantonese) copy(cantoneseVoice = name) else copy(mandarinVoice = name)
}

private val Context.dataStore by preferencesDataStore("settings")

class SettingsStore(private val store: DataStore<Preferences>) {
    constructor(context: Context) : this(context.dataStore)

    val settings: Flow<Settings> = store.data.map(::read)

    suspend fun update(change: (Settings) -> Settings) {
        store.edit { prefs -> write(prefs, change(read(prefs))) }
    }

    /** Cards reported as wrong, oldest first. */
    val problems: Flow<Map<String, Problem>> = store.data.map(::readProblems)

    private fun readProblems(prefs: Preferences) = prefs[PROBLEMS].orEmpty().lines().filter { it.isNotEmpty() }
        .associate { it.substringBefore(' ') to Problem.parse(it.substringAfter(' ')) }

    /** Changes the report on a card, null being none. */
    suspend fun report(key: String, change: (Problem?) -> Problem?) {
        store.edit { prefs ->
            val all = readProblems(prefs)
            val new = change(all[key])
            prefs[PROBLEMS] = (if (new == null) all - key else all + (key to new)).map { "${it.key} ${it.value}" }.joinToString("\n")
        }
    }

    suspend fun clearProblems() {
        store.edit { it.remove(PROBLEMS) }
    }

    /** Keys of the deck's cards taken out of study for good. */
    val removed: Flow<Set<String>> = store.data.map { it[REMOVED].orEmpty() }

    suspend fun setRemoved(key: String, removed: Boolean) {
        store.edit { it[REMOVED] = it[REMOVED].orEmpty().let { keys -> if (removed) keys + key else keys - key } }
    }

    /** New cards allowed on [day] after asking for more, or 0. Kept here so that a restart does not forget it. */
    suspend fun allowed(front: Lang, day: Long): Int =
        store.data.first()[ALLOWED]?.split(' ')?.takeIf { it[0] == front.name && it[1] == "$day" }?.get(2)?.toInt() ?: 0

    suspend fun allow(front: Lang, day: Long, total: Int) {
        store.edit { it[ALLOWED] = "${front.name} $day $total" }
    }

    val backupFile: Flow<BackupFile?> = store.data.map { prefs ->
        prefs[BACKUP_URI]?.let { BackupFile(it, prefs[BACKUP_SAVED] ?: 0, prefs[BACKUP_FAILED] ?: false) }
    }

    suspend fun setBackupFile(file: BackupFile?) {
        store.edit { prefs ->
            if (file == null) {
                listOf(BACKUP_URI, BACKUP_SAVED, BACKUP_FAILED).forEach { prefs.remove(it) }
            } else {
                prefs[BACKUP_URI] = file.uri
                prefs[BACKUP_SAVED] = file.savedAt
                prefs[BACKUP_FAILED] = file.failed
            }
        }
    }

    /** Everything stored except where backups go, which only means something on this phone. */
    suspend fun export(): Map<String, Any> =
        store.data.first().asMap().filterKeys { it !in PHONE_ONLY }.map { (key, value) -> key.name to value }.toMap()

    suspend fun restore(values: Map<String, Any>) {
        store.edit { prefs ->
            prefs.asMap().keys.filter { it !in PHONE_ONLY }.forEach { prefs.remove(it) }
            for ((name, value) in values) {
                when (value) {
                    is Boolean -> prefs[booleanPreferencesKey(name)] = value
                    is Int -> prefs[intPreferencesKey(name)] = value
                    is Float -> prefs[floatPreferencesKey(name)] = value
                    is String -> prefs[stringPreferencesKey(name)] = value
                    is Set<*> -> prefs[stringSetPreferencesKey(name)] = value.map { "$it" }.toSet()
                }
            }
        }
    }

    private fun read(prefs: Preferences): Settings {
        val default = Settings()
        return Settings(
            front = prefs[FRONT].toEnum(default.front),
            newPerDay = prefs[NEW_PER_DAY] ?: default.newPerDay,
            yale = prefs[YALE] ?: default.yale,
            font = prefs[FONT].toEnum(default.font),
            toneColors = prefs[TONE_COLORS] ?: default.toneColors,
            traditionalMandarin = prefs[TRADITIONAL] ?: default.traditionalMandarin,
            english = prefs[ENGLISH] ?: default.english,
            mandarin = prefs[MANDARIN] ?: default.mandarin,
            language = prefs[LANGUAGE].toEnum(default.language),
            theme = prefs[THEME].toEnum(default.theme),
            colors = prefs[COLORS].toEnum(default.colors),
            autoSpeak = prefs[AUTO_SPEAK] ?: default.autoSpeak,
            speed = prefs[SPEED] ?: default.speed,
            recordings = prefs[RECORDINGS] ?: default.recordings,
            roadPlays = prefs[ROAD_PLAYS].orEmpty().let { names -> Lang.entries.filter { it.name in names }.toSet() }.ifEmpty { default.roadPlays },
            // Up to 1.10 there was only a choice of which comes first.
            roadOrder = (prefs[ROAD_ORDER] ?: prefs[ROAD_FIRST]).orEmpty().split(",").let { names ->
                val known = names.mapNotNull { name -> Lang.entries.find { it.name == name } }
                (known + default.roadOrder).distinct()
            },
            engine = prefs[ENGINE],
            cantoneseVoice = prefs[CANTONESE_VOICE],
            mandarinVoice = prefs[MANDARIN_VOICE],
        )
    }

    private fun write(prefs: androidx.datastore.preferences.core.MutablePreferences, s: Settings) {
        fun put(key: Preferences.Key<String>, value: String?) {
            if (value == null) prefs.remove(key) else prefs[key] = value
        }
        prefs[FRONT] = s.front.name
        prefs[NEW_PER_DAY] = s.newPerDay
        prefs[YALE] = s.yale
        prefs[FONT] = s.font.name
        prefs[TONE_COLORS] = s.toneColors
        prefs[TRADITIONAL] = s.traditionalMandarin
        prefs[ENGLISH] = s.english
        prefs[MANDARIN] = s.mandarin
        prefs[LANGUAGE] = s.language.name
        prefs[THEME] = s.theme.name
        prefs[COLORS] = s.colors.name
        prefs[AUTO_SPEAK] = s.autoSpeak
        prefs[SPEED] = s.speed
        prefs[RECORDINGS] = s.recordings
        prefs[ROAD_PLAYS] = s.roadPlays.map { it.name }.toSet()
        prefs[ROAD_ORDER] = s.roadOrder.joinToString(",") { it.name }
        put(ENGINE, s.engine)
        put(CANTONESE_VOICE, s.cantoneseVoice)
        put(MANDARIN_VOICE, s.mandarinVoice)
    }

    private inline fun <reified T : Enum<T>> String?.toEnum(default: T): T =
        enumValues<T>().find { it.name == this } ?: default

    private companion object {
        val FRONT = stringPreferencesKey("front")
        val NEW_PER_DAY = intPreferencesKey("newPerDay")
        val YALE = booleanPreferencesKey("yale")
        val FONT = stringPreferencesKey("font")
        val TONE_COLORS = booleanPreferencesKey("toneColors")
        val TRADITIONAL = booleanPreferencesKey("traditionalMandarin")
        val ENGLISH = booleanPreferencesKey("english")
        val MANDARIN = booleanPreferencesKey("mandarin")
        val LANGUAGE = stringPreferencesKey("language")
        val THEME = stringPreferencesKey("theme")
        val COLORS = stringPreferencesKey("colors")
        val AUTO_SPEAK = booleanPreferencesKey("autoSpeak")
        val SPEED = floatPreferencesKey("speed")
        val RECORDINGS = booleanPreferencesKey("recordings")
        val ROAD_PLAYS = stringSetPreferencesKey("roadPlays")
        val ROAD_ORDER = stringPreferencesKey("roadOrder")
        val ROAD_FIRST = stringPreferencesKey("roadFirst")
        val ALLOWED = stringPreferencesKey("allowed")
        val PROBLEMS = stringPreferencesKey("problems")
        val REMOVED = stringSetPreferencesKey("removed")
        val BACKUP_URI = stringPreferencesKey("backupUri")
        val BACKUP_SAVED = longPreferencesKey("backupSaved")
        val BACKUP_FAILED = booleanPreferencesKey("backupFailed")
        val PHONE_ONLY = setOf<Preferences.Key<*>>(BACKUP_URI, BACKUP_SAVED, BACKUP_FAILED)
        val ENGINE = stringPreferencesKey("engine")
        val CANTONESE_VOICE = stringPreferencesKey("cantoneseVoice")
        val MANDARIN_VOICE = stringPreferencesKey("mandarinVoice")
    }
}
