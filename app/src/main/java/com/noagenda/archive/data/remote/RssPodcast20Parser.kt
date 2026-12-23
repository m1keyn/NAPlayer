package com.noagenda.archive.data.remote

import com.noagenda.archive.data.model.PodcastPerson
import com.noagenda.archive.data.model.PodcastValueInfo
import com.noagenda.archive.data.model.PodrollShow
import com.noagenda.archive.data.model.ValueRecipient
import org.jsoup.Jsoup
import org.jsoup.parser.Parser

data class RssEpisodeEnrichment(
    val code: String,
    val audioUrl: String?,
    val coverLargeUrl: String?,
    val durationSeconds: Int,
    val shownotesUrl: String?,
    val chaptersUrl: String?,
    val transcriptUrl: String?,
    val people: List<PodcastPerson>,
    val valueInfo: PodcastValueInfo?,
    val fundingUrl: String?
)

data class RssChannelMetadata(
    val title: String,
    val description: String,
    val artworkUrl: String?,
    val fundingUrl: String?,
    val fundingLabel: String?,
    val channelValue: PodcastValueInfo?,
    val podroll: List<PodrollShow>,
    val chatEmbedUrl: String?,
    val items: List<RssEpisodeEnrichment>
)

object RssPodcast20Parser {
    const val RSS_FEED_URL = "http://feed.nashownotes.com/rss.xml"

    private val linkCodeRegex = Regex("""https?://(\d+(?:\.\d+)?)\.noagendanotes\.com""", RegexOption.IGNORE_CASE)
    private val titleCodeRegex = Regex("""^\s*(\d+(?:\.\d+)?)\b""")
    private val directChaptersRegex = Regex("""(https?://mp3s\.nashownotes\.com/NA-[^\s"']+Chapters\.json)""", RegexOption.IGNORE_CASE)

    fun parseFeed(xml: String): RssChannelMetadata {
        val doc = Jsoup.parse(xml, "", Parser.xmlParser())
        val channel = doc.selectFirst("channel") ?: return RssChannelMetadata(
            title = "No Agenda Show",
            description = "Deconstructing Media with No Agenda",
            artworkUrl = null,
            fundingUrl = "https://noagendadonations.com",
            fundingLabel = "Support the Show!",
            channelValue = null,
            podroll = emptyList(),
            chatEmbedUrl = null,
            items = emptyList()
        )

        val channelTitle = channel.selectFirst("> title")?.text()?.trim().orEmpty().ifBlank { "No Agenda Show" }
        val channelDesc = channel.selectFirst("> description")?.text()?.trim().orEmpty()
        val channelArt = channel.selectFirst("> itunes|image")?.attr("href")?.takeIf { it.isNotBlank() }
            ?: channel.selectFirst("> image > url")?.text()?.trim()

        val fundingEl = channel.selectFirst("> podcast|funding")
        val fundingUrl = fundingEl?.attr("url")?.takeIf { it.isNotBlank() } ?: "https://noagendadonations.com"
        val fundingLabel = fundingEl?.text()?.trim()?.takeIf { it.isNotBlank() } ?: "Support the Show!"

        val channelValue = parseValueElement(channel.selectFirst("> podcast|value"))
        val chatEmbedUrl = channel.selectFirst("podcast|chat")?.attr("embedUrl")?.takeIf { it.isNotBlank() }

        val podroll = channel.select("podcast|podroll > podcast|remoteItem").mapNotNull { remote ->
            val feedUrl = remote.attr("feedUrl").trim()
            if (feedUrl.isBlank()) return@mapNotNull null
            val feedGuid = remote.attr("feedGuid").takeIf { it.isNotBlank() }
            knownPodrollInfo(feedUrl, feedGuid)
        }

        val items = channel.select("> item").mapNotNull { item ->
            val link = item.selectFirst("> link")?.text()?.trim()
            val title = item.selectFirst("> title")?.text()?.trim().orEmpty()
            val code = link?.let { linkCodeRegex.find(it)?.groupValues?.getOrNull(1) }
                ?: titleCodeRegex.find(title)?.groupValues?.getOrNull(1)
                ?: return@mapNotNull null

            val audioUrl = item.selectFirst("> enclosure")?.attr("url")?.takeIf { it.isNotBlank() }
            val coverUrl = item.selectFirst("> itunes|image")?.attr("href")?.takeIf { it.isNotBlank() }
            val durationSeconds = parseDurationToSeconds(item.selectFirst("> itunes|duration")?.text()?.trim())

            val rawChaptersUrl = item.selectFirst("> podcast|chapters")?.attr("url")?.takeIf { it.isNotBlank() }
            val chaptersUrl = normalizeChaptersUrl(rawChaptersUrl)

            val transcriptUrl = item.select("> podcast|transcript")
                .firstOrNull { it.attr("type").contains("srt", ignoreCase = true) || it.attr("url").endsWith(".srt", ignoreCase = true) }
                ?.attr("url")
                ?: item.selectFirst("> podcast|transcript")?.attr("url")?.takeIf { it.isNotBlank() }

            val people = item.select("> podcast|person").mapNotNull { p ->
                val name = p.text().trim()
                if (name.isBlank()) null
                else PodcastPerson(
                    name = name,
                    role = p.attr("role").ifBlank { "host" },
                    group = p.attr("group").ifBlank { "cast" },
                    href = p.attr("href").takeIf { it.isNotBlank() },
                    img = p.attr("img").takeIf { it.isNotBlank() }
                )
            }

            val itemValue = parseValueElement(item.selectFirst("> podcast|value")) ?: channelValue

            RssEpisodeEnrichment(
                code = code,
                audioUrl = audioUrl,
                coverLargeUrl = coverUrl,
                durationSeconds = durationSeconds,
                shownotesUrl = link?.takeIf { it.startsWith("http") } ?: "http://$code.noagendanotes.com",
                chaptersUrl = chaptersUrl,
                transcriptUrl = transcriptUrl,
                people = people,
                valueInfo = itemValue,
                fundingUrl = fundingUrl
            )
        }

        return RssChannelMetadata(
            title = channelTitle,
            description = channelDesc,
            artworkUrl = channelArt,
            fundingUrl = fundingUrl,
            fundingLabel = fundingLabel,
            channelValue = channelValue,
            podroll = podroll,
            chatEmbedUrl = chatEmbedUrl,
            items = items
        )
    }

