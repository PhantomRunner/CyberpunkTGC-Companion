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

// Put removed copies back in their old row, so an undone removal leaves no change to save.
internal fun Deck.restore(cardId: String, side: Boolean, count: Int, index: Int): Deck {
    val rows = section(side)
    val copies = if (side) count.coerceAtMost(7 - sideCount) else count
    if (copies <= 0) return this
    if (rows.any { it.cardId == cardId }) return adjust(cardId, side, copies)
    val next = rows.toMutableList().apply { add(index.coerceIn(0, size), DeckItem(cardId, copies)) }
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
