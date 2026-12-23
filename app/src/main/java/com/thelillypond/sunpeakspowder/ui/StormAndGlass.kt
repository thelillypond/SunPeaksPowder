package com.thelillypond.sunpeakspowder.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.thelillypond.sunpeakspowder.data.TierStyle
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Per-tier snow intensity: sparse flakes -> diagonal neon blizzard. */
data class SnowSpec(val count: Int, val speed: Float, val wind: Float, val neon: Boolean)

fun snowSpecFor(tier: Int) = when (tier) {
    0 -> SnowSpec(14, 0.35f, 0f, false)
    1 -> SnowSpec(40, 0.7f, 0.01f, false)
    2 -> SnowSpec(90, 1.2f, 0.05f, false)
    3 -> SnowSpec(160, 2.1f, 0.17f, false)
    else -> SnowSpec(280, 2.8f, 0.26f, true)
}

private val neonPalette = listOf(Color.White, Color.White, Color(0xFF00E5FF), Color(0xFFFF2BD6), Color(0xFFFFEA00))

private class Flake(var x: Float, var y: Float, val r: Float, val speed: Float, val phase: Float, val color: Color)

/**
 * Canvas particle system (normalized coordinates). [wind] is horizontal drift in screen-widths/sec;
 * strong wind draws flakes as diagonal streaks, [neon] tints some flakes.
 */
@Composable
fun SnowStorm(spec: SnowSpec, modifier: Modifier = Modifier) {
    val flakes = remember(spec) {
        List(spec.count) {
            Flake(
                Random.nextFloat(), Random.nextFloat(), 1.2f + Random.nextFloat() * 3.8f,
                (0.08f + Random.nextFloat() * 0.18f), Random.nextFloat() * 6.28f,
                if (spec.neon) neonPalette.random() else Color.White,
            )
        }
    }
    var tick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(flakes) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0f else ((now - last) / 1_000_000_000f).coerceAtMost(0.05f)
                last = now
                for (f in flakes) {
                    f.y += f.speed * spec.speed * dt
                    f.x += (spec.wind * (0.6f + f.r / 5f) + sin(f.y * 8f + f.phase) * 0.02f) * dt
                    if (f.y > 1.05f) { f.y = -0.05f; f.x = Random.nextFloat() * 1.2f - 0.1f }
                    if (f.x > 1.1f) f.x -= 1.2f
                }
                tick = now
            }
        }
    }
    Canvas(modifier) {
        tick
        val streaks = spec.wind > 0.1f
        for (f in flakes) {
            val c = f.color.copy(alpha = 0.35f + f.r / 9f)
            val p = Offset(f.x * size.width, f.y * size.height)
            if (streaks) {
                val vx = spec.wind * size.width
                val vy = f.speed * spec.speed * size.height
                val len = sqrt(vx * vx + vy * vy).coerceAtLeast(1f)
                val l = (10f + f.r * 5f).dp.toPx()
                drawLine(c, p, Offset(p.x - vx / len * l, p.y - vy / len * l), f.r.dp.toPx() * 0.7f, StrokeCap.Round)
            } else {
                drawCircle(c, f.r.dp.toPx(), p)
            }
        }
    }
}

/** Translucent glass card with a glowing gradient border that pulses on alarm tiers. */
@Composable
fun Modifier.glass(s: TierStyle, shape: Shape = RoundedCornerShape(18.dp)): Modifier {
    val p = if (s.tier >= 3) pulse(0.4f, if (s.tier == 4) 330 else 700) else 1f
    val width = if (s.tier >= 3) 2.5.dp else 1.5.dp
    return this
        .clip(shape)
        .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color(0xFF0B1226).copy(alpha = 0.55f))))
        .border(width, Brush.linearGradient(listOf(s.accent.copy(alpha = p), s.accent2.copy(alpha = p), s.accent.copy(alpha = p))), shape)
}

/** Vertical hop used for the Yeti / Powder Panic badges on the top tiers. */
@Composable
fun Modifier.bounce(heightDp: Float = 10f, periodMs: Int = 420): Modifier {
    val t = rememberInfiniteTransition(label = "bounce")
    val y by t.animateFloat(
        0f, -heightDp,
        infiniteRepeatable(tween(periodMs, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "by",
    )
    return graphicsLayer { translationY = y * density }
}
