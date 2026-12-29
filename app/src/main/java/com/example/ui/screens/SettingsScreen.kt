package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.prefs.BubbleSize
import com.example.data.prefs.ScriptConversionMode
import com.example.data.prefs.ThemeMode
import com.example.data.prefs.UiLanguage
import com.example.data.prefs.UserSettings
import com.example.util.PermissionHelper
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: UserSettings,
    isNativeEngineAvailable: Boolean,
    onBubbleEnabledChange: (Boolean) -> Unit,
    onBubbleSizeChange: (BubbleSize) -> Unit,
    onResetTutorial: () -> Unit,
    onAutoPunctuationChange: (Boolean) -> Unit,
    onAutoCapitalizationChange: (Boolean) -> Unit,
    onVoiceCommandsChange: (Boolean) -> Unit,
    onScriptModeChange: (ScriptConversionMode) -> Unit,
    onSilenceTimeoutChange: (Int) -> Unit,
    onHapticChange: (Boolean) -> Unit,
    onHistoryEnabledChange: (Boolean) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onUiLanguageChange: (UiLanguage) -> Unit,
    onOpenOnboarding: () -> Unit,
    onOpenErrors: () -> Unit,
    onOpenImeSettings: () -> Boolean,
) {
    val context = LocalContext.current

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )

            // Bubble Section
            SectionCard(title = stringResource(R.string.settings_section_bubble)) {
                SwitchRow(
                    title = stringResource(R.string.settings_bubble_enabled),
                    subtitle = stringResource(R.string.settings_bubble_enabled_desc),
                    checked = settings.bubbleEnabled,
                    onCheckedChange = onBubbleEnabledChange,
                    testTag = "settings_bubble_switch",
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                Text(
                    text = stringResource(R.string.settings_bubble_size),
                    style = MaterialTheme.typography.titleSmall,
                )
                Spacer(modifier = Modifier.height(8.dp))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val sizes = listOf(
                        BubbleSize.SMALL to stringResource(R.string.settings_size_small),
                        BubbleSize.MEDIUM to stringResource(R.string.settings_size_medium),
                        BubbleSize.LARGE to stringResource(R.string.settings_size_large),
                    )
                    sizes.forEachIndexed { idx, (size, label) ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = sizes.size),
                            onClick = { onBubbleSizeChange(size) },
                            selected = settings.bubbleSize == size,
                        ) { Text(label) }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ActionRow(
                    icon = Icons.Rounded.AccessibilityNew,
                    label = stringResource(R.string.settings_open_accessibility),
                    onClick = { PermissionHelper.openAccessibilitySettings(context) },
                )
                ActionRow(
                    icon = Icons.Rounded.Layers,
                    label = stringResource(R.string.settings_open_overlay),
                    onClick = { PermissionHelper.openOverlaySettings(context) },
                )
                ActionRow(
                    icon = Icons.Rounded.HelpOutline,
                    label = stringResource(R.string.settings_show_tutorial),
                    onClick = onResetTutorial,
                )
                ActionRow(
                    icon = Icons.Rounded.AccessibilityNew,
                    label = stringResource(R.string.enable_voice_keyboard),
                    onClick = { onOpenImeSettings() },
                )
            }

            // Speech & Text Section
            SectionCard(title = stringResource(R.string.settings_section_speech)) {
                SwitchRow(
                    title = stringResource(R.string.settings_auto_punctuation),
                    subtitle = null,
                    checked = settings.autoPunctuation,
                    onCheckedChange = onAutoPunctuationChange,
                )
                SwitchRow(
                    title = stringResource(R.string.settings_auto_capitalization),
                    subtitle = null,
                    checked = settings.autoCapitalization,
                    onCheckedChange = onAutoCapitalizationChange,
                )
                SwitchRow(
                    title = stringResource(R.string.settings_voice_commands),
                    subtitle = stringResource(R.string.settings_voice_commands_desc),
                    checked = settings.voiceCommandsEnabled,
                    onCheckedChange = onVoiceCommandsChange,
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                Text(
                    text = stringResource(R.string.settings_script_conversion),
                    style = MaterialTheme.typography.titleSmall,
                )
                Spacer(modifier = Modifier.height(8.dp))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val modes = listOf(
                        ScriptConversionMode.NONE to stringResource(R.string.settings_script_none),
                        ScriptConversionMode.TO_LATIN to stringResource(R.string.settings_script_latin),
                        ScriptConversionMode.TO_CYRILLIC to stringResource(R.string.settings_script_cyrillic),
                    )
                    modes.forEachIndexed { idx, (mode, label) ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = modes.size),
                            onClick = { onScriptModeChange(mode) },
                            selected = settings.scriptConversionMode == mode,
                        ) { Text(label) }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.settings_silence_timeout, settings.silenceTimeoutSec),
                    style = MaterialTheme.typography.titleSmall,
                )
                Slider(
                    value = settings.silenceTimeoutSec.toFloat(),
                    onValueChange = { onSilenceTimeoutChange(it.roundToInt().coerceIn(1, 5)) },
                    valueRange = 1f..5f,
                    steps = 3,
                    modifier = Modifier.testTag("settings_silence_slider"),
                )
            }

            // General Section
            SectionCard(title = stringResource(R.string.settings_section_general)) {
                SwitchRow(
                    title = stringResource(R.string.settings_haptic),
                    subtitle = null,
                    checked = settings.hapticFeedback,
                    onCheckedChange = onHapticChange,
                )
                SwitchRow(
                    title = stringResource(R.string.settings_history_toggle),
                    subtitle = null,
                    checked = settings.historyEnabled,
                    onCheckedChange = onHistoryEnabledChange,
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                Text(text = stringResource(R.string.settings_theme), style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(8.dp))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val themes = listOf(
                        ThemeMode.SYSTEM to stringResource(R.string.settings_theme_system),
                        ThemeMode.LIGHT to stringResource(R.string.settings_theme_light),
                        ThemeMode.DARK to stringResource(R.string.settings_theme_dark),
                    )
                    themes.forEachIndexed { idx, (mode, label) ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = themes.size),
                            onClick = { onThemeModeChange(mode) },
                            selected = settings.themeMode == mode,
                        ) { Text(label) }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(text = stringResource(R.string.settings_ui_language), style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(8.dp))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val langs = UiLanguage.entries
                    langs.forEachIndexed { idx, lang ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = langs.size),
                            onClick = { onUiLanguageChange(lang) },
                            selected = settings.uiLanguage == lang,
                        ) { Text(lang.label) }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                ActionRow(
                    icon = Icons.Rounded.VerifiedUser,
                    label = stringResource(R.string.settings_rerun_onboarding),
                    onClick = onOpenOnboarding,
                )
                ActionRow(
                    icon = Icons.Rounded.BugReport,
                    label = stringResource(R.string.settings_errors_entry),
                    onClick = onOpenErrors,
                )
            }

            // Privacy & License Section
            SectionCard(title = stringResource(R.string.settings_section_privacy)) {
                InfoRow(Icons.Rounded.PrivacyTip, stringResource(R.string.settings_privacy_body))
                Spacer(modifier = Modifier.height(8.dp))
                InfoRow(Icons.Rounded.Gavel, stringResource(R.string.settings_license_body))
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    color = if (isNativeEngineAvailable) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Memory,
                            contentDescription = null,
                            tint = if (isNativeEngineAvailable) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isNativeEngineAvailable) {
                                stringResource(R.string.settings_engine_status_ready)
                            } else {
                                stringResource(R.string.settings_engine_status_missing)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isNativeEngineAvailable) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 6.dp),
        )
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                content()
            }
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            if (!subtitle.isNullOrBlank()) {
                Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier,
        )
    }
}

@Composable
private fun ActionRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(text = label, style = MaterialTheme.typography.bodyLarge)
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun InfoRow(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .size(18.dp)
                .padding(top = 2.dp),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
