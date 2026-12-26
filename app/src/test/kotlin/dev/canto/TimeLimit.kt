package dev.canto

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

/**
 * Ends a test that hangs, saying where. JUnit's own way moves the test to another thread, and Robolectric's has to be the main one.
 * Everything that waits here can be interrupted.
 */
class TimeLimit(private val seconds: Long = 60) : TestRule {
    override fun apply(base: Statement, description: Description) = object : Statement() {
        override fun evaluate() {
            val test = Thread.currentThread()
            var hung: String? = null
            val done = CountDownLatch(1)
            val watch = thread(isDaemon = true) {
                if (done.await(seconds, TimeUnit.SECONDS)) return@thread
                hung = test.stackTrace.joinToString("\n    at ")
                test.interrupt()
            }
            val result = runCatching { base.evaluate() }
            done.countDown()
            watch.join()
            hung?.let {
                Thread.interrupted()
                throw AssertionError("${description.displayName} hung for $seconds s in $it", result.exceptionOrNull())
            }
            result.getOrThrow()
        }
    }
}
