package com.lumen.video.engine

data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

/**
 * Lightweight parser for external .srt, .vtt, and .ass/.ssa subtitle files
 * enabling live sync offset (+/- ms) directly in Compose over AMOLED black outlines.
 */
object SubtitleParser {

    private val srtTimeRegex = Regex("""(\d{2}):(\d{2}):(\d{2})[,.](\d{3})\s*-->\s*(\d{2}):(\d{2}):(\d{2})[,.](\d{3})""")
    private val assTimeRegex = Regex("""(\d+):(\d{2}):(\d{2})[.](\d{2})""")
    private val htmlTagRegex = Regex("""<[^>]+>""")
    private val assOverrideRegex = Regex("""\{[^}]*\}""")

    fun parse(content: String, fileHint: String = ""): List<SubtitleCue> {
        val lower = fileHint.lowercase()
        val normalized = content.removePrefix("\uFEFF").replace("\r\n", "\n").replace("\r", "\n")
        return when {
            lower.endsWith(".ass") || lower.endsWith(".ssa") || normalized.contains("[Events]") -> parseAss(normalized)
            lower.endsWith(".vtt") || normalized.startsWith("WEBVTT") -> parseSrtOrVtt(normalized)
            else -> parseSrtOrVtt(normalized)
        }.sortedBy { it.startMs }
    }

    fun activeCueAt(cues: List<SubtitleCue>, positionMs: Long, delayMs: Long): String? {
        if (cues.isEmpty()) return null
        val adjusted = positionMs - delayMs
        return cues.firstOrNull { adjusted in it.startMs..it.endMs }?.text
    }

    private fun parseSrtOrVtt(content: String): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        val blocks = content.split(Regex("\n{2,}"))
        for (block in blocks) {
            val lines = block.lines().map { it.trimEnd() }.filter { it.isNotBlank() }
            if (lines.isEmpty()) continue
            val timeLineIndex = lines.indexOfFirst { srtTimeRegex.containsMatchIn(it) }
            if (timeLineIndex == -1) continue
            val match = srtTimeRegex.find(lines[timeLineIndex]) ?: continue
            val startMs = toMs(
                match.groupValues[1].toLong(),
                match.groupValues[2].toLong(),
                match.groupValues[3].toLong(),
                match.groupValues[4].toLong()
            )
            val endMs = toMs(
                match.groupValues[5].toLong(),
                match.groupValues[6].toLong(),
                match.groupValues[7].toLong(),
                match.groupValues[8].toLong()
            )
            val text = lines.drop(timeLineIndex + 1)
                .joinToString("\n")
                .replace(htmlTagRegex, "")
                .trim()
            if (text.isNotBlank() && endMs > startMs) {
                cues += SubtitleCue(startMs, endMs, text)
            }
        }
        return cues
    }

    private fun parseAss(content: String): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        var inEvents = false
        for (rawLine in content.lineSequence()) {
            val line = rawLine.trim()
            if (line.equals("[Events]", ignoreCase = true)) {
                inEvents = true
                continue
            }
            if (line.startsWith("[") && line.endsWith("]")) {
                inEvents = false
                continue
            }
            if (!inEvents || !line.startsWith("Dialogue:", ignoreCase = true)) continue
            val payload = line.substringAfter(":")
            val parts = payload.split(",", limit = 10)
            if (parts.size < 10) continue
            val startMs = parseAssTimestamp(parts[1].trim()) ?: continue
            val endMs = parseAssTimestamp(parts[2].trim()) ?: continue
            val cleanedText = parts[9]
                .replace(assOverrideRegex, "")
                .replace("\\N", "\n")
                .replace("\\n", "\n")
                .replace("\\h", " ")
                .trim()
            if (cleanedText.isNotBlank() && endMs > startMs) {
                cues += SubtitleCue(startMs, endMs, cleanedText)
            }
        }
        return cues
    }

    private fun parseAssTimestamp(value: String): Long? {
        val match = assTimeRegex.matchEntire(value) ?: return null
        val h = match.groupValues[1].toLong()
        val m = match.groupValues[2].toLong()
        val s = match.groupValues[3].toLong()
        val cs = match.groupValues[4].toLong()
        return toMs(h, m, s, cs * 10L)
    }

    private fun toMs(hours: Long, minutes: Long, seconds: Long, millis: Long): Long =
        hours * 3_600_000L + minutes * 60_000L + seconds * 1_000L + millis
}
