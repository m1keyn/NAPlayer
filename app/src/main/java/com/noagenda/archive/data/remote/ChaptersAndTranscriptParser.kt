package com.noagenda.archive.data.remote

import com.noagenda.archive.data.model.Chapter
import com.noagenda.archive.data.model.TranscriptCue
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private data class PodcastChaptersDocument(
    val version: String? = null,
    val chapters: List<PodcastChapterRaw> = emptyList()
)

@Serializable
private data class PodcastChapterRaw(
    val startTime: Double = 0.0,
    val title: String? = null,
    val img: String? = null,
    val url: String? = null,
    val endTime: Double? = null,
    val toc: Boolean? = null
)

object ChaptersAndTranscriptParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val srtTimeRegex = Regex(
        """(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})\s*-->\s*(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})"""
    )

    fun parseChaptersJson(rawJson: String): List<Chapter> {
        val doc = runCatching { json.decodeFromString<PodcastChaptersDocument>(rawJson) }.getOrNull()
            ?: return emptyList()
        val filtered = doc.chapters
            .filter { it.toc != false }
            .sortedBy { it.startTime }

        return filtered.mapIndexed { idx, ch ->
            val startMs = (ch.startTime * 1000.0).toLong().coerceAtLeast(0L)
            val endMs = ch.endTime?.let { (it * 1000.0).toLong() }
                ?: filtered.getOrNull(idx + 1)?.let { (it.startTime * 1000.0).toLong() }
            Chapter(
                startTimeMs = startMs,
                title = ch.title?.trim()?.takeIf { it.isNotBlank() } ?: "Chapter ${idx + 1}",
                imgUrl = ch.img?.trim()?.takeIf { it.startsWith("http") },
                url = ch.url?.trim()?.takeIf { it.startsWith("http") },
                endTimeMs = endMs
            )
        }
    }

    fun parseSrt(rawSrt: String): List<TranscriptCue> {
        val normalized = rawSrt.replace("\r\n", "\n").replace("\r", "\n")
        val blocks = normalized.split(Regex("""\n{2,}"""))
        val cues = ArrayList<TranscriptCue>(blocks.size)
        var counter = 0

        for (block in blocks) {
            val lines = block.trim().lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.size < 2) continue
            val timeLineIndex = lines.indexOfFirst { it.contains("-->") }
            if (timeLineIndex < 0) continue

            val match = srtTimeRegex.find(lines[timeLineIndex]) ?: continue
            val startMs = toMillis(
                match.groupValues[1].toLong(),
                match.groupValues[2].toLong(),
                match.groupValues[3].toLong(),
                match.groupValues[4].padEnd(3, '0').take(3).toLong()
            )
            val endMs = toMillis(
                match.groupValues[5].toLong(),
                match.groupValues[6].toLong(),
                match.groupValues[7].toLong(),
                match.groupValues[8].padEnd(3, '0').take(3).toLong()
            )
            val text = lines.drop(timeLineIndex + 1)
                .joinToString(" ")
                .replace(Regex("""<[^>]+>"""), "")
                .replace(Regex("""\s+"""), " ")
                .trim()
            if (text.isBlank()) continue

            cues.add(
                TranscriptCue(
                    index = counter++,
                    startTimeMs = startMs,
                    endTimeMs = endMs,
                    text = text
                )
            )
        }
        return cues
    }

    private fun toMillis(h: Long, m: Long, s: Long, ms: Long): Long {
        return ((h * 3600L) + (m * 60L) + s) * 1000L + ms
    }

    fun parseTimestampToMs(raw: String): Long {
        val parts = raw.trim().split(":").mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            3 -> ((parts[0] * 3600L) + (parts[1] * 60L) + parts[2]) * 1000L
            2 -> ((parts[0] * 60L) + parts[1]) * 1000L
            1 -> parts[0] * 1000L
            else -> 0L
        }
    }
}
