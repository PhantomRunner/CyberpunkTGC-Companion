package com.example.cyberpunktcg.data.local.collection

// Show how much of one set the user has. Cards are the main count, editions are the extra one.
internal data class SetProgress(
    val id: String,
    val name: String,
    val ownedCards: Int,
    val totalCards: Int,
    val ownedEditions: Int,
    val totalEditions: Int,
)

// A card counts once any of its editions from the same set is owned. Copies without an edition
// do not count, because their set is still unknown.
internal fun calculateSetProgress(printings: List<CollectionPrinting>): List<SetProgress> =
    printings.groupBy { it.cardSet.id }.values.map { editions ->
        val owned = editions.filter { it.quantity > 0 }
        SetProgress(
            id = editions.first().cardSet.id,
            name = editions.first().cardSet.name,
            ownedCards = owned.distinctBy { it.card.id }.size,
            totalCards = editions.distinctBy { it.card.id }.size,
            ownedEditions = owned.size,
            totalEditions = editions.size,
        )
    }.sortedWith(
        // Put the main sets above small promo sets.
        compareByDescending(SetProgress::totalCards).thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }.thenBy { it.id },
    )

// Use the same rule as the progress bar, so both agree on what is still missing.
internal fun List<CollectionPrinting>.missingFromSets(): List<CollectionPrinting> {
    val owned = filter { it.quantity > 0 }.map { it.cardSet.id to it.card.id }.toSet()
    return filter { (it.cardSet.id to it.card.id) !in owned }
}
