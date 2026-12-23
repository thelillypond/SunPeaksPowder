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
private fun flatten(src: Bitmap, marks: List<Mark>, out: File): Boolean = runCatching {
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
                TextButton({ if (marks.isNotEmpty()) marks.removeAt(marks.lastIndex) }, enabled = !saving) { Text("↩ Undo", color = Color.White) }
                TextButton({ marks.clear() }, enabled = !saving) { Text("Clear", color = Color(0xFFFF6B6B)) }
                TextButton(
                    onClick = {
                        val src = bitmap ?: return@TextButton
                        saving = true
                        val out = File(File(sourcePath).parentFile, "${System.currentTimeMillis()}_edit.jpg")
                        val snapshot = marks.toList()
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) { flatten(src, snapshot, out) }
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
                            Modifier.fillMaxSize().pointerInput(w, h) {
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
                    }
                }
                if (saving) CircularProgressIndicator(color = Color(0xFFFF7A1A))
            }

            // bottom tools
            Column(Modifier.fillMaxWidth().background(Color(0xFF0E1420)).padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (showStamps) {
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("❄️ ${snowCm}cm POW", "🔥 SEND IT", "🏔️ SUN PEAKS", "⛷️ BURFIELD", "⚡ PARK LAP").forEach { s ->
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
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    brushes.forEach { (label, f) -> ToolChip("● $label", brushFrac == f) { brushFrac = f } }
                    Box(Modifier.weight(1f))
                    ToolChip("Aa Text", false) { showTextDialog = true }
                    ToolChip("Stamps", showStamps) { showStamps = !showStamps }
                }
            }
        }
    }

    if (showTextDialog) {
        TextDialog(
            onAdd = { t, pill -> addLabel(t, if (pill) LabelKind.PILL else LabelKind.PLAIN); showTextDialog = false },
            onCancel = { showTextDialog = false },
        )
    }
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
