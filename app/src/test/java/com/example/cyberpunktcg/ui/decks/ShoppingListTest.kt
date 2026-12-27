package com.example.cyberpunktcg.ui.decks

import com.example.cyberpunktcg.data.local.decks.DeckCatalog
import com.example.cyberpunktcg.data.model.Deck
import com.example.cyberpunktcg.data.model.DeckItem
import com.example.cyberpunktcg.data.sample.DemoCards
import com.example.cyberpunktcg.domain.shoppingText
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ShoppingListTest {
    @get:Rule val rule = DecksTestRule()
    private val deck = Deck("a", "Deck", listOf("demo1"), listOf(DeckItem("demo2", 3)))
    private val repository = MemoryDeckRepository(DemoCards.cards)

    private fun own(vararg counts: Pair<String, Int>) {
        repository.catalog.value = DeckCatalog(DemoCards.cards, counts.toMap())
    }

    @Test
    fun addingTheSameShortageTwiceDoesNotDoubleIt() = runTest {
        own("demo2" to 1)
        val model = rule.createModel(repository)
        val missing = model.missingFor(listOf(deck))
        assertFalse(model.isListed(missing))
        repeat(2) { model.addToShopping(missing) }
        assertTrue(model.isListed(missing))
        assertEquals(mapOf("demo1" to 1, "demo2" to 2), model.shoppingRows.associate { it.card.id to it.toBuy })
        // Building two decks at once needs more copies than either deck alone.
        val both = model.missingFor(listOf(deck, deck.copy(id = "b")))
        assertFalse(model.isListed(both))
        model.addToShopping(both)
        assertEquals(mapOf("demo1" to 2, "demo2" to 5), model.shoppingRows.associate { it.card.id to it.toBuy })
    }

    @Test
    fun copiesAddedToTheCollectionLeaveTheList() = runTest {
        own()
        val model = rule.createModel(repository)
        model.addToShopping(model.missingFor(listOf(deck)))
        own("demo1" to 1, "demo2" to 2)
        assertEquals(listOf("demo2" to 1), model.shoppingRows.map { it.card.id to it.toBuy })
        own("demo1" to 1, "demo2" to 3)
        assertTrue(model.shoppingRows.isEmpty())
    }

    @Test
    fun rowsCanBeChangedRemovedAndRestored() = runTest {
        own("demo2" to 1)
        val model = rule.createModel(repository)
        model.addToShopping(model.missingFor(listOf(deck)))
        model.changeWanted("demo2", 1)
        val row = model.shoppingRows.single { it.card.id == "demo2" }
        assertEquals(3, row.toBuy)
        model.removeWanted("demo2")
        assertEquals(listOf("demo1"), model.shoppingRows.map { it.card.id })
        model.changeWanted("demo2", row.wanted)
        assertEquals(row, model.shoppingRows.single { it.card.id == "demo2" })
        model.clearWanted()
        assertTrue(model.shoppingRows.isEmpty())
    }

    @Test
    fun sharedTextListsOnlyCopiesLeftToBuy() = runTest {
        own("demo1" to 1, "demo2" to 1)
        val model = rule.createModel(repository)
        model.addToShopping(model.missingFor(listOf(deck)))
        val text = shoppingText("To buy", model.shoppingRows)
        val card = DemoCards.cards.single { it.id == "demo2" }
        assertEquals("# To buy\n\n2 ${card.name}: ${card.subtitle}", text)
    }
}
