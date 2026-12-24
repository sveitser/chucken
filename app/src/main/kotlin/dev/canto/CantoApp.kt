package dev.canto

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class CantoApp : Application() {
    val database by lazy { CantoDatabase.open(this) }

    /** For work that should finish after the screen is gone. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
}
