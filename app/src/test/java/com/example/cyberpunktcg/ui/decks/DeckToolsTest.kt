package com.example.cyberpunktcg.ui.decks

import com.example.cyberpunktcg.data.model.*
import com.example.cyberpunktcg.data.sample.DemoCards
import com.example.cyberpunktcg.domain.missingCopies
import com.example.cyberpunktcg.domain.previewDeck
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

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
}
