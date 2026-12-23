package com.thelillypond.sunpeakspowder.log

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.IconButton
import java.util.Calendar
import java.util.Date
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.thelillypond.sunpeakspowder.data.PowderData
import com.thelillypond.sunpeakspowder.data.TierStyle
import com.thelillypond.sunpeakspowder.data.log.PowLogEntry
import com.thelillypond.sunpeakspowder.data.styleFor
import com.thelillypond.sunpeakspowder.ui.SnowStorm
import com.thelillypond.sunpeakspowder.ui.glass
import com.thelillypond.sunpeakspowder.ui.snowSpecFor
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PowLogScreen(live: PowderData?, modifier: Modifier = Modifier, vm: PowLogViewModel = viewModel()) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val entries by vm.entries.collectAsStateWithLifecycle()

    val snow = live?.snow24h ?: 0.0
    val s = styleFor(snow)
    val snapshot = ConditionsSnapshot(snow, live?.tempC ?: 0.0, s.shortName)

    var showSheet by rememberSaveable { mutableStateOf(false) }
    var captureFile by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingPath by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingType by rememberSaveable { mutableStateOf<String?>(null) }
    var viewerId by rememberSaveable { mutableStateOf<Long?>(null) }
    var openDay by rememberSaveable { mutableStateOf<String?>(null) }
    var addDay by rememberSaveable { mutableStateOf<String?>(null) }
    val titles by vm.tripTitles.collectAsStateWithLifecycle()
    val trips = remember(entries) { tripGroups(entries) }
    val openTrip = trips.firstOrNull { it.dayKey == openDay }
    // Last item deleted (or trip vanished) -> back to the Trips list.
    LaunchedEffect(openDay, openTrip == null) { if (openDay != null && openTrip == null) { openDay = null; viewerId = null } }
    var editedFor by rememberSaveable { mutableStateOf<String?>(null) }

    fun onCaptured(ok: Boolean, type: String) {
        val p = captureFile
        captureFile = null
        if (ok && p != null) { pendingPath = p; pendingType = type } else p?.let { vm.discard(it) }
    }

    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { onCaptured(it, PowLogEntry.MEDIA_PHOTO) }
    val recordVideo = rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo()) { onCaptured(it, PowLogEntry.MEDIA_VIDEO) }
    val pickMedia = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch {
            vm.importFromGallery(uri)?.let { pendingPath = it.path; pendingType = it.type }
        }
    }

    fun launchCapture(ext: String, video: Boolean) {
        showSheet = false
        val f = vm.newCaptureFile(ext)
        captureFile = f.absolutePath
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)
        if (video) recordVideo.launch(uri) else takePhoto.launch(uri)
    }

    val bg = Brush.verticalGradient(listOf(s.bgTop, lerp(s.bgTop, s.bgBottom, 0.5f), s.bgBottom, lerp(s.bgBottom, Color.Black, 0.5f)))
    Box(modifier.fillMaxSize().background(bg)) {
        SnowStorm(snowSpecFor(minOf(s.tier, 1)), Modifier.fillMaxSize())

        if (openTrip != null) {
            TripDetail(
                openTrip, titles[openTrip.dayKey], s.accent,
                onBack = { openDay = null },
                onSetTitle = { vm.setTripTitle(openTrip.dayKey, it) },
                onAdd = { addDay = openTrip.dayKey; showSheet = true },
                onOpen = { viewerId = it.id },
            )
        } else LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column {
                    Text("📓 POW LOG", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black)
                    Text("Your ski diary · ${trips.size} ${if (trips.size == 1) "trip" else "trips"} · ${entries.size} ${if (entries.size == 1) "memory" else "memories"}",
                        color = s.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (entries.isEmpty()) item { EmptyState(s) }
            items(trips, key = { it.dayKey }) { g ->
                TripCard(g, titles[g.dayKey], onClick = { openDay = g.dayKey })
            }
        }

        FloatingActionButton(
            onClick = { addDay = null; showSheet = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(18.dp),
            containerColor = s.accent, contentColor = Color(0xFF101010),
        ) { Icon(Icons.Default.Add, "Add to Pow Log") }
    }

    if (showSheet) {
        ModalBottomSheet(onDismissRequest = { showSheet = false }, containerColor = Color(0xFF0E1B33), contentColor = Color.White) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Add to Pow Log", fontSize = 20.sp, fontWeight = FontWeight.Black)
                SheetOption("📸  Take Photo", s) { launchCapture("jpg", false) }
                SheetOption("🎥  Record Video", s) { launchCapture("mp4", true) }
                SheetOption("🖼️  Add from Gallery", s) {
                    showSheet = false
                    pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                }
            }
        }
    }

    val pp = pendingPath
    val pt = pendingType
    if (pp != null && pt == PowLogEntry.MEDIA_PHOTO && editedFor != pp) {
        PhotoEditorScreen(
            sourcePath = pp, snowCm = snow.roundToInt(),
            onDone = { newPath -> vm.discard(pp); pendingPath = newPath; editedFor = newPath },
            onSkip = { editedFor = pp },
        )
    } else if (pp != null && pt != null) {
        CaptionDialog(s, snapshot,
            onSave = { cap, zone, vibe -> vm.save(StoredMedia(pp, pt), cap, snapshot, zone, vibe, addDay); pendingPath = null; pendingType = null; editedFor = null; addDay = null },
            onDiscard = { vm.discard(pp); pendingPath = null; pendingType = null; editedFor = null; addDay = null })
    }

    viewerId?.let { id ->
        val flat = openTrip?.entries ?: emptyList()
        val start = flat.indexOfFirst { it.id == id }
        if (start >= 0) PowLogViewer(flat, start, onDelete = { vm.delete(it) }, onShare = { shareEntry(ctx, it) }, onDismiss = { viewerId = null })
        else LaunchedEffect(id) { viewerId = null }
    }
}

