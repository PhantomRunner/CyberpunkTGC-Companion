package com.example.cyberpunktcg.domain

import com.example.cyberpunktcg.data.model.Card

// Store how many copies the player wants to own. The list then shrinks by itself as copies are
// scanned or added by hand.
internal data class ShoppingRow(val card: Card, val wanted: Int, val owned: Int) {
    val toBuy: Int get() = wanted - owned
}

internal fun shoppingRows(
    wanted: Map<String, Int>,
    cards: List<Card>,
    owned: Map<String, Int>,
): List<ShoppingRow> = cards.mapNotNull { card ->
    val target = wanted[card.id] ?: return@mapNotNull null
    ShoppingRow(card, target, owned[card.id] ?: 0).takeIf { it.toBuy > 0 }
}.sortedWith(
    compareBy<ShoppingRow, String>(String.CASE_INSENSITIVE_ORDER) { it.card.name }
        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.card.subtitle }.thenBy { it.card.id },
)

// Use the same "count name" lines as a shared deck, so shops and friends can read either.
internal fun shoppingText(title: String, rows: List<ShoppingRow>): String = buildString {
    appendLine("# $title")
    appendLine()
    rows.forEach { appendLine("${it.toBuy} ${it.card.fullTitle}") }
}.trimEnd()

internal val Card.fullTitle: String
    get() = listOf(name, subtitle).filter(String::isNotBlank).joinToString(": ")
