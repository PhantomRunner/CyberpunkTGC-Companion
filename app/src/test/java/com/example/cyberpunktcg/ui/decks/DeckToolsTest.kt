package com.example.cyberpunktcg.ui.decks

import com.example.cyberpunktcg.data.model.*
import com.example.cyberpunktcg.data.sample.DemoCards
import com.example.cyberpunktcg.domain.missingCopies
import com.example.cyberpunktcg.domain.previewDeck
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import com.example.cyberpunktcg.domain.transfer
import com.example.cyberpunktcg.domain.validateDeck

class DeckToolsTest {
    @get:Rule val modelRule = DecksTestRule()
    private val cards = DemoCards.cards
    private val deck = Deck("a", "Тест", listOf("demo1"), listOf(DeckItem("demo2", 2)))
    private val owned = mapOf("demo1" to 1, "demo2" to 3)

    @Test fun comparisonCountsEachPhysicalCopyOnlyOnce() {
        assertTrue(missingCopies(listOf(deck), cards, owned).isEmpty())
        val missing = missingCopies(listOf(deck, deck.copy(id = "b")), cards, owned)
        assertEquals(2, missing.size)
        assertEquals(listOf(1, 1), missing.map { it.required - it.owned })
    }

    @Test fun roundTripUsesReceivingCollectionAndCreatesSeparateDecks() = runTest {
        val model = modelRule.createModel()
        val text = deckShareText(deck, model::findCard)
        val empty = previewDeck(text, cards, emptyMap(), "Imported")
        assertTrue(empty.canSave)
        assertEquals(3, empty.checks.missingCount)
        val first = model.importDeck(text, "Imported")!!
        val second = model.importDeck(text, "Imported")!!
        assertNotEquals(first.id, second.id)
        assertEquals(deck, second.copy(id = "a"))
        assertEquals(2, model.decks.size)
    }

    @Test fun unknownReferencesAndRepeatedRowsCannotSilentlyChangeTheDeck() = runTest {
        val model = modelRule.createModel()
        val text = "2x Test 1 — test\n2 × Test 1 — test"
        assertNull(model.importDeck(text, "Imported"))
        assertNull(model.importDeck("1 × Missing [unknown]", "Imported"))
        assertTrue(model.decks.isEmpty())
        assertEquals(3, model.importDeck("1 Test 1\n2 × Test 1", "Imported")!!.mainCardCount)
    }

    @Test fun numericTitlesRoundTripAndConflictingIdentifiersRequireCorrection() {
        val named = deck.copy(name = "3 red")
        val text = deckShareText(named) { id -> cards.single { it.id == id } }
        assertEquals(named, previewDeck(text, cards, owned, "Fallback").deck.copy(id = "a"))
        assertFalse(previewDeck("1x Test 1 [demo3]", cards, owned, "Fallback").canSave)
    }

    @Test fun ambiguousSubtitleRequiresChoosingOne() {
        val alternatives = cards + cards[1].copy(id = "alt", subtitle = "other")
        val preview = previewDeck("1x Test 1", alternatives, owned, "Draft")
        assertFalse(preview.canSave)
        assertEquals(2, preview.issues.single().choices.size)
        assertTrue(previewDeck("1x Test 1 [alt]", alternatives, owned, "Draft").canSave)
    }

    @Test fun sectionsAndLimitsAreSharedWhileRowsRemainDistinct() {
        val copy = deck.copy(sideboard = listOf(DeckItem("demo2", 1)))
        val text = deckShareText(copy) { id -> cards.single { it.id == id } }
        assertFalse(text.contains("demo2"))
        val preview = previewDeck(text, cards, owned, "Fallback")
        assertTrue(preview.canSave)
        assertTrue(preview.checks.hasSideWarning)
        assertEquals(2, preview.checks.mainCount)
        assertEquals(copy, preview.deck.copy(id = "a"))
        assertTrue(missingCopies(listOf(copy), cards, owned).isEmpty())
        assertEquals(3, missingCopies(listOf(copy, copy), cards, owned).last().required - 3)
        assertFalse(previewDeck(text + "\n1 Test 1", cards, owned, "Fallback").canSave)
        assertFalse(previewDeck("// Sideboard (1)\n1 demo1", cards, owned, "Fallback").canSave)
        val legacy = previewDeck("Old\n\nLegends (1)\n1 × demo1\nMain (2)\n2 × Test 1 [demo2]", cards, owned, "x")
        assertTrue(legacy.canSave)
        assertEquals(deck.copy(id = "", name = "Old"), legacy.deck)
        assertFalse(validateDeck(deck, cards).hasSideWarning)
    }

    @Test fun fullSideboardExchangesTwoCopiesInOneOperation() {
        val base = deck.copy(items = listOf(DeckItem("a", 2), DeckItem("b", 2)),
            sideboard = listOf(DeckItem("b", 1), DeckItem("c", 3), DeckItem("d", 3)))
        assertEquals(base, base.transfer("a", false))
        assertEquals(base, base.transfer("a", false, "missing"))
        val changed = base.transfer("a", false, "b")
        assertEquals(listOf(DeckItem("a", 1), DeckItem("b", 3)), changed.items)
        assertEquals(7, changed.sideCount)
        assertEquals(4, changed.mainCardCount)
        assertFalse(validateDeck(changed, cards).hasSideWarning)
        assertEquals(3, changed.transfer("a", true).allItems.first { it.cardId == "b" }.quantity)
    }

    @Test fun changingLegendRamKeepsCopiesUntilScopedRemoval() = runTest {
        val legend = cards.first().copy(color = CardColor.YELLOW, ram = 1)
        val leaders = (1..3).map { legend.copy(id = "l$it", name = "L$it") }
        val weak = legend.copy(id = "weak", name = "Weaker", ram = 0)
        val unit = cards[1].copy(color = CardColor.YELLOW, ram = 3)
        val model = modelRule.createModel(leaders + weak + unit)
        val id = model.createDeck("Test")!!.id
        repeat(2) { model.addCard(id, unit.id) }
        model.addCard(id, unit.id, side = true)
        assertFalse(model.canAddCard(id, unit.id))
        assertFalse(model.canAddCard(id, unit.id, side = true))
        model.transfer(id, unit.id, true, null)
        assertEquals(3, model.cardQuantity(id, unit.id))
        model.transfer(id, unit.id, false, null)
        leaders.forEach { model.addLegend(id, it.id) }
        assertTrue(model.validation(id)!!.incompatibleIds.isEmpty())
        model.removeLegend(id, "l3")
        model.addLegend(id, weak.id)
        assertEquals(setOf(unit.id), model.validation(id)!!.incompatibleIds)
        assertEquals(1, model.editingDeck(id)!!.sideCount)
        assertTrue(model.selectableMainCards(id).isEmpty())
        model.removeIncompatible(id, side = true)
        assertEquals(0, model.editingDeck(id)!!.sideCount)
        assertEquals(2, model.editingDeck(id)!!.mainCardCount)
        assertTrue(model.validation(id)!!.incompatibleIds.isNotEmpty())
        model.removeIncompatible(id)
        assertTrue(model.editingDeck(id)!!.allItems.isEmpty())
        assertEquals(3, model.ownedQuantity(unit.id))
    }
}
