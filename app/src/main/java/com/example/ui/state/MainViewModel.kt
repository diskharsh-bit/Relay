package com.example.ui.state

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.ChatRepository
import com.example.data.local.ConversationEntity
import com.example.data.local.MessageEntity
import com.example.data.media.GalleryImageSaver
import com.example.data.media.SaveImageOutcome
import com.example.data.media.TtsAudioPlayer
import com.example.data.media.VoiceRecorder
import com.example.data.security.AppSettingsStore
import com.example.data.security.ImageGenConfig
import com.example.data.security.ModelReference
import com.example.data.security.ProviderConfig
import com.example.data.security.ProviderPresets
import com.example.data.security.SttConfig
import com.example.data.security.ThemeMode
import com.example.data.security.TtsConfig
import com.example.network.AiChatClient
import com.example.network.ChatCompletionEvent
import com.example.network.ChatMessagePayload
import com.example.network.ConnectionTestResult
import com.example.network.ImageGenerationResult
import com.example.network.ModelsFetchResult
import com.example.network.RemoteModel
import com.example.network.SpeechSynthesisResult
import com.example.network.TranscriptionResult
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppScreen {
  CHAT,
  IMAGE,
  SETTINGS,
}

data class ConversationGroup(
  val label: String,
  val conversations: List<ConversationEntity>,
)

data class StreamingReplyState(
  val conversationId: String,
  val messageId: String,
  val modelName: String,
  val partialText: String,
)

sealed interface ProviderTestState {
  data object Idle : ProviderTestState

  data object Testing : ProviderTestState

  data class Success(val message: String) : ProviderTestState

  data class Error(val message: String) : ProviderTestState
}

