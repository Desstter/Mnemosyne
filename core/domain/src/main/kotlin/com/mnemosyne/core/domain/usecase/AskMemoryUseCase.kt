package com.mnemosyne.core.domain.usecase

import com.mnemosyne.core.domain.ai.ChatMemorySystem
import com.mnemosyne.core.domain.ai.ChatTurn
import com.mnemosyne.core.domain.ai.MemoryAnswer
import javax.inject.Inject

/**
 * Conversational query over the memory: delegates to the [ChatMemorySystem],
 * which retrieves relevant experiences and answers grounded on them, citing the
 * entries it used. [history] keeps the thread coherent across follow-ups.
 */
class AskMemoryUseCase @Inject constructor(
    private val chatMemorySystem: ChatMemorySystem,
) {
    suspend operator fun invoke(question: String, history: List<ChatTurn> = emptyList()): MemoryAnswer =
        chatMemorySystem.ask(question, history)
}
