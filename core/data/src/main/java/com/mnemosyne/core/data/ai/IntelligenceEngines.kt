package com.mnemosyne.core.data.ai

import com.mnemosyne.core.common.TimeProvider
import com.mnemosyne.core.domain.ai.GraphGenerator
import com.mnemosyne.core.domain.ai.PatternDetector
import com.mnemosyne.core.domain.model.GraphEdge
import com.mnemosyne.core.domain.model.GraphNode
import com.mnemosyne.core.domain.model.GraphSnapshot
import com.mnemosyne.core.domain.model.KnowledgeEntity
import com.mnemosyne.core.domain.model.LifeEntry
import com.mnemosyne.core.domain.model.Metric
import com.mnemosyne.core.domain.model.MetricKey
import com.mnemosyne.core.domain.model.Pattern
import com.mnemosyne.core.domain.model.Relationship
import javax.inject.Inject
import kotlin.math.ln

class SimplePatternDetector @Inject constructor() : PatternDetector {

    override suspend fun detect(entries: List<LifeEntry>, metrics: List<Metric>): List<Pattern> {
        val patterns = mutableListOf<Pattern>()

        val badSleepDays = metrics
            .filter { it.key == MetricKey.SLEEP_HOURS && it.value < 6.0 }
        if (badSleepDays.size >= 3) {
            patterns += Pattern(
                id = "pattern-short-sleep",
                name = "Sueño insuficiente recurrente",
                description = "Se registraron ${badSleepDays.size} noches con menos de 6 horas de sueño.",
                supportCount = badSleepDays.size,
                firstSeenAt = badSleepDays.minOf { it.recordedAt },
                lastSeenAt = badSleepDays.maxOf { it.recordedAt },
                metricKey = MetricKey.SLEEP_HOURS.value,
            )
        }

        val lowMood = metrics.filter { it.key == MetricKey.MOOD_VALENCE && it.value < -0.3 }
        if (lowMood.size >= 3) {
            patterns += Pattern(
                id = "pattern-low-mood",
                name = "Ánimo bajo recurrente",
                description = "Se registraron ${lowMood.size} momentos con valencia emocional negativa.",
                supportCount = lowMood.size,
                firstSeenAt = lowMood.minOf { it.recordedAt },
                lastSeenAt = lowMood.maxOf { it.recordedAt },
                metricKey = MetricKey.MOOD_VALENCE.value,
            )
        }

        val heavyScreenDays = metrics
            .filter { it.key == MetricKey.SCREEN_TIME_MINUTES && it.value >= HEAVY_SCREEN_MINUTES }
        if (heavyScreenDays.size >= 3) {
            patterns += Pattern(
                id = "pattern-heavy-screen-time",
                name = "Uso intensivo del celular",
                description = "Hubo ${heavyScreenDays.size} días con más de " +
                    "${HEAVY_SCREEN_MINUTES.toInt() / 60} horas de pantalla.",
                supportCount = heavyScreenDays.size,
                firstSeenAt = heavyScreenDays.minOf { it.recordedAt },
                lastSeenAt = heavyScreenDays.maxOf { it.recordedAt },
                metricKey = MetricKey.SCREEN_TIME_MINUTES.value,
            )
        }

        val nightDays = metrics
            .filter { it.key == MetricKey.NIGHT_SCREEN_TIME_MINUTES && it.value >= NIGHT_SCREEN_MINUTES }
        if (nightDays.size >= 3) {
            patterns += Pattern(
                id = "pattern-night-screen",
                name = "Celular en horas de sueño",
                description = "Hubo ${nightDays.size} noches con más de " +
                    "${NIGHT_SCREEN_MINUTES.toInt()} minutos de pantalla entre las 23:00 y las 6:00.",
                supportCount = nightDays.size,
                firstSeenAt = nightDays.minOf { it.recordedAt },
                lastSeenAt = nightDays.maxOf { it.recordedAt },
                metricKey = MetricKey.NIGHT_SCREEN_TIME_MINUTES.value,
            )
        }

        val unlockDays = metrics
            .filter { it.key == MetricKey.PHONE_UNLOCKS && it.value >= HEAVY_UNLOCKS }
        if (unlockDays.size >= 3) {
            patterns += Pattern(
                id = "pattern-heavy-unlocks",
                name = "Desbloqueos muy frecuentes",
                description = "Hubo ${unlockDays.size} días con más de ${HEAVY_UNLOCKS.toInt()} " +
                    "desbloqueos: el celular como reflejo automático.",
                supportCount = unlockDays.size,
                firstSeenAt = unlockDays.minOf { it.recordedAt },
                lastSeenAt = unlockDays.maxOf { it.recordedAt },
                metricKey = MetricKey.PHONE_UNLOCKS.value,
            )
        }

        usageVsSleepPattern(
            metrics,
            usageKey = MetricKey.SCREEN_TIME_MINUTES,
            id = "pattern-screen-vs-sleep",
            name = "Más pantalla, menos sueño",
            usageLabel = "uso del celular",
        )?.let { patterns += it }
        usageVsSleepPattern(
            metrics,
            usageKey = MetricKey.NIGHT_SCREEN_TIME_MINUTES,
            id = "pattern-night-screen-vs-sleep",
            name = "Pantalla nocturna, sueño más corto",
            usageLabel = "uso nocturno del celular",
        )?.let { patterns += it }

        return patterns
    }

