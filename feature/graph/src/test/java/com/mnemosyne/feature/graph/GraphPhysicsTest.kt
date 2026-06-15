package com.mnemosyne.feature.graph

import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GraphPhysicsTest {

    private fun body(id: String, x: Float, y: Float) = NodeBody(id = id, x = x, y = y)

    @Test
    fun `simulation converges and settles within a bounded number of steps`() {
        val sim = ForceSimulation(
            nodes = listOf(body("a", 0f, 0f), body("b", 10f, 0f), body("c", -10f, 5f)),
            edges = listOf(ForceEdge("a", "b", 0.8f), ForceEdge("a", "c", 0.5f)),
            centerId = "a",
            centerX = 0f,
            centerY = 0f,
        )

        val steps = sim.settle()

        assertTrue("expected the layout to settle", sim.isSettled)
        assertTrue("expected convergence well under the cap, was $steps", steps in 1..600)
    }

    @Test
    fun `the same graph lays out deterministically`() {
        fun run(): List<Pair<Float, Float>> {
            val seeds = ForceSimulation.seedPositions(
                ids = listOf("a", "b", "c", "d"),
                centerX = 500f,
                centerY = 500f,
                spread = 300f,
            )
            val nodes = seeds.map { (id, p) -> body(id, p.first, p.second) }
            val sim = ForceSimulation(
                nodes = nodes,
                edges = listOf(ForceEdge("a", "b", 0.6f), ForceEdge("c", "d", 0.6f)),
                centerId = null,
                centerX = 500f,
                centerY = 500f,
            )
            sim.settle()
            return sim.bodies.map { it.x to it.y }
        }

        val first = run()
        val second = run()

        assertEquals(first, second)
    }

    @Test
    fun `connected nodes end closer than unconnected nodes drift apart`() {
        // a-b are linked; c sits unlinked and should be repelled outward.
        val sim = ForceSimulation(
            nodes = listOf(body("a", 0f, 0f), body("b", 2f, 0f), body("c", 1f, 1f)),
            edges = listOf(ForceEdge("a", "b", 0.9f)),
            centerId = null,
            centerX = 0f,
            centerY = 0f,
        )

        sim.settle()

        val a = sim.body("a")!!
        val b = sim.body("b")!!
        val c = sim.body("c")!!
        val linked = hypot(a.x - b.x, a.y - b.y)
        val toC = minOf(hypot(a.x - c.x, a.y - c.y), hypot(b.x - c.x, b.y - c.y))

        assertTrue("linked pair ($linked) should be tighter than the gap to c ($toC)", linked < toC)
    }
}
