package com.thelillypond.sunpeakspowder.log

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.thelillypond.sunpeakspowder.data.log.PowLogEntry
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

internal class TripGroup(val dayKey: String, val entries: List<PowLogEntry>) {
    val maxSnow get() = entries.maxOf { it.snowCmSnapshot }
    val latest get() = entries.first()
    val photos get() = entries.count { !it.isVideo }
    val videos get() = entries.count { it.isVideo }
}

internal fun dayKeyOf(ts: Long): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ts))

/** Groups by local calendar day of each timestamp; newest trip first, newest item first. */
internal fun tripGroups(entries: List<PowLogEntry>): List<TripGroup> =
    entries.sortedByDescending { it.timestamp }.groupBy { dayKeyOf(it.timestamp) }
        .map { (k, v) -> TripGroup(k, v) }.sortedByDescending { it.dayKey }

private fun parseDay(dayKey: String): Date? = runCatching { SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dayKey) }.getOrNull()

internal fun tripTitle(dayKey: String, custom: String?): String {
    if (!custom.isNullOrBlank()) return custom
    val d = parseDay(dayKey) ?: return dayKey
    return if (dayKey == dayKeyOf(System.currentTimeMillis())) "Today • " + SimpleDateFormat("MMM d", Locale.getDefault()).format(d)
    else SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(d)
}

private fun countText(g: TripGroup): String = when {
    g.videos == 0 -> if (g.photos == 1) "1 photo" else "${g.photos} shots"
    g.photos == 0 -> if (g.videos == 1) "1 video" else "${g.videos} videos"
    else -> "${g.photos} photo${if (g.photos == 1) "" else "s"} · ${g.videos} video${if (g.videos == 1) "" else "s"}"
}

private fun glowFor(snow: Double): Color? = when {
    snow >= 25.0 -> Color(0xFFFFB300)
    snow >= 10.0 -> Color(0xFF5CE1FF)
    else -> null
}

private fun conditionText(g: TripGroup) = "❄️ ${g.maxSnow.roundToInt()}cm • ${g.latest.tempSnapshot.roundToInt()}°C"

@Composable
private fun FrostPill(text: String, glow: Color? = null, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier.clip(shape).background(Color(0x990A1020))
            .border(if (glow != null) 1.5.dp else 1.dp, glow?.copy(alpha = 0.9f) ?: Color.White.copy(alpha = 0.3f), shape)
            .padding(horizontal = 11.dp, vertical = 5.dp),
    ) { Text(text, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1) }
}

@Composable
private fun MediaThumb(e: PowLogEntry, modifier: Modifier) {
    Box(modifier.background(Color.Black.copy(alpha = 0.4f))) {
        AsyncImage(e.mediaUri, e.caption, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        if (e.isVideo) PlayBadge(Modifier.align(Alignment.Center), 30)
    }
}

@Composable
private fun PlayBadge(modifier: Modifier, dp: Int) {
    Box(modifier.size(dp.dp).background(Color.Black.copy(alpha = 0.55f), CircleShape).border(1.5.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
        Icon(Icons.Default.PlayArrow, "Video", tint = Color.White, modifier = Modifier.size((dp * 0.6f).dp))
    }
}

@Composable
internal fun TripCard(g: TripGroup, customTitle: String?, onClick: () -> Unit) {
    val glow = glowFor(g.maxSnow)
    val shape = RoundedCornerShape(22.dp)
    val tags = (g.entries.mapNotNull { it.zoneTag }.distinct().map { it to true } +
        g.entries.mapNotNull { it.vibeTag }.distinct().map { it to false }).take(3)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Color(0xCC0B1424))
            .border(if (glow != null) 1.5.dp else 1.dp, glow?.copy(alpha = 0.7f) ?: Color.White.copy(alpha = 0.14f), shape)
            .clickable(onClick = onClick).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(16.dp))) {
            val items = g.entries
            when {
                items.size == 1 -> MediaThumb(items[0], Modifier.fillMaxSize())
                items.size == 2 -> Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    MediaThumb(items[0], Modifier.weight(1f).fillMaxSize()); MediaThumb(items[1], Modifier.weight(1f).fillMaxSize())
                }
                else -> Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    MediaThumb(items[0], Modifier.weight(2f).fillMaxSize())
                    Column(Modifier.weight(1f).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        MediaThumb(items[1], Modifier.weight(1f).fillMaxWidth()); MediaThumb(items[2], Modifier.weight(1f).fillMaxWidth())
                    }
                }
            }
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().aspectRatio(16f / 3f)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f)))))
            FrostPill(conditionText(g), glow, Modifier.align(Alignment.TopStart).padding(8.dp))
            FrostPill(countText(g), null, Modifier.align(Alignment.TopEnd).padding(8.dp))
        }
        Column(Modifier.padding(horizontal = 6.dp, vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(tripTitle(g.dayKey, customTitle), color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (tags.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                tags.forEach { (t, zone) -> if (zone) TagPill("📍 $t", ZONE_COLOR) else TagPill(t, VIBE_COLOR) }
            }
        }
    }
}

