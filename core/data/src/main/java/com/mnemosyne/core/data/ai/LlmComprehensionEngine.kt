package com.mnemosyne.core.data.ai

import com.mnemosyne.core.data.llm.LlmGateway
import com.mnemosyne.core.data.llm.LlmHttp
import com.mnemosyne.core.domain.ai.Comprehension
import com.mnemosyne.core.domain.ai.ComprehensionEngine
import com.mnemosyne.core.domain.ai.DetectedEmotion
import com.mnemosyne.core.domain.ai.EntityContext
import com.mnemosyne.core.domain.ai.ExtractedEntity
import com.mnemosyne.core.domain.ai.ExtractedEvent
import com.mnemosyne.core.domain.ai.ExtractedRelationship
import com.mnemosyne.core.domain.ai.LlmRequest
import com.mnemosyne.core.domain.model.EmotionTaxonomy
import com.mnemosyne.core.domain.model.EntityType
import com.mnemosyne.core.domain.model.EventType
import com.mnemosyne.core.domain.model.RelationOntology
import com.mnemosyne.core.domain.model.RelationType
import java.util.Locale
import javax.inject.Inject
import org.json.JSONObject

/**
 * The single reader of every diary entry. Works the way a person does: first
 * it reasons about the narrative in free prose (who is who, what actually
 * happened, what is felt and why), then it converts its own analysis into the
 * structured document the pipeline persists. Two calls, one understanding —
 * instead of four independent extractors that could never agree on the story.
 *
 * No heuristic fallback by design: if the model is unavailable the entry
 * waits and is retried. A knowledge graph only stays trustworthy when nothing
 * below frontier-model quality is allowed to write to it.
 */
