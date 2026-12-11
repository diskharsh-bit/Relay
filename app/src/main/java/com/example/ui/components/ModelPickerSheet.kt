package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.security.ModelReference
import com.example.data.security.ProviderConfig
import com.example.network.RemoteModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelPickerSheet(
  providers: List<ProviderConfig>,
  modelsByProvider: Map<String, List<RemoteModel>>,
  modelErrorsByProvider: Map<String, String>,
  recentModels: List<ModelReference>,
  selectedModel: ModelReference?,
  searchQuery: String,
  isLoading: Boolean,
  onSearchQueryChange: (String) -> Unit,
  onRefresh: () -> Unit,
  onSelectModel: (ModelReference) -> Unit,
  onOpenSettings: () -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val providerNameMap = remember(providers) { providers.associate { it.id to it.displayName } }

  val trimmedQuery = searchQuery.trim()
  val filteredRecent =
    remember(recentModels, trimmedQuery) {
      if (trimmedQuery.isEmpty()) recentModels
      else recentModels.filter { it.modelId.contains(trimmedQuery, ignoreCase = true) }
    }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp),
    ) {
      // Header row
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "Select model",
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
          if (isLoading) {
            CircularProgressIndicator(
              modifier = Modifier.size(20.dp).padding(end = 4.dp),
              strokeWidth = 2.dp,
            )
            Spacer(modifier = Modifier.width(8.dp))
          }
          IconButton(
            onClick = onRefresh,
            enabled = !isLoading,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("refresh_models_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Refresh,
              contentDescription = "Refresh models",
            )
          }
        }
      }

      // Search input
      OutlinedTextField(
        value = searchQuery,
        onValueChange = onSearchQueryChange,
        placeholder = { Text(stringResource(R.string.search_models_hint)) },
        singleLine = true,
        leadingIcon = {
          Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        },
        trailingIcon = {
          if (searchQuery.isNotEmpty()) {
            IconButton(
              onClick = { onSearchQueryChange("") },
              modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
              Icon(Icons.Rounded.Close, contentDescription = "Clear search")
            }
          }
        },
        shape = RoundedCornerShape(12.dp),
        modifier =
          Modifier.fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("model_search_input"),
      )

      LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp, max = 440.dp),
      ) {
        if (filteredRecent.isNotEmpty()) {
          item(key = "recent_header") {
            SectionHeading(title = "Recently used")
          }
          items(
            items = filteredRecent,
            key = { "recent_${it.providerId}_${it.modelId}" },
          ) { recent ->
            val providerName = providerNameMap[recent.providerId] ?: recent.providerId
            ModelRowItem(
              modelId = recent.modelId,
              subtitle = providerName,
              isSelected = selectedModel == recent,
              onClick = { onSelectModel(recent) },
            )
          }
        }

        providers.forEach { provider ->
          val providerModels = modelsByProvider[provider.id].orEmpty()
          val filteredModels =
            if (trimmedQuery.isEmpty()) providerModels
            else providerModels.filter { it.id.contains(trimmedQuery, ignoreCase = true) }
          val errorMsg = modelErrorsByProvider[provider.id]

          item(key = "provider_header_${provider.id}") {
            SectionHeading(title = provider.displayName)
          }

          if (filteredModels.isNotEmpty()) {
            items(
              items = filteredModels,
              key = { "${provider.id}_${it.id}" },
            ) { remoteModel ->
              val ref = ModelReference(provider.id, remoteModel.id)
              ModelRowItem(
                modelId = remoteModel.id,
                subtitle = remoteModel.ownedBy,
                isSelected = selectedModel == ref,
                onClick = { onSelectModel(ref) },
              )
            }
          } else if (errorMsg != null) {
            item(key = "provider_error_${provider.id}") {
              Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
              ) {
                Text(
                  text = errorMsg,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.error,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  TextButton(
                    onClick = onRefresh,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                  ) {
                    Text(stringResource(R.string.retry))
                  }
                  TextButton(
                    onClick = {
                      onDismiss()
                      onOpenSettings()
                    },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                  ) {
                    Text(stringResource(R.string.settings))
                  }
                }
              }
            }
          } else if (!isLoading) {
            item(key = "provider_empty_${provider.id}") {
              Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text(
                  text =
                    if (trimmedQuery.isNotEmpty()) "No matching models"
                    else "No models loaded yet",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
      }
    }
  }
}

@Composable
private fun SectionHeading(title: String) {
  Column(modifier = Modifier.fillMaxWidth()) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Text(
      text = title,
      style = MaterialTheme.typography.labelLarge,
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.primary,
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
    )
  }
}

@Composable
private fun ModelRowItem(
  modelId: String,
  subtitle: String?,
  isSelected: Boolean,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    color =
      if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
      else MaterialTheme.colorScheme.surface,
    modifier = Modifier.fillMaxWidth().testTag("model_item_$modelId"),
  ) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .minimumInteractiveComponentSize()
          .padding(horizontal = 16.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
        Text(
          text = modelId,
          style = MaterialTheme.typography.bodyLarge,
          fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
          Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      if (isSelected) {
        Icon(
          imageVector = Icons.Rounded.Check,
          contentDescription = "Selected",
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(20.dp),
        )
      }
    }
  }
}
