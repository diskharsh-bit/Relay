package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.local.ConversationEntity
import com.example.data.local.MessageEntity
import com.example.data.security.ModelReference
import com.example.data.security.ProviderConfig
import com.example.network.RemoteModel
import com.example.ui.components.HistoryDrawerContent
import com.example.ui.components.MarkdownText
import com.example.ui.components.ModelPickerSheet
import com.example.ui.state.ConversationGroup
import com.example.ui.state.StreamingReplyState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ChatScreen(
  activeConversationId: String?,
  messages: List<MessageEntity>,
  streamingState: StreamingReplyState?,
  inputText: String,
  selectedModel: ModelReference?,
  groupedConversations: List<ConversationGroup>,
  drawerSearchQuery: String,
  showModelPicker: Boolean,
  providers: List<ProviderConfig>,
  modelsByProvider: Map<String, List<RemoteModel>>,
  modelErrorsByProvider: Map<String, String>,
  recentModels: List<ModelReference>,
  modelSearchQuery: String,
  isLoadingModels: Boolean,
  ttsLoadingMessageId: String?,
  ttsPlayingMessageId: String?,
  ttsError: String?,
  isRecordingAudio: Boolean,
  isTranscribingAudio: Boolean,
  sttError: String?,
  onInputTextChange: (String) -> Unit,
  onSendMessage: () -> Unit,
  onStopStreaming: () -> Unit,
  onRetryFailedMessage: (MessageEntity) -> Unit,
  onRegenerateMessage: (MessageEntity) -> Unit,
  onToggleSpeakReply: (messageId: String, text: String) -> Unit,
  onDismissTtsError: () -> Unit,
  onStartRecording: () -> Unit,
  onStopAndTranscribe: () -> Unit,
  onAudioPermissionDenied: () -> Unit,
  onDismissSttError: () -> Unit,
  onNewChat: () -> Unit,
  onSelectConversation: (ConversationEntity) -> Unit,
  onRenameConversation: (String, String) -> Unit,
  onDeleteConversation: (String) -> Unit,
  onDrawerSearchChange: (String) -> Unit,
  onOpenModelPicker: () -> Unit,
  onCloseModelPicker: () -> Unit,
  onModelSearchChange: (String) -> Unit,
  onRefreshModels: () -> Unit,
  onSelectModel: (ModelReference) -> Unit,
  onOpenImages: () -> Unit,
  onOpenSettings: () -> Unit,
) {
  val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
  val scope = rememberCoroutineScope()
  val listState = rememberLazyListState()
  val context = LocalContext.current

  val audioPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) {
        onStartRecording()
      } else {
        onAudioPermissionDenied()
      }
    }

  val activeStream = streamingState?.takeIf { it.conversationId == activeConversationId }
  LaunchedEffect(messages.size, activeStream?.partialText?.length) {
    val totalItems = messages.size + if (activeStream != null) 1 else 0
    if (totalItems > 0) {
      listState.scrollToItem(totalItems - 1)
    }
  }

  ModalNavigationDrawer(
    drawerState = drawerState,
    drawerContent = {
      HistoryDrawerContent(
        groups = groupedConversations,
        activeConversationId = activeConversationId,
        searchQuery = drawerSearchQuery,
        onSearchQueryChange = onDrawerSearchChange,
        onSelectConversation = { conv ->
          onSelectConversation(conv)
          scope.launch { drawerState.close() }
        },
        onRenameConversation = onRenameConversation,
        onDeleteConversation = onDeleteConversation,
        onOpenImages = {
          scope.launch { drawerState.close() }
          onOpenImages()
        },
        onOpenSettings = {
          scope.launch { drawerState.close() }
          onOpenSettings()
        },
      )
    },
  ) {
    Scaffold(
      containerColor = MaterialTheme.colorScheme.background,
      contentWindowInsets = WindowInsets(0),
      topBar = {
        ChatTopBar(
          modelLabel = selectedModel?.modelId ?: stringResource(R.string.select_model),
          onMenuClick = { scope.launch { drawerState.open() } },
          onModelClick = onOpenModelPicker,
          onNewChatClick = onNewChat,
        )
      },
      bottomBar = {
        ChatInputBar(
          text = inputText,
          isReplying = streamingState != null,
          isRecording = isRecordingAudio,
          isTranscribing = isTranscribingAudio,
          audioError = sttError ?: ttsError,
          onDismissAudioError = {
            if (sttError != null) onDismissSttError()
            if (ttsError != null) onDismissTtsError()
          },
          onTextChange = onInputTextChange,
          onMicClick = {
            if (isRecordingAudio) {
              onStopAndTranscribe()
            } else {
              val hasPerm =
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                  PackageManager.PERMISSION_GRANTED
              if (hasPerm) {
                onStartRecording()
              } else {
                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
              }
            }
          },
          onSend = onSendMessage,
          onStop = onStopStreaming,
        )
      },
    ) { innerPadding ->
      Box(
        modifier = Modifier.fillMaxSize().padding(innerPadding),
        contentAlignment = Alignment.TopCenter,
      ) {
        if (messages.isEmpty() && activeStream == null) {
          EmptyChatGreeting(
            selectedModel = selectedModel,
            onOpenModelPicker = onOpenModelPicker,
            onOpenSettings = onOpenSettings,
          )
        } else {
          LazyColumn(
            state = listState,
            modifier = Modifier.widthIn(max = 680.dp).fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
          ) {
            itemsIndexed(
              items = messages,
              key = { _, msg -> msg.id },
            ) { index, message ->
              if (message.role == MessageEntity.ROLE_USER) {
                UserMessageBubble(content = message.content)
              } else {
                val isLastAssistant = index == messages.lastIndex && activeStream == null
                AssistantMessageBlock(
                  message = message,
                  showRegenerate = isLastAssistant && message.errorMessage == null,
                  isTtsLoading = ttsLoadingMessageId == message.id,
                  isTtsPlaying = ttsPlayingMessageId == message.id,
                  onToggleSpeak = { onToggleSpeakReply(message.id, message.content) },
                  onRetry = { onRetryFailedMessage(message) },
                  onRegenerate = { onRegenerateMessage(message) },
                )
              }
            }

            if (activeStream != null) {
              item(key = "streaming_reply") {
                StreamingAssistantBlock(streaming = activeStream)
              }
            }
          }
        }
      }
    }
  }

  if (showModelPicker) {
    ModelPickerSheet(
      providers = providers,
      modelsByProvider = modelsByProvider,
      modelErrorsByProvider = modelErrorsByProvider,
      recentModels = recentModels,
      selectedModel = selectedModel,
      searchQuery = modelSearchQuery,
      isLoading = isLoadingModels,
      onSearchQueryChange = onModelSearchChange,
      onRefresh = onRefreshModels,
      onSelectModel = onSelectModel,
      onOpenSettings = onOpenSettings,
      onDismiss = onCloseModelPicker,
    )
  }
}

