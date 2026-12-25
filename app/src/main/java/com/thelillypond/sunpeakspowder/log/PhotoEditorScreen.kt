package com.thelillypond.sunpeakspowder.log

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import android.media.ExifInterface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

// ---------------------------------------------------------------- model (all coordinates normalised 0..1)

private sealed class Mark

private class StrokeMark(val color: Int, val widthFrac: Float) : Mark() {
    val pts = mutableStateListOf<Offset>()
}

private enum class LabelKind { PLAIN, PILL, STAMP }

private class LabelMark(val text: String, val color: Int, val kind: LabelKind) : Mark() {
    var x by mutableFloatStateOf(0.5f)
    var y by mutableFloatStateOf(0.5f)
    val fontFrac get() = if (kind == LabelKind.STAMP) 0.06f else 0.065f
    val fg: Int get() = when (kind) {
        LabelKind.PLAIN -> color
        LabelKind.PILL -> if (androidx.core.graphics.ColorUtils.calculateLuminance(color) > 0.5) 0xFF101010.toInt() else 0xFFFFFFFF.toInt()
        LabelKind.STAMP -> 0xFFFFFFFF.toInt()
    }
    val bg: Int? get() = when (kind) {
        LabelKind.PLAIN -> null
        LabelKind.PILL -> color
        LabelKind.STAMP -> 0xE6101820.toInt()
    }
}

private val palette = listOf(
    "White" to Color(0xFFFFFFFF), "Black" to Color(0xFF000000), "Ice Cyan" to Color(0xFF8FE9FF),
    "Sun Peaks Orange" to Color(0xFFFF7A1A), "Neon Lime" to Color(0xFFB6FF00),
    "Crimson" to Color(0xFFDC143C), "Gold" to Color(0xFFFFC72C),
)
private val brushes = listOf("Fine" to 0.004f, "Medium" to 0.010f, "Thick" to 0.022f)
private const val MAX_DIM = 4096
private const val STICKER_BASE_FRAC = 0.4f   // sticker width at scale 1 = 40% of the photo width

/** Quadratic-smoothed path through normalised points, scaled to w x h. Used by BOTH preview and export. */
private fun buildPath(pts: List<Offset>, w: Float, h: Float): android.graphics.Path {
    val p = android.graphics.Path()
    if (pts.isEmpty()) return p
    p.moveTo(pts[0].x * w, pts[0].y * h)
    if (pts.size == 1) { p.lineTo(pts[0].x * w + 0.01f, pts[0].y * h); return p }
    for (i in 1 until pts.size) {
        val a = pts[i - 1]; val b = pts[i]
        p.quadTo(a.x * w, a.y * h, (a.x + b.x) / 2f * w, (a.y + b.y) / 2f * h)
    }
    val l = pts.last()
    p.lineTo(l.x * w, l.y * h)
    return p
}

private fun strokePaint(m: StrokeMark, w: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    color = m.color; strokeWidth = m.widthFrac * w
}

private fun loadBitmap(path: String): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / sample > MAX_DIM) sample *= 2
    val raw = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
    val deg = when (ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }
    if (deg == 0f) raw else Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(deg) }, true)
}.getOrNull()

