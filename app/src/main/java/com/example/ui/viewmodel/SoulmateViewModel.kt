package com.example.ui.viewmodel

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.AiRepository
import com.example.data.AppSettings
import com.example.data.PortraitGenerationResult
import com.example.data.PortraitRequest
import com.example.data.ResponseLength
import com.example.data.SettingsRepository
import com.example.data.SoulmateRepository
import com.example.data.local.CharacterEntity
import com.example.data.local.CharacterSummary
import com.example.data.local.ConversationEntity
import com.example.data.local.ConversationWithCharacter
import com.example.data.local.MessageEntity
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "SoulmateViewModel"

sealed interface PortraitGenUiState {
    data object Idle : PortraitGenUiState
    data object Loading : PortraitGenUiState
    data class Success(val path: String) : PortraitGenUiState
    data class Notice(val message: String) : PortraitGenUiState
    data class Error(val message: String) : PortraitGenUiState
}

data class ChatUiState(
    val conversationId: Long? = null,
    val character: CharacterEntity? = null,
    val conversation: ConversationEntity? = null,
    val messages: List<MessageEntity> = emptyList(),
    val isGenerating: Boolean = false,
    val streamingText: String = "",
    val errorMessage: String? = null,
    val lastFailedPrompt: String? = null
)

class SoulmateViewModel(
    private val repository: SoulmateRepository,
    private val settingsRepository: SettingsRepository,
    private val aiRepository: AiRepository
) : ViewModel() {

    val isLiveAiConnected: Boolean = aiRepository.isLiveAiConnected

    val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val characterSummaries: StateFlow<List<CharacterSummary>> = repository.characterSummaries
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val characters: StateFlow<List<CharacterEntity>> = repository.characters
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val conversations: StateFlow<List<ConversationWithCharacter>> = repository.conversationsWithCharacters
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val characterCount: StateFlow<Int> = repository.characterCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val conversationCount: StateFlow<Int> = repository.conversationCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val messageCount: StateFlow<Int> = repository.messageCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val _chatState = MutableStateFlow(ChatUiState())
    val chatState: StateFlow<ChatUiState> = _chatState.asStateFlow()

    private val _portraitState = MutableStateFlow<PortraitGenUiState>(PortraitGenUiState.Idle)
    val portraitState: StateFlow<PortraitGenUiState> = _portraitState.asStateFlow()

    private var activeConversationJob: Job? = null
    private var activeMessagesJob: Job? = null
    private var activeCharacterJob: Job? = null
    private var generationJob: Job? = null

    fun openCharacterChat(characterId: Long, defaultTitle: String, onReady: (Long) -> Unit) {
        viewModelScope.launch {
            val convId = repository.getOrCreateLatestConversation(characterId, defaultTitle)
            openConversation(convId)
            onReady(convId)
        }
    }

    fun startNewConversation(characterId: Long, title: String, onReady: (Long) -> Unit) {
        viewModelScope.launch {
            val convId = repository.createNewConversation(characterId, title)
            openConversation(convId)
            onReady(convId)
        }
    }

    fun openConversation(conversationId: Long) {
        if (_chatState.value.conversationId == conversationId && activeMessagesJob?.isActive == true) {
            return
        }
        generationJob?.cancel()
        activeConversationJob?.cancel()
        activeMessagesJob?.cancel()
        activeCharacterJob?.cancel()

        _chatState.value = ChatUiState(conversationId = conversationId)

        activeConversationJob = viewModelScope.launch {
            repository.observeConversation(conversationId).collect { conv ->
                _chatState.update { it.copy(conversation = conv) }
                if (conv != null && _chatState.value.character?.id != conv.characterId) {
                    activeCharacterJob?.cancel()
                    activeCharacterJob = viewModelScope.launch {
                        repository.observeCharacter(conv.characterId).collect { ch ->
                            _chatState.update { it.copy(character = ch) }
                        }
                    }
                }
            }
        }

        activeMessagesJob = viewModelScope.launch {
            repository.observeMessages(conversationId).collect { msgs ->
                _chatState.update { it.copy(messages = msgs) }
            }
        }
    }

    fun sendMessage(rawText: String, renameFirstMessageTitle: Boolean = true) {
        val text = rawText.trim()
        if (text.isEmpty()) return
        val state = _chatState.value
        val conversationId = state.conversationId ?: return
        val character = state.character ?: return
        if (state.isGenerating) return

        generationJob?.cancel()
        generationJob = viewModelScope.launch {
            try {
                if (renameFirstMessageTitle && state.messages.isEmpty()) {
                    val autoTitle = text.replace("\n", " ").take(38).trim()
                    if (autoTitle.isNotEmpty()) {
                        repository.renameConversation(conversationId, autoTitle)
                    }
                }
                repository.addMessage(conversationId, isUser = true, text = text, isPlaceholder = false)
                requestReply(conversationId, character, text)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to send message", e)
                _chatState.update {
                    it.copy(
                        isGenerating = false,
                        streamingText = "",
                        errorMessage = e.localizedMessage ?: "Не удалось отправить сообщение.",
                        lastFailedPrompt = text
                    )
                }
            }
        }
    }

    fun retryLastMessage() {
        val state = _chatState.value
        val conversationId = state.conversationId ?: return
        val character = state.character ?: return
        val prompt = state.lastFailedPrompt ?: return
        if (state.isGenerating) return

        generationJob?.cancel()
        generationJob = viewModelScope.launch {
            try {
                requestReply(conversationId, character, prompt)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Retry failed", e)
                _chatState.update {
                    it.copy(
                        isGenerating = false,
                        streamingText = "",
                        errorMessage = e.localizedMessage ?: "Ошибка генерации ответа.",
                        lastFailedPrompt = prompt
                    )
                }
            }
        }
    }

    fun clearChatError() {
        _chatState.update { it.copy(errorMessage = null) }
    }

    private suspend fun requestReply(
        conversationId: Long,
        character: CharacterEntity,
        userPrompt: String
    ) {
        _chatState.update {
            it.copy(isGenerating = true, streamingText = "", errorMessage = null, lastFailedPrompt = null)
        }
        val history = repository.getMessages(conversationId)
        val currentSettings = settingsRepository.settingsFlow.first()
        var finalText = ""
        var isPlaceholder = true

        aiRepository.streamReply(
            character = character,
            history = history,
            userMessage = userPrompt,
            settings = currentSettings
        ).collect { chunk ->
            finalText = chunk.fullText
            isPlaceholder = chunk.isPlaceholder
            _chatState.update { it.copy(streamingText = chunk.fullText) }
        }

        if (finalText.isNotBlank()) {
            repository.addMessage(
                conversationId = conversationId,
                isUser = false,
                text = finalText,
                isPlaceholder = isPlaceholder
            )
            _chatState.update {
                it.copy(isGenerating = false, streamingText = "", errorMessage = null)
            }
        } else {
            _chatState.update {
                it.copy(
                    isGenerating = false,
                    streamingText = "",
                    errorMessage = "Модель вернула пустой ответ.",
                    lastFailedPrompt = userPrompt
                )
            }
        }
    }

    suspend fun saveAvatarFromUri(uri: Uri): String? = repository.saveAvatarFromUri(uri)

    suspend fun getCharacter(id: Long): CharacterEntity? = repository.getCharacter(id)

    fun saveCharacter(
        character: CharacterEntity,
        previousAvatarPath: String?,
        onSaved: (Long) -> Unit
    ) {
        viewModelScope.launch {
            val savedId = repository.saveCharacter(character, previousAvatarPath)
            onSaved(savedId)
        }
    }

    fun deleteCharacter(character: CharacterEntity, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            if (_chatState.value.character?.id == character.id) {
                generationJob?.cancel()
                _chatState.value = ChatUiState()
            }
            repository.deleteCharacter(character)
            onDeleted()
        }
    }

    fun generatePortrait(request: PortraitRequest) {
        viewModelScope.launch {
            _portraitState.value = PortraitGenUiState.Loading
            try {
                when (val result = aiRepository.generatePortrait(request)) {
                    is PortraitGenerationResult.Success ->
                        _portraitState.value = PortraitGenUiState.Success(result.localPath)
                    is PortraitGenerationResult.Error ->
                        _portraitState.value = PortraitGenUiState.Error(result.message)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Portrait generation failed", e)
                _portraitState.value = PortraitGenUiState.Error(
                    e.localizedMessage ?: "Не удалось сгенерировать портрет."
                )
            }
        }
    }

    fun resetPortraitState() {
        _portraitState.value = PortraitGenUiState.Idle
    }

    fun renameConversation(conversationId: Long, newTitle: String) {
        if (newTitle.isBlank()) return
        viewModelScope.launch {
            repository.renameConversation(conversationId, newTitle)
        }
    }

    fun deleteConversation(conversationId: Long, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            if (_chatState.value.conversationId == conversationId) {
                generationJob?.cancel()
                _chatState.value = ChatUiState()
            }
            repository.deleteConversation(conversationId)
            onDeleted()
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun setResponseLength(length: ResponseLength) {
        viewModelScope.launch { settingsRepository.setResponseLength(length) }
    }

    fun setCreativity(value: Float) {
        viewModelScope.launch { settingsRepository.setCreativity(value) }
    }

    fun setStreamingEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setStreamingEnabled(enabled) }
    }

    fun clearAllConversations() {
        viewModelScope.launch {
            generationJob?.cancel()
            _chatState.value = ChatUiState()
            repository.clearAllConversations()
        }
    }

    fun resetAllData() {
        viewModelScope.launch {
            generationJob?.cancel()
            _chatState.value = ChatUiState()
            repository.resetAllData()
        }
    }

    companion object {
        fun provideFactory(
            repository: SoulmateRepository,
            settingsRepository: SettingsRepository,
            aiRepository: AiRepository
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                SoulmateViewModel(repository, settingsRepository, aiRepository)
            }
        }
    }
}
