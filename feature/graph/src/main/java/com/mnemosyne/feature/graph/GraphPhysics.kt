package com.mnemosyne.feature.graph

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Force-directed layout engine for the life graph. Pure Kotlin (no Compose, no
 * Android) so it can be unit-tested and reasoned about in isolation. With the
 * graph capped at ~40 nodes the all-pairs repulsion is O(n²) ≈ 1600 ops/frame,
 * cheap enough that no Barnes–Hut quadtree is needed.
 *
 * The simulation mirrors d3-force semantics: an [alpha] "temperature" starts hot
 * and decays toward zero each [step], scaling all motion so the graph settles to
 * a stable layout and then stops. Dragging or a new snapshot [reheat]s it.
 */

/** A node's mutable physics body. Coordinates are in canvas pixels. */
class NodeBody(
    val id: String,
    var x: Float,
    var y: Float,
    var vx: Float = 0f,
    var vy: Float = 0f,
    /** Pinned bodies are held in place (the focus node, or one being dragged). */
    var pinned: Boolean = false,
    /** Visual radius in px; larger nodes claim more space. */
    val radius: Float = 12f,
)

/** A spring between two bodies. [weight] in 0..1: stronger links rest shorter. */
class ForceEdge(val sourceId: String, val targetId: String, val weight: Float)

/**
 * Tunable force constants. The density control scales [repulsion] and
 * [restLength] together to spread the graph out or pack it tighter.
 */
data class ForceParams(
    /** Coulomb repulsion constant; higher pushes nodes further apart. */
    val repulsion: Float = 34_000f,
    /** Hooke spring stiffness for edges. */
    val springStiffness: Float = 0.06f,
    /** Base rest length of a weight-0 edge, in px. */
    val restLength: Float = 130f,
    /** Pull of every node toward the canvas centre; keeps islands on screen. */
    val gravity: Float = 0.02f,
    /** Velocity retained each tick (0..1); lower = more friction. */
    val damping: Float = 0.82f,
    /** Speed clamp so a hot start never flings a node off screen. */
    val maxVelocity: Float = 80f,
)

