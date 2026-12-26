package dev.canto

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** The file kept up to date, and how the last write went. */
data class BackupFile(val uri: String, val savedAt: Long, val failed: Boolean)

private val Context.dataStore by preferencesDataStore("settings")

/** Keeps [Stored] on the phone, and next to it where backups go, which only means something on this phone. */
class SettingsStore(private val store: DataStore<Preferences>) {
    constructor(context: Context) : this(context.dataStore)

    private val stored: Flow<Stored> = store.data.map(::read)
    val settings: Flow<Settings> = stored.map { it.settings }
    val problems: Flow<Map<String, Problem>> = stored.map { it.problems }
    val removed: Flow<Set<String>> = stored.map { it.removed }

    suspend fun update(change: (Settings) -> Settings) = edit { it.with(change(it.settings)) }

    /** Changes the report on a card, null being none. */
    suspend fun report(key: String, change: (Problem?) -> Problem?) = edit { it.report(key, change(it.problems[key])) }

    suspend fun clearProblems() = edit { it.clearProblems() }

    suspend fun setRemoved(key: String, removed: Boolean) = edit { it.setRemoved(key, removed) }

    /** A card of your own is saved or deleted. */
    suspend fun touch(key: String) = edit { it.touch(key) }

    suspend fun allowed(front: Lang, day: Long): Int = stored.first().allowed(front, day)

    suspend fun allow(front: Lang, day: Long, total: Int) = edit { it.allow(front, day, total) }

    val backupFile: Flow<BackupFile?> = store.data.map { prefs ->
        prefs[BACKUP_URI]?.let { BackupFile(it, prefs[BACKUP_SAVED] ?: 0, prefs[BACKUP_FAILED] ?: false) }
    }

    suspend fun setBackupFile(file: BackupFile?) {
        store.edit { prefs ->
            if (file == null) {
                PHONE_ONLY.forEach { prefs.remove(it) }
            } else {
                prefs[BACKUP_URI] = file.uri
                prefs[BACKUP_SAVED] = file.savedAt
                prefs[BACKUP_FAILED] = file.failed
            }
        }
    }

    suspend fun isUpgraded() = stored.first().isUpgraded

    suspend fun export(): Map<String, Any> = stored.first().values

    /** Stores what differs between the two, leaving alone what else was changed since [before]. */
    suspend fun change(before: Map<String, Any>, after: Map<String, Any>) = edit { now ->
        Stored(buildMap {
            for (name in now.values.keys + after.keys) (if (before[name] == after[name]) now.values[name] else after[name])?.let { put(name, it) }
        })
    }

    private fun read(prefs: Preferences) =
        Stored(prefs.asMap().filterKeys { it !in PHONE_ONLY }.map { (key, value) -> key.name to value }.toMap())

    /** An edit runs on the thread it is asked from, and others wait for it. Not the main one, which may itself be waiting. */
    private suspend fun edit(change: (Stored) -> Stored) = withContext(Dispatchers.Default) {
        store.edit { prefs ->
            val new = change(read(prefs))
            prefs.asMap().keys.filter { it !in PHONE_ONLY }.forEach { prefs.remove(it) }
            for ((name, value) in new.values) prefs.put(name, value)
        }
        Unit
    }

    private fun MutablePreferences.put(name: String, value: Any) {
        when (value) {
            is Boolean -> this[booleanPreferencesKey(name)] = value
            is Int -> this[intPreferencesKey(name)] = value
            is Float -> this[floatPreferencesKey(name)] = value
            is String -> this[stringPreferencesKey(name)] = value
            is Set<*> -> this[stringSetPreferencesKey(name)] = value.map { "$it" }.toSet()
        }
    }

    private companion object {
        val BACKUP_URI = stringPreferencesKey("backupUri")
        val BACKUP_SAVED = longPreferencesKey("backupSaved")
        val BACKUP_FAILED = booleanPreferencesKey("backupFailed")
        val PHONE_ONLY = setOf<Preferences.Key<*>>(BACKUP_URI, BACKUP_SAVED, BACKUP_FAILED)
    }
}