@Composable
private fun ChatTopBar(
  modelLabel: String,
  onMenuClick: () -> Unit,
  onModelClick: () -> Unit,
  onNewChatClick: () -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.surface,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column {
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = onMenuClick,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("menu_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Menu,
            contentDescription = stringResource(R.string.menu_button_desc),
            tint = MaterialTheme.colorScheme.onSurface,
          )
        }

        Box(
          modifier = Modifier.weight(1f),
          contentAlignment = Alignment.Center,
        ) {
          Surface(
            onClick = onModelClick,
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier =
              Modifier.minimumInteractiveComponentSize()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                .testTag("model_selector_button"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.Center,
            ) {
              Text(
                text = modelLabel,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
              )
              Spacer(modifier = Modifier.width(4.dp))
              Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = stringResource(R.string.change_model_desc),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }

        IconButton(
          onClick = onNewChatClick,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("new_chat_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.AddComment,
            contentDescription = stringResource(R.string.new_chat_desc),
            tint = MaterialTheme.colorScheme.onSurface,
          )
        }
      }
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
  }
}

@Composable
private fun EmptyChatGreeting(
  selectedModel: ModelReference?,
  onOpenModelPicker: () -> Unit,
  onOpenSettings: () -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp),
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(
      text = "Hello. How can I help?",
      style = MaterialTheme.typography.titleLarge,
      color = MaterialTheme.colorScheme.onSurface,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(8.dp))
    if (selectedModel == null) {
      Text(
        text = "Choose a model or configure a provider to start.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(12.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(
          onClick = onOpenModelPicker,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("empty_select_model_btn"),
        ) {
          Text(stringResource(R.string.select_model))
        }
        TextButton(
          onClick = onOpenSettings,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("empty_settings_btn"),
        ) {
          Text(stringResource(R.string.settings))
        }
      }
    } else {
      Text(
        text = selectedModel.modelId,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
    }
  }
}