/** Flattens photo + strokes + text + stamps at the bitmap's real resolution and writes a JPEG. */
private fun flatten(
    src: Bitmap, marks: List<Mark>, stickers: List<PlacedSticker>, previewW: Int,
    res: android.content.res.Resources, out: File,
): Boolean = runCatching {
    val bmp = src.copy(Bitmap.Config.ARGB_8888, true)
    val c = android.graphics.Canvas(bmp)
    val w = bmp.width.toFloat(); val h = bmp.height.toFloat()
    marks.filterIsInstance<StrokeMark>().forEach { c.drawPath(buildPath(it.pts, w, h), strokePaint(it, w)) }
    marks.filterIsInstance<LabelMark>().forEach { m ->
        val fontPx = w * m.fontFrac
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.DEFAULT_BOLD; textSize = fontPx; textAlign = Paint.Align.CENTER; color = m.fg
        }
        val fm = paint.fontMetrics
        val cx = m.x * w; val cy = m.y * h
        val baseline = cy - (fm.ascent + fm.descent) / 2f
        val bg = m.bg
        if (bg != null) {
            val tw = paint.measureText(m.text)
            val rw = tw + fontPx; val rh = (fm.descent - fm.ascent) + fontPx * 0.44f
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bg }
            c.drawRoundRect(cx - rw / 2, cy - rh / 2, cx + rw / 2, cy + rh / 2, rh / 2, rh / 2, fill)
        } else {
            paint.setShadowLayer(fontPx * 0.1f, 0f, fontPx * 0.05f, 0xCC000000.toInt())
        }
        c.drawText(m.text, cx, baseline, paint)
    }
    // Stickers, in z-order (list order). Preview coords -> full-res: k = output width / preview width.
    // No selection border / delete button is ever drawn here.
    if (stickers.isNotEmpty() && previewW > 0) {
        val k = w / previewW
        val sp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        stickers.forEach { s ->
            val sb = BitmapFactory.decodeResource(res, s.resId) ?: return@forEach
            val baseW = previewW * STICKER_BASE_FRAC          // on-screen width at scale 1
            val f = baseW / sb.width * s.scale * k
            val mtx = Matrix().apply {
                postTranslate(-sb.width / 2f, -sb.height / 2f)
                postScale(f, f)
                postRotate(s.rotation)
                postTranslate(s.offset.x * k, s.offset.y * k)
            }
            c.drawBitmap(sb, mtx, sp)
            sb.recycle()
        }
    }
    out.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
    true
}.getOrDefault(false)

// ---------------------------------------------------------------- UI

/**
 * Full-screen dark markup studio. [onDone] receives the path of the flattened JPEG (saved next to the source),
 * [onSkip] means "use the original untouched".
 */
