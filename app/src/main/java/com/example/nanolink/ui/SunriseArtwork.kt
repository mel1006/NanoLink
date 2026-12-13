package com.example.nanolink.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp

/** A print-style dawn panorama. The quiet left edge sits behind the alarm details. */
@Composable
internal fun SunriseArtwork(modifier: Modifier) {
    Canvas(modifier.clipToBounds()) {
        val w = size.width
        val h = size.height
        val sun = Offset(w * .80f, h * .53f)
        val radius = minOf(w * .15f, h * .29f)
        drawRect(Brush.linearGradient(listOf(Color(0xFF28203C), Color(0xFF744363), Color(0xFFD87D72))))
        drawCircle(
            Brush.radialGradient(listOf(Color(0x88FFAB78), Color.Transparent), sun, radius * 2.4f),
            radius * 2.4f, sun,
        )
        for (ring in 1..3) {
            drawCircle(Color(0x50FFE4B6), radius * (1f + ring * .22f), sun, style = Stroke(.7.dp.toPx()))
        }
        drawCircle(
            Brush.verticalGradient(listOf(Color(0xFFFFECC2), Color(0xFFFFAE64)), sun.y - radius, sun.y + radius),
            radius, sun,
        )
        val farHill = Path().apply {
            moveTo(0f, h * .72f)
            cubicTo(w * .30f, h * .56f, w * .46f, h * .95f, w * .68f, h * .76f)
            cubicTo(w * .84f, h * .60f, w * .90f, h * .67f, w, h * .54f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(farHill, Color(0xFFAA5866))
        clipPath(farHill) {
            val pitch = 5.dp.toPx()
            var y = h * .55f
            while (y < h) {
                drawLine(Color(0x50FFBD91), Offset(0f, y), Offset(w, y), .7.dp.toPx())
                y += pitch
            }
        }
        val ridge = Path().apply {
            moveTo(0f, h * .68f)
            cubicTo(w * .25f, h * .65f, w * .39f, h * .74f, w * .58f, h * .89f)
            cubicTo(w * .75f, h * 1.03f, w * .86f, h * .78f, w, h * .81f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(ridge, Color(0xFF53304E))
        drawRect(Brush.horizontalGradient(0f to Color(0xF32C2138), .42f to Color(0xDA302039), .79f to Color.Transparent))
    }
}