@Composable
internal fun TripDetail(
    g: TripGroup, customTitle: String?, accent: Color,
    onBack: () -> Unit, onSetTitle: (String?) -> Unit, onAdd: () -> Unit, onOpen: (PowLogEntry) -> Unit,
) {
    BackHandler(onBack = onBack)
    var editing by remember { mutableStateOf(false) }
    val glow = glowFor(g.maxSnow)
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tripTitle(g.dayKey, customTitle), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    IconButton({ editing = true }, Modifier.size(32.dp)) { Icon(Icons.Default.Edit, "Edit title", tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(18.dp)) }
                }
                val date = parseDay(g.dayKey)?.let { SimpleDateFormat("EEEE, MMM d, yyyy", Locale.getDefault()).format(it) } ?: g.dayKey
                Text(date, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
            }
            Box(Modifier.clip(RoundedCornerShape(50)).background(accent).clickable(onClick = onAdd).padding(horizontal = 14.dp, vertical = 8.dp)) {
                Text("+ Add", color = Color(0xFF101010), fontWeight = FontWeight.Black, fontSize = 13.sp)
            }
        }
        Row(Modifier.padding(horizontal = 14.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FrostPill(conditionText(g), glow)
            FrostPill(countText(g))
        }
        LazyVerticalGrid(
            GridCells.Fixed(2), Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 96.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(g.entries, key = { it.id }) { e ->
                Box(Modifier.fillMaxWidth().aspectRatio(4f / 5f).clip(RoundedCornerShape(16.dp)).background(Color.Black.copy(alpha = 0.4f)).clickable { onOpen(e) }) {
                    AsyncImage(e.mediaUri, e.caption, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    if (e.isVideo) PlayBadge(Modifier.align(Alignment.TopEnd).padding(8.dp), 28)
                    if (e.caption != null || e.zoneTag != null) {
                        Column(
                            Modifier.align(Alignment.BottomStart).fillMaxWidth()
                                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f)))).padding(8.dp),
                        ) {
                            e.caption?.let { Text(it, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                            e.zoneTag?.let { Text("📍 $it", color = ZONE_COLOR, fontSize = 11.sp, fontWeight = FontWeight.Black) }
                        }
                    }
                }
            }
        }
    }
    if (editing) {
        var text by remember { mutableStateOf(customTitle.orEmpty()) }
        AlertDialog(
            onDismissRequest = { editing = false },
            containerColor = Color(0xFF0E1B33),
            title = { Text("Trip title", color = Color.White, fontWeight = FontWeight.Black) },
            text = {
                OutlinedTextField(
                    value = text, onValueChange = { text = it.take(40) }, singleLine = true,
                    label = { Text("e.g. Burfield Pow Day") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                        focusedBorderColor = accent, unfocusedBorderColor = Color.White.copy(alpha = 0.4f),
                        focusedLabelColor = accent, unfocusedLabelColor = Color.White.copy(alpha = 0.6f), cursorColor = accent,
                    ),
                )
            },
            confirmButton = { TextButton({ onSetTitle(text); editing = false }) { Text("SAVE", color = accent, fontWeight = FontWeight.Black) } },
            dismissButton = { TextButton({ onSetTitle(null); editing = false }) { Text("CLEAR", color = Color.White.copy(alpha = 0.7f)) } },
        )
    }
}
