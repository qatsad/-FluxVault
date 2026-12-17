package com.example

import com.example.data.network.MediaLinkResolver
import com.example.domain.SocialPlatform
import com.example.ui.util.FormatUtils
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaResolverAndFormatTest {

    @Test
    fun detectFromUrl_identifiesAllSupportedPlatforms() {
        assertEquals(SocialPlatform.INSTAGRAM, SocialPlatform.detectFromUrl("https://www.instagram.com/reel/C9xyz123/"))
        assertEquals(SocialPlatform.X, SocialPlatform.detectFromUrl("https://x.com/user/status/1800000000000"))
        assertEquals(SocialPlatform.TIKTOK, SocialPlatform.detectFromUrl("https://vm.tiktok.com/ZM6abc123/"))
        assertEquals(SocialPlatform.PINTEREST, SocialPlatform.detectFromUrl("https://pin.it/4abcDEF"))
        assertEquals(SocialPlatform.FACEBOOK, SocialPlatform.detectFromUrl("https://fb.watch/abc123/"))
        assertEquals(SocialPlatform.YOUTUBE, SocialPlatform.detectFromUrl("https://youtu.be/dQw4w9WgXcQ"))
        assertEquals(SocialPlatform.REDDIT, SocialPlatform.detectFromUrl("https://www.reddit.com/r/videos/comments/abc123/"))
        assertEquals(SocialPlatform.SNAPCHAT, SocialPlatform.detectFromUrl("https://www.snapchat.com/spotlight/W7_edl"))
        assertEquals(SocialPlatform.DIRECT, SocialPlatform.detectFromUrl("https://cdn.example.com/clip.mp4"))
    }

    @Test
    fun extractUrlsFromText_extractsDeduplicatedBatchLinks() {
        val raw = """
            Check this https://www.instagram.com/reel/123/ and
            https://x.com/user/status/456, plus https://www.instagram.com/reel/123/
            https://youtu.be/abc123
        """.trimIndent()
        val extracted = MediaLinkResolver.extractUrlsFromText(raw)
        assertEquals(
            listOf(
                "https://www.instagram.com/reel/123/",
                "https://x.com/user/status/456",
                "https://youtu.be/abc123"
            ),
            extracted
        )
    }

    @Test
    fun formatUtils_formatsBytesSpeedAndDuration() {
        assertEquals("0 B", FormatUtils.formatBytes(0))
        assertEquals("1.5 MB", FormatUtils.formatBytes(1572864L))
        assertEquals("2.0 MB/s", FormatUtils.formatSpeed(2097152L))
        assertEquals("1:24", FormatUtils.formatDuration(84_000L))
    }
}