private fun groups(entries: List<PowLogEntry>) = entries.groupBy { it.dateKey }.toList()

private val ZONES = listOf("Burfield", "Crystal", "Sundance", "Morrisey", "West Bowl", "Terrain Park")
private val VIBES = listOf("Deep Pow", "Park Lap", "First Chair", "Bluebird", "Send It")
internal val ZONE_COLOR = Color(0xFF3FC8F0)
internal val VIBE_COLOR = Color(0xFFFF8A2B)

internal fun shareEntry(ctx: Context, e: PowLogEntry) {
    val path = Uri.parse(e.mediaUri).path ?: return
    val f = File(path)
    if (!f.exists()) return
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = if (e.isVideo) "video/*" else "image/*"
        putExtra(Intent.EXTRA_STREAM, uri)
        e.caption?.let { putExtra(Intent.EXTRA_TEXT, "$it · ${e.snowCmSnapshot.roundToInt()}cm at Sun Peaks ❄️") }
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    ctx.startActivity(Intent.createChooser(send, "Share your pow").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

private fun relativeDate(e: PowLogEntry): String {
    val now = Calendar.getInstance()
    val then = Calendar.getInstance().apply { timeInMillis = e.timestamp }
    val time = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(e.timestamp))
    val days = ((now.apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis -
        then.apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis) / 86_400_000L).toInt()
    return when (days) {
        0 -> "Today · $time"
        1 -> "Yesterday · $time"
        in 2..6 -> SimpleDateFormat("EEEE", Locale.getDefault()).format(Date(e.timestamp)) + " · $time"
        else -> SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(e.timestamp))
    }
}