@Composable
fun PhotoEditorScreen(sourcePath: String, snowCm: Int, onDone: (String) -> Unit, onSkip: () -> Unit) {
    val scope = rememberCoroutineScope()
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var loadFailed by remember { mutableStateOf(false) }
    val marks = remember { mutableStateListOf<Mark>() }
    var color by remember { mutableStateOf(palette[2].second) }
    var brushFrac by remember { mutableFloatStateOf(brushes[1].second) }
    var showStamps by remember { mutableStateOf(false) }
    var showTextDialog by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    val stickers = remember { mutableStateListOf<PlacedSticker>() }
    var selectedId by remember { mutableStateOf<Long?>(null) }
    var nextStickerId by remember { mutableStateOf(1L) }
    var showStickerSheet by remember { mutableStateOf(false) }
    val resources = LocalContext.current.resources

    fun addSticker(resId: Int) {
        val id = nextStickerId++
        stickers.add(PlacedSticker(id, resId, Offset(box.width / 2f, box.height / 2f)))
        selectedId = id
    }
    fun bringToFront(id: Long) {
        val i = stickers.indexOfFirst { it.id == id }
        if (i >= 0 && i != stickers.lastIndex) stickers.add(stickers.removeAt(i))
        selectedId = id
    }

    LaunchedEffect(sourcePath) {
        val b = withContext(Dispatchers.IO) { loadBitmap(sourcePath) }
        if (b == null) loadFailed = true else bitmap = b
    }
    LaunchedEffect(loadFailed) { if (loadFailed) onSkip() }

    fun addLabel(text: String, kind: LabelKind) {
        val m = LabelMark(text, color.toArgb(), kind)
        val n = marks.count { it is LabelMark }
        m.y = (0.5f + 0.08f * (n % 5)).coerceAtMost(0.9f)
        marks.add(m)
    }

    Dialog(onDismissRequest = onSkip, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)) {
        Column(Modifier.fillMaxSize().background(Color(0xFF080A0F)).statusBarsPadding().navigationBarsPadding()) {
            // top bar
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onSkip, enabled = !saving) { Text("Use Original", color = Color.White.copy(alpha = 0.8f), fontWeight = FontWeight.Bold) }
                Box(Modifier.weight(1f))
                TextButton({ if (marks.isNotEmpty()) marks.removeAt(marks.lastIndex) }, enabled = !saving) { Text("Undo", color = Color.White) }
                TextButton({ marks.clear(); stickers.clear(); selectedId = null }, enabled = !saving) { Text("Clear", color = Color(0xFFFF6B6B)) }
                TextButton(
                    onClick = {
                        val src = bitmap ?: return@TextButton
                        saving = true
                        val out = File(File(sourcePath).parentFile, "${System.currentTimeMillis()}_edit.jpg")
                        val snapshot = marks.toList()
                        val stickerSnap = stickers.toList()
                        val previewW = box.width
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) { flatten(src, snapshot, stickerSnap, previewW, resources, out) }
                            if (ok) onDone(out.absolutePath) else { saving = false }
                        }
                    },
                    enabled = bitmap != null && !saving,
                ) { Text("DONE", color = Color(0xFFFF7A1A), fontWeight = FontWeight.Black, fontSize = 16.sp) }
            }

            // canvas area
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val bmp = bitmap
                if (bmp == null) CircularProgressIndicator(color = Color(0xFF8FE9FF))
                else {
                    Box(
                        Modifier.aspectRatio(bmp.width.toFloat() / bmp.height).clipToBounds().onSizeChanged { box = it },
                    ) {
                        Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                        val w = box.width; val h = box.height
                        Canvas(
                            Modifier.fillMaxSize().pointerInput(Unit) {
                                detectTapGestures { selectedId = null }
                            }.pointerInput(w, h) {
                                var current: StrokeMark? = null
                                detectDragGestures(
                                    onDragStart = { o ->
                                        val s = StrokeMark(color.toArgb(), brushFrac)
                                        s.pts.add(Offset((o.x / size.width).coerceIn(0f, 1f), (o.y / size.height).coerceIn(0f, 1f)))
                                        marks.add(s); current = s
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        current?.pts?.add(Offset((change.position.x / size.width).coerceIn(0f, 1f), (change.position.y / size.height).coerceIn(0f, 1f)))
                                    },
                                    onDragEnd = { current = null },
                                    onDragCancel = { current = null },
                                )
                            },
                        ) {
                            drawIntoCanvas { cv ->
                                marks.forEach { m ->
                                    if (m is StrokeMark) cv.nativeCanvas.drawPath(buildPath(m.pts, size.width, size.height), strokePaint(m, size.width))
                                }
                            }
                        }
                        if (w > 0 && h > 0) marks.forEach { m -> if (m is LabelMark) LabelView(m, w, h) }
                        if (w > 0 && h > 0) stickers.toList().forEach { s ->
                            key(s.id) {
                                StickerView(
                                    s = s, selected = s.id == selectedId, boxW = w,
                                    onTap = { bringToFront(s.id) },
                                    onSelect = { selectedId = s.id },
                                    onChange = { n -> val i = stickers.indexOfFirst { it.id == n.id }; if (i >= 0) stickers[i] = n },
                                    onDelete = { stickers.removeAll { it.id == s.id }; selectedId = null },
                                )
                            }
                        }
                    }
                }
                if (saving) CircularProgressIndicator(color = Color(0xFFFF7A1A))
            }

            // bottom tools
            Column(Modifier.fillMaxWidth().background(Color(0xFF0E1420)).padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (showStamps) {
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("${snowCm}cm POW", "SEND IT", "SUN PEAKS", "BURFIELD", "PARK LAP").forEach { s ->
                            ToolChip(s, false) { addLabel(s, LabelKind.STAMP) }
                        }
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    palette.forEach { (name, c) ->
                        Box(
                            Modifier.size(34.dp).clip(CircleShape).background(c)
                                .border(if (color == c) 3.dp else 1.dp, if (color == c) Color(0xFFFF7A1A) else Color.White.copy(alpha = 0.4f), CircleShape)
                                .clickable { color = c },
                        )
                    }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    brushes.forEach { (label, f) -> BrushChip(label, brushFrac == f) { brushFrac = f } }
                    Box(Modifier.size(1.dp, 24.dp).background(Color.White.copy(alpha = 0.2f)))
                    ToolChip("Aa Text", false) { showTextDialog = true }
                    ToolChip("Stickers", showStickerSheet) { showStickerSheet = true }
                    ToolChip("Stamps", showStamps) { showStamps = !showStamps }
                }
            }
        }
    }

    if (showStickerSheet) {
        StickerSheet(onPick = { addSticker(it); showStickerSheet = false }, onDismiss = { showStickerSheet = false })
    }

    if (showTextDialog) {
        TextDialog(
            onAdd = { t, pill -> addLabel(t, if (pill) LabelKind.PILL else LabelKind.PLAIN); showTextDialog = false },
            onCancel = { showTextDialog = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StickerSheet(onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    var tab by remember { mutableStateOf(0) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Color(0xFF0E1420)) {
        TabRow(selectedTabIndex = tab, containerColor = Color.Transparent, contentColor = Color(0xFFFF7A1A)) {
            StickerPack.categories.forEachIndexed { i, cat ->
                Tab(
                    selected = tab == i, onClick = { tab = i },
                    text = { Text(cat.title, fontWeight = FontWeight.Bold, color = if (tab == i) Color(0xFFFF7A1A) else Color.White.copy(alpha = 0.7f)) },
                )
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(4), modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(StickerPack.categories[tab].stickers) { resId ->
                Image(
                    painterResource(resId), null,
                    Modifier.aspectRatio(1f).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.06f))
                        .clickable { onPick(resId) }.padding(4.dp),
                    contentScale = ContentScale.Fit,
                )
            }
        }
    }
}

/** One placed sticker: drag / pinch / twist, tap to select (+ dashed border and X). */
@Composable
private fun StickerView(
    s: PlacedSticker, selected: Boolean, boxW: Int,
    onTap: () -> Unit, onSelect: () -> Unit, onChange: (PlacedSticker) -> Unit, onDelete: () -> Unit,
) {
    val d = LocalDensity.current
    val cur by rememberUpdatedState(s)
    var sz by remember { mutableStateOf(IntSize.Zero) }
    val baseDp = with(d) { (boxW * STICKER_BASE_FRAC).toDp() }
    Box(
        Modifier.width(baseDp)
            .onSizeChanged { sz = it }
            .graphicsLayer {
                translationX = s.offset.x - sz.width / 2f
                translationY = s.offset.y - sz.height / 2f
                scaleX = s.scale; scaleY = s.scale
                rotationZ = s.rotation
            }
            .pointerInput(Unit) { detectTapGestures { onTap() } }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, rotationChange ->
                    onSelect()
                    val c = cur
                    // pan arrives in the sticker's local (unscaled/unrotated) space -> convert to preview space
                    val rad = Math.toRadians(c.rotation.toDouble())
                    val px = (pan.x * cos(rad) - pan.y * sin(rad)).toFloat() * c.scale
                    val py = (pan.x * sin(rad) + pan.y * cos(rad)).toFloat() * c.scale
                    onChange(c.copy(
                        offset = c.offset + Offset(px, py),
                        scale = (c.scale * zoom).coerceIn(0.3f, 4.0f),
                        rotation = c.rotation + rotationChange,
                    ))
                }
            }
            .drawBehind {
                if (selected) {
                    val inv = 1f / s.scale
                    drawRect(
                        Color(0xFF8FE9FF),
                        style = Stroke(width = 1.5.dp.toPx() * inv, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx() * inv, 6.dp.toPx() * inv))),
                    )
                }
            },
    ) {
        Image(painterResource(s.resId), null, Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
        if (selected) {
            Box(
                Modifier.align(Alignment.TopEnd)
                    .graphicsLayer { scaleX = 1f / s.scale; scaleY = 1f / s.scale; transformOrigin = TransformOrigin(1f, 0f) }
                    .size(26.dp).clip(CircleShape).background(Color(0xFFDC143C))
                    .border(1.5.dp, Color.White, CircleShape).clickable(onClick = onDelete),
                contentAlignment = Alignment.Center,
            ) { Text("X", color = Color.White, fontWeight = FontWeight.Black, fontSize = 13.sp) }
        }
    }
}

