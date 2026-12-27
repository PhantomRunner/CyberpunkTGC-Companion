package com.example.cyberpunktcg.domain

import com.example.cyberpunktcg.data.model.Card
import com.example.cyberpunktcg.data.model.CardColor
import com.example.cyberpunktcg.data.model.CardType
import com.example.cyberpunktcg.data.model.DeckItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeckStatisticsTest {
    private fun card(id: String, cost: Int?, type: CardType = CardType.UNIT, color: CardColor = CardColor.RED) =
        Card(id, id, type, color, cost, null, 1, "", emptyList(), "")

    @Test
    fun countsCopiesAndGroupsHighCosts() {
        val cards = listOf(card("zero", 0), card("seven", 7, CardType.GEAR), card("nine", 9, color = CardColor.BLUE))
        val result = calculateDeckStatistics(listOf(DeckItem("zero", 3), DeckItem("seven", 2), DeckItem("nine", 1)), cards)
        assertEquals(listOf(3, 0, 0, 0, 0, 0, 0, 3), result.curve)
        assertEquals(23.0 / 6, result.averageCost!!, 0.0001)
        assertEquals(mapOf(CardColor.RED to 5, CardColor.BLUE to 1), result.colors)
        assertEquals(mapOf(CardType.UNIT to 4, CardType.GEAR to 2), result.types)
    }

    @Test
    fun unknownCostsStayOutOfTheCurveAndTheAverage() {
        val cards = listOf(card("known", 4), card("unknown", null))
        val result = calculateDeckStatistics(listOf(DeckItem("known", 1), DeckItem("unknown", 3)), cards)
        assertEquals(4, result.total)
        assertEquals(1, result.curve.sum())
        assertEquals(3, result.unknownCost)
        assertEquals(4.0, result.averageCost!!, 0.0)
        assertNull(calculateDeckStatistics(listOf(DeckItem("unknown", 3)), cards).averageCost)
    }

    @Test
    fun legendsAndCardsOutsideTheCatalogDoNotCount() {
        val result = calculateDeckStatistics(
            listOf(DeckItem("legend", 1), DeckItem("gone", 2)), listOf(card("legend", 5, CardType.LEGEND)),
        )
        assertEquals(0, result.total)
        assertEquals(0, result.curve.sum())
        assertNull(result.averageCost)
    }
}
