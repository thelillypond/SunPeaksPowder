package com.thelillypond.sunpeakspowder.ui

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.SubcomposeAsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.thelillypond.sunpeakspowder.WebcamUiState
import com.thelillypond.sunpeakspowder.data.SunPeaks
import com.thelillypond.sunpeakspowder.data.TierStyle
import com.thelillypond.sunpeakspowder.data.Webcam
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun WebcamSection(s: TierStyle, ui: WebcamUiState, onRefresh: () -> Unit) {
    val scope = rememberCoroutineScope()
    var fullscreen by remember { mutableStateOf<Webcam?>(null) }
    val cams = ui.cams
    val pager = rememberPagerState(pageCount = { cams.size })

    Column(Modifier.fillMaxWidth().glass(s).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("📹 LIVE SUN PEAKS CAMS", color = Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp)
                if (ui.stamp > 0) {
                    Text("Updated ${SimpleDateFormat("h:mm:ss a", Locale.getDefault()).format(Date(ui.stamp))}",
                        color = Color.White.copy(alpha = 0.65f), fontSize = 11.sp)
                }
            }
            if (cams.size > 1) {
                Text("${pager.currentPage + 1} / ${cams.size}", color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.background(Color.White.copy(alpha = 0.12f), RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp))
            }
            val spin by rememberInfiniteTransition(label = "camspin").animateFloat(
                0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart), label = "r",
            )
            IconButton(onClick = onRefresh) {
                Icon(Icons.Default.Refresh, "Refresh cams", tint = s.accent,
                    modifier = Modifier.graphicsLayer { rotationZ = if (ui.isLoading) spin else 0f })
            }
        }

        if (cams.size > 1) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(horizontal = 2.dp)) {
                itemsIndexed(cams) { i, cam ->
                    FilterChip(
                        selected = pager.currentPage == i,
                        onClick = { scope.launch { pager.animateScrollToPage(i) } },
                        label = { Text(shortTitle(cam.title), fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = Color.White.copy(alpha = 0.10f),
                            labelColor = Color.White,
                            selectedContainerColor = s.accent,
                            selectedLabelColor = Color(0xFF101010),
                        ),
                    )
                }
            }
        }

        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(14.dp)).background(Color(0xFF05080F))) {
            when {
                cams.isNotEmpty() -> HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                    CamImage(cams[page], ui.stamp, Modifier.fillMaxSize().clickable { fullscreen = cams[page] })
                }
                ui.isLoading -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = s.accent)
                // Scrape failed: show the cams page itself inside the app (never kick out to Chrome).
                else -> CamWebView(null, SunPeaks.WEBCAMS_URL, Modifier.fillMaxSize())
            }
            if (cams.isNotEmpty()) {
                Text(cams[pager.currentPage].title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
                        .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 3.dp))
                Text("⤢ tap to expand", color = Color.White.copy(alpha = 0.8f), fontSize = 10.sp,
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
                        .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(8.dp)).padding(horizontal = 6.dp, vertical = 2.dp))
            }
            if (s.tier >= 3) {
                Sticker("💥 POWDER PANIC", -5f, s.accent, Color(0xFF101010), Color.White,
                    Modifier.align(Alignment.TopStart).padding(8.dp).bounce(6f, if (s.tier == 4) 260 else 420), size = 11f)
                Yeti(Modifier.align(Alignment.BottomEnd).padding(end = 4.dp, bottom = 2.dp).size(72.dp)
                    .bounce(10f, if (s.tier == 4) 240 else 420), goggles = true, unleashed = s.tier == 4)
            }
        }

        val hot = s.tier >= 3
        val glow = if (hot) pulse(0.65f, 400) else 1f
        val shape = RoundedCornerShape(14.dp)
        Box(
            Modifier.fillMaxWidth().height(52.dp).graphicsLayer { alpha = glow }.clip(shape)
                .hazardStripes(if (hot) Color(0xFF8E0F1B) else Color(0xFF1B3A66), if (hot) Color(0xFFFF3B3B) else Color(0xFF2F5C9E))
                .border(3.dp, if (hot) Color(0xFFFF5252) else s.accent, shape)
                .clickable(enabled = cams.isNotEmpty()) { fullscreen = cams.getOrNull(pager.currentPage) },
            contentAlignment = Alignment.Center,
        ) {
            Text(if (hot) "🚨 SEND IT! LIVE WEBCAMS 🚨" else "📷 FULLSCREEN CAM", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black)
        }
    }

    fullscreen?.let { FullscreenCam(it, ui.stamp) { fullscreen = null } }
}

