package com.example.domain

import androidx.compose.ui.graphics.Color
import java.net.URI

enum class SocialPlatform(
    val displayName: String,
    val shortCode: String,
    val accentColor: Color,
    val domains: List<String>
) {
    INSTAGRAM(
        displayName = "Instagram",
        shortCode = "IG",
        accentColor = Color(0xFFE1306C),
        domains = listOf("instagram.com", "instagr.am", "cdninstagram.com")
    ),
    X(
        displayName = "X",
        shortCode = "X",
        accentColor = Color(0xFF38BDF8),
        domains = listOf("x.com", "twitter.com", "t.co", "twimg.com")
    ),
    TIKTOK(
        displayName = "TikTok",
        shortCode = "TT",
        accentColor = Color(0xFFFE2C55),
        domains = listOf("tiktok.com", "vm.tiktok.com", "vt.tiktok.com", "tiktokcdn.com")
    ),
    PINTEREST(
        displayName = "Pinterest",
        shortCode = "PIN",
        accentColor = Color(0xFFE60023),
        domains = listOf("pinterest.com", "pin.it", "pinimg.com")
    ),
    FACEBOOK(
        displayName = "Facebook",
        shortCode = "FB",
        accentColor = Color(0xFF1877F2),
        domains = listOf("facebook.com", "fb.watch", "fb.com", "fbcdn.net")
    ),
    YOUTUBE(
        displayName = "YouTube",
        shortCode = "YT",
        accentColor = Color(0xFFFF0033),
        domains = listOf("youtube.com", "youtu.be", "googlevideo.com")
    ),
    REDDIT(
        displayName = "Reddit",
        shortCode = "RD",
        accentColor = Color(0xFFFF4500),
        domains = listOf("reddit.com", "redd.it", "v.redd.it", "i.redd.it")
    ),
    SNAPCHAT(
        displayName = "Snapchat",
        shortCode = "SC",
        accentColor = Color(0xFFEAB308),
        domains = listOf("snapchat.com", "t.snapchat.com", "story.snapchat.com")
    ),
    DIRECT(
        displayName = "Direct Link",
        shortCode = "WEB",
        accentColor = Color(0xFF22D3EE),
        domains = emptyList()
    );

    companion object {
        fun detectFromUrl(rawUrl: String): SocialPlatform {
            val normalized = rawUrl.trim().lowercase()
            val host = runCatching {
                val withScheme = if (normalized.startsWith("http")) normalized else "https://$normalized"
                URI(withScheme).host?.removePrefix("www.")?.removePrefix("m.") ?: ""
            }.getOrDefault("")

            return entries.firstOrNull { platform ->
                platform != DIRECT && platform.domains.any { domain ->
                    host == domain || host.endsWith(".$domain")
                }
            } ?: DIRECT
        }
    }
}

enum class MediaType(val label: String) {
    VIDEO("Video"),
    IMAGE("Photo")
}

enum class DownloadQuality(val label: String, val badge: String) {
    ORIGINAL("Best / Original", "MAX"),
    HD_1080("1080p Full HD", "1080p"),
    HD_720("720p Fast HD", "720p"),
    SD_480("480p Data Saver", "480p")
}

enum class DownloadStatus(val label: String) {
    QUEUED("Queued"),
    RESOLVING("Extracting Clean Stream"),
    DOWNLOADING("Downloading"),
    PAUSED("Paused"),
    SAVING_TO_GALLERY("Saving to Gallery"),
    COMPLETED("Saved"),
    FAILED("Failed"),
    CANCELLED("Cancelled")
}

data class ResolvedMedia(
    val sourceUrl: String,
    val directMediaUrl: String,
    val thumbnailUrl: String?,
    val title: String,
    val author: String?,
    val platform: SocialPlatform,
    val mediaType: MediaType,
    val mimeType: String,
    val watermarkFree: Boolean,
    val durationSeconds: Long = 0L,
    val estimatedBytes: Long = 0L
)

data class ActiveDownloadTask(
    val id: String,
    val sourceUrl: String,
    val title: String,
    val platform: SocialPlatform,
    val mediaType: MediaType,
    val quality: DownloadQuality,
    val watermarkFree: Boolean,
    val thumbnailUrl: String? = null,
    val directMediaUrl: String? = null,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val progress: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val activeThreads: Int = 1,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)
