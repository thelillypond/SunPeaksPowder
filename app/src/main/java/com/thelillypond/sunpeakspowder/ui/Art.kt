package com.thelillypond.sunpeakspowder.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import kotlin.random.Random

/** Cartoon yeti. [goggles] for tier 3+, [unleashed] opens the mouth and widens the eyes. */
@Composable
fun Yeti(modifier: Modifier = Modifier, goggles: Boolean = true, unleashed: Boolean = false) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val fur = Color(0xFFF4FAFF); val shade = Color(0xFFBCD6EE); val ink = Color(0xFF14213D)
        // Arms raised
        drawLine(shade, Offset(w * 0.18f, h * 0.9f), Offset(w * 0.04f, h * 0.45f), w * 0.2f, StrokeCap.Round)
        drawLine(shade, Offset(w * 0.82f, h * 0.9f), Offset(w * 0.96f, h * 0.45f), w * 0.2f, StrokeCap.Round)
        // Body + head
        drawOval(fur, Offset(w * 0.1f, h * 0.45f), Size(w * 0.8f, h * 0.6f))
        drawCircle(fur, w * 0.38f, Offset(w * 0.5f, h * 0.36f))
        drawCircle(shade, w * 0.38f, Offset(w * 0.5f, h * 0.36f), style = Stroke(w * 0.02f))
        // Face patch
        drawOval(Color(0xFFCFE6FA), Offset(w * 0.25f, h * 0.3f), Size(w * 0.5f, h * 0.42f))
        if (goggles) {
            drawRoundRect(ink, Offset(w * 0.2f, h * 0.2f), Size(w * 0.6f, h * 0.2f), androidx.compose.ui.geometry.CornerRadius(w * 0.08f))
            drawRoundRect(
                Brush.horizontalGradient(listOf(Color(0xFF22E58A), Color(0xFF00B8FF))),
                Offset(w * 0.23f, h * 0.22f), Size(w * 0.54f, h * 0.16f), androidx.compose.ui.geometry.CornerRadius(w * 0.06f),
            )
            drawCircle(Color.White.copy(alpha = 0.7f), w * 0.02f, Offset(w * 0.32f, h * 0.26f))
        } else {
            drawCircle(ink, w * 0.04f, Offset(w * 0.38f, h * 0.3f)); drawCircle(ink, w * 0.04f, Offset(w * 0.62f, h * 0.3f))
        }
        // Mouth
        if (unleashed) {
            drawOval(Color(0xFF7A0E2A), Offset(w * 0.32f, h * 0.5f), Size(w * 0.36f, h * 0.2f))
            drawOval(Color(0xFFFF6B8B), Offset(w * 0.4f, h * 0.62f), Size(w * 0.2f, h * 0.07f))
            for (i in 0..3) drawRect(Color.White, Offset(w * (0.35f + i * 0.075f), h * 0.5f), Size(w * 0.04f, h * 0.05f))
        } else {
            drawArc(ink, 10f, 160f, false, Offset(w * 0.38f, h * 0.5f), Size(w * 0.24f, h * 0.1f), style = Stroke(w * 0.02f, cap = StrokeCap.Round))
        }
    }
}