    internal fun normalizeChaptersUrl(rawUrl: String?): String? {
        if (rawUrl.isNullOrBlank()) return null
        // Extract direct mp3s.nashownotes.com JSON chapters URL when wrapped inside reflex.livewire.io
        val directMatch = directChaptersRegex.find(rawUrl)
        if (directMatch != null) return directMatch.groupValues[1]
        if (rawUrl.contains("chapters.hypercatcher.com")) return null
        return rawUrl.trim()
    }

    private fun parseValueElement(valueEl: org.jsoup.nodes.Element?): PodcastValueInfo? {
        if (valueEl == null) return null
        val recipients = valueEl.select("podcast|valueRecipient").mapNotNull { r ->
            val name = r.attr("name").trim()
            val address = r.attr("address").trim()
            val split = r.attr("split").trim().toIntOrNull() ?: 0
            if (name.isBlank() || address.isBlank()) null
            else ValueRecipient(
                name = name,
                type = r.attr("type").ifBlank { "node" },
                address = address,
                split = split
            )
        }
        if (recipients.isEmpty()) return null
        return PodcastValueInfo(
            type = valueEl.attr("type").ifBlank { "lightning" },
            method = valueEl.attr("method").ifBlank { "keysend" },
            suggestedBtc = valueEl.attr("suggested").ifBlank { "0.00000005000" },
            recipients = recipients
        )
    }

    internal fun parseDurationToSeconds(raw: String?): Int {
        if (raw.isNullOrBlank()) return 0
        raw.toIntOrNull()?.let { return it }
        val parts = raw.split(":").mapNotNull { it.trim().toIntOrNull() }
        return when (parts.size) {
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            2 -> parts[0] * 60 + parts[1]
            1 -> parts[0]
            else -> 0
        }
    }

    private fun knownPodrollInfo(feedUrl: String, feedGuid: String?): PodrollShow {
        val lower = feedUrl.lowercase()
        return when {
            lower.contains("catkrss") -> PodrollShow(
                title = "Curry and The Keeper",
                feedUrl = feedUrl,
                feedGuid = feedGuid,
                websiteUrl = "https://www.curryandthekeeper.com/",
                description = "Adam & Tina Curry on life, love, and wine"
            )
            lower.contains("dhunplugged") -> PodrollShow(
                title = "DH Unplugged",
                feedUrl = feedUrl,
                feedGuid = feedGuid,
                websiteUrl = "https://dhunplugged.com/",
                description = "John C. Dvorak & Andrew Horowitz on markets and tech"
            )
            lower.contains("pc20rss") -> PodrollShow(
                title = "Podcasting 2.0",
                feedUrl = feedUrl,
                feedGuid = feedGuid,
                websiteUrl = "https://podcastindex.org/",
                description = "Adam Curry & Dave Jones building the open podcast ecosystem"
            )
            lower.contains("bballrss") -> PodrollShow(
                title = "Bowl After Bowl",
                feedUrl = feedUrl,
                feedGuid = feedGuid,
                websiteUrl = "https://bowlafterbowl.com/",
                description = "No Agenda Universe sister show on the official podroll"
            )
            else -> PodrollShow(
                title = feedUrl.substringAfterLast("/").removeSuffix(".xml"),
                feedUrl = feedUrl,
                feedGuid = feedGuid,
                websiteUrl = feedUrl,
                description = "Recommended on No Agenda's Podcasting 2.0 podroll"
            )
        }
    }
}
