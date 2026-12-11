package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.AppDatabase
import com.example.data.local.ChatRepository
import com.example.data.media.TtsAudioPlayer
import com.example.data.media.VoiceRecorder
import com.example.data.security.AndroidSecureSettingsStore
import com.example.network.OpenAiCompatibleClient
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.ImageScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.state.AppScreen
import com.example.ui.state.MainViewModel
import com.example.ui.state.MainViewModelFactory
import com.example.ui.theme.RelayTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    val database = AppDatabase.getInstance(applicationContext)
    val repository = ChatRepository(database.chatDao())
    val settingsStore = AndroidSecureSettingsStore(applicationContext)
    val aiClient = OpenAiCompatibleClient()
    val voiceRecorder = VoiceRecorder(applicationContext)
    val ttsPlayer = TtsAudioPlayer(applicationContext)
    val factory = MainViewModelFactory(repository, settingsStore, aiClient, voiceRecorder, ttsPlayer)

    setContent {
      val viewModel: MainViewModel = viewModel(factory = factory)
      val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
      val currentScreen by viewModel.currentScreen.collectAsStateWithLifecycle()
      val activeConversationId by viewModel.activeConversationId.collectAsStateWithLifecycle()
      val messages by viewModel.activeMessages.collectAsStateWithLifecycle()
      val streamingState by viewModel.streamingState.collectAsStateWithLifecycle()
      val inputText by viewModel.inputText.collectAsStateWithLifecycle()
      val selectedModel by viewModel.selectedModel.collectAsStateWithLifecycle()
      val groupedConversations by viewModel.groupedConversations.collectAsStateWithLifecycle()
      val drawerSearchQuery by viewModel.drawerSearchQuery.collectAsStateWithLifecycle()
      val showModelPicker by viewModel.showModelPicker.collectAsStateWithLifecycle()
      val providersUi by viewModel.providersUi.collectAsStateWithLifecycle()
      val modelsByProvider by viewModel.modelsByProvider.collectAsStateWithLifecycle()
      val modelErrorsByProvider by viewModel.modelErrorsByProvider.collectAsStateWithLifecycle()
      val recentModels by viewModel.recentModels.collectAsStateWithLifecycle()
      val modelSearchQuery by viewModel.modelSearchQuery.collectAsStateWithLifecycle()
      val isLoadingModels by viewModel.isLoadingModels.collectAsStateWithLifecycle()

      val ttsConfig by viewModel.ttsConfig.collectAsStateWithLifecycle()
      val ttsLoadingMessageId by viewModel.ttsLoadingMessageId.collectAsStateWithLifecycle()
      val ttsPlayingMessageId by viewModel.ttsPlayingMessageId.collectAsStateWithLifecycle()
      val ttsError by viewModel.ttsError.collectAsStateWithLifecycle()

      val sttConfig by viewModel.sttConfig.collectAsStateWithLifecycle()
      val isRecordingAudio by viewModel.isRecordingAudio.collectAsStateWithLifecycle()
      val isTranscribingAudio by viewModel.isTranscribingAudio.collectAsStateWithLifecycle()
      val sttError by viewModel.sttError.collectAsStateWithLifecycle()

      val imageGenConfig by viewModel.imageGenConfig.collectAsStateWithLifecycle()
      val imagePrompt by viewModel.imagePrompt.collectAsStateWithLifecycle()
      val isGeneratingImage by viewModel.isGeneratingImage.collectAsStateWithLifecycle()
      val generatedImageBitmap by viewModel.generatedImageBitmap.collectAsStateWithLifecycle()
      val imageRevisedPrompt by viewModel.imageRevisedPrompt.collectAsStateWithLifecycle()
      val imageError by viewModel.imageError.collectAsStateWithLifecycle()
      val imageSaveMessage by viewModel.imageSaveMessage.collectAsStateWithLifecycle()
      val requestSaveDocumentPicker by viewModel.requestSaveDocumentPicker.collectAsStateWithLifecycle()

      RelayTheme(themeMode = themeMode) {
        when (currentScreen) {
          AppScreen.CHAT -> {
            ChatScreen(
              activeConversationId = activeConversationId,
              messages = messages,
              streamingState = streamingState,
              inputText = inputText,
              selectedModel = selectedModel,
              groupedConversations = groupedConversations,
              drawerSearchQuery = drawerSearchQuery,
              showModelPicker = showModelPicker,
              providers = providersUi.map { it.config },
              modelsByProvider = modelsByProvider,
              modelErrorsByProvider = modelErrorsByProvider,
              recentModels = recentModels,
              modelSearchQuery = modelSearchQuery,
              isLoadingModels = isLoadingModels,
              ttsLoadingMessageId = ttsLoadingMessageId,
              ttsPlayingMessageId = ttsPlayingMessageId,
              ttsError = ttsError,
              isRecordingAudio = isRecordingAudio,
              isTranscribingAudio = isTranscribingAudio,
              sttError = sttError,
              onInputTextChange = viewModel::updateInputText,
              onSendMessage = viewModel::sendMessage,
              onStopStreaming = { viewModel.stopStreaming(savePartial = true) },
              onRetryFailedMessage = viewModel::retryFailedMessage,
              onRegenerateMessage = viewModel::regenerateMessage,
              onToggleSpeakReply = viewModel::toggleSpeakReply,
              onDismissTtsError = viewModel::dismissTtsError,
              onStartRecording = viewModel::startVoiceRecording,
              onStopAndTranscribe = viewModel::stopAndTranscribeRecording,
              onAudioPermissionDenied = viewModel::onAudioPermissionDenied,
              onDismissSttError = viewModel::dismissSttError,
              onNewChat = viewModel::startNewChat,
              onSelectConversation = viewModel::selectConversation,
              onRenameConversation = viewModel::renameConversation,
              onDeleteConversation = viewModel::deleteConversation,
              onDrawerSearchChange = viewModel::updateDrawerSearchQuery,
              onOpenModelPicker = viewModel::openModelPicker,
              onCloseModelPicker = viewModel::closeModelPicker,
              onModelSearchChange = viewModel::updateModelSearchQuery,
              onRefreshModels = viewModel::refreshModels,
              onSelectModel = viewModel::selectModel,
              onOpenImages = viewModel::openImageScreen,
              onOpenSettings = viewModel::openSettings,
            )
          }
          AppScreen.IMAGE -> {
            ImageScreen(
              providers = providersUi.map { it.config },
              config = imageGenConfig,
              modelsByProvider = modelsByProvider,
              isLoadingModels = isLoadingModels,
              prompt = imagePrompt,
              isGenerating = isGeneratingImage,
              generatedBitmap = generatedImageBitmap,
              revisedPrompt = imageRevisedPrompt,
              errorMessage = imageError,
              saveMessage = imageSaveMessage,
              requestDocumentPicker = requestSaveDocumentPicker,
              onConfigChange = viewModel::updateImageConfig,
              onPromptChange = viewModel::updateImagePrompt,
              onRefreshModels = viewModel::refreshModels,
              onGenerate = viewModel::generateImage,
              onSaveToGallery = { viewModel.saveGeneratedImageToGallery(applicationContext) },
              onSaveToUri = { uri -> viewModel.saveGeneratedImageToUri(applicationContext, uri) },
              onBack = viewModel::closeImageScreen,
            )
          }
          AppScreen.SETTINGS -> {
            SettingsScreen(
              themeMode = themeMode,
              providers = providersUi,
              ttsConfig = ttsConfig,
              sttConfig = sttConfig,
              modelsByProvider = modelsByProvider,
              isLoadingModels = isLoadingModels,
              onThemeModeChange = viewModel::setThemeMode,
              onSaveProvider = viewModel::updateProviderConfig,
              onTestConnection = viewModel::testProviderConnection,
              onSaveTtsConfig = viewModel::updateTtsConfig,
              onSaveSttConfig = viewModel::updateSttConfig,
              onRefreshModels = viewModel::refreshModels,
              onBack = viewModel::closeSettings,
            )
          }
        }
      }
    }
  }
}
