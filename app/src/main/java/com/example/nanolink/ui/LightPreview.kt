package com.example.nanolink.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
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
        Box(Modifier.fillMaxWidth().height(132.dp).clip(RoundedCornerShape(16.dp))) {
            Canvas(Modifier.matchParentSize()) {
                val intensity = brightness / 100f
                val panel = lerp(Color(0xFF51424A), Color(0xFFFFD394), intensity)
                drawRect(Color(0xFF28212D))
                drawRect(
                    Brush.radialGradient(
                        listOf(panel.copy(alpha = .14f + .38f * intensity), Color.Transparent),
                        center, size.width * .55f,
                    ),
                )
                // Five square Canvas panels sharing edges along a diagonal grid.
                val halfDiagonal = minOf(size.width / 7f, size.height / 3.8f)
                val edge = halfDiagonal * 1.4142f - 2.dp.toPx()
                if (edge > 0) {
                    repeat(5) { i ->
                        val tile = Offset(
                            center.x + (i - 2) * halfDiagonal,
                            center.y + (if (i % 2 == 0) .5f else -.5f) * halfDiagonal,
                        )
                        rotate(45f, tile) {
                            drawRoundRect(
                                Brush.linearGradient(
                                    listOf(lerp(panel, Color.White, .18f), panel),
                                    tile - Offset(edge / 2, edge / 2), tile + Offset(edge / 2, edge / 2),
                                ),
                                topLeft = tile - Offset(edge / 2, edge / 2),
                                size = Size(edge, edge),
                                cornerRadius = CornerRadius(3.dp.toPx()),
                            )
                        }
                    }
                }
            }
            Text(
                stringResource(R.string.ui_brightness_value, brightness.roundToInt()),
                color = Color.White, style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.align(Alignment.BottomEnd).padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("preview-brightness"),
            )
        }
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
