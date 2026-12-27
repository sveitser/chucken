package dev.canto.web

import kotlin.js.Promise
import kotlinx.coroutines.await

/** Texts by name in this browser. localStorage has room for a few months of answers only. */
class Shelf private constructor(private val database: dynamic) {
    private fun texts(mode: String) = database.transaction(NAME, mode).objectStore(NAME)

    suspend fun get(name: String): String? = done(texts("readonly").get(name)).await() as? String

    /** One after the other, in the order they were asked for. */
    fun put(name: String, text: String): Promise<Any?> = done(texts("readwrite").put(text, name))

    suspend fun names(): List<String> = (done(texts("readonly").getAllKeys()).await().unsafeCast<Array<String>>()).toList()

    suspend fun remove(name: String) {
        done(texts("readwrite").delete(name)).await()
    }

    companion object {
        private const val NAME = "texts"

        private fun done(request: dynamic) = Promise<Any?> { resolve, reject ->
            request.onsuccess = { resolve(request.result) }
            request.onerror = { reject(Exception("${request.error}")) }
        }

        suspend fun open(): Shelf {
            val request = js("indexedDB.open('chucken', 1)")
            request.onupgradeneeded = { request.result.createObjectStore(NAME) }
            return Shelf(done(request).await())
        }
    }
}
