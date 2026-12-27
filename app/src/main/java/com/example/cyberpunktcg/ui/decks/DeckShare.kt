package com.example.cyberpunktcg.ui.decks

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.example.cyberpunktcg.R
import com.example.cyberpunktcg.data.model.Card
import com.example.cyberpunktcg.data.model.Deck
import com.example.cyberpunktcg.data.model.DeckItem
import com.example.cyberpunktcg.data.model.CardType
import com.example.cyberpunktcg.domain.fullTitle

// Send the list to Android's share menu so the player can choose where it goes.
internal fun shareDeck(context: Context, deck: Deck, findCard: (String) -> Card?) =
    shareText(context, deckShareText(deck, findCard))

internal fun shareText(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    try {
        context.startActivity(Intent.createChooser(send, null))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, R.string.deck_share_unavailable, Toast.LENGTH_SHORT).show()
    }
}

// List Legends and Main copies. Use the ID when a card name is missing.
internal fun deckShareText(deck: Deck, findCard: (String) -> Card?): String = buildString {
    appendLine("# ${deck.name}")
    fun section(label: String, rows: List<DeckItem>) {
        appendLine()
        appendLine("// $label (${rows.sumOf { it.quantity }})")
        for (row in rows) {
            val card = findCard(row.cardId)
            appendLine("${row.quantity} ${card?.fullTitle ?: "Unknown card"}")
        }
    }
    section("Legends", deck.legendIds.map { DeckItem(it, 1) })
    val groups = deck.items.groupBy { findCard(it.cardId)?.type }
    for ((type, label) in listOf(CardType.UNIT to "Units", CardType.GEAR to "Gears", CardType.PROGRAM to "Programs")) {
        groups[type]?.let { section(label, it) }
    }
    val other = groups[null].orEmpty() + groups[CardType.LEGEND].orEmpty()
    if (other.isNotEmpty()) section("Main", other)
    section("Sideboard", deck.sideboard)
}.trimEnd()
