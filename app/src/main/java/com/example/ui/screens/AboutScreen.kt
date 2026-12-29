package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.util.Links
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val InstagramOrange = Color(0xFFF58529)
private val InstagramPink = Color(0xFFDD2A7B)
private val InstagramPurple = Color(0xFF8134AF)
private val TelegramBlue = Color(0xFF229ED9)
private val WhatsAppGreen = Color(0xFF25D366)

@Composable
fun AboutScreen(
    snackbarHostState: SnackbarHostState,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val reduceMotion = remember(context) {
        isReduceMotionEnabled(context)
    }

    val openLink: (deepLink: String, webUrl: String) -> Unit = { deepLink, webUrl ->
        val opened = Links.openWithFallback(context, deepLink, webUrl)
        if (!opened) {
            scope.launch {
                val msg = context.getString(R.string.about_link_open_failed, webUrl)
                val copyLabel = context.getString(R.string.about_copy_action)
                val result = snackbarHostState.showSnackbar(
                    message = msg,
                    actionLabel = copyLabel,
                    duration = SnackbarDuration.Long,
                )
                if (result == SnackbarResult.ActionPerformed) {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("itsabu_tts_link", webUrl))
                    Toast.makeText(
                        context,
                        context.getString(R.string.home_copied_toast),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val minContentHeight = maxHeight

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .heightIn(min = minContentHeight)
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 1. App Logo, Name, and Version
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(24.dp),
                tonalElevation = 4.dp,
                shadowElevation = 6.dp,
                modifier = Modifier.size(88.dp),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_sado_emblem),
                    contentDescription = stringResource(R.string.app_name),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )

            Spacer(modifier = Modifier.height(6.dp))

            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(999.dp),
            ) {
                Text(
                    text = stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 2. Short Description
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.about_description),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // 3. Social Links Section
            Text(
                text = stringResource(R.string.about_social_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 6.dp, bottom = 10.dp),
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SocialLinkButton(
                    label = stringResource(R.string.about_instagram_label),
                    handle = Links.INSTAGRAM_HANDLE,
                    contentDesc = stringResource(R.string.about_cd_instagram, Links.INSTAGRAM_USERNAME),
                    accentBrush = Brush.linearGradient(
                        listOf(InstagramOrange, InstagramPink, InstagramPurple),
                    ),
                    accentBgAlpha = 0.14f,
                    customIcon = {
                        InstagramGlyph(
                            brush = Brush.linearGradient(
                                listOf(InstagramOrange, InstagramPink, InstagramPurple),
                            ),
                            modifier = Modifier.size(22.dp),
                        )
                    },
                    testTag = "about_instagram_button",
                    onClick = {
                        openLink(Links.INSTAGRAM_DEEP_LINK, Links.INSTAGRAM_WEB_URL)
                    },
                )

                SocialLinkButton(
                    label = stringResource(R.string.about_telegram_profile_label),
                    handle = Links.TELEGRAM_PROFILE_HANDLE,
                    contentDesc = stringResource(R.string.about_cd_telegram_profile, Links.TELEGRAM_PROFILE_DOMAIN),
                    accentColor = TelegramBlue,
                    icon = Icons.AutoMirrored.Rounded.Send,
                    testTag = "about_telegram_profile_button",
                    onClick = {
                        openLink(Links.TELEGRAM_PROFILE_DEEP_LINK, Links.TELEGRAM_PROFILE_WEB_URL)
                    },
                )

                SocialLinkButton(
                    label = stringResource(R.string.about_telegram_channel_label),
                    handle = Links.TELEGRAM_CHANNEL_HANDLE,
                    contentDesc = stringResource(R.string.about_cd_telegram_channel, Links.TELEGRAM_CHANNEL_DOMAIN),
                    accentColor = TelegramBlue,
                    icon = Icons.Rounded.Campaign,
                    testTag = "about_telegram_channel_button",
                    onClick = {
                        openLink(Links.TELEGRAM_CHANNEL_DEEP_LINK, Links.TELEGRAM_CHANNEL_WEB_URL)
                    },
                )

                SocialLinkButton(
                    label = stringResource(R.string.about_whatsapp_label),
                    handle = Links.WHATSAPP_HANDLE,
                    contentDesc = stringResource(R.string.about_cd_whatsapp, Links.WHATSAPP_HANDLE.removePrefix("@")),
                    accentColor = WhatsAppGreen,
                    icon = Icons.Rounded.Chat,
                    testTag = "about_whatsapp_button",
                    onClick = {
                        openLink(Links.WHATSAPP_DEEP_LINK, Links.WHATSAPP_WEB_URL)
                    },
                )
            }

            Spacer(modifier = Modifier.weight(1f))
            Spacer(modifier = Modifier.height(28.dp))

            // 4. Footer: "Created by ITSABU" with letter-by-letter & gradient pulse (respects reduce motion)
            CreatorFooter(reduceMotion = reduceMotion)

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun SocialLinkButton(
    label: String,
    handle: String,
    contentDesc: String,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    accentBrush: Brush? = null,
    accentBgAlpha: Float = 0.14f,
    icon: ImageVector? = null,
    customIcon: (@Composable () -> Unit)? = null,
    testTag: String,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 500f),
        label = "social_button_press",
    )

    val badgeBackground = accentBrush ?: Brush.linearGradient(
        listOf(accentColor, accentColor),
    )

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .scale(scale)
            .clip(RoundedCornerShape(18.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = contentDesc }
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(brush = badgeBackground, alpha = accentBgAlpha),
                contentAlignment = Alignment.Center,
            ) {
                if (customIcon != null) {
                    customIcon()
                } else if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = handle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun InstagramGlyph(
    brush: Brush,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val strokeWidth = size.minDimension * 0.10f
        val inset = strokeWidth / 2f
        val side = size.minDimension - strokeWidth
        drawRoundRect(
            brush = brush,
            topLeft = Offset(inset, inset),
            size = Size(side, side),
            cornerRadius = CornerRadius(side * 0.28f, side * 0.28f),
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
        )
        drawCircle(
            brush = brush,
            radius = side * 0.23f,
            center = center,
            style = Stroke(width = strokeWidth),
        )
        drawCircle(
            brush = brush,
            radius = side * 0.065f,
            center = Offset(size.width * 0.73f, size.height * 0.27f),
        )
    }
}

@Composable
private fun CreatorFooter(reduceMotion: Boolean) {
    val prefix = stringResource(R.string.about_footer_prefix)
    val brand = stringResource(R.string.about_footer_brand)
    val fullText = prefix + brand

    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.tertiary
    val subtleText = MaterialTheme.colorScheme.onSurfaceVariant

    if (reduceMotion) {
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = subtleText)) { append(prefix) }
                withStyle(
                    SpanStyle(
                        brush = Brush.linearGradient(listOf(primary, InstagramPink)),
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                    ),
                ) { append(brand) }
            },
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("about_creator_footer"),
        )
        return
    }

    var visibleChars by remember { mutableIntStateOf(0) }
    LaunchedEffect(fullText) {
        while (true) {
            for (i in 1..fullText.length) {
                visibleChars = i
                delay(75L)
            }
            // Keep full text visible while ITSABU gradient gently pulses
            delay(3600L)
            // Soft quick reset before looping again
            for (i in fullText.length - 1 downTo 0) {
                visibleChars = i
                delay(32L)
            }
            delay(380L)
        }
    }

    val infinite = rememberInfiniteTransition(label = "creator_brand_gradient")
    val shift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "gradient_shift",
    )
    val brandScale by infinite.animateFloat(
        initialValue = 1f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "brand_pulse",
    )

    val shownPrefix = prefix.take(visibleChars.coerceAtMost(prefix.length))
    val shownBrand = if (visibleChars > prefix.length) {
        brand.take(visibleChars - prefix.length)
    } else {
        ""
    }

    val animatedBrush = Brush.linearGradient(
        colors = listOf(primary, InstagramPink, TelegramBlue, secondary),
        start = Offset(shift * 140f, 0f),
        end = Offset(180f + shift * 140f, 40f),
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier
            .heightIn(min = 28.dp)
            .testTag("about_creator_footer"),
    ) {
        Text(
            text = shownPrefix,
            style = MaterialTheme.typography.labelLarge,
            color = subtleText,
        )
        if (shownBrand.isNotEmpty()) {
            Text(
                text = shownBrand,
                style = MaterialTheme.typography.labelLarge.copy(
                    brush = animatedBrush,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp,
                ),
                modifier = Modifier.scale(brandScale),
            )
        }
    }
}

private fun isReduceMotionEnabled(context: Context): Boolean {
    return runCatching {
        val scale = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        )
        scale == 0f
    }.getOrDefault(false)
}
