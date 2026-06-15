package com.mnemosyne.core.data.ai

import kotlin.math.abs
import kotlin.math.sqrt
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HashedProjectionTextEmbedderTest {

    private val embedder = HashedProjectionTextEmbedder()

    @Test
    fun `vectors are deterministic and L2 normalized`() = runTest {
        val text = "Hoy entrené en el gimnasio con Marilyn y me sentí feliz"
        val first = embedder.embed(text)
        val second = embedder.embed(text)

        assertEquals(embedder.dimensions, first.size)
        assertTrue(first.contentEquals(second))

        val norm = sqrt(first.sumOf { (it * it).toDouble() })
        assertTrue("norm was $norm", abs(norm - 1.0) < 1e-4)
    }

    @Test
    fun `related texts are closer than unrelated texts`() = runTest {
        val gymA = embedder.embed("Fui al gimnasio y entrené piernas, me sentí cansado pero feliz")
        val gymB = embedder.embed("Hoy entrené en el gimnasio otra vez, ejercicio de piernas")
        val cooking = embedder.embed("Cociné espaguetis con salsa de tomate para la cena de mi familia")

        val related = cosine(gymA, gymB)
        val unrelated = cosine(gymA, cooking)
        assertTrue("related=$related unrelated=$unrelated", related > unrelated)
        assertTrue("related=$related", related > 0.2f)
    }

    @Test
    fun `blank or stopword-only text yields a zero vector`() = runTest {
        assertTrue(embedder.embed("   ").all { it == 0f })
        assertTrue(embedder.embed("el la de en y").all { it == 0f })
    }

    private fun cosine(a: FloatArray, b: FloatArray): Float {
        var dot = 0f
        for (i in a.indices) dot += a[i] * b[i]
        return dot
    }
}