    /**
     * Crosses passive telemetry with sleep: when days of above-median usage
     * average noticeably less sleep, surface it.
     */
    private fun usageVsSleepPattern(
        metrics: List<Metric>,
        usageKey: MetricKey,
        id: String,
        name: String,
        usageLabel: String,
    ): Pattern? {
        val screenByDay = metrics
            .filter { it.key == usageKey }
            .groupBy { it.recordedAt / MILLIS_PER_DAY }
            .mapValues { (_, values) -> values.sumOf { it.value } }
        val sleepByDay = metrics
            .filter { it.key == MetricKey.SLEEP_HOURS }
            .groupBy { it.recordedAt / MILLIS_PER_DAY }
            .mapValues { (_, values) -> values.map { it.value }.average() }

        val days = screenByDay.keys.intersect(sleepByDay.keys)
        if (days.size < 6) return null

        val median = screenByDay.filterKeys { it in days }.values.sorted()[days.size / 2]
        val (highDays, lowDays) = days.partition { screenByDay.getValue(it) > median }
        if (highDays.size < 3 || lowDays.size < 3) return null

        val sleepHigh = highDays.map { sleepByDay.getValue(it) }.average()
        val sleepLow = lowDays.map { sleepByDay.getValue(it) }.average()
        if (sleepLow - sleepHigh < MIN_SLEEP_GAP_HOURS) return null

        return Pattern(
            id = id,
            name = name,
            description = "En los días con más $usageLabel dormiste en promedio " +
                "${"%.1f".format(sleepLow - sleepHigh)} horas menos " +
                "(${"%.1f".format(sleepHigh)} h frente a ${"%.1f".format(sleepLow)} h).",
            supportCount = days.size,
            firstSeenAt = days.min() * MILLIS_PER_DAY,
            lastSeenAt = days.max() * MILLIS_PER_DAY,
            metricKey = usageKey.value,
        )
    }

    private companion object {
        const val MILLIS_PER_DAY = 24L * 60 * 60 * 1000
        const val HEAVY_SCREEN_MINUTES = 6.0 * 60
        const val NIGHT_SCREEN_MINUTES = 45.0
        const val HEAVY_UNLOCKS = 120.0
        const val MIN_SLEEP_GAP_HOURS = 0.75
    }
}

/**
 * Projects the knowledge base into a star/neighborhood graph:
 * the user (or a chosen entity) at the center, the most relevant entities
 * around it, and the observed relationships between them. When centered the
 * neighborhood expands two layers deep (persona → eventos → emociones), and a
 * time window projects only what life touched in that period.
 */
