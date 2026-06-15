package com.mnemosyne.core.domain.usecase

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AliasNameHeuristicsTest {

    @Test
    fun `accent variants are the same person`() {
        assertTrue(AliasNameHeuristics.likelySamePerson("José", "Jose"))
        assertTrue(AliasNameHeuristics.likelySamePerson("María", "Maria"))
    }

    @Test
    fun `meaningful prefix matches Mari and Marilyn`() {
        assertTrue(AliasNameHeuristics.likelySamePerson("Mari", "Marilyn"))
        assertTrue(AliasNameHeuristics.likelySamePerson("Marilyn", "Mari"))
    }

    @Test
    fun `short prefixes do not merge`() {
        assertFalse(AliasNameHeuristics.likelySamePerson("Ana", "Anabel"))
        assertFalse(AliasNameHeuristics.likelySamePerson("Lu", "Lucía"))
    }

    @Test
    fun `spanish diminutives collapse onto the stem`() {
        assertTrue(AliasNameHeuristics.likelySamePerson("Juanito", "Juan"))
        assertTrue(AliasNameHeuristics.likelySamePerson("Carmencita", "Carmen"))
    }

    @Test
    fun `single typo on long names matches`() {
        assertTrue(AliasNameHeuristics.likelySamePerson("Marilin", "Marilyn"))
    }

    @Test
    fun `different people stay apart`() {
        assertFalse(AliasNameHeuristics.likelySamePerson("Marilyn", "Marcos"))
        assertFalse(AliasNameHeuristics.likelySamePerson("Pedro", "Pablo"))
        assertFalse(AliasNameHeuristics.likelySamePerson("Luis", "Lucas"))
    }

    @Test
    fun `blank names never match`() {
        assertFalse(AliasNameHeuristics.likelySamePerson("", "Marilyn"))
        assertFalse(AliasNameHeuristics.likelySamePerson("  ", ""))
    }
}
