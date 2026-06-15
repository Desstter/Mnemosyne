package com.mnemosyne.feature.graph

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * Visual vocabulary of the life graph: the colour, glyph and human label of each
 * entity/relationship type. Kept in one place so the canvas, the legend, the type
 * chips and the detail sheet all speak the same language.
 */

/** Fill colour per node type. Tones align with the Mnemosyne palette (Color.kt). */
fun nodeColor(type: String): Color = when (type) {
    "user" -> Color(0xFF9D8CF5)
    "person" -> Color(0xFF6FCCBD)
    "emotion" -> Color(0xFFE07A6B)
    "activity" -> Color(0xFFF5D58E)
    "location" -> Color(0xFF7FB5E8)
    "dream" -> Color(0xFFC58CE8)
    "topic" -> Color(0xFF9E96B8)
    "media" -> Color(0xFFE89CC5)
    "food" -> Color(0xFFA8D672)
    "goal" -> Color(0xFF8FD4C2)
    "concept" -> Color(0xFFB0A6E0)
    "category" -> Color(0xFF7FB3B0)
    "app" -> Color(0xFF6FA8DC)
    "habit" -> Color(0xFFE6B45E)
    "situation" -> Color(0xFFD9A06B)
    "desire" -> Color(0xFFE890A8)
    "organization" -> Color(0xFF9FB07A)
    "object" -> Color(0xFFB8AE9E)
    else -> Color(0xFF8E8E8E)
}

/** Plural human label of an entity type, shown in chips and the legend. */
fun typeLabel(type: String): String = when (type) {
    "user" -> "yo"
    "person" -> "personas"
    "emotion" -> "emociones"
    "activity" -> "actividades"
    "location" -> "lugares"
    "dream" -> "sueños"
    "topic" -> "temas"
    "media" -> "medios"
    "food" -> "comida"
    "goal" -> "metas"
    "concept" -> "conceptos"
    "category" -> "categorías"
    "app" -> "apps"
    "habit" -> "hábitos"
    "situation" -> "situaciones"
    "desire" -> "deseos"
    "organization" -> "organizaciones"
    "object" -> "objetos"
    else -> type
}

/** Readable Spanish label of a relationship type, drawn on selected edges. */
fun relationLabel(type: String): String = when (type) {
    "mentions" -> "menciona"
    "knows" -> "conoce"
    "felt" -> "sintió"
    "attracted_to" -> "atraído a"
    "worried_about" -> "preocupado por"
    "participated_in" -> "participó en"
    "attended" -> "asistió a"
    "located_at" -> "en"
    "dreamed_of" -> "soñó con"
    "desires" -> "desea"
    "relates_to" -> "se relaciona con"
    "co_occurs_with" -> "coincide con"
    "is_a" -> "es un"
    "felt_during" -> "sintió durante"
    "did_with" -> "lo hizo con"
    "caused" -> "causó"
    "affects" -> "afecta a"
    else -> type.replace('_', ' ')
}

/**
 * Recency tint for the space–time colour mode: ancient nodes fade to a muted
 * slate, recent ones glow in their full type colour. [recency] is 0 (oldest in
 * view) .. 1 (most recent).
 */
fun timeColor(type: String, recency: Float): Color {
    val faded = Color(0xFF4A4458)
    return lerp(faded, nodeColor(type), recency.coerceIn(0f, 1f))
}
