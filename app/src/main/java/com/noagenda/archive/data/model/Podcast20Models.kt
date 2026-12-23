package com.noagenda.archive.data.model

import kotlinx.serialization.Serializable

@Serializable
data class Chapter(
    val startTimeMs: Long,
    val title: String,
    val imgUrl: String? = null,
    val url: String? = null,
    val endTimeMs: Long? = null
)

@Serializable
data class TranscriptCue(
    val index: Int,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val text: String
)

@Serializable
data class PodcastPerson(
    val name: String,
    val role: String = "host",
    val group: String = "cast",
    val href: String? = null,
    val img: String? = null
)

@Serializable
data class ValueRecipient(
    val name: String,
    val type: String,
    val address: String,
    val split: Int
)

@Serializable
data class PodcastValueInfo(
    val type: String = "lightning",
    val method: String = "keysend",
    val suggestedBtc: String = "0.00000005000",
    val recipients: List<ValueRecipient> = emptyList()
)

@Serializable
data class PodrollShow(
    val title: String,
    val feedUrl: String,
    val feedGuid: String? = null,
    val websiteUrl: String? = null,
    val description: String = ""
)

data class ShownoteNode(
    val title: String,
    val textLines: List<String> = emptyList(),
    val links: List<ShownoteLink> = emptyList(),
    val children: List<ShownoteNode> = emptyList()
)

data class ShownoteLink(
    val label: String,
    val url: String
)

data class ShownotesDocument(
    val episodeCode: String,
    val externalUrl: String?,
    val noAgendaNetUrl: String,
    val sections: List<ShownoteNode> = emptyList(),
    val available: Boolean = false
)

data class BingItMatch(
    val timestampDisplay: String,
    val startTimeMs: Long,
    val snippet: String,
    val episodeUrl: String
)

data class BingItEpisodeResult(
    val episodeCode: String,
    val episodeTitle: String,
    val dateDisplay: String,
    val durationDisplay: String,
    val artworkUrl: String?,
    val bingItEpisodeUrl: String,
    val matches: List<BingItMatch>
)

data class BingItSearchResponse(
    val query: String,
    val summaryText: String,
    val results: List<BingItEpisodeResult>,
    val searchUrl: String
)

data class McpSearchHit(
    val itemId: String,
    val episodeCode: String?,
    val title: String,
    val dateIso: String?,
    val anchor: String?,
    val startTimeMs: Long?,
    val snippet: String,
    val originalUrl: String?,
    val sourceType: String
)

data class McpRecommendation(
    val feedId: String,
    val title: String,
    val author: String?,
    val imageUrl: String?,
    val link: String?,
    val reasons: List<String>,
    val recommendedBy: List<String>
)

data class McpListeningEntry(
    val title: String,
    val showTitle: String,
    val dateIso: String?,
    val link: String?,
    val imageUrl: String?
)

data class UniverseResource(
    val title: String,
    val subtitle: String,
    val url: String,
    val category: UniverseCategory,
    val badge: String? = null
)

enum class UniverseCategory(val label: String) {
    CORE("Core & Show Notes"),
    SEARCH_AI("Search, BingIt & MCP"),
    V4V("Value 4 Value & Podcasting 2.0"),
    COMMUNITY("Community & Live"),
    ART_FUN("Art, Clips & Reference"),
    PODROLL("No Agenda Universe Shows")
}
