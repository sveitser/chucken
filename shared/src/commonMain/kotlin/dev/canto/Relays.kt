package dev.canto

import io.ktor.client.plugins.websocket.webSocket
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow

/** To one relay. [incoming] ends when it hangs up. */
class Connection(val incoming: Flow<String>, val send: suspend (String) -> Unit)

fun interface Network {
    /** Hangs up when [use] is done. Throws anything if there is no connection. */
    suspend fun connect(relay: String, use: suspend (Connection) -> Unit)
}

internal class WebNetwork : Network {
    private val client by lazy(::webClient)

    override suspend fun connect(relay: String, use: suspend (Connection) -> Unit) = client.webSocket(relay) {
        use(Connection(incoming.receiveAsFlow().filterIsInstance<Frame.Text>().map { it.readText() }) { send(Frame.Text(it)) })
    }
}

/** All free, run by different people, and found to keep what a stranger sends. Devices on another version have to share some, so do not change many at once. */
internal val RELAYS = listOf("wss://nos.lol", "wss://relay.primal.net", "wss://nostr.mom", "wss://offchain.pub", "wss://relay.damus.io")
