package com.mnemosyne.core.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EmotionTaxonomyTest {

    @Test
    fun `canonical labels resolve to themselves`() {
        EmotionTaxonomy.all.forEach { canonical ->
            assertEquals(canonical, EmotionTaxonomy.canonicalize(canonical.label))
        }
    }

    @Test
    fun `adjectives collapse onto their noun`() {
        assertEquals("tristeza", EmotionTaxonomy.canonicalize("triste")?.label)
        assertEquals("soledad", EmotionTaxonomy.canonicalize("solo")?.label)
        assertEquals("soledad", EmotionTaxonomy.canonicalize("sola")?.label)
        assertEquals("excitación", EmotionTaxonomy.canonicalize("excitado")?.label)
        assertEquals("cansancio", EmotionTaxonomy.canonicalize("cansadito")?.label)
        assertEquals("alegría", EmotionTaxonomy.canonicalize("feliz")?.label)
    }

    @Test
    fun `synonyms map to the canonical emotion`() {
        assertEquals("enojo", EmotionTaxonomy.canonicalize("rabia")?.label)
        assertEquals("ansiedad", EmotionTaxonomy.canonicalize("estrés")?.label)
        assertEquals("esperanza", EmotionTaxonomy.canonicalize("ilusión")?.label)
        assertEquals("confusión", EmotionTaxonomy.canonicalize("incertidumbre")?.label)
        assertEquals("excitación", EmotionTaxonomy.canonicalize("arrecho")?.label)
    }

    @Test
    fun `accentless typing and casing still resolve`() {
        assertEquals("alegría", EmotionTaxonomy.canonicalize("alegria")?.label)
        assertEquals("excitación", EmotionTaxonomy.canonicalize("EXCITACION")?.label)
        assertEquals("tristeza", EmotionTaxonomy.canonicalize("  Triste ")?.label)
    }

    @Test
    fun `labels outside the taxonomy are rejected`() {
        assertNull(EmotionTaxonomy.canonicalize("introspección"))
        assertNull(EmotionTaxonomy.canonicalize("ver culos"))
        assertNull(EmotionTaxonomy.canonicalize(""))
    }

    @Test
    fun `default valences have the right sign`() {
        assertTrue(EmotionTaxonomy.canonicalize("tristeza")!!.defaultValence < 0f)
        assertTrue(EmotionTaxonomy.canonicalize("placer")!!.defaultValence > 0f)
    }
}
