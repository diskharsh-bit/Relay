package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.security.ImageGenConfig
import com.example.data.security.ProviderConfig
import com.example.network.RemoteModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImageScreen(
  providers: List<ProviderConfig>,
  config: ImageGenConfig,
  modelsByProvider: Map<String, List<RemoteModel>>,
  isLoadingModels: Boolean,
  prompt: String,
  isGenerating: Boolean,
  generatedBitmap: ImageBitmap?,
  revisedPrompt: String?,
  errorMessage: String?,
  saveMessage: String?,
  requestDocumentPicker: Boolean,
  onConfigChange: (providerId: String, modelId: String) -> Unit,
  onPromptChange: (String) -> Unit,
  onRefreshModels: () -> Unit,
  onGenerate: () -> Unit,
  onSaveToGallery: () -> Unit,
  onSaveToUri: (Uri?) -> Unit,
  onBack: () -> Unit,
) {
  val context = LocalContext.current
  var showModelPicker by remember { mutableStateOf(false) }

  val createDocumentLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
      onSaveToUri(uri)
    }

  LaunchedEffect(requestDocumentPicker) {
    if (requestDocumentPicker) {
      createDocumentLauncher.launch("Relay_${System.currentTimeMillis()}.png")
    }
  }

  BackHandler(onBack = onBack)

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    topBar = {
      TopAppBar(
        title = {
          Text(
            text = stringResource(R.string.image_generation),
            style = MaterialTheme.typography.titleLarge,
          )
        },
        navigationIcon = {
          IconButton(
            onClick = onBack,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("image_back_button"),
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
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        // Provider selection
        Text(
          text = "Provider",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
          providers.forEachIndexed { index, provider ->
            SegmentedButton(
              selected = config.providerId == provider.id,
              onClick = { onConfigChange(provider.id, config.modelId) },
              shape = SegmentedButtonDefaults.itemShape(index = index, count = providers.size),
              modifier =
                Modifier.minimumInteractiveComponentSize()
                  .testTag("image_provider_${provider.id}"),
            ) {
              Text(provider.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
        }

        // Model selection (editable + pick from loaded /models)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedTextField(
            value = config.modelId,
            onValueChange = { onConfigChange(config.providerId, it) },
            label = { Text("Image model") },
            placeholder = { Text("dall-e-3") },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.weight(1f).testTag("image_model_input"),
          )
          OutlinedButton(
            onClick = { showModelPicker = true },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("image_model_pick_btn"),
          ) {
            Text("List")
            Icon(
              imageVector = Icons.Rounded.ArrowDropDown,
              contentDescription = "Choose from loaded models",
              modifier = Modifier.size(18.dp),
            )
          }
        }

        // Prompt input
        OutlinedTextField(
          value = prompt,
          onValueChange = onPromptChange,
          label = { Text("Prompt") },
          placeholder = { Text(stringResource(R.string.image_prompt_hint)) },
          minLines = 3,
          maxLines = 6,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("image_prompt_input"),
        )

        Button(
          onClick = onGenerate,
          enabled = !isGenerating && prompt.isNotBlank() && config.modelId.isNotBlank(),
          modifier =
            Modifier.fillMaxWidth()
              .minimumInteractiveComponentSize()
              .testTag("generate_image_button"),
        ) {
          if (isGenerating) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              strokeWidth = 2.dp,
              color = MaterialTheme.colorScheme.onPrimary,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Generating...")
          } else {
            Text(stringResource(R.string.generate_image))
          }
        }

        if (errorMessage != null) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.errorContainer,
            modifier = Modifier.fillMaxWidth().testTag("image_error_card"),
          ) {
            Column(
              modifier = Modifier.padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.ErrorOutline,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onErrorContainer,
                  modifier = Modifier.size(20.dp),
                )
                Text(
                  text = errorMessage,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                )
              }
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(
                  onClick = onGenerate,
                  modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                  Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(stringResource(R.string.retry))
                }
              }
            }
          }
        }

        if (generatedBitmap != null) {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier =
              Modifier.fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp)),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Image(
                bitmap = generatedBitmap,
                contentDescription = prompt.ifBlank { "Generated image" },
                contentScale = ContentScale.Fit,
                modifier =
                  Modifier.fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .clip(RoundedCornerShape(10.dp)),
              )

              if (!revisedPrompt.isNullOrBlank()) {
                Text(
                  text = revisedPrompt,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }

              OutlinedButton(
                onClick = onSaveToGallery,
                modifier =
                  Modifier.fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("save_gallery_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Download,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.save_to_gallery))
              }

              if (saveMessage != null) {
                Text(
                  text = saveMessage,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }

  if (showModelPicker) {
    val providerModels = modelsByProvider[config.providerId].orEmpty()
    val providerName =
      providers.firstOrNull { it.id == config.providerId }?.displayName ?: config.providerId

    ModalBottomSheet(
      onDismissRequest = { showModelPicker = false },
      containerColor = MaterialTheme.colorScheme.surface,
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp),
      ) {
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
                else "No models loaded for $providerName. Tap refresh or type the model ID directly.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        } else {
          LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
            items(providerModels, key = { it.id }) { model ->
              val isSelected = model.id == config.modelId
              Surface(
                onClick = {
                  onConfigChange(config.providerId, model.id)
                  showModelPicker = false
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
