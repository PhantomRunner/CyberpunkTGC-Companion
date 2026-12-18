package com.example.cyberpunktcg.ui.decks

import com.example.cyberpunktcg.data.model.CardColor
import com.example.cyberpunktcg.data.model.CardType
import com.example.cyberpunktcg.data.model.DeckItem
import com.example.cyberpunktcg.data.sample.DemoCards
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.coroutines.test.runTest

class DeckColorEligibilityTest {
    @get:org.junit.Rule val modelRule = DecksTestRule()
    @Test
    fun everyMainTypeRequiresAMatchingLegendEvenWhenRamIsZero() = runTest {
        for (color in CardColor.entries) {
            val legend = DemoCards.cards[0].copy(color = color, ram = 0)
            val main = CardColor.entries.flatMap { cardColor ->
                listOf(CardType.UNIT, CardType.PROGRAM, CardType.GEAR).map { type ->
                    DemoCards.cards[1].copy(id = "$cardColor-$type", name = "$cardColor $type", color = cardColor, type = type, ram = 0)
                }
            }
            val leaders = List(3) { legend.copy(id = "L$it", name = "Legend $it") }
            val model = modelRule.createModel(leaders + main)
            val deck = model.createDeck("Colors")!!
            main.forEach { card ->
                assertTrue(model.canAddCard(deck.id, card.id))
                model.addCard(deck.id, card.id)
            }
            assertEquals(main.size, model.editingDeck(deck.id)!!.mainCardCount)
            leaders.forEach { model.addLegend(deck.id, it.id) }
            assertEquals(main.filter { it.color == color }, model.selectableMainCards(deck.id))
            model.removeIncompatible(deck.id)
            main.forEach { card ->
                assertEquals(card.color == color, model.canAddCard(deck.id, card.id))
            }
            assertEquals(main.filter { it.color == color }.map { DeckItem(it.id, 1) }, model.editingDeck(deck.id)!!.items)
            assertEquals(setOf(color), model.validation(deck.id)!!.allowedColors)
            assertTrue(model.validation(deck.id)!!.colorWarnings.isEmpty())
        }
    }

    @Test
    fun thirdLegendFiltersRamWithoutRemovingUnknownOrUnownedCards() = runTest {
        val legends = List(3) { DemoCards.cards.first().copy(id = "L$it", name = "L$it", ram = 1) }
        val over = DemoCards.cards[1].copy(color = legends.first().color, ram = 4)
        val unknown = over.copy(id = "unknown", name = "Question", ram = null)
        val valid = over.copy(id = "ok", name = "Fits", ram = 3)
        val model = modelRule.createModel(legends + listOf(over, unknown, valid))
        val id = model.createDeck("Swap")!!.id
        listOf(over, over, valid, unknown).forEach { model.addCard(id, it.id) }
        legends.forEach { model.addLegend(id, it.id) }
        assertFalse(model.canAddCard(id, over.id))
        assertEquals(2, model.cardQuantity(id, over.id))
        assertEquals(listOf(unknown, valid), model.selectableMainCards(id))
        model.removeLegend(id, "L2")
        model.removeIncompatible(id)
        assertTrue(model.canAddCard(id, over.id))
        assertEquals(2, model.cardQuantity(id, over.id))
        model.addLegend(id, "L2")
        model.removeIncompatible(id)
        assertEquals(listOf(valid.id, unknown.id), model.editingDeck(id)!!.items.map { it.cardId })
    }

    @Test
    fun incompleteLegendsAllowAllColorsWithWarnings() = runTest {
        val red = DemoCards.cards[0]
        val blue = red.copy(id = "blue-legend", name = "Blue legend", color = CardColor.BLUE)
        val model = modelRule.createModel(DemoCards.cards + blue)
        val deck = model.createDeck("Two colors")!!
        model.addLegend(deck.id, red.id)
        model.addLegend(deck.id, blue.id)
        assertEquals(setOf(CardColor.RED, CardColor.BLUE), model.validation(deck.id)!!.allowedColors)
        assertTrue(model.canAddCard(deck.id, "demo3"))
        assertTrue(model.canAddCard(deck.id, "demo5"))
        assertTrue(model.canAddCard(deck.id, "demo2"))
        model.addCard(deck.id, "demo3")
        model.addCard(deck.id, "demo5")
        model.saveDraft(deck.id)
        model.removeLegend(deck.id, blue.id)
        assertEquals(2, model.editingDeck(deck.id)!!.mainCardCount)
        assertTrue(model.canAddCard(deck.id, "demo3"))
        assertEquals(listOf("demo3"), model.validation(deck.id)!!.colorWarnings.map { it.id })
        model.addCard(deck.id, "demo3")
        assertEquals(2, model.cardQuantity(deck.id, "demo3"))
        model.discardChanges(deck.id)
        assertTrue(model.validation(deck.id)!!.colorWarnings.isEmpty())
        model.removeLegend(deck.id, blue.id)
        model.removeCard(deck.id, "demo3")
        assertEquals(0, model.cardQuantity(deck.id, "demo3"))
        assertTrue(model.validation(deck.id)!!.colorWarnings.isEmpty())
        assertTrue(model.saveDraft(deck.id))
    }
}
