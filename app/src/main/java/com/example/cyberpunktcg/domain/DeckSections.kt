package com.example.cyberpunktcg.domain

import com.example.cyberpunktcg.data.model.Deck
import com.example.cyberpunktcg.data.model.DeckItem

internal fun Deck.section(side: Boolean) = if (side) sideboard else items

internal fun Deck.adjust(cardId: String, side: Boolean, delta: Int): Deck {
    val rows = section(side)
    val existing = rows.firstOrNull { it.cardId == cardId }
    val count = (existing?.quantity ?: 0) + delta
    val next = when {
        count <= 0 -> rows.filterNot { it.cardId == cardId }
        existing == null -> rows + DeckItem(cardId, count)
        else -> rows.map { if (it == existing) it.copy(quantity = count) else it }
    }
    return if (side) copy(sideboard = next) else copy(items = next)
}

// Move existing copies, never allocate a fourth or evict a sideboard card.
internal fun Deck.transfer(id: String, fromSide: Boolean, exchange: String? = null): Deck {
    if (section(fromSide).none { it.cardId == id }) return this
    if (exchange != null && (exchange == id || section(!fromSide).none { it.cardId == exchange })) return this
    val moved = adjust(id, fromSide, -1).adjust(id, !fromSide, 1)
    val result = if (exchange == null) moved else moved.adjust(exchange, !fromSide, -1).adjust(exchange, fromSide, 1)
    return if (result.sideCount <= 7) result else this
}
