package dev.canto

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first

class CantoApp : Application() {
    val database by lazy { CantoDatabase.open(this) }

    val road by lazy {
        val speaker = Speaker(this)
        val store = SettingsStore(this)
        Road(
            MainScope(), { store.settings.first() },
            { card, lang, settings ->
                speaker.start(settings.engine)
                speaker.say(card.spoken(lang), lang, settings, card.recording.takeIf { lang == Lang.Cantonese })
            },
            speaker::shutdown,
        )
    }

    /** For work that should finish after the screen is gone. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
}
