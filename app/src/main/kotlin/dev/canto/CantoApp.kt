package dev.canto

import android.app.Application

class CantoApp : Application() {
    val database by lazy { CantoDatabase.open(this) }
}
