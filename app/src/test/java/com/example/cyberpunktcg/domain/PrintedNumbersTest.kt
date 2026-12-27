package com.example.cyberpunktcg.domain

import org.junit.Assert.*
import org.junit.Test

class PrintedNumbersTest {
    @Test fun prefixSuffixAndPadding() {
        val prints = listOf("MS01-001_b-b141", "MS01-001_r-141", "MS01-014", "MS01-001")
        fun search(q: String) = prints.filter { it.numberRank(q) < 2 }
            .sortedBy { it.numberRank(q) }.map(String::printedNumber)
        assertEquals(listOf("141", "B141"), search("141"))
        assertEquals(listOf("B141"), search("b141"))
        assertEquals(listOf("014"), search("14"))
        assertEquals(1, "MS01-005A_b-b005b".numberRank("005"))
        assertEquals(2, "B005B".numberRank("B005A"))
    }
}
