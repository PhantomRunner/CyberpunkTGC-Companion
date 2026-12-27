package com.example.cyberpunktcg.domain

import com.example.cyberpunktcg.data.model.*
import com.example.cyberpunktcg.data.sample.DemoCards
import org.junit.Assert.*
import org.junit.Test

class ScanStackTest {
    private val cards = DemoCards.cards
    private val held = mapOf("demo2" to 2)
    private val batch = ScanStack(ScanTarget.NEW, name = "Stack",
        lines = listOf(ScanLine("demo2", quantity = 4), ScanLine()))

    @Test fun overLimitAndUnrecognizedCopiesDoNotIncreaseDemand() {
        for ((mode, result) in StockMode.entries.zip(listOf(0, 1, 4))) {
            val plan = batch.copy(mode = mode).plan(cards, held)
            assertEquals(3, plan.added)
            assertEquals(3, plan.deck!!.mainCardCount)
            assertEquals(result, plan.stocked)
        }
        assertEquals(4, batch.copy(target = ScanTarget.STASH).plan(cards, held).stocked)
    }

    @Test fun missingUsesBothSectionsAndDoesNotEvictAFullSideboard() {
        val existing = Deck("a", "Deck", items = listOf(DeckItem("demo2", 2)))
        val stack = batch.copy(target = ScanTarget.SIDE, deckId = existing.id, mode = StockMode.MISSING)
        val plan = stack.plan(cards, held, existing)
        assertEquals(1, plan.stocked)
        assertEquals(1, plan.deck!!.sideCount)
        val full = existing.copy(sideboard = listOf(DeckItem("a", 3), DeckItem("b", 3), DeckItem("c", 1)))
        assertEquals(full, stack.plan(cards, held, full).deck)
        assertEquals(0, stack.plan(cards, held, full).stocked)
        assertEquals(0, stack.copy(lines = listOf(ScanLine("demo1"))).plan(cards, held, existing).added)
    }

    @Test fun archivedDraftDoesNotReplaceNewerEditsOrRecreateADeletedDeck() {
        val saved = Deck("a", "Saved")
        val draft = saved.copy(items = listOf(DeckItem("demo2", 1)))
        val newer = saved.copy(name = "Updated")
        val session = batch.copy(target = ScanTarget.MAIN, deckId = saved.id, saved = saved, draft = draft)
        assertEquals(draft, session.recoverableDraft(saved, saved))
        assertNull(session.recoverableDraft(saved, newer))
        assertNull(session.recoverableDraft(newer, newer))
        assertNull(session.recoverableDraft(null, null))
        assertEquals("Updated", session.plan(cards, held, newer).deck!!.name)
        assertEquals(3, session.plan(cards, held, saved).added)
        assertEquals(2, session.plan(cards, held, draft).added)
    }
}
