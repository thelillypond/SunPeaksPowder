package com.thelillypond.sunpeakspowder

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thelillypond.sunpeakspowder.data.LiftReport
import com.thelillypond.sunpeakspowder.data.PowderData
import com.thelillypond.sunpeakspowder.data.ResortScraper
import com.thelillypond.sunpeakspowder.data.PowderRepository
import com.thelillypond.sunpeakspowder.data.SunPeaks
import com.thelillypond.sunpeakspowder.data.Webcam
import com.thelillypond.sunpeakspowder.data.WebcamRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PowderUiState(
    val isLoading: Boolean = true,
    val live: PowderData? = null,
    val error: String? = null,
    val testMode: Boolean = false,
    val testCm: Float = 0f,
    val lifts: LiftReport? = null,
    val liftsLoading: Boolean = true,
    val liftsError: String? = null,
) {
    /** What the UI renders: live data, or live data with snowfall overridden by the simulator. */
    val data: PowderData?
        get() = if (!testMode) live else {
            val base = live ?: PowderData(0.0, 0.0, SunPeaks.FALLBACK_BASE_CM, true, -5.0, 8.0, 0.0)
            base.copy(snow24h = testCm.toDouble(), snow48h = testCm * 1.5, rateCmHr = testCm / 8.0)
        }
}

data class WebcamUiState(
    val isLoading: Boolean = true,
    val cams: List<Webcam> = emptyList(),
    val error: String? = null,
    /** Epoch millis of last fetch; appended as ?t= cache-buster to every image request. */
    val stamp: Long = 0L,
)

class PowderViewModel(
    private val repo: PowderRepository = PowderRepository(),
    private val camRepo: WebcamRepository = WebcamRepository(),
) : ViewModel() {

    private val _state = MutableStateFlow(PowderUiState())
    val state: StateFlow<PowderUiState> = _state.asStateFlow()

    private val _cams = MutableStateFlow(WebcamUiState())
    val cams: StateFlow<WebcamUiState> = _cams.asStateFlow()

    init { refresh() }

    /** Refreshes weather and webcams (used by pull-to-refresh). */
    fun refresh() {
        refreshWeather()
        refreshLifts()
        refreshCams()
    }

    fun refreshLifts() {
        _state.update { it.copy(liftsLoading = true, liftsError = null) }
        viewModelScope.launch {
            ResortScraper.loadLifts()
                .onSuccess { r -> _state.update { it.copy(liftsLoading = false, lifts = r, liftsError = null) } }
                .onFailure { e -> _state.update { it.copy(liftsLoading = false, liftsError = e.message ?: "Lift status unavailable") } }
        }
    }

    private fun refreshWeather() {
        if (_state.value.isLoading && _state.value.live != null) return
        _state.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            repo.load()
                .onSuccess { d -> _state.update { it.copy(isLoading = false, live = d, error = null) } }
                .onFailure { e -> _state.update { it.copy(isLoading = false, error = e.message ?: "Network wipeout") } }
        }
    }

    fun refreshCams() {
        _cams.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            camRepo.load()
                .onSuccess { list -> _cams.value = WebcamUiState(false, list, null, System.currentTimeMillis()) }
                .onFailure { e -> _cams.update { it.copy(isLoading = false, error = e.message ?: "Cams unavailable", stamp = System.currentTimeMillis()) } }
        }
    }

    fun setTestMode(on: Boolean) = _state.update {
        val seed = if (on && !it.testMode) (it.live?.snow24h?.toFloat() ?: 0f).coerceIn(0f, 45f) else it.testCm
        it.copy(testMode = on, testCm = seed)
    }

    fun setTestCm(cm: Float) = _state.update { it.copy(testMode = true, testCm = cm.coerceIn(0f, 45f)) }
}
