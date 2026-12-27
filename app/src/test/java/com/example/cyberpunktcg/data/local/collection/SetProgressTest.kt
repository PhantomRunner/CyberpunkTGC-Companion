package com.example.cyberpunktcg.data.local.collection

import com.example.cyberpunktcg.data.model.CardColor
import com.example.cyberpunktcg.data.model.CardType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SetProgressTest {
    @Test
    fun oneEditionCompletesTheCardButNotItsOtherEditions() {
        val rows = listOf(printing("a1", "a", "s", 2), printing("a2", "a", "s", 0), printing("b1", "b", "s", 0))
        assertEquals(listOf(SetProgress("s", "s", 1, 2, 1, 3)), calculateSetProgress(rows))
        assertEquals(listOf("b1"), rows.missingFromSets().map { it.printing.id })
    }

    @Test
    fun owningACardInOneSetLeavesItMissingInAnother() {
        val rows = listOf(printing("retail", "a", "Night", 1), printing("beta", "a", "Beta", 0))
        assertEquals(listOf("Beta" to 0, "Night" to 1), calculateSetProgress(rows).map { it.name to it.ownedCards })
        assertEquals(listOf("beta"), rows.missingFromSets().map { it.printing.id })
    }

    @Test
    fun copiesWithoutAnEditionDoNotCountTowardsASet() {
        val row = printing("a1", "a", "s", 0).copy(unassigned = UnassignedEntity("a", 3))
        assertEquals(0, calculateSetProgress(listOf(row)).single().ownedCards)
        assertEquals(1, listOf(row).missingFromSets().size)
    }

    @Test
    fun largerSetsComeFirst() {
        val rows = listOf(printing("p", "p", "Promo", 0), printing("a", "a", "Welcome", 0), printing("b", "b", "Welcome", 0))
        assertEquals(listOf("Welcome", "Promo"), calculateSetProgress(rows).map { it.name })
    }

    @Test
    fun missingCardsAndProgressAgree() {
        val rows = listOf(printing("a1", "a", "s", 1), printing("b1", "b", "s", 1), printing("b2", "b", "s", 0))
        val progress = calculateSetProgress(rows).single()
        assertEquals(progress.totalCards, progress.ownedCards)
        assertTrue(rows.missingFromSets().isEmpty())
    }

    private fun printing(id: String, cardId: String, set: String, copies: Int) = CollectionPrinting(
        CardPrintingEntity(id, cardId, set, id, null, null, null),
        CardEntity(cardId, cardId, "", CardType.UNIT, CardColor.RED, 1, 1, 1, emptyList(), null, null),
        CardSetEntity(set, set, "en"),
        if (copies > 0) OwnedPrintingEntity(id, copies) else null,
    )
}