@Composable
internal fun TagPill(text: String, color: Color) {
    Box(Modifier.clip(RoundedCornerShape(50)).background(color).padding(horizontal = 11.dp, vertical = 4.dp)) {
        Text(text, color = Color(0xFF101010), fontSize = 12.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun PostCard(e: PowLogEntry, onOpen: () -> Unit, onShare: () -> Unit) {
    val big = e.snowCmSnapshot >= 10.0
    val glow = if (e.snowCmSnapshot >= 25.0) Color(0xFFFFB300) else Color(0xFF5CE1FF)
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Color(0xCC0B1424))
            .border(1.dp, Color.White.copy(alpha = 0.14f), shape).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(relativeDate(e), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black)
                Text(e.powderTierName.uppercase(), color = Color.White.copy(alpha = 0.55f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            }
            IconButton(onShare) { Icon(Icons.Default.Share, "Share", tint = Color.White) }
        }
        Box(Modifier.fillMaxWidth().aspectRatio(4f / 5f).clip(RoundedCornerShape(18.dp)).background(Color.Black).clickable(onClick = onOpen)) {
            AsyncImage(e.mediaUri, e.caption, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().aspectRatio(4f / 1.6f)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f)))))
            if (e.isVideo) {
                Box(Modifier.align(Alignment.Center).size(56.dp).background(Color.Black.copy(alpha = 0.55f), CircleShape).border(2.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center) { Icon(Icons.Default.PlayArrow, "Video", tint = Color.White, modifier = Modifier.size(32.dp)) }
            }
            val badgeShape = RoundedCornerShape(50)
            Box(
                Modifier.align(Alignment.TopStart).padding(12.dp).clip(badgeShape)
                    .background(Color(0x990A1020))
                    .border(if (big) 1.5.dp else 1.dp, if (big) glow.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.3f), badgeShape)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text("❄️ ${e.snowCmSnapshot.roundToInt()}cm • ${e.tempSnapshot.roundToInt()}°C", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black)
            }
            if (e.zoneTag != null || e.vibeTag != null) {
                Row(Modifier.align(Alignment.BottomStart).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    e.zoneTag?.let { TagPill("📍 $it", ZONE_COLOR) }
                    e.vibeTag?.let { TagPill(it, VIBE_COLOR) }
                }
            }
        }
        e.caption?.let { Text(it, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black, lineHeight = 23.sp, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) }
    }
}

@Composable
private fun SheetOption(label: String, s: TierStyle, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.08f))
            .border(1.5.dp, s.accent.copy(alpha = 0.7f), RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(16.dp),
    ) { Text(label, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White) }
}

@Composable
private fun EmptyState(s: TierStyle) {
    Column(Modifier.fillMaxWidth().glass(s).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("⛷️", fontSize = 44.sp)
        Text("No pow memories yet", color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp)
        Text("Tap + to snap a photo, record a run, or pull something from your gallery. Each one gets stamped with the day's snow.",
            color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
    }
}


@Composable
private fun CaptionDialog(s: TierStyle, snap: ConditionsSnapshot, onSave: (String?, String?, String?) -> Unit, onDiscard: () -> Unit) {
    var caption by rememberSaveable { mutableStateOf("") }
    var zone by rememberSaveable { mutableStateOf<String?>(null) }
    var vibe by rememberSaveable { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDiscard,
        containerColor = Color(0xFF0E1B33),
        title = { Text("Save to Pow Log", color = Color.White, fontWeight = FontWeight.Black) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Stamping: ${snap.snowCm.roundToInt()} cm · ${snap.tempC.roundToInt()}°C · ${snap.tierName}", color = s.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = caption, onValueChange = { caption = it }, singleLine = false,
                    label = { Text("Quick caption (optional)") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                        focusedBorderColor = s.accent, unfocusedBorderColor = Color.White.copy(alpha = 0.4f),
                        focusedLabelColor = s.accent, unfocusedLabelColor = Color.White.copy(alpha = 0.6f), cursorColor = s.accent,
                    ),
                )
                Text("ZONE", color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp, fontWeight = FontWeight.Black)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ZONES.forEach { z -> ChoicePill(z, zone == z, ZONE_COLOR) { zone = if (zone == z) null else z } }
                }
                Text("VIBE", color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp, fontWeight = FontWeight.Black)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    VIBES.forEach { v -> ChoicePill(v, vibe == v, VIBE_COLOR) { vibe = if (vibe == v) null else v } }
                }
            }
        },
        confirmButton = { TextButton({ onSave(caption, zone, vibe) }) { Text("SAVE", color = s.accent, fontWeight = FontWeight.Black) } },
        dismissButton = { TextButton(onDiscard) { Text("DISCARD", color = Color.White.copy(alpha = 0.7f)) } },
    )
}


@Composable
private fun ChoicePill(label: String, selected: Boolean, color: Color, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50))
            .background(if (selected) color else Color.White.copy(alpha = 0.08f))
            .border(1.dp, color.copy(alpha = if (selected) 1f else 0.6f), RoundedCornerShape(50))
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp),
    ) { Text(label, color = if (selected) Color(0xFF101010) else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
}
