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

data class Settings(
    val front: Lang = Lang.Cantonese,
    val newPerDay: Int = 10,
    /** What to study. Your own cards are always included. */
    val kinds: Set<Kind> = setOf(Kind.Sentence, Kind.Slang),
    val yale: Boolean = false,
    val font: CardFont = CardFont.Sans,
    val traditionalMandarin: Boolean = false,
    val theme: ThemeMode = ThemeMode.System,
    val autoSpeak: Boolean = true,
    val speed: Float = 0.8f,
    /** Play the recordings that come with the deck rather than the phone's Cantonese voice. */
    val recordings: Boolean = true,
    /** Null means the phone's preferred speech engine. */
    val engine: String? = null,
    /** Null means the best installed voice. */
    val cantoneseVoice: String? = null,
    val mandarinVoice: String? = null,
) {
    fun voice(lang: Lang) = if (lang == Lang.Cantonese) cantoneseVoice else mandarinVoice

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

    /** Cards reported as wrong, with what was playing, oldest first. */
    val problems: Flow<Map<String, Source>> = store.data.map { prefs ->
        prefs[PROBLEMS].orEmpty().lines().filter { it.isNotEmpty() }
            .associate { line -> line.substringBefore(' ') to Source.valueOf(line.substringAfter(' ')) }
    }

    /** Reports a card, or takes the report back. */
    suspend fun toggleProblem(key: String, source: Source) {
        store.edit { prefs ->
            val lines = prefs[PROBLEMS].orEmpty().lines().filter { it.isNotEmpty() }
            val others = lines.filter { it.substringBefore(' ') != key }
            prefs[PROBLEMS] = (if (others.size < lines.size) others else lines + "$key $source").joinToString("\n")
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
            kinds = prefs[KINDS]?.let { names -> Kind.entries.filter { it.name in names }.toSet() } ?: default.kinds,
            yale = prefs[YALE] ?: default.yale,
            font = prefs[FONT].toEnum(default.font),
            traditionalMandarin = prefs[TRADITIONAL] ?: default.traditionalMandarin,
            theme = prefs[THEME].toEnum(default.theme),
            autoSpeak = prefs[AUTO_SPEAK] ?: default.autoSpeak,
            speed = prefs[SPEED] ?: default.speed,
            recordings = prefs[RECORDINGS] ?: default.recordings,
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
        prefs[KINDS] = s.kinds.map { it.name }.toSet()
        prefs[YALE] = s.yale
        prefs[FONT] = s.font.name
        prefs[TRADITIONAL] = s.traditionalMandarin
        prefs[THEME] = s.theme.name
        prefs[AUTO_SPEAK] = s.autoSpeak
        prefs[SPEED] = s.speed
        prefs[RECORDINGS] = s.recordings
        put(ENGINE, s.engine)
        put(CANTONESE_VOICE, s.cantoneseVoice)
        put(MANDARIN_VOICE, s.mandarinVoice)
    }

    private inline fun <reified T : Enum<T>> String?.toEnum(default: T): T =
        enumValues<T>().find { it.name == this } ?: default

    private companion object {
        val FRONT = stringPreferencesKey("front")
        val NEW_PER_DAY = intPreferencesKey("newPerDay")
        val KINDS = stringSetPreferencesKey("kinds")
        val YALE = booleanPreferencesKey("yale")
        val FONT = stringPreferencesKey("font")
        val TRADITIONAL = booleanPreferencesKey("traditionalMandarin")
        val THEME = stringPreferencesKey("theme")
        val AUTO_SPEAK = booleanPreferencesKey("autoSpeak")
        val SPEED = floatPreferencesKey("speed")
        val RECORDINGS = booleanPreferencesKey("recordings")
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
