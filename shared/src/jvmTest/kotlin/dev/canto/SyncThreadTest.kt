package dev.canto

import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/** A web socket talks on threads of its own, but the apps take the state only on the main thread. */
class SyncThreadTest {
    @Test
    fun tellsOnTheThreadOfItsScope() = runBlocking {
        val main = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
        val scope = CoroutineScope(main)
        val relay = FakeRelay(Random(1))
        val network = Network { _, use -> withContext(Dispatchers.Default) { relay.connect(use) } }
        val store = object : SyncStore {
            var backup = Backup(emptyList(), emptyList(), emptyList(), Stored().with(Settings()).values).upgraded()
            override suspend fun read() = backup
            override suspend fun take(old: Backup, new: Backup) = true.also { backup = new }
        }
        val threads = ConcurrentLinkedQueue<Thread>()
        val sync = withContext(main) {
            Sync(scope, store, FakeShelf(), network, System::currentTimeMillis, Dispatchers.Default, listOf("relay"), MANY, FULL) { threads += Thread.currentThread() }
                .apply { invite(); start() }
        }
        withTimeout(10.seconds) { while (withContext(main) { sync.state?.done } != true) delay(50) }
        scope.cancel()
        val home = withContext(main) { Thread.currentThread() }
        main.close()
        assertEquals(setOf(home), threads.toSet())
    }
}
