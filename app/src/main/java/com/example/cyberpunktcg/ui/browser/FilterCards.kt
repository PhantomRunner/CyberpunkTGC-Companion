package com.example.cyberpunktcg.ui.browser

import com.example.cyberpunktcg.domain.*
import com.example.cyberpunktcg.data.model.BrowsableCard
import com.example.cyberpunktcg.data.model.Card
import com.example.cyberpunktcg.data.local.collection.CardEntity

// Match the search, types and colours. An empty filter lets every value through.
internal fun <T : BrowsableCard> filterCards(
    cards: List<T>,
    state: CardBrowserState,
    matchesEdition: (T, String) -> Boolean = { _, _ -> false },
): List<T> {
    // Trim extra spaces. A blank search shows all names.
    val query = state.query.trim()
    return cards.filter { card ->
        val subtitle = when (card) {
            is Card -> card.subtitle
            is CardEntity -> card.subtitle
            else -> ""
        }
        val matchesName = if (query.isCardNumber()) {
            if (card is Card) card.numberRankFor(query) < 2 else matchesEdition(card, query)
        } else card.name.contains(query, ignoreCase = true) ||
            card.id.contains(query, ignoreCase = true) ||
            (card.name + ": " + subtitle).contains(query, ignoreCase = true) ||
            matchesEdition(card, query)
        val matchesType = state.selectedTypes.isEmpty() || card.type in state.selectedTypes
        val matchesColor = state.selectedColors.isEmpty() || card.color in state.selectedColors
        matchesName && matchesType && matchesColor
    }
}
