package com.example.nanolink.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.nanolink.R
import kotlin.math.roundToInt

@Composable
internal fun LightPreviewCard(start: Int, target: Int) {
    var running by remember(start, target) { mutableStateOf(false) }
    var progress by remember(start, target) { mutableFloatStateOf(0f) }
    val brightness = start + (target - start) * progress

    LaunchedEffect(running, start, target) {
        if (running) {
            animate(0f, 1f, animationSpec = tween(4_000, easing = LinearEasing)) { value, _ ->
                progress = value
            }
            running = false
        }
    }
    DashboardCard(R.string.ui_preview) {
        Hint(R.string.ui_preview_hint)
        Canvas(
            Modifier.fillMaxWidth().height(116.dp),
        ) {
            val corner = CornerRadius(14.dp.toPx())
            val panel = lerp(Color(0xFF2C292B), Color(0xFFFFD188), brightness / 100f)
            drawRoundRect(
                Brush.verticalGradient(listOf(Color(0xFF13151F), lerp(Color(0xFF201B24), panel, 0.3f))),
                cornerRadius = corner,
            )
            val gap = 4.dp.toPx()
            val edge = (size.height * 0.54f).coerceAtMost((size.width - gap * 4) / 5)
            if (edge > 0) {
                val left = (size.width - (edge * 5 + gap * 4)) / 2
                val top = (size.height - edge) / 2
                repeat(5) { index ->
                    drawRoundRect(
                        brush = Brush.linearGradient(listOf(lerp(panel, Color.White, 0.11f), panel)),
                        topLeft = Offset(left + index * (edge + gap), top),
                        size = Size(edge, edge),
                        cornerRadius = CornerRadius(4.dp.toPx()),
                    )
                }
            }
        }
        Text(
            stringResource(R.string.ui_brightness_value, brightness.roundToInt()),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.testTag("preview-brightness"),
        )
        Button(
            onClick = {
                progress = 0f
                running = !running
            },
            modifier = Modifier.fillMaxWidth().testTag("preview"),
        ) {
            val label = if (running) R.string.ui_preview_stop else R.string.ui_preview_play
            Text(stringResource(label))
        }
    }
}
