package com.thelillypond.sunpeakspowder.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.thelillypond.sunpeakspowder.data.EventSource
import com.thelillypond.sunpeakspowder.data.EventsRepository
import com.thelillypond.sunpeakspowder.data.SunEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.util.Locale

data class EventsUiState(
    val events: List<SunEvent> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val loaded: Boolean = false,
)

class EventsViewModel : ViewModel() {
    private val repo = EventsRepository()
    private val _state = MutableStateFlow(EventsUiState())
    val state: StateFlow<EventsUiState> = _state.asStateFlow()

    fun load(force: Boolean = false) {
        val s = _state.value
        if (s.isLoading || (s.loaded && !force)) return
        _state.value = s.copy(isLoading = true, error = null)
        viewModelScope.launch {
            repo.load()
                .onSuccess { _state.value = EventsUiState(it, false, null, true) }
                .onFailure { _state.value = _state.value.copy(isLoading = false, error = it.message ?: "Couldn't load events", loaded = true) }
        }
    }
}

private enum class EventFilter(val label: String) { PARK("Park & Ski"), ALL_AGES("All Ages"), ALL("All") }

private val Ice = Color(0xFF8FD3FF)
private val ParkOrange = Color(0xFFFF8A3D)

@Composable
fun EventsScreen(vm: EventsViewModel = viewModel()) {
    val ui by vm.state.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf(EventFilter.ALL_AGES) }
    LaunchedEffect(Unit) { vm.load() }

    val shown = remember(ui.events, filter) {
        when (filter) {
            EventFilter.PARK -> ui.events.filter { it.isPark && !it.isAdult }
            EventFilter.ALL_AGES -> ui.events.filter { !it.isAdult }
            EventFilter.ALL -> ui.events
        }
    }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0A1226), Color(0xFF05080F))))) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("🎿 EVENTS", color = Color.White, fontWeight = FontWeight.Black, fontSize = 22.sp, modifier = Modifier.weight(1f))
                IconButton(onClick = { vm.load(force = true) }) { Icon(Icons.Default.Refresh, "Refresh events", tint = Ice) }
            }
            Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EventFilter.entries.forEach { f ->
                    FilterChip(
                        selected = filter == f, onClick = { filter = f },
                        label = { Text(f.label, fontWeight = FontWeight.Bold, fontSize = 13.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = Color.White.copy(alpha = 0.10f), labelColor = Color.White,
                            selectedContainerColor = Ice, selectedLabelColor = Color(0xFF101010),
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true, selected = filter == f,
                            borderColor = Color.White.copy(alpha = 0.2f), selectedBorderColor = Ice,
                        ),
                    )
                }
            }
            Box(Modifier.fillMaxSize()) {
                when {
                    ui.isLoading && ui.events.isEmpty() ->
                        CircularProgressIndicator(Modifier.align(Alignment.Center), color = Ice)
                    ui.error != null && ui.events.isEmpty() ->
                        Text("Couldn't load events.\n${ui.error}\nTap refresh to retry.", color = Color.White.copy(alpha = 0.8f),
                            modifier = Modifier.align(Alignment.Center).padding(24.dp))
                    shown.isEmpty() ->
                        Text("No upcoming events for this filter.", color = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.align(Alignment.Center))
                    else -> LazyColumn(
                        contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) { items(shown, key = { it.url }) { EventCard(it) } }
                }
            }
        }
    }
}

private val monthFmt = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)
private val shortFmt = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)

@Composable
private fun EventCard(e: SunEvent) {
    val ctx = LocalContext.current
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .background(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.05f))))
            .border(BorderStroke(1.dp, Color.White.copy(alpha = if (e.isPark) 0.35f else 0.18f)), shape)
            .clickable {
                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(e.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            Modifier.width(56.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF1E3A66)).padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(e.start.format(monthFmt).uppercase(), color = Ice, fontSize = 11.sp, fontWeight = FontWeight.Black)
            Text("${e.start.dayOfMonth}", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (e.isPark) Pill("PARK & SKI", ParkOrange, Color(0xFF101010))
                else Pill(EventSource.VILLAGE.label, Color.White.copy(alpha = 0.15f), Color.White.copy(alpha = 0.85f))
            }
            Text(e.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val range = if (e.end != e.start) "${e.start.format(shortFmt)} – ${e.end.format(shortFmt)}" else null
            val whenText = listOfNotNull(range, e.time).joinToString(" • ")
            if (whenText.isNotEmpty()) Text("🕒 $whenText", color = Ice, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            if (e.description.isNotEmpty())
                Text(e.description, color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Pill(text: String, bg: Color, fg: Color) {
    Text(text, color = fg, fontSize = 10.sp, fontWeight = FontWeight.Black,
        modifier = Modifier.background(bg, RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp))
}