@Composable
private fun UserMessageBubble(content: String) {
  BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
    val bubbleMaxWidth = maxWidth * 0.84f
    Box(
      modifier = Modifier.fillMaxWidth(),
      contentAlignment = Alignment.CenterEnd,
    ) {
      Surface(
        shape =
          RoundedCornerShape(
            topStart = 18.dp,
            topEnd = 18.dp,
            bottomStart = 18.dp,
            bottomEnd = 4.dp,
          ),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.widthIn(max = bubbleMaxWidth),
      ) {
        SelectionContainer {
          Text(
            text = content,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun AssistantMessageBlock(
  message: MessageEntity,
  showRegenerate: Boolean,
  isTtsLoading: Boolean,
  isTtsPlaying: Boolean,
  onToggleSpeak: () -> Unit,
  onRetry: () -> Unit,
  onRegenerate: () -> Unit,
) {
  val clipboardManager = LocalClipboardManager.current
  var copied by remember { mutableStateOf(false) }

  LaunchedEffect(copied) {
    if (copied) {
      delay(1500)
      copied = false
    }
  }

  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Text(
      text = message.modelName ?: "Assistant",
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    if (message.content.isNotBlank()) {
      MarkdownText(
        markdown = message.content,
        modifier = Modifier.fillMaxWidth(),
      )
    }

    if (message.errorMessage != null) {
      ChatErrorCard(
        errorMessage = message.errorMessage,
        onRetry = onRetry,
      )
    }

    if (message.content.isNotBlank()) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = {
            clipboardManager.setText(AnnotatedString(message.content))
            copied = true
          },
          modifier = Modifier.minimumInteractiveComponentSize().testTag("copy_reply_button"),
        ) {
          Icon(
            imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
            contentDescription =
              if (copied) stringResource(R.string.copied) else stringResource(R.string.copy_desc),
            tint =
              if (copied) MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
          )
        }

        IconButton(
          onClick = onToggleSpeak,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("tts_play_button"),
        ) {
          if (isTtsLoading) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              strokeWidth = 2.dp,
            )
          } else {
            Icon(
              imageVector =
                if (isTtsPlaying) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.VolumeUp,
              contentDescription =
                if (isTtsPlaying) stringResource(R.string.stop_speech_desc)
                else stringResource(R.string.play_speech_desc),
              tint =
                if (isTtsPlaying) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(19.dp),
            )
          }
        }

        if (showRegenerate) {
          IconButton(
            onClick = onRegenerate,
            modifier =
              Modifier.minimumInteractiveComponentSize().testTag("regenerate_reply_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Refresh,
              contentDescription = stringResource(R.string.regenerate_desc),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun StreamingAssistantBlock(streaming: StreamingReplyState) {
  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Text(
      text = streaming.modelName,
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    if (streaming.partialText.isEmpty()) {
      Text(
        text = "Thinking...",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    } else {
      MarkdownText(
        markdown = streaming.partialText,
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}

@Composable
private fun ChatErrorCard(
  errorMessage: String,
  onRetry: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.errorContainer,
    modifier = Modifier.fillMaxWidth().testTag("chat_error_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.ErrorOutline,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onErrorContainer,
          modifier = Modifier.size(20.dp).padding(top = 2.dp),
        )
        Text(
          text = errorMessage,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onErrorContainer,
          modifier = Modifier.weight(1f),
        )
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
      ) {
        TextButton(
          onClick = onRetry,
          colors =
            ButtonDefaults.textButtonColors(
              contentColor = MaterialTheme.colorScheme.onErrorContainer,
            ),
          modifier = Modifier.minimumInteractiveComponentSize().testTag("retry_error_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(stringResource(R.string.retry), fontWeight = FontWeight.SemiBold)
        }
      }
    }
  }
}

@Composable
private fun ChatInputBar(
  text: String,
  isReplying: Boolean,
  isRecording: Boolean,
  isTranscribing: Boolean,
  audioError: String?,
  onDismissAudioError: () -> Unit,
  onTextChange: (String) -> Unit,
  onMicClick: () -> Unit,
  onSend: () -> Unit,
  onStop: () -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.surface,
    modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding(),
  ) {
    Column {
      if (audioError != null) {
        Surface(
          color = MaterialTheme.colorScheme.errorContainer,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = audioError,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.weight(1f),
            )
            IconButton(
              onClick = onDismissAudioError,
              modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
              Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Dismiss error",
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        OutlinedTextField(
          value = text,
          onValueChange = onTextChange,
          placeholder = {
            Text(
              when {
                isRecording -> "Recording..."
                isTranscribing -> "Transcribing..."
                else -> stringResource(R.string.message_input_hint)
              }
            )
          },
          maxLines = 5,
          shape = RoundedCornerShape(22.dp),
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
              unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
              focusedBorderColor = MaterialTheme.colorScheme.primary,
              unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
            ),
          modifier = Modifier.weight(1f).testTag("chat_message_input"),
        )

        // Mic / STT button
        FilledTonalIconButton(
          onClick = onMicClick,
          enabled = !isTranscribing && !isReplying,
          colors =
            IconButtonDefaults.filledTonalIconButtonColors(
              containerColor =
                if (isRecording) MaterialTheme.colorScheme.errorContainer
                else MaterialTheme.colorScheme.surfaceContainerHigh,
              contentColor =
                if (isRecording) MaterialTheme.colorScheme.onErrorContainer
                else MaterialTheme.colorScheme.onSurfaceVariant,
            ),
          modifier = Modifier.size(48.dp).testTag("mic_button"),
        ) {
          if (isTranscribing) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
          } else {
            Icon(
              imageVector = if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
              contentDescription =
                if (isRecording) stringResource(R.string.stop_recording_desc)
                else stringResource(R.string.record_audio_desc),
            )
          }
        }

        if (isReplying) {
          FilledIconButton(
            onClick = onStop,
            colors =
              IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
              ),
            modifier = Modifier.size(48.dp).testTag("stop_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Stop,
              contentDescription = stringResource(R.string.stop_reply_desc),
            )
          }
        } else {
          val canSend = text.isNotBlank() && !isRecording && !isTranscribing
          FilledIconButton(
            onClick = onSend,
            enabled = canSend,
            colors =
              IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
              ),
            modifier = Modifier.size(48.dp).testTag("send_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.Send,
              contentDescription = stringResource(R.string.send_message_desc),
            )
          }
        }
      }
    }
  }
}
