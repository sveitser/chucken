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

    val road by lazy {
        val speaker = Speaker(this)
        val store = SettingsStore(this)
        Road(
            MainScope(), { store.settings.first() },
            { card, lang, settings ->
                speaker.start(settings.engine)
                speaker.say(card.spoken(lang), lang, settings, if (lang == Lang.Cantonese) recordings.file(card) else null)
            },
            speaker::shutdown,
        )
    }

    /** For work that should finish after the screen is gone. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
}
