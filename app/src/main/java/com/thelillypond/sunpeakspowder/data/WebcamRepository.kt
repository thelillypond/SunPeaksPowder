package com.thelillypond.sunpeakspowder.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup

data class Webcam(
    val title: String,
    /** Absolute image URL without cache-buster, or null if the page injects it via JS. */
    val imageUrl: String?,
    val pageUrl: String,
)

class WebcamRepository {

    private val priority = listOf("rusty", "sundance", "west bowl express", "morrisey", "clock tower")

    suspend fun load(): Result<List<Webcam>> = withContext(Dispatchers.IO) {
        runCatching {
            val doc = Jsoup.connect(SunPeaks.WEBCAMS_URL)
                .userAgent("Mozilla/5.0 (Linux; Android 14) SunPeaksPowder/1.0")
                .timeout(15_000)
                .get()

            val cams = doc.select("div.cam").mapNotNull { el ->
                val title = el.selectFirst("h2")?.text()?.trim().orEmpty()
                if (title.isEmpty()) return@mapNotNull null
                val img = el.select("img[src]").firstOrNull {
                    !it.hasClass("webcam-logo") && !it.hasClass("webcam-timelapse__frame") && it.attr("src").isNotBlank()
                }
                val url = img?.absUrl("src")?.takeIf { it.isNotBlank() }
                    ?.substringBefore('?')      // drop the site's own ?timestamp=
                    ?.replace(" ", "%20")       // some files have spaces in their names
                Webcam(title, url, SunPeaks.WEBCAMS_URL)
            }
            require(cams.isNotEmpty()) { "No webcams found on page" }

            cams.sortedBy { cam ->
                priority.indexOfFirst { cam.title.lowercase().contains(it) }.let { if (it < 0) 99 else it }
            }
        }
    }
}
