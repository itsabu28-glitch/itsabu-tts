package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.models.LanguageModelInfo
import com.example.data.models.ModelErrorKind
import com.example.data.models.ModelInstallState
import com.example.data.models.ModelManager

private enum class LanguageFilter {
    ALL, UZBEK, POPULAR, DOWNLOADED
}

@Composable
fun LanguagesScreen(
    allModels: List<LanguageModelInfo>,
    modelStates: Map<String, ModelInstallState>,
    activeLanguageCode: String,
    totalUsedBytes: Long,
    readyCount: Int,
    onDownload: (LanguageModelInfo) -> Unit,
    onCancelDownload: (String) -> Unit,
    onDelete: (LanguageModelInfo) -> Unit,
    onSetActive: (String) -> Unit,
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedFilter by rememberSaveable { mutableStateOf(LanguageFilter.ALL) }
    var pendingDelete by remember { mutableStateOf<LanguageModelInfo?>(null) }

    val filteredModels = remember(allModels, modelStates, searchQuery, selectedFilter) {
        allModels.filter { model ->
            val matchesFilter = when (selectedFilter) {
                LanguageFilter.ALL -> true
                LanguageFilter.UZBEK -> model.isUzbek
                LanguageFilter.POPULAR -> model.isPopular
                LanguageFilter.DOWNLOADED -> modelStates[model.code] is ModelInstallState.Ready
            }
            val q = searchQuery.trim()
            val matchesSearch = q.isEmpty() ||
                model.displayName.contains(q, ignoreCase = true) ||
                model.nativeName.contains(q, ignoreCase = true) ||
                model.code.contains(q, ignoreCase = true) ||
                model.scriptLabel.contains(q, ignoreCase = true) ||
                model.fileName.contains(q, ignoreCase = true) ||
                model.note.contains(q, ignoreCase = true)
            matchesFilter && matchesSearch
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .padding(horizontal = 20.dp),
        ) {
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.languages_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.languages_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Storage summary card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Storage,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = stringResource(
                                    R.string.languages_storage_used,
                                    ModelManager.formatBytes(totalUsedBytes),
                                ),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                                text = stringResource(R.string.languages_ready_count, readyCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(stringResource(R.string.languages_search_hint)) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.home_action_clear))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("languages_search_input"),
            )

            Spacer(modifier = Modifier.height(10.dp))

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    FilterChip(
                        selected = selectedFilter == LanguageFilter.ALL,
                        onClick = { selectedFilter = LanguageFilter.ALL },
                        label = { Text(stringResource(R.string.languages_filter_all)) },
                    )
                }
                item {
                    FilterChip(
                        selected = selectedFilter == LanguageFilter.UZBEK,
                        onClick = { selectedFilter = LanguageFilter.UZBEK },
                        label = { Text(stringResource(R.string.languages_filter_uzbek)) },
                    )
                }
                item {
                    FilterChip(
                        selected = selectedFilter == LanguageFilter.POPULAR,
                        onClick = { selectedFilter = LanguageFilter.POPULAR },
                        label = { Text(stringResource(R.string.languages_filter_popular)) },
                    )
                }
                item {
                    FilterChip(
                        selected = selectedFilter == LanguageFilter.DOWNLOADED,
                        onClick = { selectedFilter = LanguageFilter.DOWNLOADED },
                        label = { Text(stringResource(R.string.languages_filter_downloaded)) },
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (filteredModels.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.languages_empty_downloaded),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp),
                ) {
                    items(filteredModels, key = { it.code }) { model ->
                        val state = modelStates[model.code] ?: ModelInstallState.NotDownloaded
                        LanguageModelCard(
                            model = model,
                            state = state,
                            isActive = model.code == activeLanguageCode,
                            onDownload = { onDownload(model) },
                            onCancel = { onCancelDownload(model.code) },
                            onDeleteClick = { pendingDelete = model },
                            onSetActive = { onSetActive(model.code) },
                        )
                    }
                }
            }
        }
    }

    pendingDelete?.let { model ->
        val deleteSize = (modelStates[model.code] as? ModelInstallState.Ready)?.extractedSizeBytes
            ?: model.expectedSizeBytes
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.languages_delete_confirm_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.languages_delete_confirm_body,
                        model.displayName,
                        ModelManager.formatBytes(deleteSize),
                    ),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDelete(model)
                        pendingDelete = null
                    },
                ) { Text(stringResource(R.string.languages_delete_confirm_yes)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.languages_delete_confirm_no))
                }
            },
        )
    }
}

