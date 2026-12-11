package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.security.ProviderPresets
import com.example.data.security.SttConfig
import com.example.data.security.ThemeMode
import com.example.data.security.TtsConfig
import com.example.network.RemoteModel
import com.example.ui.state.ProviderTestState
import com.example.ui.state.ProviderUiState

private enum class ModelPickerTarget {
  TTS,
  STT,
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
  themeMode: ThemeMode,
  providers: List<ProviderUiState>,
  ttsConfig: TtsConfig,
  sttConfig: SttConfig,
  modelsByProvider: Map<String, List<RemoteModel>>,
  isLoadingModels: Boolean,
  onThemeModeChange: (ThemeMode) -> Unit,
  onSaveProvider: (providerId: String, baseUrl: String, apiKey: String) -> Unit,
  onTestConnection: (providerId: String, baseUrl: String, apiKey: String) -> Unit,
  onSaveTtsConfig: (providerId: String, modelId: String, voice: String) -> Unit,
  onSaveSttConfig: (providerId: String, modelId: String) -> Unit,
  onRefreshModels: () -> Unit,
  onBack: () -> Unit,
) {
  val draftUrls = remember(providers.map { it.config.id }) {
    mutableStateMapOf<String, String>().apply {
      providers.forEach { put(it.config.id, it.config.baseUrl) }
    }
  }
  val draftKeys = remember(providers.map { it.config.id }) {
    mutableStateMapOf<String, String>().apply {
      providers.forEach { put(it.config.id, it.apiKey) }
    }
  }

  var ttsProviderId by remember(ttsConfig.providerId) { mutableStateOf(ttsConfig.providerId) }
  var ttsModelId by remember(ttsConfig.modelId) { mutableStateOf(ttsConfig.modelId) }
  var ttsVoice by remember(ttsConfig.voice) { mutableStateOf(ttsConfig.voice) }

  var sttProviderId by remember(sttConfig.providerId) { mutableStateOf(sttConfig.providerId) }
  var sttModelId by remember(sttConfig.modelId) { mutableStateOf(sttConfig.modelId) }

  var pickerTarget by remember { mutableStateOf<ModelPickerTarget?>(null) }

  fun commitAllDraftsAndBack() {
    providers.forEach { p ->
      val url = draftUrls[p.config.id] ?: p.config.baseUrl
      val key = draftKeys[p.config.id] ?: p.apiKey
      if (url.trim().trimEnd('/') != p.config.baseUrl || key.trim() != p.apiKey) {
        onSaveProvider(p.config.id, url, key)
      }
    }
    onSaveTtsConfig(ttsProviderId, ttsModelId, ttsVoice)
    onSaveSttConfig(sttProviderId, sttModelId)
    onBack()
  }

  BackHandler(onBack = ::commitAllDraftsAndBack)

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    topBar = {
      TopAppBar(
        title = {
          Text(
            text = stringResource(R.string.settings),
            style = MaterialTheme.typography.titleLarge,
          )
        },
        navigationIcon = {
          IconButton(
            onClick = ::commitAllDraftsAndBack,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("settings_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = stringResource(R.string.back_desc),
            )
          }
        },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
          ),
      )
    },
  ) { innerPadding ->
    Column(
      modifier =
        Modifier.fillMaxSize()
          .padding(innerPadding)
          .imePadding()
          .navigationBarsPadding()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 12.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Column(
        modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(20.dp),
      ) {
        // Appearance section
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "Appearance",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          SingleChoiceSegmentedButtonRow(
            modifier = Modifier.fillMaxWidth(),
          ) {
            ThemeMode.entries.forEachIndexed { index, mode ->
              SegmentedButton(
                selected = themeMode == mode,
                onClick = { onThemeModeChange(mode) },
                shape =
                  SegmentedButtonDefaults.itemShape(
                    index = index,
                    count = ThemeMode.entries.size,
                  ),
                modifier = Modifier.minimumInteractiveComponentSize().testTag("theme_${mode.key}"),
              ) {
                Text(mode.label, maxLines = 1)
              }
            }
          }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Providers section
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text(
            text = "Providers",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "OpenAI-compatible endpoints ending in /v1. API keys are encrypted on device.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          providers.forEach { providerUi ->
            val id = providerUi.config.id
            val baseUrl = draftUrls[id] ?: providerUi.config.baseUrl
            val apiKey = draftKeys[id] ?: providerUi.apiKey

            ProviderSettingsCard(
              providerUi = providerUi,
              baseUrl = baseUrl,
              apiKey = apiKey,
              onBaseUrlChange = { draftUrls[id] = it },
              onApiKeyChange = { draftKeys[id] = it },
              onSave = { onSaveProvider(id, baseUrl, apiKey) },
              onTestConnection = { onTestConnection(id, baseUrl, apiKey) },
            )
          }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Text-to-Speech section
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          modifier =
            Modifier.fillMaxWidth()
              .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp)),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Text(
              text = "Text-to-Speech",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
              providers.forEachIndexed { index, p ->
                SegmentedButton(
                  selected = ttsProviderId == p.config.id,
                  onClick = {
                    ttsProviderId = p.config.id
                    onSaveTtsConfig(p.config.id, ttsModelId, ttsVoice)
                  },
                  shape =
                    SegmentedButtonDefaults.itemShape(index = index, count = providers.size),
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("tts_provider_${p.config.id}"),
                ) {
                  Text(p.config.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              OutlinedTextField(
                value = ttsModelId,
                onValueChange = {
                  ttsModelId = it
                  onSaveTtsConfig(ttsProviderId, it, ttsVoice)
                },
                label = { Text("TTS model") },
                placeholder = { Text("tts-1") },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f).testTag("tts_model_input"),
              )
              OutlinedButton(
                onClick = { pickerTarget = ModelPickerTarget.TTS },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("tts_model_pick_btn"),
              ) {
                Text("List")
                Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
              }
            }

            Text(
              text = "Voice",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              ProviderPresets.TTS_VOICES.forEach { voiceOption ->
                FilterChip(
                  selected = ttsVoice == voiceOption,
                  onClick = {
                    ttsVoice = voiceOption
                    onSaveTtsConfig(ttsProviderId, ttsModelId, voiceOption)
                  },
                  label = { Text(voiceOption) },
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("tts_voice_$voiceOption"),
                )
              }
            }

            OutlinedTextField(
              value = ttsVoice,
              onValueChange = {
                ttsVoice = it
                onSaveTtsConfig(ttsProviderId, ttsModelId, it)
              },
              label = { Text("Custom voice") },
              singleLine = true,
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.fillMaxWidth().testTag("tts_voice_input"),
            )
          }
        }

        // Speech-to-Text section
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          modifier =
            Modifier.fillMaxWidth()
              .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp)),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Text(
              text = "Speech-to-Text",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
              providers.forEachIndexed { index, p ->
                SegmentedButton(
                  selected = sttProviderId == p.config.id,
                  onClick = {
                    sttProviderId = p.config.id
                    onSaveSttConfig(p.config.id, sttModelId)
                  },
                  shape =
                    SegmentedButtonDefaults.itemShape(index = index, count = providers.size),
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("stt_provider_${p.config.id}"),
                ) {
                  Text(p.config.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              OutlinedTextField(
                value = sttModelId,
                onValueChange = {
                  sttModelId = it
                  onSaveSttConfig(sttProviderId, it)
                },
                label = { Text("STT model") },
                placeholder = { Text("whisper-1") },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f).testTag("stt_model_input"),
              )
              OutlinedButton(
                onClick = { pickerTarget = ModelPickerTarget.STT },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("stt_model_pick_btn"),
              ) {
                Text("List")
                Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }

  pickerTarget?.let { target ->
    val activeProviderId = if (target == ModelPickerTarget.TTS) ttsProviderId else sttProviderId
    val currentModelId = if (target == ModelPickerTarget.TTS) ttsModelId else sttModelId
    val providerModels = modelsByProvider[activeProviderId].orEmpty()
    val providerName =
      providers.firstOrNull { it.config.id == activeProviderId }?.config?.displayName
        ?: activeProviderId

    ModalBottomSheet(
      onDismissRequest = { pickerTarget = null },
      containerColor = MaterialTheme.colorScheme.surface,
    ) {
      Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "$providerName models",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
          IconButton(
            onClick = onRefreshModels,
            enabled = !isLoadingModels,
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh models")
          }
        }
        if (providerModels.isEmpty()) {
          Box(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
            Text(
              text =
                if (isLoadingModels) "Loading models..."
                else "No models loaded for $providerName. Tap refresh or enter the model ID manually.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        } else {
          LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
            items(providerModels, key = { it.id }) { model ->
              val isSelected = model.id == currentModelId
              Surface(
                onClick = {
                  if (target == ModelPickerTarget.TTS) {
                    ttsModelId = model.id
                    onSaveTtsConfig(ttsProviderId, model.id, ttsVoice)
                  } else {
                    sttModelId = model.id
                    onSaveSttConfig(sttProviderId, model.id)
                  }
                  pickerTarget = null
                },
                color =
                  if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                  else MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier =
                    Modifier.fillMaxWidth()
                      .minimumInteractiveComponentSize()
                      .padding(horizontal = 16.dp, vertical = 12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text = model.id,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                  )
                  if (isSelected) {
                    Icon(
                      imageVector = Icons.Rounded.Check,
                      contentDescription = "Selected",
                      tint = MaterialTheme.colorScheme.primary,
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ProviderSettingsCard(
  providerUi: ProviderUiState,
  baseUrl: String,
  apiKey: String,
  onBaseUrlChange: (String) -> Unit,
  onApiKeyChange: (String) -> Unit,
  onSave: () -> Unit,
  onTestConnection: () -> Unit,
) {
  var showKey by remember { mutableStateOf(false) }
  var savedIndicator by remember(providerUi.config.baseUrl, providerUi.apiKey) {
    mutableStateOf(false)
  }

  val normalizedDraft = baseUrl.trim().trimEnd('/')
  val isUrlValid =
    (normalizedDraft.startsWith("http://") || normalizedDraft.startsWith("https://")) &&
      normalizedDraft.endsWith("/v1")
  val isDirty = normalizedDraft != providerUi.config.baseUrl || apiKey.trim() != providerUi.apiKey

  Surface(
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    modifier =
      Modifier.fillMaxWidth()
        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp)),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = providerUi.config.displayName,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
      )

      OutlinedTextField(
        value = baseUrl,
        onValueChange = {
          savedIndicator = false
          onBaseUrlChange(it)
        },
        label = { Text("Base URL") },
        placeholder = { Text(providerUi.config.defaultBaseUrl) },
        singleLine = true,
        isError = baseUrl.isNotBlank() && !isUrlValid,
        supportingText =
          if (baseUrl.isNotBlank() && !isUrlValid) {
            { Text("Use http:// or https:// ending in /v1") }
          } else null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth().testTag("provider_url_${providerUi.config.id}"),
      )

      OutlinedTextField(
        value = apiKey,
        onValueChange = {
          savedIndicator = false
          onApiKeyChange(it)
        },
        label = { Text("API Key") },
        placeholder = { Text("Optional for local servers") },
        singleLine = true,
        visualTransformation =
          if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
          IconButton(
            onClick = { showKey = !showKey },
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(
              imageVector =
                if (showKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
              contentDescription = if (showKey) "Hide API key" else "Show API key",
            )
          }
        },
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth().testTag("provider_key_${providerUi.config.id}"),
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = {
            onSave()
            savedIndicator = true
          },
          enabled = isDirty,
          modifier =
            Modifier.weight(1f)
              .minimumInteractiveComponentSize()
              .testTag("save_provider_${providerUi.config.id}"),
        ) {
          Text(if (savedIndicator && !isDirty) "Saved" else stringResource(R.string.save))
        }

        Button(
          onClick = onTestConnection,
          enabled = providerUi.testState !is ProviderTestState.Testing && baseUrl.isNotBlank(),
          modifier =
            Modifier.weight(1.4f)
              .minimumInteractiveComponentSize()
              .testTag("test_connection_${providerUi.config.id}"),
        ) {
          if (providerUi.testState is ProviderTestState.Testing) {
            CircularProgressIndicator(
              modifier = Modifier.size(16.dp),
              strokeWidth = 2.dp,
              color = MaterialTheme.colorScheme.onPrimary,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Testing...")
          } else {
            Text("Test connection")
          }
        }
      }

      when (val status = providerUi.testState) {
        is ProviderTestState.Success -> {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.CheckCircle,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = status.message,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
        is ProviderTestState.Error -> {
          Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.ErrorOutline,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.error,
              modifier = Modifier.size(18.dp).padding(top = 2.dp),
            )
            Text(
              text = status.message,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.error,
            )
          }
        }
        else -> Unit
      }
    }
  }
}