private fun shortTitle(t: String) = when {
    t.contains("morrisey", true) -> "Mt. Morrisey"
    t.startsWith("View of ") -> t.removePrefix("View of ")
    else -> t
}

/** Static image via Coil (with ?t= cache-buster); falls back to an in-app WebView if there is no URL or it fails. */
@Composable
fun CamImage(cam: Webcam, stamp: Long, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop) {
    var failed by remember(cam.imageUrl, stamp) { mutableStateOf(false) }
    if (cam.imageUrl == null || failed) {
        CamWebView(cam.title, cam.pageUrl, modifier)
        return
    }
    val ctx = LocalContext.current
    val request = remember(cam.imageUrl, stamp) {
        ImageRequest.Builder(ctx).data("${cam.imageUrl}?t=$stamp").crossfade(true).build()
    }
    SubcomposeAsyncImage(
        model = request,
        contentDescription = cam.title,
        contentScale = contentScale,
        modifier = modifier,
        loading = { Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp), color = Color.White) } },
        onError = { failed = true },
    )
}

/** Clean in-app WebView, scrolled to the named cam block on the webcams page. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CamWebView(title: String?, url: String, modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier.clip(RoundedCornerShape(14.dp)),
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                isVerticalScrollBarEnabled = false
                setBackgroundColor(android.graphics.Color.BLACK)
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, u: String?) {
                        val t = title?.replace("\\", "")?.replace("'", "")?.replace("\"", "") ?: return
                        view.evaluateJavascript(
                            "(function(){document.querySelectorAll('header,footer,nav').forEach(function(e){e.style.display='none'});" +
                                "var h=document.querySelectorAll('.cam h2');for(var i=0;i<h.length;i++){" +
                                "if(h[i].textContent.indexOf('$t')>=0){h[i].parentElement.scrollIntoView();break;}}})()", null,
                        )
                    }
                }
                loadUrl(url)
            }
        },
        onRelease = { it.destroy() },
    )
}

/** Full-screen viewer: pinch-to-zoom, pan, double-tap to reset. */
@Composable
fun FullscreenCam(cam: Webcam, stamp: Long, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            var scale by remember { mutableFloatStateOf(1f) }
            var offset by remember { mutableStateOf(Offset.Zero) }
            Box(
                Modifier.fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(onDoubleTap = { scale = 1f; offset = Offset.Zero })
                    }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(1f, 6f)
                            val maxX = size.width * (scale - 1f) / 2f
                            val maxY = size.height * (scale - 1f) / 2f
                            offset = Offset(
                                (offset.x + pan.x * scale).coerceIn(-maxX, maxX),
                                (offset.y + pan.y * scale).coerceIn(-maxY, maxY),
                            )
                        }
                    }
                    .graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y },
                contentAlignment = Alignment.Center,
            ) {
                CamImage(cam, stamp, Modifier.fillMaxWidth().aspectRatio(16f / 9f), ContentScale.Fit)
            }
            Text(cam.title, color = Color.White, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 12.dp)
                    .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 4.dp))
            IconButton(onClick = onDismiss, Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(8.dp)) {
                Icon(Icons.Default.Close, "Close", tint = Color.White)
            }
            Spacer(Modifier.height(0.dp))
        }
    }
}
