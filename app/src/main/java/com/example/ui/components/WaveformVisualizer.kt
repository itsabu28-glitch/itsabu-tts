package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun WaveformVisualizer(
    amplitude: Float,
    isListening: Boolean,
    modifier: Modifier = Modifier,
    barCount: Int = 34,
) {
    val activeColor = MaterialTheme.colorScheme.primary
    val idleColor = MaterialTheme.colorScheme.outlineVariant

    val transition = rememberInfiniteTransition(label = "waveform")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "wave_phase",
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp),
    ) {
        val totalWidth = size.width
        val centerY = size.height / 2f
        val slotWidth = totalWidth / barCount
        val barWidth = (slotWidth * 0.56f).coerceAtLeast(3.dp.toPx())
        val maxHeight = size.height * 0.90f
        val minHeight = 5.dp.toPx()

        for (i in 0 until barCount) {
            val normalizedPos = i.toFloat() / (barCount - 1).coerceAtLeast(1)
            val centerEnvelope = sin(normalizedPos * PI).toFloat()
            val dynamicWave = if (isListening) {
                val wave = abs(sin(phase + i * 0.42f)) * 0.65f +
                    abs(sin(phase * 1.5f - i * 0.28f)) * 0.35f
                val boosted = (amplitude.coerceAtLeast(0.14f) * wave * centerEnvelope)
                boosted.coerceIn(0.08f, 1f)
            } else {
                0.08f + 0.08f * centerEnvelope
            }

            val barHeight = (minHeight + dynamicWave * (maxHeight - minHeight)).coerceAtMost(maxHeight)
            val x = i * slotWidth + (slotWidth - barWidth) / 2f
            drawRoundRect(
                color = if (isListening) activeColor.copy(alpha = 0.45f + 0.55f * centerEnvelope) else idleColor,
                topLeft = Offset(x, centerY - barHeight / 2f),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}
