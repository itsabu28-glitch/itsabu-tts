package com.example.ui.screens

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.util.PermissionSnapshot

/**
 * Pure presentation onboarding screen. Does NOT own or register any
 * ActivityResultLauncher; all permission requests and system settings launches
 * are hoisted to `MainActivity` and passed in as lambdas.
 */
@Composable
fun OnboardingScreen(
    permissions: PermissionSnapshot,
    onRefreshPermissions: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onOpenAccessibilitySettings: () -> Boolean,
    onOpenAppInfoSettings: () -> Unit,
    onOpenImeSettings: () -> Boolean,
    onFinish: () -> Unit,
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var accessibilityLaunchFailed by remember { mutableStateOf(false) }
    val totalSteps = 5

    BackHandler(enabled = step > 0) {
        step -= 1
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
            ) {
                // Header progress row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    if (step > 0) {
                        IconButton(
                            onClick = { step -= 1 },
                            modifier = Modifier.testTag("onboarding_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.onboarding_step_counter, step + 1, totalSteps),
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.width(48.dp))
                    }

                    Text(
                        text = stringResource(R.string.onboarding_step_counter, step + 1, totalSteps),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )

                    TextButton(
                        onClick = onFinish,
                        modifier = Modifier.testTag("onboarding_skip_button"),
                    ) {
                        Text(stringResource(R.string.onboarding_skip))
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { (step + 1).toFloat() / totalSteps },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(6.dp)),
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )

                Spacer(modifier = Modifier.height(24.dp))

                // Step content
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                ) {
                    AnimatedContent(
                        targetState = step,
                        label = "onboarding_step_content",
                    ) { currentStep ->
                        when (currentStep) {
                            0 -> WelcomeStep()
                            1 -> PermissionStep(
                                icon = Icons.Rounded.Mic,
                                title = stringResource(R.string.onboarding_mic_title),
                                body = stringResource(R.string.onboarding_mic_body),
                                impact = stringResource(R.string.onboarding_mic_impact),
                                granted = runCatching { permissions.recordAudio }.getOrDefault(false),
                                actionLabel = stringResource(R.string.onboarding_grant),
                                onAction = { runCatching { onRequestMicPermission() } },
                                onRecheck = { runCatching { onRefreshPermissions() } },
                            )
                            2 -> PermissionStep(
                                icon = Icons.Rounded.NotificationsActive,
                                title = stringResource(R.string.onboarding_notif_title),
                                body = stringResource(R.string.onboarding_notif_body),
                                impact = stringResource(R.string.onboarding_notif_impact),
                                granted = runCatching { permissions.notifications }.getOrDefault(false),
                                isOptional = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU,
                                actionLabel = stringResource(R.string.onboarding_grant),
                                onAction = { runCatching { onRequestNotificationPermission() } },
                                onRecheck = { runCatching { onRefreshPermissions() } },
                            )
                            3 -> PermissionStep(
                                icon = Icons.Rounded.Layers,
                                title = stringResource(R.string.onboarding_overlay_title),
                                body = stringResource(R.string.onboarding_overlay_body),
                                impact = stringResource(R.string.onboarding_overlay_impact),
                                granted = runCatching { permissions.overlay }.getOrDefault(false),
                                actionLabel = stringResource(R.string.onboarding_open_settings),
                                onAction = { runCatching { onOpenOverlaySettings() } },
                                onRecheck = { runCatching { onRefreshPermissions() } },
                            )
                            else -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                val a11yGranted = runCatching { permissions.accessibility }.getOrDefault(false)
                                PermissionStep(
                                    icon = Icons.Rounded.AccessibilityNew,
                                    title = stringResource(R.string.onboarding_accessibility_title),
                                    body = stringResource(R.string.onboarding_accessibility_body),
                                    impact = stringResource(R.string.onboarding_accessibility_impact),
                                    granted = a11yGranted,
                                    actionLabel = stringResource(R.string.onboarding_open_settings),
                                    onAction = {
                                        val ok = runCatching { onOpenAccessibilitySettings() }.getOrDefault(false)
                                        accessibilityLaunchFailed = !ok
                                    },
                                    onRecheck = { runCatching { onRefreshPermissions() } },
                                )
                                if (!a11yGranted &&
                                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU || accessibilityLaunchFailed)
                                ) {
                                    RestrictedSettingsHelpCard(
                                        onOpenAppInfo = { runCatching { onOpenAppInfoSettings() } },
                                    )
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { runCatching { onOpenImeSettings() } },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.enable_voice_keyboard))
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // Persistent summary checklist of all permissions
                    if (step > 0) {
                        PermissionStatusSummary(permissions = permissions)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Bottom CTA
                Button(
                    onClick = {
                        if (step < totalSteps - 1) step += 1 else onFinish()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("onboarding_next_button"),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(
                        text = if (step < totalSteps - 1) {
                            stringResource(R.string.onboarding_next)
                        } else {
                            stringResource(R.string.onboarding_finish)
                        },
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun WelcomeStep() {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Image(
            painter = painterResource(id = R.drawable.img_onboarding_hero),
            contentDescription = stringResource(R.string.onboarding_welcome_title),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .clip(RoundedCornerShape(24.dp)),
        )

        Text(
            text = stringResource(R.string.onboarding_welcome_title),
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
        )

        Text(
            text = stringResource(R.string.onboarding_welcome_body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(modifier = Modifier.height(4.dp))

        FeatureHighlightRow(Icons.Rounded.Lock, stringResource(R.string.onboarding_feature_offline))
        FeatureHighlightRow(Icons.Rounded.Mic, stringResource(R.string.onboarding_feature_bubble))
        FeatureHighlightRow(Icons.Rounded.Translate, stringResource(R.string.onboarding_feature_uzbek))
    }
}

@Composable
private fun FeatureHighlightRow(icon: ImageVector, label: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun PermissionStep(
    icon: ImageVector,
    title: String,
    body: String,
    impact: String,
    granted: Boolean,
    isOptional: Boolean = false,
    actionLabel: String,
    onAction: () -> Unit,
    onRecheck: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            if (granted) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(28.dp),
                    )
                }

                PermissionBadge(granted = granted, isOptional = isOptional)
            }

            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier
                            .size(18.dp)
                            .padding(top = 2.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = impact,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onAction,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("onboarding_grant_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(actionLabel)
                }
                OutlinedButton(
                    onClick = onRecheck,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("onboarding_recheck_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.onboarding_recheck),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionBadge(granted: Boolean, isOptional: Boolean = false) {
    val bg = when {
        granted -> MaterialTheme.colorScheme.primaryContainer
        isOptional -> MaterialTheme.colorScheme.surfaceVariant
        else -> MaterialTheme.colorScheme.tertiaryContainer
    }
    val fg = when {
        granted -> MaterialTheme.colorScheme.onPrimaryContainer
        isOptional -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onTertiaryContainer
    }
    val label = when {
        granted -> stringResource(R.string.onboarding_status_granted)
        isOptional -> stringResource(R.string.onboarding_status_optional)
        else -> stringResource(R.string.onboarding_status_needed)
    }
    Surface(color = bg, shape = RoundedCornerShape(999.dp)) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (granted) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(text = label, style = MaterialTheme.typography.labelMedium, color = fg)
        }
    }
}

@Composable
private fun PermissionStatusSummary(permissions: PermissionSnapshot) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SummaryRow(stringResource(R.string.onboarding_mic_title), runCatching { permissions.recordAudio }.getOrDefault(false))
            SummaryRow(stringResource(R.string.onboarding_notif_title), runCatching { permissions.notifications }.getOrDefault(false))
            SummaryRow(stringResource(R.string.onboarding_overlay_title), runCatching { permissions.overlay }.getOrDefault(false))
            SummaryRow(stringResource(R.string.onboarding_accessibility_title), runCatching { permissions.accessibility }.getOrDefault(false))
        }
    }
}

@Composable
private fun SummaryRow(label: String, granted: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        PermissionBadge(granted = granted)
    }
}

@Composable
private fun RestrictedSettingsHelpCard(
    onOpenAppInfo: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("restricted_settings_help_card"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.restricted_settings_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
            Text(
                text = stringResource(R.string.restricted_settings_steps),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            OutlinedButton(
                onClick = onOpenAppInfo,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("open_app_info_button"),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(stringResource(R.string.restricted_settings_open_app_info))
            }
        }
    }
}