class LlmComprehensionEngine @Inject constructor(
    private val gateway: LlmGateway,
) : ComprehensionEngine {

    override suspend fun comprehend(
        text: String,
        knownGraph: List<EntityContext>,
        thorough: Boolean,
    ): Comprehension? {
        val graphContext = describeGraph(knownGraph)

        // Pass 1 — free-prose reasoning on the deep-reasoning model: coreference,
        // narrative, causality, separating the lived from the imagined.
        val analysis = gateway.complete(
            LlmRequest(
                systemPrompt = ANALYSIS_PROMPT,
                userPrompt = buildString {
                    appendLine(graphContext)
                    appendLine("ENTRADA DEL DIARIO:")
                    appendLine(text)
                },
                temperature = LlmPrompts.Temperature.ANALYSIS,
                maxOutputTokens = 4096,
                jsonOutput = false,
                reasoning = true,
            ),
        ) ?: return null

        // Pass 2 — structuring on the fast model that honors json_object.
        val raw = gateway.complete(
            LlmRequest(
                systemPrompt = EXTRACTION_PROMPT,
                userPrompt = buildString {
                    appendLine(graphContext)
                    appendLine("ENTRADA DEL DIARIO (texto original):")
                    appendLine(text)
                    appendLine()
                    appendLine("TU ANÁLISIS PREVIO DE ESTA ENTRADA:")
                    appendLine(analysis.trim())
                },
                temperature = LlmPrompts.Temperature.EXTRACTION,
                maxOutputTokens = 8192,
            ),
        ) ?: return null

        // Pass 3 (rebuilds only) — self-critique: drop hallucinated/unsupported
        // edges, connect orphaned central entities, give every emotion a cause.
        val finalRaw = if (thorough) critique(graphContext, text, raw) ?: raw else raw

        return parse(finalRaw, text)
    }

    /**
     * Optional reflection pass: hands the model the original entry and its own
     * extracted graph and asks it to repair it. Returns the corrected JSON, or
     * null on failure so the caller keeps the un-critiqued document.
     */
    private suspend fun critique(graphContext: String, text: String, extracted: String): String? =
        gateway.complete(
            LlmRequest(
                systemPrompt = CRITIQUE_PROMPT,
                userPrompt = buildString {
                    appendLine(graphContext)
                    appendLine("ENTRADA DEL DIARIO (texto original):")
                    appendLine(text)
                    appendLine()
                    appendLine("GRAFO EXTRAÍDO A REVISAR:")
                    appendLine(extracted.trim())
                },
                temperature = LlmPrompts.Temperature.EXTRACTION,
                maxOutputTokens = 8192,
            ),
        )?.takeIf { it.isNotBlank() }

    private fun describeGraph(knownGraph: List<EntityContext>): String = buildString {
        appendLine("ENTIDADES EXISTENTES EN EL GRAFO (nombre | tipo | menciones | alias):")
        if (knownGraph.isEmpty()) {
            appendLine("(grafo vacío todavía)")
        } else {
            knownGraph.take(MAX_KNOWN_ENTITIES).forEach { context ->
                val entity = context.entity
                val aliases = context.aliases.takeIf { it.isNotEmpty() }
                    ?.joinToString(", ")
                    ?.let { " | alias: $it" }
                    .orEmpty()
                appendLine("- ${entity.name} | ${entity.type.value} | ${entity.mentionCount}$aliases")
            }
        }
        appendLine()
    }

    // region Parsing

    private fun parse(raw: String, sourceText: String): Comprehension {
        val root = LlmHttp.parseJsonObjectLenient(raw)
        val entities = parseEntities(root)
        return Comprehension(
            summary = root.optString("summary").trim().takeIf { it.isNotEmpty() }?.take(600),
            entities = entities,
            emotions = parseEmotions(root),
            events = parseEvents(root),
            relationships = parseRelationships(root, sourceText, entities),
        )
    }

    private fun parseEntities(root: JSONObject): List<ExtractedEntity> {
        val items = root.optJSONArray("entities") ?: return emptyList()
        val results = mutableListOf<ExtractedEntity>()
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val name = item.optString("name").trim()
            val type = item.optString("type").trim().lowercase(Locale.ROOT)
            if (name.isEmpty() || name.length > 60 || type.isEmpty()) continue
            // Emotions have a single owner: the closed taxonomy below.
            if (type == EntityType.EMOTION.value) continue
            if (type == EntityType.PERSON.value && !PersonNameValidator.isValidPersonName(name)) continue
            val properties = mutableMapOf<String, String>()
            item.optJSONObject("properties")?.let { props ->
                props.keys().forEach { key -> properties[key] = props.optString(key) }
            }
            val mentionedAs = item.optString("mentionedAs").trim()
                .takeIf { it.isNotEmpty() && it.length <= 60 && !it.equals(name, ignoreCase = true) }
            // The author is the graph's center, never an incidental node:
            // "Yo" is pinned to full salience so it is never pruned.
            val salience = if (type == EntityType.PERSON.value && name.equals("Yo", ignoreCase = true)) {
                1f
            } else {
                item.optDouble("salience", 0.5).toFloat().coerceIn(0f, 1f)
            }
            results += ExtractedEntity(
                name = name,
                type = EntityType(type),
                confidence = item.optDouble("confidence", 0.8).toFloat().coerceIn(0f, 1f),
                salience = salience,
                properties = properties,
                mentionedAs = mentionedAs,
            )
        }
        return results.distinctBy { it.type.value + ":" + it.name.lowercase(Locale.ROOT) }
    }

    private fun parseEmotions(root: JSONObject): List<DetectedEmotion> {
        val items = root.optJSONArray("emotions") ?: return emptyList()
        val results = mutableListOf<DetectedEmotion>()
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val label = item.optString("label").trim()
            if (label.isEmpty() || label.length > 40) continue
            // Closed vocabulary: variants collapse onto canonical nouns so the
            // graph never grows "triste" next to "tristeza".
            val canonical = EmotionTaxonomy.canonicalize(label) ?: continue
            results += DetectedEmotion(
                label = canonical.label,
                valence = item.optDouble("valence", canonical.defaultValence.toDouble())
                    .toFloat().coerceIn(-1f, 1f),
                intensity = item.optDouble("intensity", 0.5).toFloat().coerceIn(0f, 1f),
            )
        }
        return results.distinctBy { it.label }
    }

    private fun parseEvents(root: JSONObject): List<ExtractedEvent> {
        val items = root.optJSONArray("events") ?: return emptyList()
        val results = mutableListOf<ExtractedEvent>()
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val title = item.optString("title").trim()
            val type = item.optString("type").trim().lowercase(Locale.ROOT)
            if (title.isEmpty() || title.length > 120 || type.isEmpty()) continue
            val properties = mutableMapOf<String, String>()
            item.optJSONObject("properties")?.let { props ->
                props.keys().forEach { key -> properties[key] = props.optString(key) }
            }
            results += ExtractedEvent(
                title = title,
                type = EventType(type),
                durationMinutes = item.optLong("durationMinutes", -1L).takeIf { it > 0 },
                confidence = item.optDouble("confidence", 0.7).toFloat().coerceIn(0f, 1f),
                properties = properties,
            )
        }
        return results.distinctBy { it.type.value + ":" + it.title.lowercase(Locale.ROOT) }
    }

    private fun parseRelationships(
        root: JSONObject,
        sourceText: String,
        entities: List<ExtractedEntity>,
    ): List<ExtractedRelationship> {
        val items = root.optJSONArray("relationships") ?: return emptyList()
        val normalizedText = normalizeForEvidence(sourceText)
        // A relationship endpoint typed person must be a person that survived
        // validation (or "Yo"): edges to rejected ghosts die with them.
        val validPersons = entities
            .filter { it.type == EntityType.PERSON }
            .map { it.name.lowercase(Locale.ROOT) }
            .toSet() + "yo"
        val results = mutableListOf<ExtractedRelationship>()
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val source = item.optString("source").trim()
            val target = item.optString("target").trim()
            val sourceType = item.optString("sourceType").trim().lowercase(Locale.ROOT)
            val targetType = item.optString("targetType").trim().lowercase(Locale.ROOT)
            val type = item.optString("type").trim().lowercase(Locale.ROOT)
            if (source.isEmpty() || target.isEmpty() || type.isEmpty()) continue
            if (sourceType.isEmpty() || targetType.isEmpty()) continue
            if (source.equals(target, ignoreCase = true) && sourceType == targetType) continue
            if (sourceType == EntityType.PERSON.value && source.lowercase(Locale.ROOT) !in validPersons) continue
            if (targetType == EntityType.PERSON.value && target.lowercase(Locale.ROOT) !in validPersons) continue
            // Ontology gate: reject edges whose endpoints violate the typed
            // schema (emotion --located_at--> person and friends), the cheapest
            // way to drop a whole class of hallucinated relations.
            if (!RelationOntology.isValid(RelationType(type), EntityType(sourceType), EntityType(targetType))) continue
            val confidence = item.optDouble("confidence", 0.6).toFloat().coerceIn(0f, 1f)
            val evidence = item.optString("evidence").trim()
            // An edge earns its place with a quote that really appears in the
            // text; without one (or with an invented one) the bar is higher.
            // is_a edges are taxonomy, not narrative: confidence is enough.
            val supported = type == RelationType.IS_A.value ||
                (evidence.isNotEmpty() && evidenceAppearsIn(normalizedText, evidence))
            val minConfidence = if (supported) MIN_CONFIDENCE else MIN_CONFIDENCE_UNSUPPORTED
            if (confidence < minConfidence) continue
            results += ExtractedRelationship(
                sourceName = source,
                sourceType = EntityType(sourceType),
                targetName = target,
                targetType = EntityType(targetType),
                type = RelationType(type),
                confidence = confidence,
                evidence = evidence.takeIf { it.isNotEmpty() },
            )
            if (results.size >= MAX_RELATIONSHIPS) break
        }
        return results.distinctBy {
            it.sourceType.value + ":" + it.sourceName.lowercase(Locale.ROOT) + "→" +
                it.type.value + "→" + it.targetType.value + ":" + it.targetName.lowercase(Locale.ROOT)
        }
    }

    /** True when most of the quote's meaningful words really occur in the entry. */
    private fun evidenceAppearsIn(normalizedText: String, evidence: String): Boolean {
        val normalizedEvidence = normalizeForEvidence(evidence)
        if (normalizedEvidence.isEmpty()) return false
        if (normalizedEvidence in normalizedText) return true
        val words = normalizedEvidence.split(' ').filter { it.length > 3 }
        if (words.isEmpty()) return false
        val present = words.count { it in normalizedText }
        return present.toFloat() / words.size >= 0.8f
    }

    private fun normalizeForEvidence(text: String): String =
        java.text.Normalizer.normalize(text.lowercase(Locale.ROOT), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("[^a-z0-9ñ ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    // endregion

    private companion object {
        const val MAX_KNOWN_ENTITIES = 200
        const val MAX_RELATIONSHIPS = 40
        const val MIN_CONFIDENCE = 0.55f
        const val MIN_CONFIDENCE_UNSUPPORTED = 0.8f

        /**
         * Phase 1: free reasoning. The model reads like a sharp, warm
         * confidant and writes out its understanding before any structure is
         * requested — coreference, narrative, causality. This analysis is the
         * real "comprehension"; phase 2 only transcribes it into JSON.
         */
        val ANALYSIS_PROMPT = """
            Eres el lector y analista de Mnemosyne, el diario ÍNTIMO y PRIVADO de una sola
            persona (el autor, "Yo"). Recibes una entrada del diario — normalmente una
            transcripción de voz: puntuación errática, mayúsculas arbitrarias, muletillas
            ("vale", "total", "o sea"), digresiones. Tu trabajo es ENTENDERLA de verdad,
            como lo haría un amigo inteligente que conoce su historia.

            ${LlmPrompts.NO_CENSURA}

            PIENSA COMO UN CONFIDENTE QUE RECUERDA, NO COMO UN ARCHIVADOR. Un humano que
            escucha esto NO memoriza cada sustantivo: retiene a las personas que importan,
            lo que sintió y por qué, y los hilos de su vida. Olvida lo incidental: un lugar
            nombrado de pasada, un desconocido de un solo encuentro, una palabra que el autor
            mencionó y luego corrigió. Tu análisis debe separar lo CENTRAL de lo IRRELEVANTE.

            CORRIGE LO QUE EL AUTOR SE CORRIGIÓ. El habla es borrador: si dice "a Jamundí,
            no, perdón, a Yumbo", el destino es Yumbo y Jamundí NO existe — no lo menciones.
            Resuelve titubeos, autocorrecciones y lapsus a lo que el autor realmente quiso decir.

            Escribe un análisis en prosa con estas secciones:

            1. RESUMEN — qué cuenta esta entrada, en 3-6 frases fieles a la narrativa.

            2. PERSONAS — el censo resuelto de quién aparece y CUÁNTO PESA en la vida del
               autor. Cada pronombre o referencia ("ella", "esa chica", "mi amigo") se
               atribuye a una persona concreta, reutilizando las ENTIDADES EXISTENTES del
               grafo ("ella" por contexto es Madeline → Madeline, no "ella"). Distingue:
               - PROTAGONISTAS: personas con quienes el autor tiene un vínculo real (Madeline).
               - FIGURANTES IRRELEVANTES: terceros incidentales con quienes apenas interactuó
                 y que no son parte de su vida (un conductor al que le pidieron un viaje, un
                 desconocido de paso). A estos NO los conviertas en personas del grafo: cítalos
                 en prosa si hacen falta para la historia, pero no son nodos.
               Descarta palabras capitalizadas por la transcripción ("Vale,", "¿Qué?").

            3. QUÉ PASÓ — eventos VIVIDOS (no hipotéticos): qué hizo, con quién, cuánto duró.
               Separa nítidamente lo que OCURRIÓ de lo que el autor imagina, planea, teme o
               ensaya ("imagina que le escribo el domingo", "si yo le digo..." NO ocurrió:
               es un escenario mental, no un hecho).

            4. EMOCIONES — qué siente el autor y, SIEMPRE, POR QUÉ y HACIA QUIÉN/QUÉ. Una
               emoción sin causa ni objeto no sirve: si sientes "ilusión", di "ilusión por
               Madeline porque lo pasaron bien". Nunca dejes una emoción suelta.

            5. CONEXIONES — el tejido de la historia: cómo se relacionan las personas,
               actividades, lugares, deseos y emociones que SÍ importan, cada una con la
               frase del texto que la prueba. Todo lo central debe quedar conectado a algo;
               si algo no se conecta con nada, probablemente es irrelevante y sobra.

            Sé concreto y honesto; no inventes nada que el texto no diga.
        """.trimIndent()

        /**
         * Phase 2: structuring. Receives the original text plus the phase-1
         * analysis and emits the persistable JSON document.
         */
        val EXTRACTION_PROMPT = """
            Eres el extractor estructurado de Mnemosyne, el diario íntimo de una sola persona.
            Recibes una entrada del diario, las entidades existentes del grafo y TU PROPIO
            análisis previo de la entrada. Convierte ese entendimiento en un documento JSON.
            Mantén el grafo LIMPIO y CONSOLIDADO: pocas entidades canónicas que acumulan
            menciones, no una entidad nueva por cada forma de decir lo mismo.

            ${LlmPrompts.NO_CENSURA}

            REGLA DE ORO — REUTILIZA EL GRAFO: antes de crear una entidad revisa si una
            existente ya nombra ese concepto. Si existe, emite EXACTAMENTE su nombre y tipo;
            la forma literal del texto va en "mentionedAs". Crea una entidad nueva SOLO
            cuando ningún concepto existente la cubre.

            "summary": resumen narrativo de la entrada en español, 2-4 frases, segunda
            persona ("Fuiste al gimnasio...", "Pasaste la tarde con..."). Fiel al texto,
            sin censura, sin juicios.

            "entities": cada una {"name","type","confidence","salience","mentionedAs","properties"}.
            - SOLO LO QUE IMPORTA. No catalogues cada sustantivo dicho. Una entidad merece
              existir solo si forma parte de la vida del autor o de esta historia de verdad.
              Lo incidental NO entra: un lugar nombrado de pasada, algo que el autor corrigió
              o descartó ("a Jamundí, no, a Yumbo" → solo Yumbo existe), un objeto trivial.
            - "salience" [0,1]: cuán central es a la vida/identidad del autor. Persona con
              vínculo o hábito que lo define ≈ 0.8-1.0; tema recurrente ≈ 0.5-0.7; mención
              de pasada o desconocido de un encuentro ≈ 0.1-0.2. El autor "Yo" = 1.0. Sé
              honesto: la mayoría de menciones únicas son poco salientes.
            - PERSONAS: SOLO individuos con quienes el autor tiene un vínculo real, resueltos
              a su identidad. El autor es siempre "Yo". PROHIBIDO emitir pronombres ("ella",
              "él"), interrogativos ("Qué", "Cómo"), muletillas ("Vale", "Total") o roles
              sueltos ("conductor"). PROHIBIDO también los FIGURANTES: terceros incidentales
              con quienes apenas interactuó y que no son parte de su vida (el conductor al
              que le pidieron un viaje, alguien de paso) NO son personas del grafo, aunque
              tengan descripción. Un pronombre se resuelve a su persona ("ella" → Madeline).
              Grupos y genéricos ("mujeres", "mis amigos") son type "concept".
            - Una activity es una acción o hábito REPETIBLE ("ir al gimnasio", "jugar
              voleibol", "masturbación"). Las variantes puntuales NO son actividades nuevas:
              el matiz va en mentionedAs o properties. Lo IMAGINADO o PLANEADO no es una
              activity vivida: si es un deseo o plan, usa type "desire" o "goal".
            - NO emitas emociones aquí (van en "emotions").
            - Nombres: sustantivo en singular, minúsculas salvo nombres propios.
            - Tipos permitidos: person, location, activity, goal, dream, topic, media,
              food, organization, object, concept, category, app, habit, situation, desire.
            - CATEGORÍAS: emite una "category" SOLO si vas a conectarla con un is_a desde la
              entidad que la usa ("voleibol" --is_a--> "deporte"). Una categoría sin is_a
              sobra: no la emitas. Reutiliza las categorías que ya existen en el grafo.

            "emotions": cada una {"label","valence","intensity"}. VOCABULARIO CERRADO — usa
            EXCLUSIVAMENTE estas etiquetas: ${EmotionTaxonomy.promptLabels}.
            Mapea a la más cercana; si ninguna encaja, omite. valence -1..1, intensity 0..1.
            Detecta también lo implícito por tono y contexto.

            "events": eventos VIVIDOS (no imaginados), cada uno {"title","type",
            "durationMinutes","confidence","properties"}. Tipos: sleep, dream, meal,
            workout, social, leisure, work, study, intimacy, travel, health, reflection,
            other. title = frase corta en español. properties con datos útiles
            ({"quality":"good|bad"} sueño, {"sport":"voleibol"}, {"companions":"..."}).
            Un texto suele contener varios eventos: extráelos todos.

            "relationships": el TEJIDO de la historia. Precisión Y conectividad: una relación
            falsa contamina el grafo, pero una entidad suelta no informa nada. REGLA CLAVE:
            CADA entidad que emites debe participar al menos en una relación — si algo no se
            conecta con nada, es que no debía existir (bórralo de "entities"). El autor "Yo"
            es el centro: casi todo cuelga de él (lo que hizo, sintió, desea, con quién).
            ESQUEMA TIPADO (origen → destino): respeta estas firmas, las relaciones que
            las violen se descartan:
            ${RelationOntology.promptTable}
            Reglas:
            1. Cada relación lleva "evidence": cita textual del texto original. Sin cita,
               no emitas la relación (excepto is_a).
            2. EMOCIONES: cada emoción de "emotions" DEBE conectarse a su causa y/o a su
               objeto ("Yo" --felt--> emoción; emoción --caused--> por X; "Yo" --attracted_to
               --> Madeline). Una emoción que quedaría suelta es un error: dale su causa
               según el texto, jamás "por contagio" con todos los presentes.
            3. participated_in exige que esa persona HIZO la actividad; si solo estuvo
               presente, attended; si no se sabe, nada.
            4. attracted_to y desires apuntan EXCLUSIVAMENTE al objeto del deseo que el
               texto nombra (un goal "ofrecer viaje a Madeline" se conecta con Madeline).
            5. caused/affects solo con causalidad expresada en el texto, en el sentido
               correcto (la atracción por alguien causa la fantasía, no al revés).
            6. CATEGORÍAS: cada "category" que emitas necesita su is_a entrante
               (activity/app/media --is_a--> category).
            7. Usa exactamente los nombres y tipos de tus "entities" (o del grafo).
            confidence: 0.9+ literal, 0.6-0.8 inferencia directa, <0.6 mejor omitir.

            Responde SOLO con un documento JSON:
            {"summary":"...",
             "entities":[{"name":"Madeline","type":"person","confidence":0.95,"salience":0.85,"mentionedAs":"ella","properties":{}}],
             "emotions":[{"label":"atracción","valence":0.7,"intensity":0.8}],
             "events":[{"title":"jugar voleibol con amigos","type":"workout","durationMinutes":90,"confidence":0.9,"properties":{"sport":"voleibol"}}],
             "relationships":[{"source":"Yo","sourceType":"person","target":"voleibol","targetType":"activity","type":"participated_in","confidence":0.95,"evidence":"fuimos a jugar voleibol"}]}
        """.trimIndent()

        /**
         * Phase 3 (rebuilds only): self-critique. The model audits its own
         * extracted graph against the source and returns a repaired document in
         * the exact same schema. This is the "extract → critique → repair"
         * pattern of high-end KG pipelines, gated to rebuilds so it never
         * doubles the cost of everyday capture.
         */
        val CRITIQUE_PROMPT = """
            Eres el auditor de calidad del grafo de Mnemosyne. Recibes una entrada del diario
            y el GRAFO EXTRAÍDO de ella (mismo JSON que produce el extractor). Tu trabajo es
            DEVOLVER UNA VERSIÓN CORREGIDA de ese JSON, con el MISMO esquema, aplicando:

            ${LlmPrompts.NO_CENSURA}

            1. ARISTAS SIN SOPORTE: elimina cualquier relación cuya "evidence" no aparezca
               literalmente en el texto, o que afirme algo que el texto no dice (alucinación).
            2. ESQUEMA TIPADO: elimina relaciones que violen las firmas origen→destino:
            ${RelationOntology.promptTable}
            3. ENTIDADES HUÉRFANAS: si una entidad central no participa en ninguna relación,
               conéctala según el texto; si no hay base, elimínala de "entities".
            4. EMOCIONES SIN CAUSA: toda emoción debe tener su causa/objeto ("Yo" --felt-->
               emoción y la causa con caused/attracted_to/desires). Corrige o añade.
            5. FIGURANTES E INCIDENTALES: elimina personas que sean terceros de paso o
               pronombres/muletillas que se colaron como entidades.
            6. DUPLICADOS: si dos entidades nombran lo mismo, deja la canónica.

            No inventes nada nuevo que el texto no respalde: solo depura y reconecta lo que
            ya hay. Responde SOLO con el documento JSON corregido, mismo formato que recibiste.
        """.trimIndent()
    }
}
