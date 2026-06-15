package com.mnemosyne.core.domain.ai

/**
 * Converts free text into a dense vector. V1 ships a deterministic local
 * implementation (hashed projection); swapping in an on-device sentence
 * encoder or an API is a one-line DI change, like every other AI contract.
 */
interface TextEmbedder {
    /** Identifies the embedding space; vectors from different models never mix. */
    val modelId: String

    val dimensions: Int

    /** Returns an L2-normalized vector of [dimensions] floats. */
    suspend fun embed(text: String): FloatArray
}
