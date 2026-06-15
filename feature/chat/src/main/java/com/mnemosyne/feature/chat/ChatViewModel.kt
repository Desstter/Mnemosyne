package com.mnemosyne.feature.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mnemosyne.core.domain.ai.ChatRole
import com.mnemosyne.core.domain.ai.ChatTurn
import com.mnemosyne.core.domain.usecase.AskMemoryUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChatMessage(
    val id: String,
    val role: ChatRole,
    val text: String,
    val supportingEntryIds: List<String> = emptyList(),
    /** Assistant placeholder shown while the answer is being generated. */
    val pending: Boolean = false,
)

data class ChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    val isResponding: Boolean = false,
)

@HiltViewModel
class ChatViewModel @Inject constructor(
    private val askMemory: AskMemoryUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    fun send(text: String) {
        val question = text.trim()
        if (question.isEmpty() || _uiState.value.isResponding) return

        // History excludes the pending placeholder; it is the real prior turns.
        val history = _uiState.value.messages
            .filterNot { it.pending }
            .map { ChatTurn(it.role, it.text) }

        val userMessage = ChatMessage(id = UUID.randomUUID().toString(), role = ChatRole.USER, text = question)
        val placeholder = ChatMessage(
            id = UUID.randomUUID().toString(),
            role = ChatRole.ASSISTANT,
            text = "",
            pending = true,
        )
        _uiState.update {
            it.copy(messages = it.messages + userMessage + placeholder, isResponding = true)
        }

        viewModelScope.launch {
            val answer = askMemory(question, history)
            _uiState.update { state ->
                state.copy(
                    messages = state.messages.map { message ->
                        if (message.id == placeholder.id) {
                            message.copy(
                                text = answer.answer,
                                supportingEntryIds = answer.supportingEntryIds,
                                pending = false,
                            )
                        } else {
                            message
                        }
                    },
                    isResponding = false,
                )
            }
        }
    }
}
