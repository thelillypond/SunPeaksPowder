package com.thelillypond.sunpeakspowder.log

import android.app.Application
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.thelillypond.sunpeakspowder.data.log.PowLogDatabase
import com.thelillypond.sunpeakspowder.data.log.PowLogEntry
import com.thelillypond.sunpeakspowder.data.log.PowTrip
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Conditions stamped onto each new entry. */
data class ConditionsSnapshot(val snowCm: Double, val tempC: Double, val tierName: String)

/** Media that has been captured/imported into app storage but not yet saved as an entry. */
data class StoredMedia(val path: String, val type: String)

class PowLogViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = PowLogDatabase.get(app).dao()
    private val dir = File(app.filesDir, "pow_log").apply { mkdirs() }

    val entries: StateFlow<List<PowLogEntry>> =
        dao.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** dayKey -> custom title. */
    val tripTitles: StateFlow<Map<String, String?>> =
        dao.observeTrips().map { l -> l.associate { it.dayKey to it.customTitle } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun setTripTitle(dayKey: String, title: String?) {
        viewModelScope.launch { dao.upsertTrip(PowTrip(dayKey, title?.trim()?.takeIf { it.isNotEmpty() })) }
    }

    /** Empty file inside the FileProvider-shared folder for the camera to write into. */
    fun newCaptureFile(ext: String): File = File(dir, "${System.currentTimeMillis()}.$ext")

    /** Copies a picked gallery item into app-private storage so the URI never expires. */
    suspend fun importFromGallery(uri: Uri): StoredMedia? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = getApplication<Application>().contentResolver
            val mime = resolver.getType(uri).orEmpty()
            val isVideo = mime.startsWith("video")
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: if (isVideo) "mp4" else "jpg"
            val out = newCaptureFile(ext)
            resolver.openInputStream(uri)!!.use { input -> out.outputStream().use { input.copyTo(it) } }
            StoredMedia(out.absolutePath, if (isVideo) PowLogEntry.MEDIA_VIDEO else PowLogEntry.MEDIA_PHOTO)
        }.getOrNull()
    }

    fun save(media: StoredMedia, caption: String?, snap: ConditionsSnapshot, zone: String? = null, vibe: String? = null, dayKey: String? = null) {
        val real = System.currentTimeMillis()
        // Adding from inside a past trip files the item under that day (noon), otherwise "now".
        val now = if (dayKey != null && dayKey != dateKey(real)) {
            runCatching { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).parse("$dayKey 12:00")!!.time }.getOrDefault(real)
        } else real
        viewModelScope.launch {
            dao.insert(
                PowLogEntry(
                    dateKey = dateKey(now), timestamp = now,
                    mediaUri = Uri.fromFile(File(media.path)).toString(), mediaType = media.type,
                    caption = caption?.trim()?.takeIf { it.isNotEmpty() },
                    snowCmSnapshot = snap.snowCm, tempSnapshot = snap.tempC, powderTierName = snap.tierName,
                    zoneTag = zone, vibeTag = vibe,
                ),
            )
        }
    }

    fun discard(path: String) {
        viewModelScope.launch(Dispatchers.IO) { File(path).delete() }
    }

    fun delete(entry: PowLogEntry) {
        viewModelScope.launch {
            dao.delete(entry)
            val key = dateKey(entry.timestamp)
            if (entries.value.none { it.id != entry.id && dateKey(it.timestamp) == key }) dao.deleteTrip(key)
            withContext(Dispatchers.IO) { Uri.parse(entry.mediaUri).path?.let { File(it).delete() } }
        }
    }

    private fun dateKey(ms: Long) = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ms))
}
