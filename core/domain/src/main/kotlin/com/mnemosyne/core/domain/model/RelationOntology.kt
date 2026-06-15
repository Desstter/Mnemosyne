package com.mnemosyne.core.domain.model

/**
 * Typed schema for the knowledge graph: which entity types may sit at each end
 * of each relation. Professional KG extraction is ontology-first — a
 * `participated_in` only makes sense from a person to an activity, a
 * `located_at` only points at a location — so the LLM is given these
 * signatures in the extraction prompt and the parser rejects any edge that
 * violates them. That kills a whole class of hallucinated edges
 * (emotion --located_at--> person) without leaning solely on confidence.
 *
 * The constraints are deliberately tight only where the meaning is
 * unambiguous (felt, knows, participated_in, located_at, is_a) and permissive
 * (any → any) for the genuinely cross-cutting relations (caused, affects,
 * relates_to, co_occurs_with, mentions), so real narrative edges are never
 * dropped just because the schema was too rigid.
 */
object RelationOntology {

    /** Empty set ⇒ any type allowed at that endpoint. */
    private data class Signature(
        val sources: Set<EntityType> = emptySet(),
        val targets: Set<EntityType> = emptySet(),
    )

    private val person = setOf(EntityType.PERSON)
    private val emotion = setOf(EntityType.EMOTION)
    private val location = setOf(EntityType.LOCATION)
    private val category = setOf(EntityType.CATEGORY)

    private val signatures: Map<String, Signature> = mapOf(
        RelationType.KNOWS.value to Signature(person, person),
        RelationType.DID_WITH.value to Signature(person, person),
        RelationType.FELT.value to Signature(person, emotion),
        RelationType.FELT_DURING.value to Signature(emotion),
        RelationType.PARTICIPATED_IN.value to Signature(person, setOf(EntityType.ACTIVITY, EntityType.HABIT)),
        RelationType.ATTENDED.value to Signature(person, setOf(EntityType.ACTIVITY, EntityType.SITUATION, EntityType.HABIT)),
        RelationType.LOCATED_AT.value to Signature(targets = location),
        RelationType.ATTRACTED_TO.value to Signature(person),
        RelationType.WORRIED_ABOUT.value to Signature(person),
        RelationType.DESIRES.value to Signature(person),
        RelationType.DREAMED_OF.value to Signature(person),
        RelationType.IS_A.value to Signature(targets = category),
        // Cross-cutting, intentionally unconstrained:
        RelationType.CAUSED.value to Signature(),
        RelationType.AFFECTS.value to Signature(),
        RelationType.RELATES_TO.value to Signature(),
        RelationType.CO_OCCURS_WITH.value to Signature(),
        RelationType.MENTIONS.value to Signature(),
    )

    /** True when [type] is a known relation whose endpoints satisfy its signature. */
    fun isValid(type: RelationType, sourceType: EntityType, targetType: EntityType): Boolean {
        val signature = signatures[type.value] ?: return true
        val sourceOk = signature.sources.isEmpty() || sourceType in signature.sources
        val targetOk = signature.targets.isEmpty() || targetType in signature.targets
        return sourceOk && targetOk
    }

    /** Human-readable signature table to embed in the extraction prompt. */
    val promptTable: String = buildString {
        fun names(types: Set<EntityType>) =
            if (types.isEmpty()) "cualquiera" else types.joinToString("/") { it.value }
        signatures.entries.forEach { (type, signature) ->
            appendLine("- $type: ${names(signature.sources)} → ${names(signature.targets)}")
        }
    }.trim()
}
