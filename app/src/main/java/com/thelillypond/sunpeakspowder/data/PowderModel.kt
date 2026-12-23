package com.thelillypond.sunpeakspowder.data

import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

data class PowderData(
    val snow24h: Double,
    val snow48h: Double,
    val baseCm: Int,
    val baseIsEstimate: Boolean,
    /** Null when Open-Meteo was unreachable (official report only). */
    val tempC: Double?,
    val windKmh: Double?,
    val rateCmHr: Double,
    /** True when snowfall/base come from the official Sun Peaks report. */
    val isOfficial: Boolean = false,
    val snow7d: Double? = null,
    val alpineBaseCm: Int? = null,
    val midBaseCm: Int? = null,
)

class PowderRepository(private val api: OpenMeteoApi = Network.api) {

    /** Official resort numbers are primary; Open-Meteo is the fallback and supplies wind/rate. */
    suspend fun load(): Result<PowderData> = coroutineScope {
        val officialJob = async { ResortScraper.loadSnow() }
        val meteoJob = async { runCatching { loadOpenMeteo() } }
        val official = officialJob.await().getOrNull()
        val meteo = meteoJob.await()
        val m = meteo.getOrNull()

        when {
            official != null -> Result.success(
                PowderData(
                    snow24h = official.snow24h, snow48h = official.snow48h,
                    baseCm = official.baseCm, baseIsEstimate = false,
                    tempC = m?.tempC ?: official.valleyTempC,
                    windKmh = m?.windKmh, rateCmHr = m?.rateCmHr ?: 0.0,
                    isOfficial = true, snow7d = official.snow7d,
                    alpineBaseCm = official.alpineBaseCm, midBaseCm = official.midBaseCm,
                ),
            )
            m != null -> Result.success(m)
            else -> Result.failure(meteo.exceptionOrNull() ?: IllegalStateException("No data"))
        }
    }

    private suspend fun loadOpenMeteo(): PowderData {
        val r = api.forecast()
        val cur = requireNotNull(r.current) { "No current conditions" }
        val h = requireNotNull(r.hourly) { "No hourly data" }

        // Hourly timestamps are local ("2026-12-22T20:00"); ISO strings sort lexicographically.
        val now = h.time.indexOfLast { it <= cur.time }
        require(now >= 0) { "No hourly data for now" }

        fun sum(hours: Int): Double =
            ((now - hours + 1).coerceAtLeast(0)..now).sumOf { h.snowfall.getOrNull(it) ?: 0.0 }

        // snow_depth is in METRES. Open-Meteo often returns 0.00 (not null) when the model has no
        // depth for the cell, so treat <= 0 as "unavailable" and use the estimate.
        val depthM = (now downTo 0).firstNotNullOfOrNull { h.snowDepth.getOrNull(it) }?.takeIf { it > 0.0 }

        return PowderData(
            snow24h = sum(24),
            snow48h = sum(48),
            baseCm = depthM?.let { (it * 100).toInt() } ?: SunPeaks.FALLBACK_BASE_CM,
            baseIsEstimate = depthM == null,
            tempC = cur.temperature ?: 0.0,
            windKmh = cur.windSpeed ?: 0.0,
            rateCmHr = cur.snowfall ?: 0.0,
        )
    }
}

/** Everything the UI needs to look and sound insane, driven purely by 24h snowfall. */
data class TierStyle(
    val tier: Int,
    val title: String,
    /** Compact label for the Pow Log, e.g. "POW DAY". */
    val shortName: String,
    val tagline: String,
    val subtitle: String,
    val badge: String?,
    val status: String,
    val yeti: String,
    val recommendation: String,
    val meterLabel: String,
    val accent: Color,
    val accent2: Color,
    val bgTop: Color,
    val bgBottom: Color,
    val fire: String,
)

/** 0: 0-2 cm, 1: 3-9, 2: 10-19, 3: 20-30, 4: 31+. */
fun tierFor(cm: Double): Int = when {
    cm < 3 -> 0
    cm < 10 -> 1
    cm < 20 -> 2
    cm < 31 -> 3
    else -> 4
}

fun styleFor(cm: Double): TierStyle = when (tierFor(cm)) {
    0 -> TierStyle(
        0, "DUST ON CRUST", "DUST ON CRUST", "Chill Mode", "Mainly groomers today, buddy.", null,
        "STATUS: CORDUROY CRUISING", "YETI LEVEL: HIBERNATING", "RECOMMENDATION: GROOMERS & HOT CHOCOLATE",
        "POWDER SCALE: CALM",
        Color(0xFF8FD3FF), Color(0xFF5AA9E6), Color(0xFF0A1830), Color(0xFF16345E), "❄️",
    )
    1 -> TierStyle(
        1, "FRESH SKIFF", "FRESH SKIFF", "Getting Interested", "A little dusting on the peaks!", null,
        "STATUS: CRISP LIGHT SNOW", "YETI LEVEL: ONE EYE OPEN", "RECOMMENDATION: HUNT THE FRESH-ISH LINES",
        "POWDER SCALE: FRESH SKIFF",
        Color(0xFF1DE9B6), Color(0xFF00E5FF), Color(0xFF021F24), Color(0xFF065663), "🧊",
    )
    2 -> TierStyle(
        2, "PROPER POWDER DAY", "POW DAY", "Excited Powder", "Slight delay on chores recommended.", "FRESH TRACKS AWAIT!",
        "STATUS: FRESH TRACKS AVAILABLE", "YETI LEVEL: WAXING SKIS", "RECOMMENDATION: DELAY THE CHORES",
        "POWDER SCALE: PROPER POW",
        Color(0xFFFFB300), Color(0xFFFF6F00), Color(0xFF261600), Color(0xFF5E3A06), "🔥",
    )
    3 -> TierStyle(
        3, "🚨 POWDER ALARM 🚨", "POWDER ALARM", "Red Alert", "Skipping first period / morning meeting?", "FACE SHOTS GUARANTEED",
        "STATUS: FACE SHOTS GUARANTEED", "YETI LEVEL: GOGGLES ON", "RECOMMENDATION: SKIP FIRST PERIOD",
        "POWDER SCALE: ALARM / DEEP",
        Color(0xFFD500F9), Color(0xFFFF4081), Color(0xFF1A0536), Color(0xFF4F0F82), "⚡",
    )
    else -> TierStyle(
        4, "🚨 MAXIMUM HYSTERIA / NUCLEAR DUMP 🚨", "MAX HYSTERIA", "Crazy Powder",
        "CALL IN SICK / FULL SEND PROTOCOL!", "FACE SHOTS GUARANTEED",
        "STATUS: ABSOLUTE FACE SHOTS GUARANTEED", "YETI LEVEL: FULLY UNLEASHED", "RECOMMENDATION: CALL IN SICK / CANCEL SCHOOL",
        "POWDER SCALE: UNHINGED / DEEP SNOW MAYHEM",
        Color(0xFFFFEA00), Color(0xFF00E5FF), Color(0xFF14052E), Color(0xFF3A0A5C), "🔥",
    )
}
