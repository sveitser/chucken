package dev.canto

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first

class CantoApp : Application() {
    val database by lazy { CantoDatabase.open(this) }

    val recordings by lazy { Recordings.open(this, scope) }

    private val store by lazy { SettingsStore(this) }

    val progress by lazy { Progress(database.dao(), store, MainScope()) }

    val sync by lazy { PhoneSync(this, progress, MainScope()) }

    val road by lazy {
        val speaker = Speaker(this)
        Road(
            MainScope(), { store.settings.first() },
            { card, lang, settings ->
                speaker.start(settings.engine)
                speaker.say(card.spoken(lang), lang, settings, if (lang == Lang.Cantonese) recordings.sound(card) else null)
            },
            speaker::shutdown,
        )
    }

    /** For work that should finish after the screen is gone. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
}
