package com.mnemosyne.core.data.di

import com.mnemosyne.core.data.ai.DefaultEnrichmentPipeline
import com.mnemosyne.core.data.ai.DefaultGraphGenerator
import com.mnemosyne.core.data.ai.EmbeddingMemoryClusterer
import com.mnemosyne.core.data.ai.HashedProjectionTextEmbedder
import com.mnemosyne.core.data.ai.LlmChatMemorySystem
import com.mnemosyne.core.data.ai.LlmComprehensionEngine
import com.mnemosyne.core.data.ai.LlmGraphConsolidator
import com.mnemosyne.core.data.ai.LlmInsightGenerator
import com.mnemosyne.core.data.ai.LlmSelfModelGenerator
import com.mnemosyne.core.data.ai.SimplePatternDetector
import com.mnemosyne.core.data.ai.StatisticalInferenceEngine
import com.mnemosyne.core.data.llm.DataStoreLlmSettingsRepository
import com.mnemosyne.core.data.llm.DeepSeekLlmClient
import com.mnemosyne.core.data.llm.GeminiLlmClient
import com.mnemosyne.core.data.stt.DataStoreSttSettingsRepository
import com.mnemosyne.core.data.stt.WhisperSpeechToTextEngine
import com.mnemosyne.core.domain.ai.ChatMemorySystem
import com.mnemosyne.core.domain.ai.ComprehensionEngine
import com.mnemosyne.core.domain.ai.EnrichmentPipeline
import com.mnemosyne.core.domain.ai.GraphConsolidator
import com.mnemosyne.core.domain.ai.GraphGenerator
import com.mnemosyne.core.domain.ai.InferenceEngine
import com.mnemosyne.core.domain.ai.InsightGenerator
import com.mnemosyne.core.domain.ai.LlmClient
import com.mnemosyne.core.domain.ai.LlmSettingsRepository
import com.mnemosyne.core.domain.ai.MemoryClusterer
import com.mnemosyne.core.domain.ai.PatternDetector
import com.mnemosyne.core.domain.ai.SelfModelGenerator
import com.mnemosyne.core.domain.ai.SpeechToTextEngine
import com.mnemosyne.core.domain.ai.SttSettingsRepository
import com.mnemosyne.core.domain.ai.TextEmbedder
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/**
 * Swappable AI bindings. Replacing an engine with an on-device model or
 * another provider is a one-line change here; no other layer is affected.
 *
 * V2: all language understanding (comprehension, insights, chat, self-model)
 * goes through the opt-in frontier LLM. There are deliberately no heuristic
 * fallbacks: without a configured model nothing writes to the knowledge graph.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class AiModule {

    @Binds abstract fun bindSpeechToText(impl: WhisperSpeechToTextEngine): SpeechToTextEngine

    @Binds abstract fun bindSttSettingsRepository(impl: DataStoreSttSettingsRepository): SttSettingsRepository

    @Binds abstract fun bindComprehensionEngine(impl: LlmComprehensionEngine): ComprehensionEngine

    @Binds abstract fun bindTextEmbedder(impl: HashedProjectionTextEmbedder): TextEmbedder

    @Binds abstract fun bindMemoryClusterer(impl: EmbeddingMemoryClusterer): MemoryClusterer

    @Binds abstract fun bindPatternDetector(impl: SimplePatternDetector): PatternDetector

    @Binds abstract fun bindInferenceEngine(impl: StatisticalInferenceEngine): InferenceEngine

    @Binds abstract fun bindInsightGenerator(impl: LlmInsightGenerator): InsightGenerator

    @Binds abstract fun bindGraphGenerator(impl: DefaultGraphGenerator): GraphGenerator

    @Binds abstract fun bindChatMemorySystem(impl: LlmChatMemorySystem): ChatMemorySystem

    @Binds abstract fun bindSelfModelGenerator(impl: LlmSelfModelGenerator): SelfModelGenerator

    @Binds abstract fun bindGraphConsolidator(impl: LlmGraphConsolidator): GraphConsolidator

    @Binds abstract fun bindEnrichmentPipeline(impl: DefaultEnrichmentPipeline): EnrichmentPipeline

    // region LLM frontera (Fase 4) — proveedores intercambiables

    @Binds abstract fun bindLlmSettingsRepository(impl: DataStoreLlmSettingsRepository): LlmSettingsRepository

    @Binds @IntoSet abstract fun bindGeminiClient(impl: GeminiLlmClient): LlmClient

    @Binds @IntoSet abstract fun bindDeepSeekClient(impl: DeepSeekLlmClient): LlmClient

    // endregion
}
