package dev.canto

/** What a card is about. The deck and the settings know them by these names, so never change one. */
enum class Topic {
    Swearing, Arguing, Greetings, Phone, Food, Cooking, EatingOut, Shopping, Money, Work, School, Home, Family, Love,
    Feelings, Health, Looks, Time, Transport, Travel, Nature, Leisure, News;

    companion object {
        /** How many of [cards] there are for each topic, leaving out those without any. */
        fun count(cards: Collection<Card>): Map<Topic, Int> =
            entries.associateWith { topic -> cards.count { topic in it.topics } }.filterValues { it > 0 }
    }
}