class DefaultGraphGenerator @Inject constructor(
    private val timeProvider: TimeProvider,
) : GraphGenerator {

    override suspend fun project(
        centerEntityId: String?,
        entities: List<KnowledgeEntity>,
        relationships: List<Relationship>,
        sinceMillis: Long?,
    ): GraphSnapshot {
        val now = timeProvider.nowMillis()
        // The center survives the window so navigation never strands the user.
        val center = centerEntityId?.let { id -> entities.firstOrNull { it.id == id } }
        val visibleEntities = entities
            .filter { sinceMillis == null || it.lastSeenAt >= sinceMillis || it.id == center?.id }
        val visibleRelationships = relationships
            .filter { sinceMillis == null || it.lastObservedAt >= sinceMillis }
        if (visibleEntities.isEmpty()) return GraphSnapshot.empty(now)

        // The author is the graph's center, not a peer node. In the root view the
        // "Yo" person entity is folded into the synthetic user root: its edges are
        // rewired to the root so "Yo --attracted_to--> Madeline" reads as the user
        // reaching out, and "Yo" never appears twice. Match by canonical key first,
        // but fall back to any person literally named "Yo" so a drifted key can
        // never leak a second self node onto the canvas.
        val self = if (center == null) {
            visibleEntities.firstOrNull { it.canonicalKey == SELF_KEY }
                ?: visibleEntities.firstOrNull {
                    it.type.value == "person" && it.name.trim().equals("Yo", ignoreCase = true)
                }
        } else {
            null
        }
        val rewire = { entityId: String -> if (entityId == self?.id) USER_NODE_ID else entityId }

        val included: List<KnowledgeEntity> = if (center != null) {
            val byId = visibleEntities.associateBy { it.id }
            val ringOneIds = neighborIds(center.id, visibleRelationships) - center.id
            val ringOne = ringOneIds.mapNotNull(byId::get)
                .sortedByDescending { it.mentionCount }
                .take(MAX_NODES - 1)
            val taken = ringOne.map { it.id }.toSet() + center.id
            val ringTwo = ringOne
                .flatMap { neighbor -> neighborIds(neighbor.id, visibleRelationships) }
                .toSet()
                .minus(taken)
                .mapNotNull(byId::get)
                .sortedByDescending { it.mentionCount }
                .take((MAX_NODES - taken.size).coerceAtLeast(0))
            listOf(center) + ringOne + ringTwo
        } else {
            visibleEntities
                .filter { it.id != self?.id }
                .sortedByDescending { it.mentionCount }
                .take(MAX_NODES)
        }

        val nodes = mutableListOf<GraphNode>()
        val edges = mutableListOf<GraphEdge>()
        val centerNodeId: String

        if (center == null) {
            centerNodeId = USER_NODE_ID
            nodes += GraphNode(
                id = USER_NODE_ID,
                entityId = null,
                label = "Yo",
                type = "user",
                weight = 3f,
            )
        } else {
            centerNodeId = center.id
        }

        included.forEach { entity ->
            nodes += GraphNode(
                id = entity.id,
                entityId = entity.id,
                label = entity.name,
                type = entity.type.value,
                weight = 1f + ln(1.0 + entity.mentionCount).toFloat(),
                // Carry recency/frequency forward so the UI can drive the
                // space–time colour mode and node sizing without another query.
                properties = entity.properties +
                    mapOf(
                        "firstSeenAt" to entity.firstSeenAt.toString(),
                        "lastSeenAt" to entity.lastSeenAt.toString(),
                        "mentionCount" to entity.mentionCount.toString(),
                    ),
            )
        }

        val includedIds = nodes.map { it.id }.toSet()
        visibleRelationships
            .map { it to (rewire(it.sourceEntityId) to rewire(it.targetEntityId)) }
            .filter { (_, ends) -> ends.first in includedIds && ends.second in includedIds && ends.first != ends.second }
            .forEach { (relationship, ends) ->
                edges += GraphEdge(
                    id = relationship.id,
                    sourceNodeId = ends.first,
                    targetNodeId = ends.second,
                    type = relationship.type.value,
                    weight = relationship.strength,
                )
            }

        if (center == null) {
            // Nothing floats: any node the narrative left unconnected to the
            // center is anchored to the user root, so the graph is always a
            // single web hanging off "Yo" instead of scattered islands.
            anchorDisconnectedToRoot(nodes, edges)
        }

        return GraphSnapshot(
            centerNodeId = centerNodeId,
            nodes = nodes,
            edges = edges.distinctBy { listOf(it.sourceNodeId, it.targetNodeId, it.type) },
            generatedAt = now,
        )
    }

    private fun neighborIds(entityId: String, relationships: List<Relationship>): Set<String> =
        relationships
            .filter { it.sourceEntityId == entityId || it.targetEntityId == entityId }
            .flatMap { listOf(it.sourceEntityId, it.targetEntityId) }
            .toSet()

    /**
     * Connects every node that the semantic edges left unreachable from the user
     * root with a light "mentions" edge, attaching whole islands by their most
     * prominent node. The result is always a single connected web centered on
     * the user — never the scatter of disconnected dots the raw extraction leaves.
     */
    private fun anchorDisconnectedToRoot(nodes: List<GraphNode>, edges: MutableList<GraphEdge>) {
        val adjacency = mutableMapOf<String, MutableSet<String>>()
        edges.forEach { edge ->
            adjacency.getOrPut(edge.sourceNodeId) { mutableSetOf() } += edge.targetNodeId
            adjacency.getOrPut(edge.targetNodeId) { mutableSetOf() } += edge.sourceNodeId
        }
        val reachable = mutableSetOf(USER_NODE_ID)
        val queue = ArrayDeque(listOf(USER_NODE_ID))
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            adjacency[current]?.forEach { next ->
                if (reachable.add(next)) queue += next
            }
        }
        // Heaviest (most mentioned) unreached nodes first, so an island attaches
        // through its hub and the rest comes along via existing edges.
        nodes.filter { it.id != USER_NODE_ID }
            .sortedByDescending { it.weight }
            .forEach { node ->
                if (node.id in reachable) return@forEach
                edges += GraphEdge(
                    id = "user-edge-${node.id}",
                    sourceNodeId = USER_NODE_ID,
                    targetNodeId = node.id,
                    type = "mentions",
                    weight = 1f,
                )
                // Mark the node and its whole island reachable.
                val islandQueue = ArrayDeque(listOf(node.id))
                reachable += node.id
                while (islandQueue.isNotEmpty()) {
                    val current = islandQueue.removeFirst()
                    adjacency[current]?.forEach { next ->
                        if (reachable.add(next)) islandQueue += next
                    }
                }
            }
    }

    private companion object {
        const val USER_NODE_ID = "node-user-root"
        const val MAX_NODES = 40
        /** Canonical key of the author entity, folded into the user root. */
        const val SELF_KEY = "person:yo"
    }
}
