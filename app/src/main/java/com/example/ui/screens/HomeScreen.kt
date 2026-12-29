package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.models.LanguageModelInfo
import com.example.engine.DictationSnapshot
import com.example.engine.DictationStatus
import com.example.ui.components.WaveformVisualizer
import com.example.util.PermissionHelper
import com.example.util.PermissionSnapshot

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    activeModel: LanguageModelInfo,
    isActiveModelReady: Boolean,
    permissions: PermissionSnapshot,
    dictationState: DictationSnapshot,
    onToggleMic: () -> Unit,
    onClear: () -> Unit,
    onConvertScript: (toCyrillic: Boolean) -> Unit,
    onOpenLanguages: () -> Unit,
    onOpenOnboarding: () -> Unit,
    onOpenErrors: () -> Unit,
) {
    val context = LocalContext.current
    val isListening = dictationState.status is DictationStatus.Listening
    val isProcessing = dictationState.status is DictationStatus.Processing
    val displayedText = buildString {
        if (dictationState.finalText.isNotBlank()) append(dictationState.finalText)
        if (dictationState.partialText.isNotBlank()) {
            if (isNotEmpty()) append(" ")
            append(dictationState.partialText)
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top bar: brand + offline badge + active language chip
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.home_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(12.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.home_status_offline_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }

                AssistChip(
                    onClick = onOpenLanguages,
                    label = { Text(activeModel.nativeName.substringBefore(" ")) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Translate,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    modifier = Modifier.testTag("home_active_language_chip"),
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Helpful non-blocking status banners
            if (dictationState.status is DictationStatus.NativeEngineMissing) {
                StatusBanner(
                    icon = Icons.Rounded.WarningAmber,
                    title = stringResource(R.string.native_load_failed_message),
                    body = stringResource(R.string.home_banner_native_pending_body),
                    actionLabel = stringResource(R.string.native_view_error_button),
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    onAction = onOpenErrors,
                )
                Spacer(modifier = Modifier.height(10.dp))
            } else if (!permissions.recordAudio) {
                StatusBanner(
                    icon = Icons.Rounded.MicOff,
                    title = stringResource(R.string.home_banner_no_mic_title),
                    body = stringResource(R.string.home_banner_no_mic_body),
                    actionLabel = stringResource(R.string.onboarding_grant),
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    onAction = onOpenOnboarding,
                )
                Spacer(modifier = Modifier.height(10.dp))
            } else if (!isActiveModelReady) {
                StatusBanner(
                    icon = Icons.Rounded.Download,
                    title = stringResource(R.string.home_banner_no_model_title),
                    body = stringResource(R.string.home_banner_no_model_body),
                    actionLabel = stringResource(R.string.home_banner_no_model_action),
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    onAction = onOpenLanguages,
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            if (!permissions.accessibility) {
                StatusBanner(
                    icon = Icons.Rounded.AccessibilityNew,
                    title = stringResource(R.string.home_banner_a11y_disabled_title),
                    body = stringResource(R.string.home_banner_a11y_disabled_body),
                    actionLabel = stringResource(R.string.onboarding_open_settings),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    onAction = { PermissionHelper.openAccessibilitySettings(context) },
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            // Live Transcript Card
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 190.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.home_active_language, activeModel.displayName),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (dictationState.partialText.isNotBlank()) {
                            Text(
                                text = stringResource(R.string.home_partial_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 104.dp),
                    ) {
                        if (displayedText.isBlank()) {
                            Text(
                                text = stringResource(R.string.home_transcript_placeholder),
                                style = MaterialTheme.typography.bodyLarge.copy(fontStyle = FontStyle.Italic),
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            )
                        } else {
                            Text(
                                text = displayedText,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.testTag("home_transcript_text"),
                            )
                        }
                    }

                    // Transcript action chips (Copy, Share, Clear, Latin/Cyrillic for Uzbek)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton(
                            onClick = {
                                if (displayedText.isNotBlank()) {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("sado_transcript", displayedText))
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.home_copied_toast),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            },
                            enabled = displayedText.isNotBlank(),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("home_copy_button"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.home_action_copy))
                        }

                        OutlinedButton(
                            onClick = {
                                if (displayedText.isNotBlank()) {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, displayedText)
                                    }
                                    context.startActivity(
                                        Intent.createChooser(
                                            shareIntent,
                                            context.getString(R.string.home_share_chooser),
                                        ),
                                    )
                                }
                            },
                            enabled = displayedText.isNotBlank(),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("home_share_button"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.home_action_share))
                        }

                        OutlinedButton(
                            onClick = onClear,
                            enabled = displayedText.isNotBlank(),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("home_clear_button"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.home_action_clear))
                        }

                        if (activeModel.isUzbek && dictationState.finalText.isNotBlank()) {
                            OutlinedButton(
                                onClick = { onConvertScript(false) },
                                modifier = Modifier.height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                            ) { Text(stringResource(R.string.home_action_to_latin)) }
                            OutlinedButton(
                                onClick = { onConvertScript(true) },
                                modifier = Modifier.height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                            ) { Text(stringResource(R.string.home_action_to_cyrillic)) }
                        }
                    }

                    // Word timestamps strip when available from tinyasr
                    AnimatedVisibility(visible = dictationState.wordTimestamps.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(R.string.home_word_timestamps),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                dictationState.wordTimestamps.take(16).forEach { wt ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        shape = RoundedCornerShape(8.dp),
                                    ) {
                                        Text(
                                            text = "${wt.word} ${String.format("%.1f", wt.startSec)}s",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Waveform Visualizer
            WaveformVisualizer(
                amplitude = dictationState.amplitude,
                isListening = isListening,
                modifier = Modifier.padding(horizontal = 8.dp),
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Status text
            val statusMessage = when (val s = dictationState.status) {
                is DictationStatus.Idle -> stringResource(R.string.home_status_ready)
                is DictationStatus.Listening -> stringResource(R.string.home_status_listening)
                is DictationStatus.Processing -> stringResource(R.string.home_status_processing)
                is DictationStatus.NoSpeech -> stringResource(R.string.home_status_no_speech)
                is DictationStatus.MissingMicPermission -> stringResource(R.string.home_banner_no_mic_title)
                is DictationStatus.MissingModel -> stringResource(R.string.home_banner_no_model_title)
                is DictationStatus.NativeEngineMissing -> stringResource(R.string.native_load_failed_message)
                is DictationStatus.Error -> s.message.ifBlank { stringResource(R.string.languages_status_error) }
            }
            Text(
                text = statusMessage,
                style = MaterialTheme.typography.titleSmall,
                color = when (dictationState.status) {
                    is DictationStatus.Listening -> MaterialTheme.colorScheme.error
                    is DictationStatus.NoSpeech,
                    is DictationStatus.Error,
                    -> MaterialTheme.colorScheme.tertiary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(22.dp))

            // Central Animated Microphone Button
            CentralMicButton(
                isListening = isListening,
                isProcessing = isProcessing,
                amplitude = dictationState.amplitude,
                onClick = onToggleMic,
            )

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun CentralMicButton(
    isListening: Boolean,
    isProcessing: Boolean,
    amplitude: Float,
    onClick: () -> Unit,
) {
    val micCd = if (isListening) {
        stringResource(R.string.home_mic_cd_stop)
    } else {
        stringResource(R.string.home_mic_cd_start)
    }

    val infinite = rememberInfiniteTransition(label = "mic_pulse")
    val pulse by infinite.animateFloat(
        initialValue = 1f,
        targetValue = 1.16f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_scale",
    )

    val outerScale = if (isListening) (pulse + amplitude * 0.22f) else 1f
    val primary = MaterialTheme.colorScheme.primary
    val recording = MaterialTheme.colorScheme.error

    Box(
        modifier = Modifier.size(136.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Outer soft halo
        Box(
            modifier = Modifier
                .size(116.dp)
                .scale(outerScale)
                .clip(CircleShape)
                .background(
                    if (isListening) recording.copy(alpha = 0.20f)
                    else primary.copy(alpha = 0.14f),
                ),
        )

        // Interactive mic circle
        Box(
            modifier = Modifier
                .size(92.dp)
                .clip(CircleShape)
                .background(
                    brush = if (isListening) {
                        Brush.linearGradient(listOf(recording, recording.copy(alpha = 0.85f)))
                    } else {
                        Brush.linearGradient(
                            listOf(
                                primary,
                                primary.copy(alpha = 0.82f),
                            ),
                        )
                    },
                )
                .clickable(enabled = !isProcessing, onClick = onClick)
                .semantics { contentDescription = micCd }
                .testTag("home_mic_button"),
            contentAlignment = Alignment.Center,
        ) {
            if (isProcessing) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(34.dp),
                )
            } else {
                Icon(
                    imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                    contentDescription = micCd,
                    tint = if (isListening) Color.White else MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(40.dp),
                )
            }
        }
    }
}

@Composable
private fun StatusBanner(
    icon: ImageVector,
    title: String,
    body: String,
    actionLabel: String?,
    containerColor: Color,
    contentColor: Color,
    onAction: () -> Unit,
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier
                        .size(20.dp)
                        .padding(top = 2.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = title, style = MaterialTheme.typography.titleSmall, color = contentColor)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(text = body, style = MaterialTheme.typography.bodySmall, color = contentColor.copy(alpha = 0.85f))
                }
            }
            if (actionLabel != null) {
                Button(
                    onClick = onAction,
                    modifier = Modifier
                        .align(Alignment.End)
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}
