package com.noagenda.archive.data.remote

import com.noagenda.archive.data.model.McpListeningEntry
import com.noagenda.archive.data.model.McpRecommendation
import com.noagenda.archive.data.model.McpSearchHit
import com.noagenda.archive.data.model.TranscriptCue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Native Streamable HTTP JSON-RPC 2.0 client for Adam Curry's public MCP server
 * at https://askmyclanker.com/adam (discovered via https://askmyclanker.com/.well-known/mcp.json).
 */
class AdamCurryMcpClient(private val okHttpClient: OkHttpClient) {
    companion object {
        const val MCP_ENDPOINT = "https://askmyclanker.com/adam"
        const val MCP_DIRECTORY_URL = "https://askmyclanker.com/"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val json = Json { ignoreUnknownKeys = true; isLenient = true }
        private val naItemIdRegex = Regex("""^na-(\d+(?:\.\d+)?)$""", RegexOption.IGNORE_CASE)
        private val anchorTimeRegex = Regex("""t(\d{2}:\d{2}:\d{2})""")

        internal fun extractNoAgendaCode(itemId: String, originalUrl: String?): String? {
            naItemIdRegex.find(itemId)?.groupValues?.getOrNull(1)?.let { return it }
            if (!originalUrl.isNullOrBlank()) {
                val m = Regex("""noagendashow\.net/listen/(\d+(?:\.\d+)?)""").find(originalUrl)
                if (m != null) return m.groupValues[1]
            }
            return null
        }

        internal fun parseHitsFromArray(array: JsonArray): List<McpSearchHit> {
            return array.mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                val itemId = obj["item_id"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val title = obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val originalUrl = obj["original_url"]?.jsonPrimitive?.contentOrNull
                val anchor = obj["anchor"]?.jsonPrimitive?.contentOrNull
                val startSec = obj["start_seconds"]?.jsonPrimitive?.doubleOrNull
                val startMs = when {
                    startSec != null -> (startSec * 1000.0).toLong()
                    anchor != null -> anchorTimeRegex.find(anchor)?.groupValues?.getOrNull(1)
                        ?.let { ChaptersAndTranscriptParser.parseTimestampToMs(it) }
                    else -> null
                }
                val snippet = obj["snippet"]?.jsonPrimitive?.contentOrNull
                    ?: obj["text"]?.jsonPrimitive?.contentOrNull
                    ?: ""
                if (title.isBlank() && snippet.isBlank()) return@mapNotNull null
                McpSearchHit(
                    itemId = itemId,
                    episodeCode = extractNoAgendaCode(itemId, originalUrl),
                    title = title.ifBlank { itemId },
                    dateIso = obj["date"]?.jsonPrimitive?.contentOrNull?.take(10),
                    anchor = anchor,
                    startTimeMs = startMs,
                    snippet = snippet.replace("[", "").replace("]", "").trim(),
                    originalUrl = originalUrl,
                    sourceType = obj["type"]?.jsonPrimitive?.contentOrNull ?: "episode"
                )
            }
        }
    }

    private suspend fun callTool(toolName: String, arguments: JsonObject): JsonObject = withContext(Dispatchers.IO) {
        val payload = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", 1)
            put("method", "tools/call")
            put("params", buildJsonObject {
                put("name", toolName)
                put("arguments", arguments)
            })
        }.toString()

