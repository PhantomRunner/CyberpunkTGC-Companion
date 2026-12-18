package com.example.cyberpunktcg.domain

import com.example.cyberpunktcg.data.model.Card
import com.example.cyberpunktcg.data.model.CardType
import com.example.cyberpunktcg.data.model.Deck
import java.util.UUID

internal enum class ScanTarget { STASH, NEW, MAIN, SIDE }
internal enum class StockMode { UNCHANGED, MISSING, ALL }

internal data class ScanLine(
    val cardId: String? = null,
    val printingId: String? = null,
    val quantity: Int = 1,
    val suggestions: List<String> = emptyList(),
    val photo: String? = null,
    val key: String = UUID.randomUUID().toString(),
)

internal data class ScanStack(
    val target: ScanTarget,
    val deckId: String? = null,
    val name: String = "",
    val lines: List<ScanLine> = emptyList(),
    val mode: StockMode = StockMode.UNCHANGED,
    val token: String = UUID.randomUUID().toString(),
    val draft: Deck? = null,
    val saved: Deck? = null,
)

// A snapshot can outlive an explicit discard in the editor. Only restore it by request,
// and only when neither the saved deck nor the live editor has changed underneath it.
internal fun ScanStack.recoverableDraft(savedNow: Deck?, editor: Deck?): Deck? =
    draft?.takeIf { it.id == deckId && savedNow != null && savedNow == saved && editor == savedNow && it != editor }

internal data class ScanPlan(
    val deck: Deck?,
    val accepted: Map<String, Int>,
    val incompatible: Set<String>,
    val stock: List<ScanLine>,
) {
    val added get() = accepted.values.sum()
    val stocked get() = stock.sumOf { it.quantity }
}

// Entries are keyed by scan, not card, so one uncertain photo or extra copy can be corrected.
internal fun ScanStack.plan(cards: List<Card>, owned: Map<String, Int>, source: Deck? = null): ScanPlan {
    val lookup = cards.associateBy { it.id }
    val known = lines.filter { it.cardId != null && it.cardId in lookup }
    if (target == ScanTarget.STASH) return ScanPlan(null, emptyMap(), emptySet(), known)
    var deck = if (target == ScanTarget.NEW) Deck(token, name.trim()) else requireNotNull(source)
    val side = target == ScanTarget.SIDE
    val accepted = mutableMapOf<String, Int>()
    val blocked = mutableSetOf<String>()
    // Resolve legends first so the physical order of the stack does not change eligibility.
    val (leaders, rest) = known.partition { lookup[it.cardId]?.type == CardType.LEGEND }
    if (!side) {
        for (row in leaders) {
            val legend = lookup.getValue(row.cardId!!)
            if (deck.legendIds.size >= 3 || deck.legendIds.any { lookup[it]?.name == legend.name }) continue
            deck = deck.copy(legendIds = deck.legendIds + legend.id)
            accepted[row.key] = 1
        }
    }
    val legends = deck.legendIds.mapNotNull(lookup::get)
    val limits = calculateRamLimits(legends)
    for (row in rest) {
        val card = lookup.getValue(row.cardId!!)
        if (!card.fits(legends, limits)) {
            blocked.add(row.key)
            continue
        }
        val room = 3 - countCardCopies(deck.allItems, cards, card)
        val count = minOf(room, row.quantity, if (side) 7 - deck.sideCount else row.quantity)
        if (count > 0) {
            deck = deck.adjust(card.id, side, count)
            accepted[row.key] = count
        }
    }
    val stock = when (mode) {
        StockMode.UNCHANGED -> emptyList()
        StockMode.ALL -> known
        StockMode.MISSING -> {
            val need = deck.legendIds.groupingBy { it }.eachCount().toMutableMap()
            deck.allItems.forEach { need[it.cardId] = (need[it.cardId] ?: 0) + it.quantity }
            val missing = need.mapValues { (id, count) -> count - (owned[id] ?: 0) }.toMutableMap()
            // Prefer a confirmed edition when multiple scanned copies can cover a shortage.
            known.sortedBy { it.printingId == null }.mapNotNull { row ->
                val id = row.cardId!!
                val count = minOf(missing[id] ?: 0, row.quantity)
                if (count <= 0) return@mapNotNull null
                missing[id] = missing.getValue(id) - count
                row.copy(quantity = count)
            }
        }
    }
    return ScanPlan(deck, accepted, blocked, stock)
}