/** Compact brush-size chip: a drawn dot whose size matches the brush (label is only used for the size). */
@Composable
private fun BrushChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val dot = when (label) { "Fine" -> 5.dp; "Medium" -> 9.dp; else -> 14.dp }
    Box(
        Modifier.size(40.dp).clip(CircleShape)
            .background(if (selected) Color(0xFFFF7A1A) else Color.White.copy(alpha = 0.1f))
            .border(1.dp, if (selected) Color(0xFFFF7A1A) else Color.White.copy(alpha = 0.25f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Box(Modifier.size(dot).clip(CircleShape).background(if (selected) Color(0xFF101010) else Color.White)) }
}

@Composable
private fun ToolChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50))
            .background(if (selected) Color(0xFFFF7A1A) else Color.White.copy(alpha = 0.1f))
            .border(1.dp, if (selected) Color(0xFFFF7A1A) else Color.White.copy(alpha = 0.25f), RoundedCornerShape(50))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
    ) { Text(label, color = if (selected) Color(0xFF101010) else Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1) }
}

@Composable
private fun LabelView(m: LabelMark, w: Int, h: Int) {
    val d = LocalDensity.current
    val fontPx = w * m.fontFrac
    var sz by remember { mutableStateOf(IntSize.Zero) }
    val bg = m.bg
    val mod = Modifier
        .offset { IntOffset((m.x * w - sz.width / 2f).roundToInt(), (m.y * h - sz.height / 2f).roundToInt()) }
        .onSizeChanged { sz = it }
        .pointerInput(w, h) {
            detectDragGestures { change, drag ->
                change.consume()
                m.x = (m.x + drag.x / w).coerceIn(0f, 1f)
                m.y = (m.y + drag.y / h).coerceIn(0f, 1f)
            }
        }
    with(d) {
        Text(
            m.text, color = Color(m.fg), fontSize = fontPx.toSp(), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
            style = if (bg == null) TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.8f), Offset(0f, fontPx * 0.05f), fontPx * 0.1f)) else TextStyle.Default,
            modifier = if (bg != null) mod.background(Color(bg), RoundedCornerShape(50)).padding(horizontal = (fontPx * 0.5f).toDp(), vertical = (fontPx * 0.22f).toDp()) else mod,
        )
    }
}

