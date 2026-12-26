package com.lumen.video

import com.lumen.video.engine.SubtitleParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SubtitleParserTest {

    @Test
    fun parseSrt_stripsTagsAndAppliesLiveSyncDelay() {
        val srt = """
            1
            00:00:01,000 --> 00:00:04,000
            <i>Hello</i> Nothing Phone

            2
            00:00:05,000 --> 00:00:08,000
            Second line
        """.trimIndent()

        val cues = SubtitleParser.parse(srt, "movie.srt")
        assertEquals(2, cues.size)
        assertEquals("Hello Nothing Phone", SubtitleParser.activeCueAt(cues, positionMs = 2000L, delayMs = 0L))
        // With +1500ms delay, position 2000ms maps to 500ms (before cue 1)
        assertNull(SubtitleParser.activeCueAt(cues, positionMs = 2000L, delayMs = 1500L))
        // With +1500ms delay, position 3000ms maps to 1500ms (inside cue 1)
        assertEquals("Hello Nothing Phone", SubtitleParser.activeCueAt(cues, positionMs = 3000L, delayMs = 1500L))
    }

    @Test
    fun parseAss_cleansOverridesAndNewlines() {
        val ass = """
            [Script Info]
            Title: Sample

            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:00:02.50,0:00:05.00,Default,,0,0,0,,{\an8}Line One\NLine Two
        """.trimIndent()

        val cues = SubtitleParser.parse(ass, "anime.ass")
        assertEquals(1, cues.size)
        assertEquals("Line One\nLine Two", cues[0].text)
        assertEquals(2_500L, cues[0].startMs)
        assertEquals(5_000L, cues[0].endMs)
    }
}