data class ProviderUiState(
  val config: ProviderConfig,
  val apiKey: String,
  val testState: ProviderTestState = ProviderTestState.Idle,
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
  private val repository: ChatRepository,
  private val settingsStore: AppSettingsStore,
  private val aiClient: AiChatClient,
  private val voiceRecorder: VoiceRecorder,
  private val ttsPlayer: TtsAudioPlayer,
) : ViewModel() {

  private val _currentScreen = MutableStateFlow(AppScreen.CHAT)
  val currentScreen: StateFlow<AppScreen> = _currentScreen.asStateFlow()

  private val _themeMode = MutableStateFlow(settingsStore.getThemeMode())
  val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

  private val _activeConversationId = MutableStateFlow<String?>(null)
  val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

  private val _drawerSearchQuery = MutableStateFlow("")
  val drawerSearchQuery: StateFlow<String> = _drawerSearchQuery.asStateFlow()

  private val _inputText = MutableStateFlow("")
  val inputText: StateFlow<String> = _inputText.asStateFlow()

  private val _selectedModel = MutableStateFlow(settingsStore.getSelectedModel())
  val selectedModel: StateFlow<ModelReference?> = _selectedModel.asStateFlow()

  private val _recentModels = MutableStateFlow(settingsStore.getRecentModels())
  val recentModels: StateFlow<List<ModelReference>> = _recentModels.asStateFlow()

  private val _showModelPicker = MutableStateFlow(false)
  val showModelPicker: StateFlow<Boolean> = _showModelPicker.asStateFlow()

  private val _modelSearchQuery = MutableStateFlow("")
  val modelSearchQuery: StateFlow<String> = _modelSearchQuery.asStateFlow()

  private val _isLoadingModels = MutableStateFlow(false)
  val isLoadingModels: StateFlow<Boolean> = _isLoadingModels.asStateFlow()

  private val _modelsByProvider = MutableStateFlow<Map<String, List<RemoteModel>>>(emptyMap())
  val modelsByProvider: StateFlow<Map<String, List<RemoteModel>>> = _modelsByProvider.asStateFlow()

  private val _modelErrorsByProvider = MutableStateFlow<Map<String, String>>(emptyMap())
  val modelErrorsByProvider: StateFlow<Map<String, String>> =
    _modelErrorsByProvider.asStateFlow()

  private val _providersUi = MutableStateFlow(loadProviderUiList())
  val providersUi: StateFlow<List<ProviderUiState>> = _providersUi.asStateFlow()

  private val _streamingState = MutableStateFlow<StreamingReplyState?>(null)
  val streamingState: StateFlow<StreamingReplyState?> = _streamingState.asStateFlow()

  // Image Generation state
  private val _imageGenConfig = MutableStateFlow(settingsStore.getImageGenConfig())
  val imageGenConfig: StateFlow<ImageGenConfig> = _imageGenConfig.asStateFlow()

  private val _imagePrompt = MutableStateFlow("")
  val imagePrompt: StateFlow<String> = _imagePrompt.asStateFlow()

  private val _isGeneratingImage = MutableStateFlow(false)
  val isGeneratingImage: StateFlow<Boolean> = _isGeneratingImage.asStateFlow()

  private val _generatedImageBytes = MutableStateFlow<ByteArray?>(null)
  private val _generatedImageBitmap = MutableStateFlow<ImageBitmap?>(null)
  val generatedImageBitmap: StateFlow<ImageBitmap?> = _generatedImageBitmap.asStateFlow()

  private val _imageRevisedPrompt = MutableStateFlow<String?>(null)
  val imageRevisedPrompt: StateFlow<String?> = _imageRevisedPrompt.asStateFlow()

  private val _imageError = MutableStateFlow<String?>(null)
  val imageError: StateFlow<String?> = _imageError.asStateFlow()

  private val _imageSaveMessage = MutableStateFlow<String?>(null)
  val imageSaveMessage: StateFlow<String?> = _imageSaveMessage.asStateFlow()

  private val _requestSaveDocumentPicker = MutableStateFlow(false)
  val requestSaveDocumentPicker: StateFlow<Boolean> = _requestSaveDocumentPicker.asStateFlow()

  // Text-to-Speech state
  private val _ttsConfig = MutableStateFlow(settingsStore.getTtsConfig())
  val ttsConfig: StateFlow<TtsConfig> = _ttsConfig.asStateFlow()

  private val _ttsLoadingMessageId = MutableStateFlow<String?>(null)
  val ttsLoadingMessageId: StateFlow<String?> = _ttsLoadingMessageId.asStateFlow()

  private val _ttsPlayingMessageId = MutableStateFlow<String?>(null)
  val ttsPlayingMessageId: StateFlow<String?> = _ttsPlayingMessageId.asStateFlow()

  private val _ttsError = MutableStateFlow<String?>(null)
  val ttsError: StateFlow<String?> = _ttsError.asStateFlow()

  // Speech-to-Text state
  private val _sttConfig = MutableStateFlow(settingsStore.getSttConfig())
  val sttConfig: StateFlow<SttConfig> = _sttConfig.asStateFlow()

  private val _isRecordingAudio = MutableStateFlow(false)
  val isRecordingAudio: StateFlow<Boolean> = _isRecordingAudio.asStateFlow()

  private val _isTranscribingAudio = MutableStateFlow(false)
  val isTranscribingAudio: StateFlow<Boolean> = _isTranscribingAudio.asStateFlow()

  private val _sttError = MutableStateFlow<String?>(null)
  val sttError: StateFlow<String?> = _sttError.asStateFlow()

  private var streamJob: Job? = null
  private var ttsJob: Job? = null
  private var sttJob: Job? = null
  private var imageJob: Job? = null

  val allConversations: StateFlow<List<ConversationEntity>> =
    repository.conversations.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = emptyList(),
    )

  val groupedConversations: StateFlow<List<ConversationGroup>> =
    combine(allConversations, _drawerSearchQuery) { list, query ->
        val trimmed = query.trim()
        val filtered =
          if (trimmed.isEmpty()) list
          else list.filter { it.title.contains(trimmed, ignoreCase = true) }
        groupConversationsByDate(filtered)
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
      )

  val activeMessages: StateFlow<List<MessageEntity>> =
    _activeConversationId
      .flatMapLatest { convId ->
        if (convId == null) flowOf(emptyList()) else repository.observeMessages(convId)
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
      )

  private fun loadProviderUiList(): List<ProviderUiState> =
    settingsStore.getProviders().map { config ->
      ProviderUiState(
        config = config,
        apiKey = settingsStore.getApiKey(config.id),
      )
    }

  fun openSettings() {
    _providersUi.value = loadProviderUiList()
    _currentScreen.value = AppScreen.SETTINGS
    if (_modelsByProvider.value.isEmpty() && !_isLoadingModels.value) {
      refreshModels()
    }
  }

  fun closeSettings() {
    _currentScreen.value = AppScreen.CHAT
  }

  fun openImageScreen() {
    _currentScreen.value = AppScreen.IMAGE
    if (_modelsByProvider.value.isEmpty() && !_isLoadingModels.value) {
      refreshModels()
    }
  }

  fun closeImageScreen() {
    _currentScreen.value = AppScreen.CHAT
  }

  fun setThemeMode(mode: ThemeMode) {
    settingsStore.setThemeMode(mode)
    _themeMode.value = mode
  }

  fun updateDrawerSearchQuery(query: String) {
    _drawerSearchQuery.value = query
  }

  fun updateInputText(text: String) {
    _inputText.value = text
  }

  fun openModelPicker() {
    _showModelPicker.value = true
    if (_modelsByProvider.value.isEmpty() && !_isLoadingModels.value) {
      refreshModels()
    }
  }

  fun closeModelPicker() {
    _showModelPicker.value = false
    _modelSearchQuery.value = ""
  }

  fun updateModelSearchQuery(query: String) {
    _modelSearchQuery.value = query
  }

  fun selectModel(model: ModelReference) {
    _selectedModel.value = model
    settingsStore.setSelectedModel(model)
    val convId = _activeConversationId.value
    if (convId != null) {
      viewModelScope.launch {
        repository.updateConversationModel(convId, model.providerId, model.modelId)
      }
    }
    _showModelPicker.value = false
    _modelSearchQuery.value = ""
  }

  fun refreshModels() {
    if (_isLoadingModels.value) return
    viewModelScope.launch {
      _isLoadingModels.value = true
      val providers = settingsStore.getProviders()
      val results =
        providers
          .map { provider ->
            async {
              val apiKey = settingsStore.getApiKey(provider.id)
              provider.id to aiClient.fetchModels(provider.id, provider.baseUrl, apiKey)
            }
          }
          .awaitAll()

      val newModels = LinkedHashMap<String, List<RemoteModel>>()
      val newErrors = LinkedHashMap<String, String>()
      for ((providerId, result) in results) {
        when (result) {
          is ModelsFetchResult.Success -> newModels[providerId] = result.models
          is ModelsFetchResult.Failure -> newErrors[providerId] = result.errorMessage
        }
      }
      _modelsByProvider.value = newModels
      _modelErrorsByProvider.value = newErrors
      _isLoadingModels.value = false
    }
  }

  fun updateProviderConfig(providerId: String, baseUrl: String, apiKey: String) {
    val normalized = ProviderPresets.normalizeBaseUrl(baseUrl)
    settingsStore.updateProviderBaseUrl(providerId, normalized)
    settingsStore.setApiKey(providerId, apiKey)
    _providersUi.update { list ->
      list.map { item ->
        if (item.config.id == providerId) {
          item.copy(
            config = item.config.copy(baseUrl = normalized),
            apiKey = apiKey.trim(),
            testState = ProviderTestState.Idle,
          )
        } else {
          item
        }
      }
    }
  }

  fun testProviderConnection(providerId: String, baseUrl: String, apiKey: String) {
    val normalized = ProviderPresets.normalizeBaseUrl(baseUrl)
    settingsStore.updateProviderBaseUrl(providerId, normalized)
    settingsStore.setApiKey(providerId, apiKey)

    _providersUi.update { list ->
      list.map { item ->
        if (item.config.id == providerId) {
          item.copy(
            config = item.config.copy(baseUrl = normalized),
            apiKey = apiKey.trim(),
            testState = ProviderTestState.Testing,
          )
        } else {
          item
        }
      }
    }

    viewModelScope.launch {
      val result = aiClient.testConnection(normalized, apiKey.trim())
      val newState =
        when (result) {
          is ConnectionTestResult.Success ->
            ProviderTestState.Success(
              "Connected — ${result.modelCount} ${if (result.modelCount == 1) "model" else "models"} available"
            )
          is ConnectionTestResult.Failure -> ProviderTestState.Error(result.errorMessage)
        }
      _providersUi.update { list ->
        list.map { item ->
          if (item.config.id == providerId) item.copy(testState = newState) else item
        }
      }
      if (result is ConnectionTestResult.Success) {
        refreshModels()
      }
    }
  }

  // Image Generation actions
  fun updateImagePrompt(prompt: String) {
    _imagePrompt.value = prompt
  }

  fun updateImageConfig(providerId: String, modelId: String) {
    val updated = ImageGenConfig(providerId = providerId, modelId = modelId.trim())
    _imageGenConfig.value = updated
    settingsStore.setImageGenConfig(updated)
  }

  fun generateImage() {
    val prompt = _imagePrompt.value.trim()
    val config = _imageGenConfig.value
    if (prompt.isEmpty() || _isGeneratingImage.value) return
    if (config.modelId.isBlank()) {
      _imageError.value = "Enter or select an image model."
      return
    }

    val provider = settingsStore.getProviders().firstOrNull { it.id == config.providerId }
    if (provider == null) {
      _imageError.value = "Provider '${config.providerId}' not found."
      return
    }

    imageJob?.cancel()
    _isGeneratingImage.value = true
    _imageError.value = null
    _imageSaveMessage.value = null

    imageJob =
      viewModelScope.launch {
        val apiKey = settingsStore.getApiKey(provider.id)
        when (
          val result =
            aiClient.generateImage(
              baseUrl = provider.baseUrl,
              apiKey = apiKey,
              model = config.modelId,
              prompt = prompt,
            )
        ) {
          is ImageGenerationResult.Success -> {
            val bitmap =
              withContext(Dispatchers.Default) {
                BitmapFactory.decodeByteArray(result.imageBytes, 0, result.imageBytes.size)
                  ?.asImageBitmap()
              }
            if (bitmap == null) {
              _imageError.value = "Received invalid image bytes from server."
            } else {
              _generatedImageBytes.value = result.imageBytes
              _generatedImageBitmap.value = bitmap
              _imageRevisedPrompt.value = result.revisedPrompt
            }
          }
          is ImageGenerationResult.Failure -> {
            _imageError.value = result.errorMessage
          }
        }
        _isGeneratingImage.value = false
      }
  }

  fun saveGeneratedImageToGallery(context: Context) {
    val bytes = _generatedImageBytes.value ?: return
    viewModelScope.launch {
      when (val outcome = GalleryImageSaver.saveToGallery(context, bytes)) {
        is SaveImageOutcome.Saved -> _imageSaveMessage.value = outcome.label
        SaveImageOutcome.NeedsDocumentPicker -> _requestSaveDocumentPicker.value = true
        is SaveImageOutcome.Failure -> _imageSaveMessage.value = outcome.errorMessage
      }
    }
  }

  fun saveGeneratedImageToUri(context: Context, uri: Uri?) {
    _requestSaveDocumentPicker.value = false
    if (uri == null) return
    val bytes = _generatedImageBytes.value ?: return
    viewModelScope.launch {
      when (val outcome = GalleryImageSaver.saveToUri(context, uri, bytes)) {
        is SaveImageOutcome.Saved -> _imageSaveMessage.value = outcome.label
        is SaveImageOutcome.Failure -> _imageSaveMessage.value = outcome.errorMessage
        SaveImageOutcome.NeedsDocumentPicker -> Unit
      }
    }
  }

  // TTS actions
  fun updateTtsConfig(providerId: String, modelId: String, voice: String) {
    val updated =
      TtsConfig(
        providerId = providerId,
        modelId = modelId.trim().ifEmpty { "tts-1" },
        voice = voice.trim().ifEmpty { "alloy" },
      )
    _ttsConfig.value = updated
    settingsStore.setTtsConfig(updated)
  }

  fun toggleSpeakReply(messageId: String, text: String) {
    if (_ttsPlayingMessageId.value == messageId || _ttsLoadingMessageId.value == messageId) {
      stopTts()
      return
    }
    if (text.isBlank()) return

    stopTts()
    _ttsError.value = null
    val config = _ttsConfig.value
    val provider = settingsStore.getProviders().firstOrNull { it.id == config.providerId }
    if (provider == null) {
      _ttsError.value = "TTS provider '${config.providerId}' not found."
      return
    }

    _ttsLoadingMessageId.value = messageId
    ttsJob =
      viewModelScope.launch {
        val apiKey = settingsStore.getApiKey(provider.id)
        when (
          val result =
            aiClient.synthesizeSpeech(
              baseUrl = provider.baseUrl,
              apiKey = apiKey,
              model = config.modelId,
              input = text,
              voice = config.voice,
            )
        ) {
          is SpeechSynthesisResult.Success -> {
            _ttsLoadingMessageId.value = null
            _ttsPlayingMessageId.value = messageId
            ttsPlayer.play(
              audioBytes = result.audioBytes,
              extension = result.fileExtension,
              onCompleted = { _ttsPlayingMessageId.value = null },
              onError = { err ->
                _ttsPlayingMessageId.value = null
                _ttsError.value = err
              },
            )
          }
          is SpeechSynthesisResult.Failure -> {
            _ttsLoadingMessageId.value = null
            _ttsError.value = result.errorMessage
          }
        }
      }
  }

  fun stopTts() {
    ttsJob?.cancel()
    ttsJob = null
    ttsPlayer.stop()
    _ttsLoadingMessageId.value = null
    _ttsPlayingMessageId.value = null
  }

  fun dismissTtsError() {
    _ttsError.value = null
  }

  // STT actions
  fun updateSttConfig(providerId: String, modelId: String) {
    val updated =
      SttConfig(
        providerId = providerId,
        modelId = modelId.trim().ifEmpty { "whisper-1" },
      )
    _sttConfig.value = updated
    settingsStore.setSttConfig(updated)
  }

  fun startVoiceRecording() {
    if (_isRecordingAudio.value || _isTranscribingAudio.value) return
    _sttError.value = null
    val result = voiceRecorder.startRecording()
    if (result.isSuccess) {
      _isRecordingAudio.value = true
    } else {
      _sttError.value =
        "Could not start microphone: ${result.exceptionOrNull()?.localizedMessage ?: "recorder error"}"
    }
  }

  fun stopAndTranscribeRecording() {
    if (!_isRecordingAudio.value) return
    _isRecordingAudio.value = false
    val audioFile = voiceRecorder.stopRecording()
    if (audioFile == null) {
      _sttError.value = "Recording was too short or empty."
      return
    }

    val config = _sttConfig.value
    val provider = settingsStore.getProviders().firstOrNull { it.id == config.providerId }
    if (provider == null) {
      audioFile.delete()
      _sttError.value = "STT provider '${config.providerId}' not found."
      return
    }

    _isTranscribingAudio.value = true
    sttJob?.cancel()
    sttJob =
      viewModelScope.launch {
        try {
          val apiKey = settingsStore.getApiKey(provider.id)
          when (
            val result =
              aiClient.transcribeAudio(
                baseUrl = provider.baseUrl,
                apiKey = apiKey,
                model = config.modelId,
                audioFile = audioFile,
              )
          ) {
            is TranscriptionResult.Success -> {
              val current = _inputText.value
              _inputText.value =
                if (current.isBlank()) result.text
                else "${current.trimEnd()} ${result.text}"
            }
            is TranscriptionResult.Failure -> {
              _sttError.value = result.errorMessage
            }
          }
        } finally {
          audioFile.delete()
          _isTranscribingAudio.value = false
        }
      }
  }

  fun onAudioPermissionDenied() {
    _sttError.value = "Microphone permission is required for voice input."
  }

  fun dismissSttError() {
    _sttError.value = null
  }

  // Chat actions
  fun startNewChat() {
    stopStreaming(savePartial = true)
    stopTts()
    _activeConversationId.value = null
  }

  fun selectConversation(conversation: ConversationEntity) {
    if (_activeConversationId.value == conversation.id) return
    stopStreaming(savePartial = true)
    stopTts()
    _activeConversationId.value = conversation.id
    val pid = conversation.providerId
    val mid = conversation.modelId
    if (!pid.isNullOrBlank() && !mid.isNullOrBlank()) {
      val ref = ModelReference(pid, mid)
      _selectedModel.value = ref
      settingsStore.setSelectedModel(ref)
    }
  }

  fun renameConversation(id: String, newTitle: String) {
    viewModelScope.launch { repository.renameConversation(id, newTitle) }
  }

  fun deleteConversation(id: String) {
    if (_activeConversationId.value == id) {
      stopStreaming(savePartial = false)
      stopTts()
      _activeConversationId.value = null
    }
    viewModelScope.launch { repository.deleteConversation(id) }
  }

  fun sendMessage() {
    val text = _inputText.value.trim()
    if (text.isEmpty() || _streamingState.value != null) return

    val model = _selectedModel.value
    if (model == null) {
      openModelPicker()
      return
    }

    _inputText.value = ""
    viewModelScope.launch {
      val now = System.currentTimeMillis()
      val existingId = _activeConversationId.value
      val convId =
        if (existingId != null) {
          repository.updateConversationModel(existingId, model.providerId, model.modelId)
          existingId
        } else {
          val newId = UUID.randomUUID().toString()
          val title =
            text.lineSequence().firstOrNull()?.take(48)?.trim().orEmpty().ifEmpty { "New chat" }
          repository.upsertConversation(
            ConversationEntity(
              id = newId,
              title = title,
              providerId = model.providerId,
              modelId = model.modelId,
              createdAt = now,
              updatedAt = now,
            )
          )
          _activeConversationId.value = newId
          newId
        }

      val userMessage =
        MessageEntity(
          id = UUID.randomUUID().toString(),
          conversationId = convId,
          role = MessageEntity.ROLE_USER,
          content = text,
          modelName = null,
          errorMessage = null,
          createdAt = now,
        )
      repository.insertMessage(userMessage)
      repository.touchConversation(convId)

      settingsStore.recordRecentModel(model)
      _recentModels.value = settingsStore.getRecentModels()

      startAssistantStreaming(convId, model)
    }
  }

  fun stopStreaming(savePartial: Boolean = true) {
    val current = _streamingState.value ?: return
    streamJob?.cancel()
    streamJob = null
    _streamingState.value = null

    if (savePartial && current.partialText.isNotBlank()) {
      viewModelScope.launch {
        repository.insertMessage(
          MessageEntity(
            id = current.messageId,
            conversationId = current.conversationId,
            role = MessageEntity.ROLE_ASSISTANT,
            content = current.partialText,
            modelName = current.modelName,
            errorMessage = null,
            createdAt = System.currentTimeMillis(),
          )
        )
        repository.touchConversation(current.conversationId)
      }
    }
  }

  fun retryFailedMessage(failedMessage: MessageEntity) {
    if (_streamingState.value != null) return
    val model =
      _selectedModel.value
        ?: run {
          openModelPicker()
          return
        }
    viewModelScope.launch {
      repository.deleteMessage(failedMessage.id)
      startAssistantStreaming(failedMessage.conversationId, model)
    }
  }

  fun regenerateMessage(assistantMessage: MessageEntity) {
    if (_streamingState.value != null) return
    val model =
      _selectedModel.value
        ?: run {
          openModelPicker()
          return
        }
    stopTts()
    viewModelScope.launch {
      repository.deleteMessagesFrom(assistantMessage.conversationId, assistantMessage.createdAt)
      settingsStore.recordRecentModel(model)
      _recentModels.value = settingsStore.getRecentModels()
      startAssistantStreaming(assistantMessage.conversationId, model)
    }
  }

  private fun startAssistantStreaming(conversationId: String, model: ModelReference) {
    streamJob?.cancel()
    streamJob =
      viewModelScope.launch {
        val provider = settingsStore.getProviders().firstOrNull { it.id == model.providerId }
        if (provider == null) {
          repository.insertMessage(
            MessageEntity(
              id = UUID.randomUUID().toString(),
              conversationId = conversationId,
              role = MessageEntity.ROLE_ASSISTANT,
              content = "",
              modelName = model.modelId,
              errorMessage = "Provider '${model.providerId}' not found. Check Settings.",
              createdAt = System.currentTimeMillis(),
            )
          )
          return@launch
        }

        val apiKey = settingsStore.getApiKey(provider.id)
        val history =
          repository
            .getMessages(conversationId)
            .filter { it.errorMessage == null && it.content.isNotBlank() }
            .map { ChatMessagePayload(role = it.role, content = it.content) }

        val messageId = UUID.randomUUID().toString()
        val buffer = StringBuilder()
        _streamingState.value =
          StreamingReplyState(
            conversationId = conversationId,
            messageId = messageId,
            modelName = model.modelId,
            partialText = "",
          )

        var terminalHandled = false
        aiClient
          .streamChatCompletion(
            baseUrl = provider.baseUrl,
            apiKey = apiKey,
            model = model.modelId,
            messages = history,
          )
          .collect { event ->
            when (event) {
              is ChatCompletionEvent.Delta -> {
                buffer.append(event.text)
                _streamingState.value =
                  StreamingReplyState(
                    conversationId = conversationId,
                    messageId = messageId,
                    modelName = model.modelId,
                    partialText = buffer.toString(),
                  )
              }
              ChatCompletionEvent.Completed -> {
                terminalHandled = true
                _streamingState.value = null
                repository.insertMessage(
                  MessageEntity(
                    id = messageId,
                    conversationId = conversationId,
                    role = MessageEntity.ROLE_ASSISTANT,
                    content = buffer.toString(),
                    modelName = model.modelId,
                    errorMessage = null,
                    createdAt = System.currentTimeMillis(),
                  )
                )
                repository.touchConversation(conversationId)
              }
              is ChatCompletionEvent.Error -> {
                terminalHandled = true
                _streamingState.value = null
                repository.insertMessage(
                  MessageEntity(
                    id = messageId,
                    conversationId = conversationId,
                    role = MessageEntity.ROLE_ASSISTANT,
                    content = buffer.toString(),
                    modelName = model.modelId,
                    errorMessage = event.error.userMessage,
                    createdAt = System.currentTimeMillis(),
                  )
                )
                repository.touchConversation(conversationId)
              }
            }
          }

        if (!terminalHandled && _streamingState.value?.messageId == messageId) {
          _streamingState.value = null
          if (buffer.isNotEmpty()) {
            repository.insertMessage(
              MessageEntity(
                id = messageId,
                conversationId = conversationId,
                role = MessageEntity.ROLE_ASSISTANT,
                content = buffer.toString(),
                modelName = model.modelId,
                errorMessage = null,
                createdAt = System.currentTimeMillis(),
              )
            )
            repository.touchConversation(conversationId)
          }
        }
      }
  }

  private fun groupConversationsByDate(list: List<ConversationEntity>): List<ConversationGroup> {
    if (list.isEmpty()) return emptyList()
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val yesterday = today.minusDays(1)
    val weekAgo = today.minusDays(7)

    val todayList = ArrayList<ConversationEntity>()
    val yesterdayList = ArrayList<ConversationEntity>()
    val weekList = ArrayList<ConversationEntity>()
    val olderList = ArrayList<ConversationEntity>()

    for (conv in list) {
      val date = Instant.ofEpochMilli(conv.updatedAt).atZone(zone).toLocalDate()
      when {
        !date.isBefore(today) -> todayList.add(conv)
        date == yesterday -> yesterdayList.add(conv)
        !date.isBefore(weekAgo) -> weekList.add(conv)
        else -> olderList.add(conv)
      }
    }

    return buildList {
      if (todayList.isNotEmpty()) add(ConversationGroup("Today", todayList))
      if (yesterdayList.isNotEmpty()) add(ConversationGroup("Yesterday", yesterdayList))
      if (weekList.isNotEmpty()) add(ConversationGroup("Previous 7 Days", weekList))
      if (olderList.isNotEmpty()) add(ConversationGroup("Older", olderList))
    }
  }

  override fun onCleared() {
    streamJob?.cancel()
    ttsJob?.cancel()
    sttJob?.cancel()
    imageJob?.cancel()
    ttsPlayer.stop()
    voiceRecorder.stopAndCleanup()
    super.onCleared()
  }
}

class MainViewModelFactory(
  private val repository: ChatRepository,
  private val settingsStore: AppSettingsStore,
  private val aiClient: AiChatClient,
  private val voiceRecorder: VoiceRecorder,
  private val ttsPlayer: TtsAudioPlayer,
) : ViewModelProvider.Factory {
  @Suppress("UNCHECKED_CAST")
  override fun <T : ViewModel> create(modelClass: Class<T>): T {
    if (modelClass.isAssignableFrom(MainViewModel::class.java)) {
      return MainViewModel(repository, settingsStore, aiClient, voiceRecorder, ttsPlayer) as T
    }
    throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
  }
}
