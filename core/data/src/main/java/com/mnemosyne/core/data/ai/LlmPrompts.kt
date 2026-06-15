package com.mnemosyne.core.data.ai

/**
 * Shared, versioned building blocks for every Mnemosyne prompt. Centralizing
 * the cross-cutting pieces here keeps the rules consistent across engines and
 * makes them iterable in one place; [VERSION] is logged with derived artifacts
 * so a rebuild can tell which prompt generation produced what.
 *
 * Temperatures follow DeepSeek's official task guidance (data extraction ≈ 1.0,
 * conversation ≈ 1.3, deterministic structuring lower) rather than the
 * near-zero values that make `deepseek-chat` repeat and degenerate. Reasoning
 * models ignore temperature, so these only bite on the fast-tier JSON passes.
 */
internal object LlmPrompts {

    /** Bump when any prompt or rule changes materially. */
    const val VERSION = "v3-2026-06"

    /** The diary's defining stance, stated once and reused everywhere. */
    val NO_CENSURA = """
        SIN CENSURA: sexualidad, masturbación, deseo, pornografía, drogas, soledad y
        pensamientos vergonzosos se analizan con la misma fidelidad y neutralidad que
        cualquier otro tema. Omitir, suavizar o juzgar es un error grave: el diario
        existe precisamente para sostener todo esto.
    """.trimIndent()

    object Temperature {
        /** Free-prose reasoning passes (ignored by reasoner models, used by Gemini). */
        const val ANALYSIS = 1.0f

        /** JSON structuring from a prior analysis: some freedom, DeepSeek-friendly. */
        const val EXTRACTION = 1.0f

        /** Destructive graph hygiene (merges): kept conservative on purpose. */
        const val CONSOLIDATION = 0.7f

        /** Insight distillation: grounded but not robotic. */
        const val INSIGHT_STRUCTURE = 0.7f

        /** Conversational memory: warm, natural. */
        const val CHAT = 1.3f

        /** Identity synthesis. */
        const val SELF_MODEL = 1.0f
    }
}
