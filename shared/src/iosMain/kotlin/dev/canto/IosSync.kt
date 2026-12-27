package dev.canto

import kotlin.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope

/** [Sync] as Swift can make it. */
fun makeSync(store: SyncStore, shelf: SyncShelf, onState: (SyncState?) -> Unit) =
    Sync(MainScope(), store, shelf, { Clock.System.now().toEpochMilliseconds() }, Dispatchers.Default, onState = onState)