        val request = Request.Builder()
            .url(MCP_ENDPOINT)
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .header("Accept", "application/json")
            .header("User-Agent", "NoAgendaArchiveAndroid/1.0")
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("Adam Curry MCP returned HTTP ${response.code}")
            }
            val raw = response.body?.string().orEmpty()
            val rpc = json.parseToJsonElement(raw).jsonObject
            val result = rpc["result"]?.jsonObject ?: error("Empty MCP result")
            val text = result["content"]?.jsonArray?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
                ?: error("Missing MCP content text")
            json.parseToJsonElement(text).jsonObject
        }
    }

    suspend fun search(query: String, limit: Int = 20): Result<List<McpSearchHit>> = runCatching {
        val payload = callTool(
            "search",
            buildJsonObject {
                put("query", query.trim())
                put("limit", limit)
            }
        )
        val arr = payload["results"] as? JsonArray ?: JsonArray(emptyList())
        parseHitsFromArray(arr)
    }

    suspend fun ask(question: String): Result<List<McpSearchHit>> = runCatching {
        val payload = callTool(
            "ask",
            buildJsonObject {
                put("question", question.trim())
            }
        )
        val resultsObj = payload["results"] as? JsonObject
        val passages = resultsObj?.get("passages") as? JsonArray ?: JsonArray(emptyList())
        parseHitsFromArray(passages)
    }

    suspend fun thread(topic: String, limit: Int = 25): Result<List<McpSearchHit>> = runCatching {
        val payload = callTool(
            "thread",
            buildJsonObject {
                put("topic", topic.trim())
                put("limit", limit)
            }
        )
        val results = payload["results"]
        val arr = when (results) {
            is JsonArray -> results
            is JsonObject -> (results["passages"] as? JsonArray) ?: (results["items"] as? JsonArray) ?: JsonArray(emptyList())
            else -> JsonArray(emptyList())
        }
        parseHitsFromArray(arr)
    }

    suspend fun getEpisodeNotes(episodeCode: String): Result<List<String>> = runCatching {
        val payload = callTool(
            "notes",
            buildJsonObject {
                put("item_id", "na-$episodeCode")
            }
        )
        val results = payload["results"] as? JsonArray ?: return@runCatching emptyList()
        results.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            obj["body"]?.jsonPrimitive?.contentOrNull
                ?: obj["note"]?.jsonPrimitive?.contentOrNull
                ?: obj["text"]?.jsonPrimitive?.contentOrNull
        }
    }

    suspend fun getEpisodeTranscriptCues(episodeCode: String): Result<List<TranscriptCue>> = runCatching {
        val payload = callTool(
            "get",
            buildJsonObject {
                put("item_id", "na-$episodeCode")
                put("part", "transcript")
            }
        )
        val resObj = payload["results"] as? JsonObject ?: return@runCatching emptyList()
        val segments = (resObj["segments"] as? JsonArray)
            ?: (resObj["chunks"] as? JsonArray)
            ?: (resObj["paragraphs"] as? JsonArray)
        if (segments != null) {
            return@runCatching segments.mapIndexedNotNull { idx, elem ->
                val obj = elem as? JsonObject ?: return@mapIndexedNotNull null
                val text = obj["text"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (text.isBlank()) return@mapIndexedNotNull null
                val startSec = obj["start_seconds"]?.jsonPrimitive?.doubleOrNull
                    ?: obj["start"]?.jsonPrimitive?.doubleOrNull
                    ?: obj["anchor"]?.jsonPrimitive?.contentOrNull?.let { a ->
                        anchorTimeRegex.find(a)?.groupValues?.getOrNull(1)?.let {
                            ChaptersAndTranscriptParser.parseTimestampToMs(it) / 1000.0
                        }
                    } ?: 0.0
                val endSec = obj["end_seconds"]?.jsonPrimitive?.doubleOrNull ?: (startSec + 5.0)
                TranscriptCue(
                    index = idx,
                    startTimeMs = (startSec * 1000.0).toLong(),
                    endTimeMs = (endSec * 1000.0).toLong(),
                    text = text
                )
            }
        }
        // Fallback if transcript is returned as plain text with [HH:MM:SS] markers
        val rawText = resObj["transcript"]?.jsonPrimitive?.contentOrNull
            ?: resObj["text"]?.jsonPrimitive?.contentOrNull
            ?: return@runCatching emptyList()
        parseTimestampedLines(rawText)
    }

    private fun parseTimestampedLines(rawText: String): List<TranscriptCue> {
        val lineTs = Regex("""^\[?(\d{1,2}:\d{2}(?::\d{2})?)\]?\s*(.+)$""")
        val lines = rawText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val cues = mutableListOf<TranscriptCue>()
        var idx = 0
        for (line in lines) {
            val m = lineTs.find(line)
            if (m != null) {
                val startMs = ChaptersAndTranscriptParser.parseTimestampToMs(m.groupValues[1])
                cues.add(TranscriptCue(idx++, startMs, startMs + 5000L, m.groupValues[2].trim()))
            } else if (cues.isEmpty()) {
                cues.add(TranscriptCue(idx++, 0L, 5000L, line))
            } else {
                val prev = cues.removeAt(cues.lastIndex)
                cues.add(prev.copy(text = "${prev.text} $line"))
            }
        }
        return cues
    }

    suspend fun getRecommends(walk: Int = 1): Result<List<McpRecommendation>> = runCatching {
        val payload = callTool(
            "recommends",
            buildJsonObject {
                put("walk", walk)
            }
        )
        val arr = payload["results"] as? JsonArray ?: return@runCatching emptyList()
        arr.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val title = obj["title"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            McpRecommendation(
                feedId = obj["feed_id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                title = title,
                author = obj["author"]?.jsonPrimitive?.contentOrNull,
                imageUrl = obj["image"]?.jsonPrimitive?.contentOrNull,
                link = obj["link"]?.jsonPrimitive?.contentOrNull,
                reasons = (obj["reasons"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList(),
                recommendedBy = (obj["recommended_by"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()
            )
        }
    }

    suspend fun getListening(limit: Int = 15): Result<List<McpListeningEntry>> = runCatching {
        val payload = callTool(
            "listening",
            buildJsonObject {
                put("limit", limit)
            }
        )
        val results = payload["results"]
        val arr = when (results) {
            is JsonArray -> results
            is JsonObject -> (results["items"] as? JsonArray) ?: (results["plays"] as? JsonArray) ?: JsonArray(emptyList())
            else -> JsonArray(emptyList())
        }
        arr.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val title = obj["episode_title"]?.jsonPrimitive?.contentOrNull
                ?: obj["title"]?.jsonPrimitive?.contentOrNull
                ?: return@mapNotNull null
            val showTitle = obj["podcast_title"]?.jsonPrimitive?.contentOrNull
                ?: obj["show"]?.jsonPrimitive?.contentOrNull
                ?: obj["feed_title"]?.jsonPrimitive?.contentOrNull
                ?: "Podcast"
            McpListeningEntry(
                title = title,
                showTitle = showTitle,
                dateIso = (obj["played_at"] ?: obj["date"])?.jsonPrimitive?.contentOrNull?.take(10),
                link = (obj["link"] ?: obj["url"])?.jsonPrimitive?.contentOrNull,
                imageUrl = (obj["image"] ?: obj["artwork"])?.jsonPrimitive?.contentOrNull
            )
        }
    }
}
