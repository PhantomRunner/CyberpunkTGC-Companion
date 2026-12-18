package com.example.cyberpunktcg.domain

import com.example.cyberpunktcg.data.local.collection.CollectionPrinting
import com.example.cyberpunktcg.data.model.Card

private val shortNumber = Regex("[a-zA-Z]?[0-9]{1,5}[a-zA-Z]?")

internal fun String.printedNumber(): String =
    substringAfterLast('-').takeIf(shortNumber::matches)?.uppercase() ?: this

internal fun String.isCardNumber() = shortNumber.matches(this)

// A bare number finds every prefix/suffix variant, never a partial numeric match.
internal fun String.numberRank(query: String): Int {
    val label = printedNumber()
    if (label.equals(query, true)) return 0
    val digits = query.toIntOrNull() ?: return 2
    if (label.filter(Char::isDigit).toIntOrNull() != digits) return 2
    return if (label.all(Char::isDigit)) 0 else 1
}

internal fun Card.numberRankFor(query: String): Int =
    numbers.minOfOrNull { it.numberRank(query) } ?: id.numberRank(query)

internal fun List<CollectionPrinting>.searchNumbers(query: String): List<CollectionPrinting> {
    if (!query.isCardNumber()) return this
    return filter { it.printing.collectorNumber.numberRank(query) < 2 }
        .sortedBy { it.printing.collectorNumber.numberRank(query) }
}