class ForceSimulation(
    nodes: List<NodeBody>,
    private val edges: List<ForceEdge>,
    /** Held at the canvas centre; null for the root view where many share the hub. */
    val centerId: String?,
    private val centerX: Float,
    private val centerY: Float,
    var params: ForceParams = ForceParams(),
) {
    val bodies: List<NodeBody> = nodes
    private val byId: Map<String, NodeBody> = nodes.associateBy { it.id }

    fun body(id: String): NodeBody? = byId[id]

    /** Layout temperature: 1 = hot, decays toward 0; below [ALPHA_MIN] = settled. */
    var alpha: Float = 1f
        private set

    init {
        byId[centerId]?.let {
            it.x = centerX
            it.y = centerY
            it.pinned = true
        }
    }

    val isSettled: Boolean get() = alpha < ALPHA_MIN

    /** Re-energises the layout (after a drag, density change, or new snapshot). */
    fun reheat(to: Float = 1f) {
        alpha = alpha.coerceAtLeast(to)
    }

    /** Advances the simulation one frame. No-op once settled. */
    fun step() {
        if (isSettled) return

        // Reset force accumulators on each body (reuse vx/vy after integration).
        val fx = HashMap<String, Float>(bodies.size)
        val fy = HashMap<String, Float>(bodies.size)
        bodies.forEach { fx[it.id] = 0f; fy[it.id] = 0f }

        // Repulsion: every pair pushes apart, inverse-square in distance.
        for (i in bodies.indices) {
            val a = bodies[i]
            for (j in i + 1 until bodies.size) {
                val b = bodies[j]
                var dx = a.x - b.x
                var dy = a.y - b.y
                var d2 = dx * dx + dy * dy
                if (d2 < MIN_DIST_SQ) {
                    // Coincident nodes: nudge apart deterministically by index.
                    dx = ((i - j).toFloat()).coerceAtLeast(0.5f)
                    dy = 0.5f
                    d2 = dx * dx + dy * dy
                }
                val d = sqrt(d2)
                val f = params.repulsion / d2
                val ux = dx / d
                val uy = dy / d
                fx[a.id] = fx[a.id]!! + ux * f
                fy[a.id] = fy[a.id]!! + uy * f
                fx[b.id] = fx[b.id]!! - ux * f
                fy[b.id] = fy[b.id]!! - uy * f
            }
        }

        // Springs: edges pull their endpoints toward a weight-scaled rest length.
        edges.forEach { edge ->
            val s = byId[edge.sourceId] ?: return@forEach
            val t = byId[edge.targetId] ?: return@forEach
            var dx = t.x - s.x
            var dy = t.y - s.y
            var d = sqrt(dx * dx + dy * dy)
            if (d < 0.01f) { dx = 0.01f; dy = 0f; d = 0.01f }
            val rest = params.restLength * (1.25f - 0.7f * edge.weight.coerceIn(0f, 1f))
            val f = params.springStiffness * (d - rest)
            val ux = dx / d
            val uy = dy / d
            fx[s.id] = fx[s.id]!! + ux * f
            fy[s.id] = fy[s.id]!! + uy * f
            fx[t.id] = fx[t.id]!! - ux * f
            fy[t.id] = fy[t.id]!! - uy * f
        }

        // Gravity toward centre + integration.
        bodies.forEach { node ->
            if (node.pinned) {
                node.vx = 0f
                node.vy = 0f
                return@forEach
            }
            var ax = fx[node.id]!! + (centerX - node.x) * params.gravity
            var ay = fy[node.id]!! + (centerY - node.y) * params.gravity

            node.vx = (node.vx + ax * alpha) * params.damping
            node.vy = (node.vy + ay * alpha) * params.damping
            // Clamp speed.
            val speed = sqrt(node.vx * node.vx + node.vy * node.vy)
            if (speed > params.maxVelocity) {
                val k = params.maxVelocity / speed
                node.vx *= k
                node.vy *= k
            }
            node.x += node.vx
            node.y += node.vy
        }

        // Cool down toward zero.
        alpha += (0f - alpha) * ALPHA_DECAY
    }

    /** Runs to convergence (or [maxSteps]); used by tests and warm starts. */
    fun settle(maxSteps: Int = 600): Int {
        var n = 0
        while (!isSettled && n < maxSteps) {
            step()
            n++
        }
        return n
    }

    companion object {
        const val ALPHA_MIN = 0.012f
        const val ALPHA_DECAY = 0.0228f
        private const val MIN_DIST_SQ = 1f

        /**
         * Deterministic seed: a phyllotaxis-style spiral around the centre, with
         * each node's angle perturbed by a stable hash of its id so the same
         * graph always lays out the same way (no jitter across recompositions).
         * Reuses [previous] positions for ids that persist across snapshots.
         */
        fun seedPositions(
            ids: List<String>,
            centerX: Float,
            centerY: Float,
            spread: Float,
            previous: Map<String, Pair<Float, Float>> = emptyMap(),
        ): Map<String, Pair<Float, Float>> = buildMap {
            ids.forEachIndexed { index, id ->
                val kept = previous[id]
                if (kept != null) {
                    put(id, kept)
                } else {
                    val hash = (id.hashCode().toFloat() % 360f) * (Math.PI.toFloat() / 180f)
                    val angle = index * GOLDEN_ANGLE + hash
                    val radius = spread * sqrt((index + 1).toFloat()) / sqrt(ids.size.toFloat().coerceAtLeast(1f))
                    put(id, (centerX + radius * cos(angle)) to (centerY + radius * sin(angle)))
                }
            }
        }

        private const val GOLDEN_ANGLE = 2.399963f
    }
}
