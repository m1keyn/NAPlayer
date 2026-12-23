package com.noagenda.archive.data.remote

import com.noagenda.archive.data.model.BingItEpisodeResult
import com.noagenda.archive.data.model.BingItMatch
import com.noagenda.archive.data.model.BingItSearchResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.net.URLEncoder

class BingItClient(private val okHttpClient: OkHttpClient) {
    companion object {
        const val BASE_URL = "https://search.noagendashow.net"
        private val episodeSlugCodeRegex = Regex("""/episode/(\d+(?:\.\d+)?)\b""")
        private val titleCodeRegex = Regex("""^\s*(\d+(?:\.\d+)?)\s*:""")

        fun buildSearchUrl(query: String): String {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            return "$BASE_URL/search?q=$encoded"
        }

        fun parseSearchHtml(query: String, html: String): BingItSearchResponse {
            val doc = Jsoup.parse(html, BASE_URL)
            val searchUrl = buildSearchUrl(query)
            val summaryText = doc.select("p")
                .firstOrNull { it.text().contains("Found", ignoreCase = true) && it.text().contains("episode", ignoreCase = true) }
                ?.text()?.trim()
                ?: ""

            val articles = doc.select("#search-results article.card, article.card")
            val results = ArrayList<BingItEpisodeResult>(articles.size)

            for (article in articles) {
                val titleAnchor = article.selectFirst("h2 a[href]") ?: continue
                val episodeTitle = titleAnchor.text().trim()
                val rawHref = titleAnchor.attr("href").trim()
                val fullHref = if (rawHref.startsWith("http")) rawHref else "$BASE_URL$rawHref"

                val code = episodeSlugCodeRegex.find(rawHref)?.groupValues?.getOrNull(1)
                    ?: titleCodeRegex.find(episodeTitle)?.groupValues?.getOrNull(1)
                    ?: continue

                val dateDisplay = article.selectFirst("time")?.text()?.trim().orEmpty()
                val imgRaw = article.selectFirst("img[src]")?.attr("src")?.trim()
                val artworkUrl = when {
                    imgRaw.isNullOrBlank() -> null
                    imgRaw.startsWith("http") -> imgRaw
                    imgRaw.startsWith("/") -> "$BASE_URL$imgRaw"
                    else -> "$BASE_URL/$imgRaw"
                }

                // Duration appears as the last span in the timeline header row (0:00 | Match distribution | 3:34:26)
                val durationDisplay = article.select("div.flex.items-center.justify-between span")
                    .lastOrNull()?.text()?.trim().orEmpty()

                val matches = article.select("a.snippet-item").mapNotNull { item ->
                    val tsText = item.selectFirst("span.badge")?.text()?.trim() ?: return@mapNotNull null
                    val snippetText = item.selectFirst("p")?.text()?.trim() ?: return@mapNotNull null
                    val itemHref = item.attr("href").trim()
                    val fullItemUrl = if (itemHref.startsWith("http")) itemHref else "$BASE_URL$itemHref"
                    BingItMatch(
                        timestampDisplay = tsText,
                        startTimeMs = ChaptersAndTranscriptParser.parseTimestampToMs(tsText),
                        snippet = snippetText,
                        episodeUrl = fullItemUrl
                    )
                }.distinctBy { "${it.timestampDisplay}|${it.snippet.take(40)}" }

                results.add(
                    BingItEpisodeResult(
                        episodeCode = code,
                        episodeTitle = episodeTitle,
                        dateDisplay = dateDisplay,
                        durationDisplay = durationDisplay,
                        artworkUrl = artworkUrl,
                        bingItEpisodeUrl = fullHref,
                        matches = matches
                    )
                )
            }

            return BingItSearchResponse(
                query = query,
                summaryText = summaryText.ifBlank { "${results.size} matching episodes" },
                results = results,
                searchUrl = searchUrl
            )
        }
    }

    suspend fun search(query: String): Result<BingItSearchResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = query.trim()
            if (trimmed.isBlank()) {
                return@runCatching BingItSearchResponse(
                    query = "",
                    summaryText = "",
                    results = emptyList(),
                    searchUrl = BASE_URL
                )
            }
            val url = buildSearchUrl(trimmed)
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "NoAgendaArchiveAndroid/1.0")
                .build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("BingIt search returned HTTP ${response.code}")
                }
                val html = response.body?.string().orEmpty()
                parseSearchHtml(trimmed, html)
            }
        }
    }
}
