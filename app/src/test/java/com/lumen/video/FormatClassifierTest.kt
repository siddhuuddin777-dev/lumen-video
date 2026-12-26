package com.lumen.video

import com.lumen.video.downloads.FormatClassifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatClassifierTest {

    @Test
    fun classify_splitsVideoAndAudioWithM4aOpusMp3Targets() {
        val raw = listOf(
            FormatClassifier.RawFormat("137", "mp4", "avc1.640028", "none", 1920, 1080, 60, 0, 4200, 100_000_000L, 0L, "1080p60"),
            FormatClassifier.RawFormat("313", "webm", "vp09.00.50.08", "none", 3840, 2160, 30, 0, 12000, 0L, 350_000_000L, "2160p"),
            FormatClassifier.RawFormat("140", "m4a", "none", "mp4a.40.2", 0, 0, 0, 128, 128, 4_000_000L, 0L, "medium"),
            FormatClassifier.RawFormat("251", "webm", "none", "opus", 0, 0, 0, 160, 160, 5_000_000L, 0L, "high")
        )

        val (videos, audios) = FormatClassifier.classify(raw, durationSec = 240L)

        assertEquals(2, videos.size)
        assertEquals("4K", videos[0].resolutionLabel)
        assertEquals("VP9", videos[0].codecLabel)
        assertEquals("1080p", videos[1].resolutionLabel)
        assertEquals(60, videos[1].fps)
        assertTrue(videos[1].needsAudioMux)
        assertEquals("137+bestaudio/best", videos[1].formatSelector)

        val audioContainers = audios.map { it.containerLabel }.toSet()
        assertTrue("M4A" in audioContainers)
        assertTrue("Opus" in audioContainers)
        assertTrue("MP3" in audioContainers)
    }

    @Test
    fun formatBytes_formatsCorrectly() {
        assertEquals("Est. auto", FormatClassifier.formatBytes(0L))
        assertEquals("10.0 MB", FormatClassifier.formatBytes(10L * 1024L * 1024L))
        assertEquals("2.00 GB", FormatClassifier.formatBytes(2L * 1024L * 1024L * 1024L))
    }
}