@Composable
private fun TextDialog(onAdd: (String, Boolean) -> Unit, onCancel: () -> Unit) {
    var text by remember { mutableStateOf("") }
    var pill by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = Color(0xFF0E1B33),
        title = { Text("Add Text", color = Color.White, fontWeight = FontWeight.Black) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = text, onValueChange = { text = it.take(24) }, singleLine = true, label = { Text("Caption / callout") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                        focusedBorderColor = Color(0xFFFF7A1A), unfocusedBorderColor = Color.White.copy(alpha = 0.4f),
                        focusedLabelColor = Color(0xFFFF7A1A), unfocusedLabelColor = Color.White.copy(alpha = 0.6f), cursorColor = Color(0xFFFF7A1A),
                    ),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ToolChip("Bold text", !pill) { pill = false }
                    ToolChip("Pill background", pill) { pill = true }
                }
                Text("Uses the selected color. Drag it into place on the photo.", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
            }
        },
        confirmButton = { TextButton({ if (text.isNotBlank()) onAdd(text.trim(), pill) }) { Text("ADD", color = Color(0xFFFF7A1A), fontWeight = FontWeight.Black) } },
        dismissButton = { TextButton(onCancel) { Text("CANCEL", color = Color.White.copy(alpha = 0.7f)) } },
    )
}
