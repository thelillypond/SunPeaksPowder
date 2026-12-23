package com.thelillypond.sunpeakspowder.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

enum class EventSource(val label: String) { PARK_SKI("PARK & SKI"), VILLAGE("VILLAGE") }

data class SunEvent(
    val title: String,
    val start: LocalDate,
    val end: LocalDate,
    val time: String?,
    val description: String,
    val url: String,
    val source: EventSource,
    /** Freestyle / rail jam / terrain park flavoured -> gets the PARK & SKI pill. */
    val isPark: Boolean,
    /** 19+ / alcohol-focused. */
    val isAdult: Boolean,
)

class EventsRepository {

    private val parkUrl = "https://www.sunpeaksresort.com/ski-ride/the-mountain/terrain-parks/terrain-park-events"
    private val villageUrl = "https://www.sunpeaksresort.com/events-things-to-do/events"

    private val adultWords = listOf(
        "19 or older", "19+", "19 and over", "19 and older", "wine series", "harvest dinner",
        "wine tasting", "beer", "brewery", "cocktail", "whisky", "whiskey", "pub crawl", "après",
    )
    private val parkWords = listOf("freestyle", "rail jam", "terrain park", "park & ski", "slopestyle", "big air", "stoke series", "grom series")

    suspend fun load(): Result<List<SunEvent>> = withContext(Dispatchers.IO) {
        runCatching {
            coroutineScope {
                val park = async { runCatching { scrape(parkUrl, EventSource.PARK_SKI) } }
                val village = async { runCatching { scrape(villageUrl, EventSource.VILLAGE) } }
                val p = park.await()
                val v = village.await()
                if (p.isFailure && v.isFailure) throw p.exceptionOrNull()!!
                val merged = LinkedHashMap<String, SunEvent>()
                // Park page first so its tag wins on duplicates.
                (p.getOrDefault(emptyList()) + v.getOrDefault(emptyList())).forEach { e ->
                    val prev = merged[e.url]
                    merged[e.url] = if (prev == null) e else prev.copy(isPark = prev.isPark || e.isPark, isAdult = prev.isAdult || e.isAdult)
                }
                merged.values.sortedWith(compareBy({ it.start }, { it.title }))
            }
        }
    }

    private fun scrape(pageUrl: String, source: EventSource): List<SunEvent> {
        val doc = Jsoup.connect(pageUrl)
            .userAgent("Mozilla/5.0 (Linux; Android 14) SunPeaksPowder/1.0")
            .timeout(15_000)
            .get()
        val today = LocalDate.now()
        return doc.select(".node-type-event").mapNotNull { parse(it, source, today) }
    }

    private fun parse(el: Element, source: EventSource, today: LocalDate): SunEvent? {
        val link = el.selectFirst("a.teaser-link[href]") ?: el.selectFirst("a[href]") ?: return null
        val url = link.absUrl("href").ifBlank { return null }
        val title = el.selectFirst("h4")?.text()?.trim().orEmpty().ifEmpty { return null }

        var start: LocalDate? = null
        var end: LocalDate? = null
        var time: String? = null

        // Format A (terrain park page): <time datetime="2026-12-31T18:30:00-07:00">
        val times = el.select("time[datetime]")
        if (times.isNotEmpty()) {
            start = runCatching { LocalDate.parse(times.first()!!.attr("datetime").take(10)) }.getOrNull()
            end = runCatching { LocalDate.parse(times.last()!!.attr("datetime").take(10)) }.getOrNull()
            val t = times.mapNotNull { it.selectFirst("span.time")?.text()?.takeIf { s -> s.isNotBlank() } }
            time = t.joinToString(" – ").ifEmpty { null }
        }
        // Format B (village page): <span class="date"><span class="month">Dec</span><span class="day">17</span><span class="year">2026</span>
        if (start == null) {
            val dates = el.select("span.date").mapNotNull { d ->
                val m = d.selectFirst(".month")?.text()?.trim() ?: return@mapNotNull null
                val day = d.selectFirst(".day")?.text()?.trim()?.toIntOrNull() ?: return@mapNotNull null
                val y = d.selectFirst(".year")?.text()?.trim()?.toIntOrNull() ?: today.year
                monthOf(m)?.let { mo -> runCatching { LocalDate.of(y, mo, day) }.getOrNull() }
            }
            start = dates.firstOrNull()
            end = dates.lastOrNull()
        }
        if (start == null) return null          // "All dates for this event have passed"
        val last = end ?: start
        if (last.isBefore(today)) return null

        if (time == null) {
            time = el.selectFirst(".field--name-field-time")?.text()?.trim()?.takeIf { it.isNotEmpty() }
        }
        val desc = (el.selectFirst(".field--name-body") ?: el.selectFirst(".copy"))?.text()?.trim().orEmpty()
            .removePrefix(title).trim()
        val blob = "$title $desc ${time.orEmpty()}".lowercase()
        return SunEvent(
            title = title, start = start, end = last, time = time,
            description = desc.take(220),
            url = url, source = source,
            isPark = source == EventSource.PARK_SKI || parkWords.any { blob.contains(it) },
            isAdult = adultWords.any { blob.contains(it) },
        )
    }

    private fun monthOf(s: String): Month? =
        Month.entries.firstOrNull { it.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).equals(s.take(3), true) }
}
