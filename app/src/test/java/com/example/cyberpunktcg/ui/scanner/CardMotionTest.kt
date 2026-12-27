package com.example.cyberpunktcg.ui.scanner

import org.junit.Assert.assertEquals
import org.junit.Test

class CardMotionTest {
    private val gate = CardMotion()
    private val card = IntArray(24*32) { if ((it / 48 + it % 24 / 4) % 2 == 0) 37 else 210 }
    private var now = 0L
    private fun feed(a: IntArray, times: Int) = (1..times).count {
        now += 60
        gate.frame(a, now)
    }

    @Test fun threeIdenticalCardsNeedTwoTransitions() {
        assertEquals(1, feed(card, 14))
        repeat(2) {
            assertEquals(0, feed(IntArray(card.size) { 115 }, 2))
            assertEquals(1, feed(card, 12))
        }
    }

    @Test fun lightNoiseOrElapsedTimeCannotAddACopy() {
        assertEquals(0, feed(IntArray(card.size), 20))
        assertEquals(1, feed(card, 10))
        now += 7000
        val shifted = IntArray(card.size) { card[it] + 35 + it % 10 }
        assertEquals(0, feed(shifted, 25))
        val wobble = IntArray(card.size) { card[(it + 1) % card.size] }
        assertEquals(0, feed(wobble, 8))
        assertEquals(0, feed(card, 500))
    }

    @Test fun focusAndContrastLossCannotRearmTheSameFace() {
        assertEquals(1, feed(card, 14))
        val soft = IntArray(card.size) { 108 + card[it] / 8 + it % 4 }
        assertEquals(0, feed(soft, 10))
        assertEquals(0, feed(card, 15))
    }

    @Test fun newFaceRequiresStability() {
        assertEquals(1, feed(card, 15))
        val other = IntArray(card.size) { 255 - card[it] }
        assertEquals(0, feed(other, 3))
        assertEquals(1, feed(other, 20))
    }
}
