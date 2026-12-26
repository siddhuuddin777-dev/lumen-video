package com.lumen.video

import com.lumen.video.sources.StreamFormatParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamFormatParserTest {

    @Test
    fun parseHlsMasterPlaylist_extractsQualitiesCodecsAndHindiFlag() {
        val playlist = """
            #EXTM3U
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aud",NAME="Hindi",LANGUAGE="hi",DEFAULT=YES
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aud",NAME="English",LANGUAGE="en"
            #EXT-X-STREAM-INF:BANDWIDTH=12000000,RESOLUTION=3840x2160,CODECS="hev1.1.6.L150.90,mp4a.40.2"
            uhd/index.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=4500000,RESOLUTION=1920x1080,CODECS="avc1.640028,mp4a.40.2"
            fhd/index.m3u8
        """.trimIndent()

        val options = StreamFormatParser.parseHlsMasterPlaylist(
            playlistContent = playlist,
            baseUrl = "https://cdn.example.com/movie/master.m3u8",
            providerName = "TestHLS"
        )

        assertEquals(2, options.size)
        assertEquals("4K", options[0].qualityLabel)
        assertEquals("HEVC", options[0].codecLabel)
        assertTrue(options[0].is4kOrLarger)
        assertTrue(options[0].isHindiDubbed)
        assertEquals("https://cdn.example.com/movie/uhd/index.m3u8", options[0].url)
        assertEquals("1080p", options[1].qualityLabel)
        assertEquals("H.264", options[1].codecLabel)
        assertFalse(options[1].is4kOrLarger)
    }

    @Test
    fun parseDirectoryListing_handlesHtmlAndWebDavXml() {
        val html = """
            <html><body>
            <a href="../">Parent</a>
            <a href="Dune.Part.Two.2024.1080p.Hindi.mkv">Dune</a>
            <a href="readme.txt">Readme</a>
            </body></html>
        """.trimIndent()

        val items = StreamFormatParser.parseDirectoryListing(html, "https://nas.local/movies/")
        assertEquals(1, items.size)
        assertTrue(items[0].hasHindiHint)
        assertEquals("https://nas.local/movies/Dune.Part.Two.2024.1080p.Hindi.mkv", items[0].directUrl)
    }

    @Test
    fun inferStreamOptionFromTitle_parsesTagsAndSize() {
        val opt = StreamFormatParser.inferStreamOptionFromTitle(
            id = "s1",
            providerName = "Addon",
            title = "Movie.2026.2160p.HEVC.HDR10.Hindi.Dual.Audio.4.5 GB",
            url = "https://cdn.example.com/movie.mkv"
        )
        assertEquals("4K", opt.qualityLabel)
        assertEquals("HEVC", opt.codecLabel)
        assertEquals("HDR10", opt.hdrLabel)
        assertEquals("MKV", opt.containerLabel)
        assertTrue(opt.isHindiDubbed)
        assertTrue(opt.estimatedSizeBytes > 4_000_000_000L)
    }
}
