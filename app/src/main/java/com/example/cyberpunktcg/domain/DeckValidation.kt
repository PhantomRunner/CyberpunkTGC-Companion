package com.example.cyberpunktcg.domain

import com.example.cyberpunktcg.data.model.Card
import com.example.cyberpunktcg.data.model.CardColor
import com.example.cyberpunktcg.data.model.CardType
import com.example.cyberpunktcg.data.model.Deck
import com.example.cyberpunktcg.data.model.DeckItem

// Show one warning for a name and subtitle, even when its copies have different IDs.
internal data class CardCopyWarning(val name: String, val subtitle: String, val quantity: Int)

// Keep the RAM a card needs and the RAM the deck has so the editor can show both.
internal data class CardRamWarning(
    val cardId: String,
    val cardName: String,
    val color: CardColor,
    val requiredRam: Int,
    val availableRam: Int,
)

// Show how many copies the deck needs and how many the player owns.
internal data class CardOwnershipWarning(val cardId: String, val cardName: String, val required: Int, val owned: Int)

// Give the editor one list of checks for the current draft.
internal data class DeckValidation(
    val legendCount: Int,
    val mainCount: Int,
    val sideCount: Int,
    val ramLimits: Map<CardColor, Int?>,
    val allowedColors: Set<CardColor>,
    val colorWarnings: List<Card>,
    val duplicateLegendNames: List<String>,
    val copyWarnings: List<CardCopyWarning>,
    val legendsInMain: List<Card>,
    val ramWarnings: List<CardRamWarning>,
    val hasUnknownRam: Boolean,
    val ownershipWarnings: List<CardOwnershipWarning>,
) {
    val incompatibleIds: Set<String> get() = if (legendCount != 3) emptySet() else
        (colorWarnings.map { it.id } + ramWarnings.map { it.cardId }).toSet()
    val missingCount: Int get() = ownershipWarnings.sumOf { it.required - it.owned }
    val hasLegendCountWarning: Boolean get() = legendCount != 3
    val hasMainCountWarning: Boolean get() = mainCount !in 40..50
    val hasSideWarning get() = sideCount != 0 && sideCount != 7
    val hasWarnings: Boolean
        get() = hasLegendCountWarning || hasMainCountWarning || hasSideWarning || duplicateLegendNames.isNotEmpty() ||
            copyWarnings.isNotEmpty() || legendsInMain.isNotEmpty() || colorWarnings.isNotEmpty() || ramWarnings.isNotEmpty() ||
            hasUnknownRam || ownershipWarnings.isNotEmpty()
}

// A Main card needs a selected Legend of the same colour.
internal fun selectedLegendColors(deck: Deck, cards: List<Card>): Set<CardColor> {
    return cards.filter { it.type == CardType.LEGEND && it.id in deck.legendIds }.map { it.color }.toSet()
}

// Legends add RAM to their own colour. If one value is missing, that colour has no known total.
internal fun calculateRamLimits(legends: List<Card>): Map<CardColor, Int?> {
    return CardColor.entries.associateWith { color ->
        val matching = legends.filter { it.type == CardType.LEGEND && it.color == color }
        if (matching.any { it.ram == null }) null else matching.sumOf { requireNotNull(it.ram) }
    }
}

// Count cards with the same name and subtitle together, even if they have different IDs.
internal fun countCardCopies(items: List<DeckItem>, cards: List<Card>, card: Card): Int {
    val matchingIds = cards.filter {
        it.type != CardType.LEGEND && it.name == card.name && it.subtitle == card.subtitle
    }.map { it.id }
    return items.filter { it.cardId in matchingIds }.sumOf { it.quantity }
}

// Find problems in the current deck. The player can still save it as a draft.
internal fun validateDeck(deck: Deck, cards: List<Card>, ownedQuantities: Map<String, Int>? = null): DeckValidation {
    // Find the cards by ID before checking rules that need their stats or types.
    val cardsById = cards.associateBy { it.id }
    val legends = deck.legendIds.mapNotNull { cardsById[it] }.filter { it.type == CardType.LEGEND }
    val mainCards = deck.allItems.mapNotNull { cardsById[it.cardId] }
        .filter { it.type != CardType.LEGEND }.distinctBy { it.id }
    val limits = calculateRamLimits(legends)
    val allowedColors = selectedLegendColors(deck, cards)
    val mainCount = deck.items.filter { item ->
        val card = cardsById[item.cardId]
        card != null && card.type != CardType.LEGEND
    }.sumOf { it.quantity }
    val copyWarnings = mainCards.distinctBy { it.name to it.subtitle }.mapNotNull { card ->
        val quantity = countCardCopies(deck.allItems, cards, card)
        if (quantity > 3) CardCopyWarning(card.name, card.subtitle, quantity) else null
    }

    // Only compare RAM when both numbers are known. Show a separate warning for missing values.
    val ramWarnings = mainCards.mapNotNull { card ->
        val available = limits.getValue(card.color)
        if (card.ram != null && available != null && card.ram > available) {
            CardRamWarning(card.id, card.name, card.color, card.ram, available)
        } else null
    }
    return DeckValidation(
        legendCount = legends.size,
        mainCount = mainCount,
        sideCount = deck.sideCount,
        ramLimits = limits,
        allowedColors = allowedColors,
        colorWarnings = mainCards.filter { it.color !in allowedColors },
        duplicateLegendNames = legends.groupingBy { it.name }.eachCount().filterValues { it > 1 }.keys.toList(),
        copyWarnings = copyWarnings,
        legendsInMain = deck.allItems.mapNotNull { cardsById[it.cardId] }
            .filter { it.type == CardType.LEGEND }.distinctBy { it.id },
        ramWarnings = ramWarnings,
        hasUnknownRam = legends.any { it.ram == null } || mainCards.any { it.ram == null },
        ownershipWarnings = if (ownedQuantities == null) emptyList() else
            missingCopies(listOf(deck), cards, ownedQuantities),
    )
}

internal fun Card.fits(legends: List<Card>, limits: Map<CardColor, Int?>): Boolean {
    if (legends.size < 3) return true
    if (legends.none { it.color == color }) return false
    val available = limits[color] ?: return true
    return ram == null || ram <= available
}

internal fun missingCopies(
    decks: List<Deck>,
    cards: List<Card>,
    owned: Map<String, Int>,
): List<CardOwnershipWarning> {
    val required = linkedMapOf<String, Int>()
    for (deck in decks) {
        deck.legendIds.forEach { id -> required[id] = (required[id] ?: 0) + 1 }
        deck.allItems.forEach { item ->
            required[item.cardId] = (required[item.cardId] ?: 0) + item.quantity
        }
    }
    val byId = cards.associateBy { it.id }
    return required.mapNotNull { (id, need) ->
        val have = owned[id] ?: 0
        val card = byId[id] ?: return@mapNotNull null
        if (need <= have) null else CardOwnershipWarning(
            id, listOf(card.name, card.subtitle).filter(String::isNotBlank).joinToString(" — "), need, have,
        )
    }
}
