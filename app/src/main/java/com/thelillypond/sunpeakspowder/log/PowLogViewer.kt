package com.thelillypond.sunpeakspowder.log

import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.thelillypond.sunpeakspowder.data.log.PowLogEntry
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** Full-screen swipeable viewer: pinch-zoom photos, inline Media3 video, caption, delete. */
@Composable
fun PowLogViewer(entries: List<PowLogEntry>, startIndex: Int, onDelete: (PowLogEntry) -> Unit, onShare: (PowLogEntry) -> Unit, onDismiss: () -> Unit) {
    if (entries.isEmpty()) { LaunchedEffect(Unit) { onDismiss() }; return }
    val pager = rememberPagerState(initialPage = startIndex.coerceIn(0, entries.lastIndex), pageCount = { entries.size })
    var confirmDelete by remember { mutableStateOf(false) }
    val current = entries.getOrNull(pager.currentPage)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(pager, Modifier.fillMaxSize(), key = { entries[it].id }) { page ->
                val e = entries[page]
                if (e.isVideo) VideoPage(e.mediaUri, active = pager.currentPage == page)
                else ZoomableImage(e.mediaUri, e.caption)
            }

            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onDismiss) { Icon(Icons.Default.Close, "Close", tint = Color.White) }
                Box(Modifier.weight(1f))
                IconButton({ current?.let(onShare) }) { Icon(Icons.Default.Share, "Share", tint = Color.White) }
                IconButton({ confirmDelete = true }) { Icon(Icons.Default.Delete, "Delete", tint = Color(0xFFFF6B6B)) }
            }

            current?.let { e ->
                Column(
                    Modifier.align(Alignment.BottomStart).fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
                        .navigationBarsPadding().padding(16.dp),
                ) {
                    e.caption?.let { Text(it, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                    if (e.zoneTag != null || e.vibeTag != null) {
                        Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
                            e.zoneTag?.let { TagPill("📍 $it", ZONE_COLOR) }
                            e.vibeTag?.let { TagPill(it, VIBE_COLOR) }
                        }
                    }
                    Text(
                        "${SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(e.timestamp))} · ${e.snowCmSnapshot.roundToInt()} cm · ${e.tempSnapshot.roundToInt()}°C · ${e.powderTierName}",
                        color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp,
                    )
                    Text("${pager.currentPage + 1} / ${entries.size} · ${e.authorName}", color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp)
                }
            }
        }
    }

    if (confirmDelete && current != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = Color(0xFF0E1B33),
            title = { Text("Delete this memory?", color = Color.White) },
            text = { Text("It will be removed from your Pow Log and this phone.", color = Color.White.copy(alpha = 0.75f)) },
            confirmButton = { TextButton({ onDelete(current); confirmDelete = false }) { Text("DELETE", color = Color(0xFFFF6B6B), fontWeight = FontWeight.Black) } },
            dismissButton = { TextButton({ confirmDelete = false }) { Text("CANCEL", color = Color.White) } },
        )
    }
}

/**
 * Pinch-to-zoom that only consumes gestures when zoomed or multi-touch, so single-finger
 * swipes at 1x still reach the pager.
 */
@Composable
private fun ZoomableImage(uri: String, description: String?) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    Box(
        Modifier.fillMaxSize()
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { scale = 1f; offset = Offset.Zero }) }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.size >= 2 || scale > 1f) {
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            scale = (scale * zoom).coerceIn(1f, 6f)
                            val maxX = size.width * (scale - 1f) / 2f
                            val maxY = size.height * (scale - 1f) / 2f
                            offset = if (scale == 1f) Offset.Zero else Offset(
                                (offset.x + pan.x * scale).coerceIn(-maxX, maxX),
                                (offset.y + pan.y * scale).coerceIn(-maxY, maxY),
                            )
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y },
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(uri, description, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
    }
}

/** Inline Media3 ExoPlayer; plays only while its page is the visible one. */
@Composable
private fun VideoPage(uri: String, active: Boolean) {
    val ctx = LocalContext.current
    val player = remember(uri) {
        ExoPlayer.Builder(ctx).build().apply {
            setMediaItem(MediaItem.fromUri(uri))
            prepare()
        }
    }
    LaunchedEffect(active) { player.playWhenReady = active; if (!active) player.pause() }
    DisposableEffect(player) { onDispose { player.release() } }
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { c -> PlayerView(c).apply { this.player = player; useController = true; setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING); visibility = View.VISIBLE } },
        update = { it.player = player },
    )
}
