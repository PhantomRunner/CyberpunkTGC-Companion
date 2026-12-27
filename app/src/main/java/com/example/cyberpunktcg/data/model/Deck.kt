package com.example.cyberpunktcg.data.model

// A deck keeps card IDs. The editor uses them to find the details when it shows the deck.
data class Deck(
    val id: String,
    val name: String,
    val legendIds: List<String> = emptyList(),
    val items: List<DeckItem> = emptyList(),
    val sideboard: List<DeckItem> = emptyList(),
) {
    val allItems get() = items + sideboard
    val sideCount get() = sideboard.sumOf { it.quantity }

    // Three copies of one card take three slots in Main.
    val mainCardCount: Int
        get() = items.sumOf { it.quantity }
}
