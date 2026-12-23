package com.noagenda.archive.data.remote

import com.noagenda.archive.data.model.Episode
import com.noagenda.archive.data.model.ShownoteLink
import com.noagenda.archive.data.model.ShownoteNode
import com.noagenda.archive.data.model.ShownotesDocument
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.util.Calendar

@Serializable
data class PlayMetadataJson(
    val type: String? = null,
    val code: String? = null,
    val title: String? = null,
    val src: String? = null,
    val duration: Int = 0,
    val publishedAt: String? = null,
    val url: String? = null,
    val cover: String? = null,
    val transcript: String? = null,
    val chapters: String? = null
)

data class EpisodePageDetails(
    val code: String,
    val audioUrl: String?,
    val coverLargeUrl: String?,
    val durationSeconds: Int,
    val publishedDateIso: String?,
    val transcriptUrl: String?,
    val chaptersUrl: String?,
    val hasShownotesPage: Boolean,
    val shownotesPageUrl: String?,
    val creditsSummary: String?
)

object ArchiveHtmlParser {
    const val BASE_URL = "https://noagendashow.net"

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val yearRegex = Regex("""\b(20\d{2})\b""")

    fun resolveUrl(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        return when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("/") -> "$BASE_URL$trimmed"
            else -> "$BASE_URL/$trimmed"
        }
    }

    fun parseArchiveHtml(html: String, defaultCurrentYear: Int = Calendar.getInstance().get(Calendar.YEAR)): List<Episode> {
        val doc = Jsoup.parse(html, BASE_URL)
        val links = doc.select("div.archive-list a.episode")
        val seenCodes = LinkedHashSet<String>()
        val result = ArrayList<Episode>(links.size)
        var inferredYear = defaultCurrentYear

        for (el in links) {
            val href = el.attr("href").trim()
            if (!href.startsWith("/listen/")) continue
            val code = href.removePrefix("/listen/").trim().trimEnd('/')
            if (code.isBlank() || !seenCodes.add(code)) continue

            val numericCode = code.toDoubleOrNull() ?: continue
            val spans = el.select("span")
            val rawFullTitle = spans.getOrNull(0)?.text()?.trim().orEmpty()
            val rawDate = spans.getOrNull(1)?.text()?.trim().orEmpty()

            val yearMatch = yearRegex.find(rawDate)
            val year = if (yearMatch != null) {
                yearMatch.groupValues[1].toInt().also { inferredYear = it }
            } else {
                inferredYear
            }

            val dateDisplay = if (yearMatch != null || rawDate.isBlank()) {
                rawDate
            } else {
                "$rawDate, $year"
            }

            val cleanTitle = cleanEpisodeTitle(code, rawFullTitle)
            val displayFullTitle = if (rawFullTitle.isNotBlank()) "$code: $cleanTitle" else "Episode $code"

            val defaultShownotes = if (numericCode >= 620.0) {
                "http://$code.noagendanotes.com"
            } else {
                null
            }

            result.add(
                Episode(
                    code = code,
                    numericCode = numericCode,
                    title = cleanTitle,
                    fullTitle = displayFullTitle,
                    dateDisplay = dateDisplay,
                    year = year,
                    episodePageUrl = "$BASE_URL/listen/$code",
                    coverThumbUrl = "$BASE_URL/media/cache/cover_small/$code.png",
                    shownotesUrl = defaultShownotes,
                    shownotesPageUrl = if (numericCode >= 620.0) "$BASE_URL/listen/$code/shownotes" else null
                )
            )
        }
        return result
    }

    internal fun cleanEpisodeTitle(code: String, rawTitle: String): String {
        var title = rawTitle.trim()
        val prefixColon = "$code:"
        if (title.startsWith(prefixColon)) {
            title = title.removePrefix(prefixColon).trim()
        }
        val duplicateDash = "$code -"
        if (title.startsWith(duplicateDash)) {
            title = title.removePrefix(duplicateDash).trim()
        }
        if (title.startsWith("\"") && !title.endsWith("\"")) {
            title = title.removePrefix("\"").trim()
        }
        return title.ifBlank { "No Agenda $code" }
    }

    fun parseEpisodePage(code: String, html: String): EpisodePageDetails {
        val doc = Jsoup.parse(html, BASE_URL)
        val metaRaw = doc.selectFirst("[data-play-metadata-value]")?.attr("data-play-metadata-value")
            ?: doc.selectFirst("[data-resume-metadata-value]")?.attr("data-resume-metadata-value")

        val meta = metaRaw?.let {
            runCatching { json.decodeFromString<PlayMetadataJson>(it) }.getOrNull()
        }

        val fallbackAudio = doc.selectFirst("audio[src]")?.attr("src")
            ?: doc.selectFirst("a.btn[href$=.mp3]")?.attr("href")
        val fallbackCover = doc.selectFirst("section.episode-hero img[src]")?.attr("src")

        val audioUrl = resolveUrl(meta?.src ?: fallbackAudio)
        val coverLargeUrl = resolveUrl(meta?.cover ?: fallbackCover)
        val transcriptUrl = resolveUrl(meta?.transcript)

        // Note: chapters.hypercatcher.com on the web page often has an invalid SSL cert;
        // prefer direct mp3s.nashownotes.com chapters from RSS when available, and normalize here.
        val rawChapters = resolveUrl(meta?.chapters)
        val safeChapters = rawChapters?.takeUnless { it.contains("chapters.hypercatcher.com") }

        val hasShownotesPage = doc.selectFirst("a[href=/listen/$code/shownotes]") != null
        val shownotesPageUrl = if (hasShownotesPage) "$BASE_URL/listen/$code/shownotes" else null

        val creditsSection = doc.select("section.section").firstOrNull {
            it.selectFirst("h2")?.text()?.equals("Credits", ignoreCase = true) == true
        }
        val creditsSummary = creditsSection?.let { sec ->
            val headings = sec.select("h3")
            val parts = mutableListOf<String>()
            for (h3 in headings) {
                val label = h3.text().trim()
                val value = h3.nextElementSibling()?.text()?.trim().orEmpty()
                if (label.isNotBlank() && value.isNotBlank()) {
                    val clipped = if (value.length > 350) value.take(350) + "…" else value
                    parts.add("$label: $clipped")
                }
            }
            parts.joinToString("\n\n").takeIf { it.isNotBlank() }
        }

        return EpisodePageDetails(
            code = code,
            audioUrl = audioUrl,
            coverLargeUrl = coverLargeUrl,
            durationSeconds = meta?.duration ?: 0,
            publishedDateIso = meta?.publishedAt,
            transcriptUrl = transcriptUrl,
            chaptersUrl = safeChapters,
            hasShownotesPage = hasShownotesPage,
            shownotesPageUrl = shownotesPageUrl,
            creditsSummary = creditsSummary
        )
    }

    fun parseShownotesPage(code: String, html: String): ShownotesDocument {
        val doc = Jsoup.parse(html, BASE_URL)
        val pageUrl = "$BASE_URL/listen/$code/shownotes"

        val externalLink = doc.select("a").firstOrNull { a ->
            val text = a.text()
            val href = a.attr("href")
            text.contains("View Shownotes", ignoreCase = true) ||
                href.contains("adam.curry.com/html/", ignoreCase = true) ||
                href.contains("noagendanotes.com", ignoreCase = true)
        }?.attr("href")?.takeIf { it.startsWith("http") }

        val rootContainer = doc.selectFirst("[data-controller=shownotes] div.shownotes")
        val sections = if (rootContainer != null) {
            parseShownoteChildren(rootContainer)
        } else {
            emptyList()
        }

        return ShownotesDocument(
            episodeCode = code,
            externalUrl = externalLink,
            noAgendaNetUrl = pageUrl,
            sections = sections,
            available = externalLink != null || sections.isNotEmpty()
        )
    }

    private fun parseShownoteChildren(container: Element): List<ShownoteNode> {
        val nodes = mutableListOf<ShownoteNode>()
        for (child in container.children()) {
            if (child.tagName().equals("details", ignoreCase = true)) {
                val summary = child.selectFirst("> summary")?.text()?.trim().orEmpty()
                val inner = child.selectFirst("> div.shownotes")
                val textLines = mutableListOf<String>()
                val links = mutableListOf<ShownoteLink>()
                val subNodes = mutableListOf<ShownoteNode>()

                if (inner != null) {
                    for (innerChild in inner.children()) {
                        when {
                            innerChild.tagName().equals("details", ignoreCase = true) -> {
                                subNodes.addAll(parseShownoteChildren(Element("div").appendChild(innerChild.clone())))
                            }
                            innerChild.hasClass("outline") -> {
                                val anchors = innerChild.select("a[href]")
                                if (anchors.isNotEmpty()) {
                                    for (a in anchors) {
                                        val href = resolveUrl(a.attr("href")) ?: continue
                                        val label = a.text().trim().ifBlank { href }
                                        links.add(ShownoteLink(label = label, url = href))
                                    }
                                    val stripped = innerChild.text().trim()
                                    if (stripped.isNotBlank() && anchors.none { it.text().trim() == stripped }) {
                                        textLines.add(stripped)
                                    }
                                } else {
                                    val txt = innerChild.text().trim()
                                    if (txt.isNotBlank()) textLines.add(txt)
                                }
                            }
                        }
                    }
                }
                if (summary.isNotBlank() || textLines.isNotEmpty() || links.isNotEmpty() || subNodes.isNotEmpty()) {
                    nodes.add(
                        ShownoteNode(
                            title = summary.ifBlank { "Notes" },
                            textLines = textLines,
                            links = links,
                            children = subNodes
                        )
                    )
                }
            }
        }
        return nodes
    }
}
