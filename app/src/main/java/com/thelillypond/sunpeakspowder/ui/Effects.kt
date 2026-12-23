package com.thelillypond.sunpeakspowder.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.sin
import kotlin.random.Random

/** Playful tilt that oscillates around [tilt] degrees. */
@Composable
fun Modifier.wobble(tilt: Float = 0f, amount: Float = 3f, periodMs: Int = 700): Modifier {
    val t = rememberInfiniteTransition(label = "wobble")
    val a by t.animateFloat(
        tilt - amount, tilt + amount,
        infiniteRepeatable(tween(periodMs, easing = LinearEasing), RepeatMode.Reverse),
        label = "wobbleA",
    )
    return graphicsLayer { rotationZ = a }
}

/** Violent jitter for tier 4. */
@Composable
fun Modifier.shake(amplitudeDp: Float = 3f, tilt: Float = 0f): Modifier {
    val t = rememberInfiniteTransition(label = "shake")
    val x by t.animateFloat(
        -amplitudeDp, amplitudeDp,
        infiniteRepeatable(tween(60, easing = LinearEasing), RepeatMode.Reverse), label = "sx",
    )
    val r by t.animateFloat(
        tilt - 2f, tilt + 2f,
        infiniteRepeatable(tween(85, easing = LinearEasing), RepeatMode.Reverse), label = "sr",
    )
    return graphicsLayer { translationX = x * density; rotationZ = r }
}

/** Gentle pulse (alpha) for alarm tiers. */
@Composable
fun pulse(min: Float = 0.55f, periodMs: Int = 500): Float {
    val t = rememberInfiniteTransition(label = "pulse")
    val v by t.animateFloat(
        min, 1f, infiniteRepeatable(tween(periodMs), RepeatMode.Reverse), label = "pulseV",
    )
    return v
}

fun Modifier.hazardStripes(base: Color, stripe: Color, width: Float = 28f): Modifier = drawBehind {
    drawRect(base)
    var x = -size.height
    while (x < size.width) {
        val p = Path().apply {
            moveTo(x, size.height)
            lineTo(x + width, size.height)
            lineTo(x + width + size.height, 0f)
            lineTo(x + size.height, 0f)
            close()
        }
        drawPath(p, stripe)
        x += width * 2
    }
}

/** Angled sticker label. Set [wob] > 0 for animated wobble, [shaking] for tier 4 jitter. */
@Composable
fun Sticker(
    text: String,
    tilt: Float,
    bg: Color,
    fg: Color,
    border: Color,
    modifier: Modifier = Modifier,
    size: Float = 13f,
    wob: Float = 0f,
    shaking: Boolean = false,
    corner: Dp = 8.dp,
) {
    val m = when {
        shaking -> modifier.shake(1.5f, tilt)
        wob > 0f -> modifier.wobble(tilt, wob)
        else -> modifier.graphicsLayer { rotationZ = tilt }
    }
    val shape = RoundedCornerShape(corner)
    Box(m.background(bg, shape).border(2.dp, border, shape).padding(horizontal = 10.dp, vertical = 6.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
        Text(text, color = fg, textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = TextStyle(fontSize = size.sp, fontWeight = FontWeight.Black, lineHeight = (size * 1.4f).sp))
    }
}


