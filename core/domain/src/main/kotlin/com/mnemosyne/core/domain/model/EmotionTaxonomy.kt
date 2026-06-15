package com.mnemosyne.core.domain.model

import java.text.Normalizer
import java.util.Locale

/**
 * Closed vocabulary for emotion nodes. Free-form labels fragmented the graph
 * ("triste", "tristeza" and "solo" as three unrelated nodes), so every
 * detected emotion is normalized here before it can touch the graph or the
 * mood metrics: one canonical noun per emotion, adjectives and synonyms
 * collapse onto it, and labels outside the taxonomy are simply not entities.
 */
object EmotionTaxonomy {

    data class CanonicalEmotion(val label: String, val defaultValence: Float)

    val all: List<CanonicalEmotion> = listOf(
        CanonicalEmotion("alegría", 0.8f),
        CanonicalEmotion("tristeza", -0.8f),
        CanonicalEmotion("ansiedad", -0.6f),
        CanonicalEmotion("miedo", -0.7f),
        CanonicalEmotion("enojo", -0.7f),
        CanonicalEmotion("frustración", -0.6f),
        CanonicalEmotion("aburrimiento", -0.3f),
        CanonicalEmotion("cansancio", -0.4f),
        CanonicalEmotion("pereza", -0.4f),
        CanonicalEmotion("calma", 0.5f),
        CanonicalEmotion("soledad", -0.6f),
        CanonicalEmotion("vergüenza", -0.5f),
        CanonicalEmotion("culpa", -0.6f),
        CanonicalEmotion("deseo", 0.3f),
        CanonicalEmotion("excitación", 0.6f),
        CanonicalEmotion("placer", 0.8f),
        CanonicalEmotion("satisfacción", 0.7f),
        CanonicalEmotion("insatisfacción", -0.5f),
        CanonicalEmotion("amor", 0.9f),
        CanonicalEmotion("atracción", 0.5f),
        CanonicalEmotion("esperanza", 0.6f),
        CanonicalEmotion("nostalgia", -0.2f),
        CanonicalEmotion("gratitud", 0.8f),
        CanonicalEmotion("orgullo", 0.7f),
        CanonicalEmotion("celos", -0.5f),
        CanonicalEmotion("confusión", -0.3f),
        CanonicalEmotion("curiosidad", 0.4f),
        CanonicalEmotion("motivación", 0.7f),
    )

    /** Comma-separated canonical labels, ready to embed in an LLM prompt. */
    val promptLabels: String = all.joinToString(", ") { it.label }

    /**
     * Maps any reasonable Spanish spelling of an emotion (adjective, gendered
     * form, synonym, accentless typing) to its canonical entry, or null when
     * the label does not belong to the taxonomy.
     */
    fun canonicalize(label: String): CanonicalEmotion? = byNormalizedLabel[normalize(label)]

    private val variants: Map<String, String> = buildMap {
        fun variant(canonical: String, vararg forms: String) = forms.forEach { put(normalize(it), canonical) }

        variant("alegría", "feliz", "felicidad", "contento", "contenta", "alegre", "diversión", "divertido", "divertida", "euforia", "eufórico", "eufórica", "emocionado", "emocionada", "emoción", "humor", "risa", "risas")
        variant("tristeza", "triste", "deprimido", "deprimida", "depresión", "melancolía", "melancólico", "melancólica", "decepción", "decepcionado", "decepcionada", "rechazado", "rechazada", "rechazo", "vacío", "vacía", "desánimo", "desanimado", "desanimada")
        variant("ansiedad", "ansioso", "ansiosa", "nervioso", "nerviosa", "nervios", "preocupación", "preocupado", "preocupada", "estrés", "estresado", "estresada", "abrumado", "abrumada", "agobio", "agobiado", "agobiada", "angustia", "angustiado", "angustiada")
        variant("miedo", "temor", "asustado", "asustada", "pánico", "terror", "pavor")
        variant("enojo", "enojado", "enojada", "rabia", "ira", "molesto", "molesta", "molestia", "irritado", "irritada", "irritación", "fastidio", "fastidiado", "fastidiada", "furia", "furioso", "furiosa")
        variant("frustración", "frustrado", "frustrada", "impotencia")
        variant("aburrimiento", "aburrido", "aburrida")
        variant("cansancio", "cansado", "cansada", "cansadito", "cansadita", "agotado", "agotada", "agotamiento", "fatiga", "fatigado", "fatigada")
        variant("pereza", "perezoso", "perezosa", "desgano", "desgana", "flojera")
        variant("calma", "tranquilo", "tranquila", "tranquilidad", "relajado", "relajada", "relajación", "paz", "alivio", "aliviado", "aliviada", "serenidad", "sereno", "serena")
        variant("soledad", "solo", "sola", "aislamiento", "aislado", "aislada", "abandono", "abandonado", "abandonada")
        variant("vergüenza", "avergonzado", "avergonzada", "pena", "apenado", "apenada", "humillación", "humillado", "humillada")
        variant("culpa", "culpable", "arrepentido", "arrepentida", "arrepentimiento", "remordimiento")
        variant("deseo", "ganas", "antojo", "anhelo", "ansias")
        variant("excitación", "excitado", "excitada", "prendido", "prendida", "caliente", "arrecho", "arrecha", "morbo", "lujuria", "calentura")
        variant("placer", "gozo", "gusto", "disfrute", "goce", "deleite")
        variant("satisfacción", "satisfecho", "satisfecha", "realizado", "realizada", "plenitud", "pleno", "plena")
        variant("insatisfacción", "insatisfecho", "insatisfecha", "vacío existencial")
        variant("amor", "enamorado", "enamorada", "enamoramiento", "cariño", "afecto", "ternura", "querer")
        variant("atracción", "atraído", "atraída", "embelesado", "embelesada", "encanto", "flechazo")
        variant("esperanza", "esperanzado", "esperanzada", "ilusión", "ilusionado", "ilusionada", "optimismo", "optimista", "expectativa")
        variant("nostalgia", "nostálgico", "nostálgica", "añoranza", "extrañar", "melancolía dulce")
        variant("gratitud", "agradecido", "agradecida", "agradecimiento")
        variant("orgullo", "orgulloso", "orgullosa")
        variant("celos", "celoso", "celosa", "envidia", "envidioso", "envidiosa")
        variant("confusión", "confundido", "confundida", "duda", "dudas", "incertidumbre", "inseguridad", "inseguro", "insegura", "desconcierto", "desconcertado", "desconcertada", "indecisión")
        variant("curiosidad", "curioso", "curiosa", "intriga", "intrigado", "intrigada", "interés", "interesado", "interesada")
        variant("motivación", "motivado", "motivada", "determinación", "determinado", "determinada", "inspirado", "inspirada", "inspiración", "entusiasmo", "entusiasmado", "entusiasmada")
    }

    private val byNormalizedLabel: Map<String, CanonicalEmotion> = buildMap {
        val byLabel = all.associateBy { it.label }
        all.forEach { put(normalize(it.label), it) }
        variants.forEach { (variant, canonical) ->
            byLabel[canonical]?.let { putIfAbsent(variant, it) }
        }
    }

    private fun normalize(label: String): String =
        Normalizer.normalize(label.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
}
