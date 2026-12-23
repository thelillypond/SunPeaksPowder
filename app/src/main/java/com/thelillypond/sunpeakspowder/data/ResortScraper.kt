package com.thelillypond.sunpeakspowder.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.TextNode

/** Official numbers from the Sun Peaks Weather & Snow Report page. */
data class OfficialSnow(
    val snow24h: Double,
    val snow48h: Double,
    val snow7d: Double?,
    val alpineBaseCm: Int?,
    val midBaseCm: Int?,
    val valleyTempC: Double?,
) {
    /** Alpine is the headline base; mid-mountain if alpine isn't reported. */
    val baseCm: Int get() = alpineBaseCm ?: midBaseCm ?: 0
}

enum class LiftStatus { OPEN, HOLD, CLOSED }

data class Lift(
    val name: String,
    val status: LiftStatus,
    /** Today's operating hours, e.g. "9:30am to 4:00pm". */
    val hours: String,
    /** Seasonal change, e.g. "9:00am to 4:00pm, starting February 1". */
    val laterHours: String?,
) {
    val isChair: Boolean get() = name.contains("chair", true) || name.contains("express", true)
}

data class LiftReport(
    val lifts: List<Lift>,
    val liftsOpen: Int,
    val liftsTotal: Int,
    val trailsOpen: Int?,
    val trailsTotal: Int?,
) {
    fun find(keyword: String): Lift? = lifts.firstOrNull { it.name.contains(keyword, true) }
}

object ResortScraper {
    const val SNOW_URL = "https://www.sunpeaksresort.com/ski-ride/weather-conditions-cams/weather-snow-report"
    const val LIFTS_URL = "https://www.sunpeaksresort.com/ski-ride/weather-conditions-cams/lifts-trail-status"
    private const val UA = "Mozilla/5.0 (Linux; Android 14) SunPeaksPowder/1.0"

    private fun fetch(url: String): Document =
        Jsoup.connect(url).userAgent(UA).timeout(15_000).get()

    suspend fun loadSnow(): Result<OfficialSnow> = withContext(Dispatchers.IO) {
        runCatching { parseSnow(fetch(SNOW_URL)) }
    }

    suspend fun loadLifts(): Result<LiftReport> = withContext(Dispatchers.IO) {
        runCatching { parseLifts(fetch(LIFTS_URL)) }
    }

    private fun num(s: String?): Double? =
        s?.replace(",", "")?.let { Regex("-?\\d+(\\.\\d+)?").find(it)?.value?.toDoubleOrNull() }

    /** Maps each `<li><h4>label</h4> ... .value_switch</li>` in a list to its numeric value. */
    private fun values(list: Element?): Map<String, Double> {
        if (list == null) return emptyMap()
        val out = HashMap<String, Double>()
        for (li in list.select("> li")) {
            val label = li.selectFirst("h4")?.text()?.lowercase()?.trim() ?: continue
            val v = num(li.selectFirst(".value_switch")?.text()) ?: continue
            out[label] = v
        }
        return out
    }

    internal fun parseSnow(doc: Document): OfficialSnow {
        val root = doc.selectFirst("#snow-conditions") ?: error("Snow conditions section missing")
        val snow = values(root.selectFirst("ul.list-snow:not(.snow-base)"))
        val base = values(root.selectFirst("ul.snow-base"))

        fun find(m: Map<String, Double>, prefix: String) = m.entries.firstOrNull { it.key.startsWith(prefix) }?.value
        val s24 = find(snow, "24") ?: error("24h snowfall missing")
        val s48 = find(snow, "48") ?: error("48h snowfall missing")
        val alpine = find(base, "alpine")?.toInt()
        val mid = find(base, "mid")?.toInt()
        require(alpine != null || mid != null) { "Snow base missing" }

        return OfficialSnow(
            snow24h = s24, snow48h = s48, snow7d = find(snow, "7"),
            alpineBaseCm = alpine, midBaseCm = mid,
            valleyTempC = num(doc.selectFirst(".valley-temp")?.text()),
        )
    }

    internal fun parseLifts(doc: Document): LiftReport {
        val lifts = doc.select("article.node-type-lift").mapNotNull { a ->
            val name = a.selectFirst(".field--name-title")?.text()?.trim().orEmpty().ifEmpty { return@mapNotNull null }
            val notes = a.selectFirst(".notes")
            val lines = notes?.childNodes()?.filterIsInstance<TextNode>()
                ?.map { it.text().trim() }?.filter { it.isNotEmpty() }.orEmpty()
            val cell = a.selectFirst(".row-cell.status")
            val cls = cell?.select("[class]")?.joinToString(" ") { it.className() }?.lowercase().orEmpty()
            val txt = cell?.text()?.lowercase().orEmpty()
            val status = when {
                cls.contains("hold") || cls.contains("standby") || txt.contains("hold") || txt.contains("standby") -> LiftStatus.HOLD
                cls.contains("icon-open") -> LiftStatus.OPEN
                else -> LiftStatus.CLOSED
            }
            Lift(name, status, lines.firstOrNull() ?: "Hours unavailable", lines.getOrNull(1))
        }
        require(lifts.isNotEmpty()) { "No lifts found on status page" }

        val open = num(doc.selectFirst(".lifts-open")?.text())?.toInt() ?: lifts.count { it.status == LiftStatus.OPEN }
        val total = num(doc.selectFirst(".lifts-total")?.text())?.toInt() ?: lifts.size
        return LiftReport(
            lifts = lifts, liftsOpen = open, liftsTotal = total,
            trailsOpen = num(doc.selectFirst(".trails-open")?.text())?.toInt(),
            trailsTotal = num(doc.selectFirst(".trails-total")?.text())?.toInt(),
        )
    }
}
