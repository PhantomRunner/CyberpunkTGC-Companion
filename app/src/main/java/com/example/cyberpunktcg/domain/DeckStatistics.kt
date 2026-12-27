package com.example.cyberpunktcg.domain

import com.example.cyberpunktcg.data.model.Card
import com.example.cyberpunktcg.data.model.CardColor
import com.example.cyberpunktcg.data.model.CardType
import com.example.cyberpunktcg.data.model.DeckItem

// The last column of the cost curve also holds every higher cost.
internal const val LAST_CURVE_COST = 7

internal data class DeckStatistics(
    val total: Int,
    // Copies for each cost from zero to LAST_CURVE_COST.
    val curve: List<Int>,
    val unknownCost: Int,
    // Null when no card has a known cost.
    val averageCost: Double?,
    val colors: Map<CardColor, Int>,
    val types: Map<CardType, Int>,
)

// Count copies, not different cards. Legends stay out because they are not drawn from the deck.
internal fun calculateDeckStatistics(items: List<DeckItem>, cards: List<Card>): DeckStatistics {
    val byId = cards.associateBy { it.id }
    val rows = items.mapNotNull { item ->
        byId[item.cardId]?.takeIf { it.type != CardType.LEGEND }?.let { it to item.quantity }
    }
    fun count(matches: (Card) -> Boolean) = rows.filter { matches(it.first) }.sumOf { it.second }
    val total = count { true }
    val unknown = count { it.cost == null }
    return DeckStatistics(
        total = total,
        curve = List(LAST_CURVE_COST + 1) { cost ->
            count { card -> card.cost?.coerceAtMost(LAST_CURVE_COST) == cost }
        },
        unknownCost = unknown,
        averageCost = if (total == unknown) null else
            rows.sumOf { (card, copies) -> (card.cost ?: 0) * copies }.toDouble() / (total - unknown),
        colors = CardColor.entries.associateWith { color -> count { it.color == color } }.filterValues { it > 0 },
        types = CardType.entries.associateWith { type -> count { it.type == type } }.filterValues { it > 0 },
    )
}
