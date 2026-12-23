package com.thelillypond.sunpeakspowder.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import com.thelillypond.sunpeakspowder.PowderUiState
import com.thelillypond.sunpeakspowder.WebcamUiState
import com.thelillypond.sunpeakspowder.data.Lift
import com.thelillypond.sunpeakspowder.data.LiftReport
import com.thelillypond.sunpeakspowder.data.LiftStatus
import com.thelillypond.sunpeakspowder.data.PowderData
import com.thelillypond.sunpeakspowder.data.TierStyle
import com.thelillypond.sunpeakspowder.data.styleFor
import com.thelillypond.sunpeakspowder.data.tierFor
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PowderScreen(
    state: PowderUiState,
    cams: WebcamUiState,
    onRefresh: () -> Unit,
    onRefreshCams: () -> Unit,
    onRefreshLifts: () -> Unit,
    onSetTestMode: (Boolean) -> Unit,
    onSetTestCm: (Float) -> Unit,
) {
    val data = state.data
    val snow24 = data?.snow24h ?: 0.0
    val s = styleFor(snow24)
    val cm = snow24.roundToInt()
    val pullState = rememberPullToRefreshState()
    var showSim by remember { mutableStateOf(false) }
    var showLifts by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val openSim = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); showSim = true }

    val bg = Brush.verticalGradient(
        listOf(s.bgTop, lerp(s.bgTop, s.bgBottom, 0.45f), s.bgBottom, lerp(s.bgBottom, Color.Black, 0.55f)),
    )
    Box(Modifier.fillMaxSize().background(bg)) {
        // Accent glow behind the hero number
        if (s.tier >= 1) {
            val g = if (s.tier >= 3) pulse(0.5f, 700) else 0.7f
            Box(Modifier.fillMaxSize().drawBehind {
                drawRect(Brush.radialGradient(listOf(s.accent.copy(alpha = 0.28f * g), Color.Transparent),
                    center = Offset(size.width / 2, size.height * 0.2f), radius = size.width * 0.9f))
            })
        }
        SnowStorm(snowSpecFor(s.tier), Modifier.fillMaxSize())

        PullToRefreshBox(
            isRefreshing = state.isLoading,
            onRefresh = onRefresh,
            state = pullState,
            modifier = Modifier.fillMaxSize(),
            indicator = { SnowIndicator(pullState, state.isLoading, s, Modifier.align(Alignment.TopCenter)) },
        ) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TopBar(s, onLongPress = openSim)
                if (state.testMode) TestPill(state.testCm, onReset = { onSetTestMode(false) })
                Banner(s, cm, data != null)
                if (state.error != null) ErrorCard(state.error, state.live != null)
                Hero(s, cm, data != null, onLongPress = openSim)
                PowderMeter(s, snow24)
                WebcamSection(s, cams, onRefreshCams)
                StatusDeck(s)
                if (data != null) {
                    StatsPill(data, s)
                    StatCards(data, s, state.lifts, onLifts = { showLifts = true })
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showLifts) {
        LiftsSheet(state.lifts, state.liftsLoading, state.liftsError, onRetry = onRefreshLifts, onDismiss = { showLifts = false })
    }

    if (showSim) {
        SimulatorSheet(
            s = s, testMode = state.testMode, testCm = state.testCm, liveCm = state.live?.snow24h,
            onDismiss = { showSim = false }, onSetTestMode = onSetTestMode, onSetTestCm = onSetTestCm,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TopBar(s: TierStyle, onLongPress: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Sticker("SUN\nPEAKS\nPOW", -8f, Color(0xFF2B6CB0), Color.White, Color.White, size = 15f,
            wob = if (s.tier >= 2) 3f else 0f, modifier = Modifier.combinedClickable(onClick = {}, onLongClick = onLongPress))
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("SUN PEAKS POWDER ALERT", color = Color.White, textAlign = TextAlign.Center,
                style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Black))
            Text(s.tagline, color = s.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Sticker("⛷️\nSKI", 7f, Color(0xFF1B5E8C), Color.White, Color.White, size = 14f)
    }
}

@Composable
private fun TestPill(cm: Float, onReset: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        Row(
            Modifier.clip(RoundedCornerShape(50)).background(Color(0x33FFFFFF)).border(1.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(50))
                .clickable(onClick = onReset).padding(horizontal = 12.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("🧪 TEST MODE · ${cm.roundToInt()} cm", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text("✕ BACK TO LIVE", color = Color(0xFFFFD54F), fontSize = 11.sp, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
private fun Banner(s: TierStyle, cm: Int, loaded: Boolean) {
    val text = when {
        !loaded -> "CHECKING THE SNOW GODS…"
        s.tier == 4 -> "🚨 MAXIMUM HYSTERIA: $cm cm OVERNIGHT! 🚨"
        s.tier == 3 -> "🚨 POWDER ALARM: $cm cm OVERNIGHT! 🚨"
        else -> "${s.title}: $cm cm overnight"
    }
    val alpha = if (s.tier >= 3) pulse() else 1f
    val shape = RoundedCornerShape(12.dp)
    val base = Modifier.fillMaxWidth().graphicsLayer { this.alpha = alpha }
    val m = if (s.tier == 4) base.clip(shape).hazardStripes(Color(0xFF220033), Color(0xFFFFEA00).copy(alpha = 0.35f)).border(2.dp, s.accent, shape)
    else base.glass(s, shape)
    Box(m.padding(10.dp), contentAlignment = Alignment.Center) {
        Text(text, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun ErrorCard(msg: String, hasData: Boolean) {
    Box(Modifier.fillMaxWidth().background(Color(0xFF5A1020), RoundedCornerShape(10.dp)).padding(10.dp)) {
        Text("⚠️ Couldn't load snow data ($msg). ${if (hasData) "Showing last known snow. " else ""}Pull down to retry.",
            color = Color.White, fontSize = 13.sp)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Hero(s: TierStyle, cm: Int, loaded: Boolean, onLongPress: () -> Unit) {
    val glow = if (s.tier >= 3) pulse(0.4f, 450) else 1f
    val size = if (cm >= 100) 120.sp else 150.sp
    val common = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic,
        fontSize = size, lineHeight = size, letterSpacing = (-6).sp,
    )
    val label = if (loaded) "$cm" else "--"
    val shake = if (s.tier == 4) Modifier.shake(2f) else Modifier
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(shake.combinedClickable(onClick = {}, onLongClick = onLongPress), contentAlignment = Alignment.Center) {
            Row(verticalAlignment = Alignment.Bottom) {
                Box {
                    // Outline + glow layer, then gradient fill on top.
                    Text(label, style = common.copy(color = s.accent.copy(alpha = glow), drawStyle = Stroke(width = 14f, join = androidx.compose.ui.graphics.StrokeJoin.Round),
                        shadow = Shadow(s.accent.copy(alpha = glow), Offset.Zero, 60f)))
                    Text(label, style = common.copy(brush = Brush.verticalGradient(listOf(Color.White, s.accent2, s.accent))))
                }
                Text("cm", color = s.accent2, fontSize = 40.sp, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic,
                    modifier = Modifier.padding(bottom = 26.dp, start = 6.dp))
            }
        }
        if (s.tier == 4) {
            Text("${cm}cm+ OVERNIGHT! UNHINGED DEEP SNOW MAYHEM", color = s.accent, fontWeight = FontWeight.Black,
                fontSize = 15.sp, textAlign = TextAlign.Center)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(s.fire, fontSize = 34.sp, modifier = if (s.tier >= 3) Modifier.wobble(0f, 8f, 300) else Modifier)
            Text(s.title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f, fill = false).let { if (s.tier == 3) it.wobble(0f, 1.5f, 120) else it })
            Text(s.fire, fontSize = 34.sp, modifier = if (s.tier >= 3) Modifier.wobble(0f, 8f, 300) else Modifier)
        }
        Text(s.subtitle, color = Color.White.copy(alpha = 0.9f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Text("FRESH OVERNIGHT DUMP (24H)", color = s.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        if (s.badge != null) {
            val flash = if (s.tier == 4) pulse(0.3f, 220) else 1f
            val m = Modifier.graphicsLayer { alpha = flash }.let { if (s.tier >= 3) it.bounce(6f, 380) else it }
            // Generous outer padding + no clipping so the rotated pill and emoji are never cut off.
            Box(Modifier.padding(vertical = 14.dp)) {
                Sticker("${if (s.tier >= 3) "🔥 " else ""}${s.badge}", 2f, s.accent, Color(0xFF111111), Color.White, m, size = 13f, wob = if (s.tier >= 2) 2f else 0f)
            }
        } else if (s.tier == 0) {
            Text("❄️", fontSize = 18.sp)
        }
    }
}

@Composable
private fun PowderMeter(s: TierStyle, snow24: Double) {
    val target = (snow24 / 30.0).coerceIn(0.0, 1.0).toFloat()
    val frac by animateFloatAsState(target, tween(900), label = "meter")
    val rainbow = Brush.horizontalGradient(
        listOf(Color(0xFF2ECC40), Color(0xFFFFDC00), Color(0xFFFF851B), Color(0xFFFF2D2D), Color(0xFF8E24AA)),
    )
    Column(Modifier.fillMaxWidth().glass(s, RoundedCornerShape(16.dp)).padding(12.dp)) {
        Text(s.meterLabel, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
        Canvas(Modifier.fillMaxWidth().height(22.dp)) {
            val r = size.height / 2
            drawRoundRect(Color(0xFF0A1226), cornerRadius = CornerRadius(r))
            drawRoundRect(rainbow, size = Size(size.width * frac.coerceAtLeast(0.03f), size.height), cornerRadius = CornerRadius(r))
            for (i in 1..4) drawLine(Color.White.copy(alpha = 0.5f), Offset(size.width * i / 5f, 4f), Offset(size.width * i / 5f, size.height - 4f), 2f)
            val tx = size.width * frac.coerceIn(0.02f, 0.98f)
            drawRoundRect(Color.White, Offset(tx - 4f, -3f), Size(8f, size.height + 6f), CornerRadius(4f))
        }
    }
}

/** Status / Yeti / Recommendation stickers, stacked with clear spacing so they never collide. */
@Composable
private fun StatusDeck(s: TierStyle) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Sticker(s.status, -1.5f, Color(0xFF2A2210), Color.White, s.accent, Modifier.fillMaxWidth(), size = 13f, wob = if (s.tier >= 2) 1f else 0f)
        Sticker(s.yeti, 1f, Color(0xFF1B4F8C), Color.White, Color(0xFF9FD8FF), Modifier.fillMaxWidth(), size = 13f, shaking = s.tier == 4, wob = if (s.tier == 3) 1.2f else 0f)
        Sticker(s.recommendation, -1f, Color(0xFF4B1D8F), Color.White, Color(0xFFD1A6FF), Modifier.fillMaxWidth(), size = 13f, wob = if (s.tier >= 3) 1.5f else 0f)
    }
}

@Composable
private fun StatsPill(d: PowderData, s: TierStyle) {
    val shape = RoundedCornerShape(50)
    val base = when {
        d.baseIsEstimate -> "~${d.baseCm} (est.)"
        d.alpineBaseCm != null && d.midBaseCm != null -> "${d.alpineBaseCm} alpine / ${d.midBaseCm} mid"
        else -> "${d.baseCm}"
    }
    val week = d.snow7d?.let { "  |  7D: ${it.roundToInt()} cm" }.orEmpty()
    val temp = d.tempC?.let { "  |  TEMP: ${it.roundToInt()}°C" }.orEmpty()
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.fillMaxWidth().glass(s, shape).padding(vertical = 10.dp, horizontal = 12.dp), contentAlignment = Alignment.Center) {
            Text("48H: ${d.snow48h.roundToInt()} cm$week  |  BASE: $base cm$temp",
                color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        }
        Text(if (d.isOfficial) "Official Sun Peaks Resort snow report" else "Open-Meteo estimate (resort report unavailable)",
            color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp)
    }
}

@Composable
private fun StatCards(d: PowderData, s: TierStyle, lifts: LiftReport?, onLifts: () -> Unit) {
    val wind = d.windKmh
    val windHold = wind != null && wind >= 50
    val rate = when {
        d.rateCmHr >= 2.0 -> "DUMPING"
        d.rateCmHr >= 0.3 -> "SNOWING"
        else -> "QUIET"
    }
    val burfield = lifts?.find("burfield")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val liftMod = Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable(onClick = onLifts)
        if (burfield != null && lifts != null) {
            val (word, col) = when (burfield.status) {
                LiftStatus.OPEN -> "OPEN" to Color(0xFF3DDC84)
                LiftStatus.HOLD -> "STANDBY" to Color(0xFFFFB300)
                LiftStatus.CLOSED -> "CLOSED" to Color(0xFFFF5252)
            }
            StatCard(s, "BURFIELD CHAIRLIFT", word, "${burfield.hours}\n${lifts.liftsOpen}/${lifts.liftsTotal} lifts · tap", col, liftMod)
        } else {
            StatCard(s, "IS BURFIELD OPEN?", if (windHold) "WIND HOLD?" else "LIKELY YES", "(ESTIMATED – live status unavailable)\ntap for lifts",
                if (windHold) Color(0xFFFF5252) else Color(0xFF3DDC84), liftMod)
        }
        StatCard(s, "WIND:", wind?.let { "${it.roundToInt()} km/h" } ?: "--",
            when { wind == null -> "(n/a)"; wind < 15 -> "(CALM & DEEP)"; windHold -> "(HOLD RISK)"; else -> "(BREEZY)" }, s.accent2, Modifier.weight(1f))
        StatCard(s, "SNOW RATE:", rate, "${"%.1f".format(d.rateCmHr)} cm/hr", s.accent, Modifier.weight(1f))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LiftsSheet(report: LiftReport?, loading: Boolean, error: String?, onRetry: () -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xE6101B33),
        contentColor = Color.White,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 28.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Sun Peaks Lifts & Trails", fontSize = 22.sp, fontWeight = FontWeight.Black, color = Color.White)
            if (report == null) {
                Box(Modifier.fillMaxWidth().liftGlass().padding(16.dp), contentAlignment = Alignment.Center) {
                    if (loading) Text("Loading live lift status…", color = Color.White.copy(alpha = 0.8f))
                    else Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Couldn't load lift status${error?.let { " ($it)" } ?: ""}.", color = Color.White, textAlign = TextAlign.Center)
                        Text("TRY AGAIN", color = Color(0xFF8FD3FF), fontWeight = FontWeight.Black, modifier = Modifier.clickable(onClick = onRetry).padding(8.dp))
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SummaryTile("LIFTS OPEN", report.liftsOpen, report.liftsTotal, Modifier.weight(1f))
                    SummaryTile("TRAILS OPEN", report.trailsOpen, report.trailsTotal, Modifier.weight(1f))
                }
                if (report.liftsOpen == 0) {
                    Text("🌙 All lifts are closed right now — that's normal outside operating hours. Hours are listed below.",
                        color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp)
                }
                val order = compareBy<Lift>({ it.status.ordinal }, { it.name })
                val (chairs, surface) = report.lifts.partition { it.isChair }
                LiftGroup("CHAIRLIFTS", chairs.sortedWith(order))
                LiftGroup("PLATTERS & CARPETS", surface.sortedWith(order))
            }
        }
    }
}

private fun Modifier.liftGlass(): Modifier =
    this.clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.08f))
        .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(16.dp))

@Composable
private fun SummaryTile(label: String, open: Int?, total: Int?, modifier: Modifier) {
    Column(modifier.liftGlass().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.7f))
        Text("${open ?: "--"} / ${total ?: "--"}", fontSize = 24.sp, fontWeight = FontWeight.Black, color = Color.White)
    }
}

@Composable
private fun LiftGroup(title: String, lifts: List<Lift>) {
    if (lifts.isEmpty()) return
    Text(title, fontSize = 11.sp, fontWeight = FontWeight.Black, color = Color.White.copy(alpha = 0.6f))
    Column(Modifier.fillMaxWidth().liftGlass().padding(horizontal = 14.dp, vertical = 6.dp)) {
        lifts.forEach { LiftRow(it) }
    }
}

@Composable
private fun LiftRow(l: Lift) {
    val (dot, word) = when (l.status) {
        LiftStatus.OPEN -> Color(0xFF3DDC84) to "Open"
        LiftStatus.HOLD -> Color(0xFFFFB300) to "Standby"
        LiftStatus.CLOSED -> Color(0xFFFF5252) to "Closed"
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(12.dp).background(dot, CircleShape))
        Column(Modifier.weight(1f)) {
            Text(l.name, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)
            Text(l.hours, fontSize = 12.sp, color = Color.White.copy(alpha = 0.65f))
        }
        Text(word, fontWeight = FontWeight.Black, fontSize = 13.sp, color = dot)
    }
}
@Composable
private fun StatCard(s: TierStyle, label: String, value: String, sub: String, color: Color, modifier: Modifier) {
    Column(modifier.glass(s, RoundedCornerShape(14.dp)).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = Color.White.copy(alpha = 0.75f), fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(value, color = color, fontSize = 15.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
        Text(sub, color = Color.White.copy(alpha = 0.7f), fontSize = 10.sp, textAlign = TextAlign.Center)
    }
}

/** "Powder Simulator": override the live snowfall to preview every tier. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SimulatorSheet(
    s: TierStyle, testMode: Boolean, testCm: Float, liveCm: Double?,
    onDismiss: () -> Unit, onSetTestMode: (Boolean) -> Unit, onSetTestCm: (Float) -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color(0xFF0E1B33), contentColor = Color.White) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Powder Simulator", fontSize = 22.sp, fontWeight = FontWeight.Black, color = Color.White)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (testMode) "Test Mode" else "Use Live Data", fontWeight = FontWeight.Bold, color = Color.White)
                    Text(if (testMode) "Overriding snowfall with the slider" else "Live: ${liveCm?.roundToInt() ?: "--"} cm in last 24h",
                        fontSize = 12.sp, color = Color.White.copy(alpha = 0.65f))
                }
                Text(if (testMode) "TEST" else "LIVE", fontSize = 11.sp, fontWeight = FontWeight.Black, color = s.accent, modifier = Modifier.padding(end = 8.dp))
                Switch(checked = testMode, onCheckedChange = onSetTestMode,
                    colors = SwitchDefaults.colors(checkedTrackColor = s.accent, checkedThumbColor = Color.Black))
            }
            Column {
                Text("${testCm.roundToInt()} cm overnight  ·  ${s.title}", fontWeight = FontWeight.Bold, color = Color.White)
                Slider(
                    value = testCm, onValueChange = onSetTestCm, valueRange = 0f..45f,
                    colors = SliderDefaults.colors(thumbColor = s.accent, activeTrackColor = s.accent),
                )
            }
            Text("PRESETS", fontSize = 11.sp, fontWeight = FontWeight.Black, color = Color.White.copy(alpha = 0.6f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (p in listOf(0, 5, 12, 22, 35)) {
                    FilterChip(
                        selected = testMode && tierFor(testCm.toDouble()) == tierFor(p.toDouble()),
                        onClick = { onSetTestCm(p.toFloat()) },
                        label = { Text("$p cm", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = Color.White.copy(alpha = 0.10f), labelColor = Color.White,
                            selectedContainerColor = s.accent, selectedLabelColor = Color.Black,
                        ),
                    )
                }
            }
        }
    }
}

/** Custom snowy pull-to-refresh indicator. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SnowIndicator(pull: PullToRefreshState, refreshing: Boolean, s: TierStyle, modifier: Modifier) {
    val t = rememberInfiniteTransition(label = "flake")
    val spin by t.animateFloat(0f, 360f, infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart), label = "spin")
    val f = if (refreshing) 1f else pull.distanceFraction
    if (f <= 0f) return
    Box(modifier.offset(y = (f.coerceAtMost(1.2f) * 72).dp - 20.dp).graphicsLayer { alpha = f.coerceIn(0f, 1f) }) {
        Box(Modifier.background(Color(0xE60E1B33), RoundedCornerShape(50)).border(2.dp, s.accent, RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("❄️", fontSize = 24.sp, modifier = Modifier.graphicsLayer { rotationZ = if (refreshing) spin else f * 270f })
                Text(if (refreshing) "SCANNING THE SNOW…" else if (f >= 1f) "RELEASE TO REFRESH" else "PULL FOR POW", color = Color.White,
                    fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
            }
        }
    }
}
