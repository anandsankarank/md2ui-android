package com.amdui.parser

import com.amdui.entity.MarkdownBlockType
import com.amdui.entity.MarkdownMedia
import com.amdui.entity.MarkdownMediaKind
import com.amdui.entity.MarkdownMediaParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class MarkdownMediaComponentTest {

    private fun parseMedia(markdown: String): List<MarkdownMedia> {
        val parser = MarkdownSAXParser()
        val accumulator = MarkdownUIAccumulator()
        parser.listener = accumulator
        parser.parse(markdown)
        return accumulator.getResult().filterIsInstance<MarkdownBlockType.MediaBlock>().map { it.media }
    }

    @Test
    fun testExtendedTagVideoParsing() {
        val md = """![video: "Product Demo"](https://example.com/demo.mp4){poster:"https://example.com/thumb.jpg" ratio:16/9 loop autoplay}"""
        val items = parseMedia(md)
        assertEquals(1, items.size)

        val media = items[0]
        assertEquals(MarkdownMediaKind.Video, media.kind)
        assertEquals("https://example.com/demo.mp4", media.url)
        assertEquals("Product Demo", media.title)
        assertEquals("https://example.com/thumb.jpg", media.posterUrl)
        assertNotNull(media.aspectRatio)
        assertTrue(abs((media.aspectRatio ?: 0.0) - (16.0 / 9.0)) < 0.001)
        assertTrue(media.loop)
        assertTrue(media.autoplay)
    }

    @Test
    fun testExtendedTagAudioParsing() {
        val md = """![audio: "Podcast Episode 1"](https://example.com/ep1.mp3){artist:"Jane Doe" loop}"""
        val items = parseMedia(md)
        assertEquals(1, items.size)

        val media = items[0]
        assertEquals(MarkdownMediaKind.Audio, media.kind)
        assertEquals("https://example.com/ep1.mp3", media.url)
        assertEquals("Podcast Episode 1", media.title)
        assertEquals("Jane Doe", media.artist)
        assertTrue(media.loop)
    }

    @Test
    fun testYouTubeWatchUrlEmbedResolution() {
        val md = """![embed](https://www.youtube.com/watch?v=dQw4w9WgXcQ)"""
        val items = parseMedia(md)
        assertEquals(1, items.size)

        val media = items[0]
        assertEquals(MarkdownMediaKind.Embed, media.kind)
        val embedUrl = media.resolvedEmbedUrl ?: ""
        assertTrue(embedUrl.contains("youtube-nocookie.com/embed/dQw4w9WgXcQ"))
        assertTrue(embedUrl.contains("playsinline=1"))
    }

    @Test
    fun testYouTubeShortlinkEmbedResolution() {
        val md = """![youtube](https://youtu.be/dQw4w9WgXcQ?si=abc123xyz)"""
        val items = parseMedia(md)
        assertEquals(1, items.size)

        val media = items[0]
        assertEquals(MarkdownMediaKind.Embed, media.kind)
        val embedUrl = media.resolvedEmbedUrl ?: ""
        assertTrue(embedUrl.contains("youtube-nocookie.com/embed/dQw4w9WgXcQ"))
    }

    @Test
    fun testYouTubeShortsEmbedResolution() {
        val md = """![embed](https://www.youtube.com/shorts/dQw4w9WgXcQ)"""
        val items = parseMedia(md)
        assertEquals(1, items.size)

        val media = items[0]
        assertEquals(MarkdownMediaKind.Embed, media.kind)
        val embedUrl = media.resolvedEmbedUrl ?: ""
        assertTrue(embedUrl.contains("youtube-nocookie.com/embed/dQw4w9WgXcQ"))
    }

    @Test
    fun testVimeoEmbedResolution() {
        val md = """![vimeo](https://vimeo.com/123456789)"""
        val items = parseMedia(md)
        assertEquals(1, items.size)

        val media = items[0]
        assertEquals(MarkdownMediaKind.Embed, media.kind)
        assertEquals("https://player.vimeo.com/video/123456789", media.resolvedEmbedUrl)
    }

    @Test
    fun testMediaParserAspectRatioVariants() {
        assertEquals(16.0 / 9.0, MarkdownMediaParser.parseAspectRatio("16/9") ?: 0.0, 0.001)
        assertEquals(4.0 / 3.0, MarkdownMediaParser.parseAspectRatio("4:3") ?: 0.0, 0.001)
        assertEquals(1.777, MarkdownMediaParser.parseAspectRatio("1.777") ?: 0.0, 0.001)
    }

    @Test
    fun testMediaParserDetectKindFromExtensions() {
        assertEquals(MarkdownMediaKind.Video, MarkdownMediaParser.detectKind("", "https://example.com/movie.mp4"))
        assertEquals(MarkdownMediaKind.Video, MarkdownMediaParser.detectKind("", "https://example.com/stream.m3u8"))
        assertEquals(MarkdownMediaKind.Audio, MarkdownMediaParser.detectKind("", "https://example.com/sound.mp3"))
        assertEquals(MarkdownMediaKind.Audio, MarkdownMediaParser.detectKind("", "https://example.com/track.m4a"))
        assertEquals(MarkdownMediaKind.Embed, MarkdownMediaParser.detectKind("", "https://www.youtube.com/watch?v=123"))
    }
}