@Composable
private fun LanguageModelCard(
    model: LanguageModelInfo,
    state: ModelInstallState,
    isActive: Boolean,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onDeleteClick: () -> Unit,
    onSetActive: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isActive) {
                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLowest
            },
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("language_card_${model.code}"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = model.nativeName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                text = model.scriptLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    val compressedText = stringResource(
                        R.string.languages_compressed_size,
                        ModelManager.formatBytes(model.expectedSizeBytes),
                    )
                    val metaLine = if (state is ModelInstallState.Ready) {
                        val usedText = stringResource(
                            R.string.languages_extracted_size,
                            ModelManager.formatBytes(state.extractedSizeBytes),
                        )
                        "$compressedText · $usedText"
                    } else {
                        "${model.fileName} · $compressedText"
                    }
                    Text(
                        text = metaLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (model.note.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = model.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                        )
                    }
                }

                when (state) {
                    is ModelInstallState.NotDownloaded -> {
                        FilledTonalButton(
                            onClick = onDownload,
                            modifier = Modifier.height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.languages_action_download))
                        }
                    }
                    is ModelInstallState.Downloading,
                    is ModelInstallState.Verifying,
                    is ModelInstallState.Extracting,
                    -> {
                        TextButton(
                            onClick = onCancel,
                            modifier = Modifier.height(48.dp),
                        ) {
                            Text(stringResource(R.string.languages_action_cancel))
                        }
                    }
                    is ModelInstallState.Ready -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (isActive) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = RoundedCornerShape(999.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            stringResource(R.string.languages_status_active),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                        )
                                    }
                                }
                            } else {
                                Button(
                                    onClick = onSetActive,
                                    modifier = Modifier.height(48.dp),
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Text(stringResource(R.string.languages_action_set_active))
                                }
                            }
                            IconButton(onClick = onDeleteClick) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = stringResource(R.string.languages_action_delete),
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                    is ModelInstallState.Error -> {
                        FilledTonalButton(
                            onClick = onDownload,
                            modifier = Modifier.height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.languages_action_retry))
                        }
                    }
                }
            }

            // Progress or error feedback row
            when (state) {
                is ModelInstallState.Downloading -> {
                    val pct = (state.progress * 100).toInt()
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(
                            progress = { state.progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(6.dp)),
                        )
                        Text(
                            text = "${stringResource(R.string.languages_status_downloading, pct)} (${ModelManager.formatBytes(state.bytesDownloaded)} / ${ModelManager.formatBytes(state.totalBytes)})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                is ModelInstallState.Verifying -> {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(6.dp)),
                    )
                    Text(
                        text = stringResource(R.string.languages_status_verifying),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                is ModelInstallState.Extracting -> {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(6.dp)),
                    )
                    Text(
                        text = stringResource(R.string.languages_status_extracting),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                is ModelInstallState.Error -> {
                    val urlDisplay = state.failedUrl.ifBlank { model.downloadUrl }
                    val msg = when (state.kind) {
                        ModelErrorKind.NETWORK -> stringResource(R.string.languages_error_network, urlDisplay)
                        ModelErrorKind.CHECKSUM_MISMATCH -> stringResource(R.string.languages_error_checksum)
                        ModelErrorKind.SIZE_MISMATCH -> stringResource(R.string.languages_error_size)
                        ModelErrorKind.EXTRACT_FAILED -> stringResource(R.string.languages_error_extract)
                        ModelErrorKind.HTTP -> stringResource(
                            R.string.languages_error_http,
                            state.httpCode ?: 0,
                            urlDisplay,
                        )
                    }
                    val fullMsg = if (state.detail.isNotBlank() && state.kind == ModelErrorKind.EXTRACT_FAILED) {
                        "$msg\n${state.detail}"
                    } else {
                        msg
                    }
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = fullMsg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                else -> Unit
            }
        }
    }
}
