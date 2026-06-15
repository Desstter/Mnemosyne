package com.mnemosyne.core.data.ai

import java.text.Normalizer
import java.util.Locale

/**
 * Last line of defense before a person node enters the graph. Voice
 * transcripts capitalize fillers and question words arbitrarily, and even a
 * good LLM occasionally emits a pronoun as a person; once persisted, those
 * ghosts ("Qué", "Vale", "ella") poison every projection and insight. Every
 * person name — whatever engine produced it — must pass this gate.
 */
object PersonNameValidator {

    /** True when [name] can be a real person node ("Yo" is always valid: the author). */
    fun isValidPersonName(name: String): Boolean {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || trimmed.length > 60) return false
        if (trimmed.equals("yo", ignoreCase = true)) return true

        val words = normalize(trimmed).split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return false
        // Every word is a function word / filler → "por como", "que" etc.
        if (words.all { it in FORBIDDEN_WORDS }) return false
        // A bare role word is not an identity: "conductor" no, pero
        // "conductor amigo de Madeline" o "chico del gimnasio" sí.
        if (words.size == 1 && words.single() in BARE_ROLE_WORDS) return false
        if (words.size == 1 && words.single().length < 3) return false
        return true
    }

    private fun normalize(text: String): String =
        Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")

    /**
     * Pronouns, question words, conjunctions, fillers and other function
     * words (accent-stripped) that transcripts capitalize and extractors
     * mistake for names.
     */
    private val FORBIDDEN_WORDS = setOf(
        // Pronombres
        "el", "ella", "ellos", "ellas", "nosotros", "nosotras", "ustedes",
        "tu", "usted", "vos", "mi", "me", "te", "se", "le", "les", "lo", "la",
        "los", "las", "alguien", "nadie", "todos", "todas", "todo", "toda",
        "nada", "algo", "uno", "una", "otro", "otra", "quien", "quienes",
        "este", "esta", "esto", "ese", "esa", "eso", "aquel", "aquella", "aquello",
        // Interrogativos / relativos
        "que", "como", "cuando", "donde", "cual", "cuales", "cuanto", "cuanta",
        "cuantos", "cuantas", "porque",
        // Preposiciones / conjunciones / adverbios comunes
        "por", "para", "con", "sin", "sobre", "entre", "hasta", "desde",
        "pero", "aunque", "entonces", "luego", "despues", "antes", "ahora",
        "aqui", "alla", "ahi", "asi", "tambien", "tampoco", "muy", "mas",
        "menos", "bien", "mal", "si", "no", "ya", "aun", "casi", "solo",
        // Muletillas y arranques de frase hablada
        "vale", "bueno", "listo", "total", "igual", "claro", "obvio", "tipo",
        "pues", "osea", "sea", "mira", "oye", "imagina", "imaginate", "digamos",
        "saben", "sabes", "fin", "punto", "perdon", "gracias", "hola", "chao",
        "adios", "ok", "okay", "eh", "ah", "mmm", "umm", "nose",
        // Tiempo
        "hoy", "ayer", "manana", "anoche", "lunes", "martes", "miercoles",
        "jueves", "viernes", "sabado", "domingo", "enero", "febrero", "marzo",
        "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre",
        "noviembre", "diciembre", "semana", "mes", "ano", "dia", "noche", "tarde",
    )

    /**
     * Role/generic nouns that are not an identity on their own ("conductor"
     * could be anyone). As part of a descriptive multiword name they are fine
     * ("conductor amigo de Madeline"). Kinship terms are NOT here: in a
     * personal diary "mamá" or "mi hermana" do identify a unique person.
     */
    private val BARE_ROLE_WORDS = setOf(
        "conductor", "conductora", "chofer", "taxista", "amigo", "amiga",
        "chico", "chica", "muchacho", "muchacha", "joven", "senor", "senora",
        "senorita", "hombre", "mujer", "nino", "nina", "persona", "gente",
        "companero", "companera", "vecino", "vecina", "profesor", "profesora",
        "doctor", "doctora", "jefe", "jefa", "cliente", "clienta", "pasajero",
        "pasajera", "desconocido", "desconocida", "tipo", "tipa", "man",
    )
}
