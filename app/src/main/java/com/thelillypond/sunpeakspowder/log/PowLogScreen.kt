package com.thelillypond.sunpeakspowder.log

import android.net.Uri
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

        val groups = entries.groupBy { it.dateKey }.entries.toList() // already newest-first from the DAO
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column {
                    Text("📓 POW LOG", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black)
                    Text("Your ski diary · ${entries.size} ${if (entries.size == 1) "memory" else "memories"} · stored on this phone",
                        color = s.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (groups.isEmpty()) item { EmptyState(s) }
            items(groups, key = { it.key }) { (dateKey, list) ->
                DayCard(s, dateKey, list) { viewerId = it.id }
            }
        }

        FloatingActionButton(
            onClick = { showSheet = true },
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
    if (pp != null && pt != null) {
        CaptionDialog(s, snapshot,
            onSave = { cap -> vm.save(StoredMedia(pp, pt), cap, snapshot); pendingPath = null; pendingType = null },
            onDiscard = { vm.discard(pp); pendingPath = null; pendingType = null })
    }

    viewerId?.let { id ->
        val flat = groups(entries).flatMap { it.second }
        val start = flat.indexOfFirst { it.id == id }
        if (start >= 0) PowLogViewer(flat, start, onDelete = { vm.delete(it) }, onDismiss = { viewerId = null })
        else viewerId = null
    }
}

private fun groups(entries: List<PowLogEntry>) = entries.groupBy { it.dateKey }.toList()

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
private fun DayCard(s: TierStyle, dateKey: String, list: List<PowLogEntry>, onOpen: (PowLogEntry) -> Unit) {
    val head = list.first() // newest entry of the day supplies the conditions badge
    val date = runCatching {
        SimpleDateFormat("MMM d", Locale.getDefault()).format(SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateKey)!!)
    }.getOrDefault(dateKey)
    val dayStyle = styleFor(head.snowCmSnapshot)

    Column(Modifier.fillMaxWidth().glass(dayStyle).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier.clip(RoundedCornerShape(50)).background(dayStyle.accent).padding(horizontal = 12.dp, vertical = 5.dp),
        ) {
            Text("$date · ${head.snowCmSnapshot.roundToInt()} cm · ${head.powderTierName} · ${head.tempSnapshot.roundToInt()}°C",
                color = Color(0xFF101010), fontSize = 12.sp, fontWeight = FontWeight.Black)
        }
        list.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { e -> Thumb(e, Modifier.weight(1f)) { onOpen(e) } }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun Thumb(e: PowLogEntry, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.aspectRatio(1f).clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.4f)).clickable(onClick = onClick)) {
        AsyncImage(e.mediaUri, e.caption, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        if (e.isVideo) {
            Box(Modifier.align(Alignment.Center).size(34.dp).background(Color.Black.copy(alpha = 0.55f), CircleShape).border(1.5.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center) {
                Icon(Icons.Default.PlayArrow, "Video", tint = Color.White)
            }
        }
    }
}

@Composable
private fun CaptionDialog(s: TierStyle, snap: ConditionsSnapshot, onSave: (String?) -> Unit, onDiscard: () -> Unit) {
    var caption by rememberSaveable { mutableStateOf("") }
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
            }
        },
        confirmButton = { TextButton({ onSave(caption) }) { Text("SAVE", color = s.accent, fontWeight = FontWeight.Black) } },
        dismissButton = { TextButton(onDiscard) { Text("DISCARD", color = Color.White.copy(alpha = 0.7f)) } },
    )
}
