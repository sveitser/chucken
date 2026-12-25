package dev.canto

import kotlin.random.Random

/** The cards to play on the road. The ones you have [met] come first, mixed, then the new ones in their order. */
fun roadOrder(cards: List<Card>, met: Set<String>, random: Random = Random.Default): List<Card> {
    val (old, new) = cards.partition { it.key in met }
    return old.shuffled(random) + new
}
