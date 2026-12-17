package com.example.data.network

import com.example.domain.DownloadQuality
import com.example.domain.MediaType
import com.example.domain.ResolvedMedia
import com.example.domain.SocialPlatform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class MediaLinkResolver(
    private val client: OkHttpClient = defaultOkHttpClient()
) {
    companion object {
        private const val MOBILE_UA =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
        private const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

        fun defaultOkHttpClient(): OkHttpClient {
            return OkHttpClient.Builder()
                .followRedirects(true)
                .followSslRedirects(true)
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .build()
        }

        fun extractUrlsFromText(rawInput: String): List<String> {
            val regex = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)
            return regex.findAll(rawInput)
                .map { it.value.trimEnd('.', ',', ';', ')', ']') }
                .distinct()
                .toList()
        }
    }

    suspend fun resolve(
        rawUrl: String,
        preferredQuality: DownloadQuality = DownloadQuality.ORIGINAL,
        watermarkFree: Boolean = true
    ): Result<ResolvedMedia> = withContext(Dispatchers.IO) {
        val cleanUrl = normalizeUrl(rawUrl)
        if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
            return@withContext Result.failure(IllegalArgumentException("Please enter a valid http/https URL."))
        }

        runCatching {
            // 1. Check if URL itself is a direct video/image stream
            probeDirectMedia(cleanUrl)?.let { return@runCatching it }

            val platform = SocialPlatform.detectFromUrl(cleanUrl)
            when (platform) {
                SocialPlatform.TIKTOK -> resolveTikTok(cleanUrl, preferredQuality, watermarkFree)
                SocialPlatform.X -> resolveX(cleanUrl, watermarkFree)
                SocialPlatform.REDDIT -> resolveReddit(cleanUrl, watermarkFree)
                SocialPlatform.YOUTUBE -> resolveYouTube(cleanUrl, preferredQuality, watermarkFree)
                SocialPlatform.INSTAGRAM -> resolveInstagram(cleanUrl, watermarkFree)
                SocialPlatform.PINTEREST -> resolvePinterest(cleanUrl, watermarkFree)
                SocialPlatform.FACEBOOK -> resolveFacebook(cleanUrl, watermarkFree)
                SocialPlatform.SNAPCHAT -> resolveSnapchat(cleanUrl, watermarkFree)
                SocialPlatform.DIRECT -> resolveGenericOpenGraph(cleanUrl, platform, watermarkFree)
            }
        }
    }

    private fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else if (trimmed.contains(".")) {
            "https://$trimmed"
        } else {
            trimmed
        }
    }

    private fun probeDirectMedia(url: String): ResolvedMedia? {
        val lower = url.substringBefore("?").lowercase()
        val looksLikeVideo = lower.endsWith(".mp4") || lower.endsWith(".mov") ||
            lower.endsWith(".webm") || lower.endsWith(".m4v")
        val looksLikeImage = lower.endsWith(".jpg") || lower.endsWith(".jpeg") ||
            lower.endsWith(".png") || lower.endsWith(".webp")

        if (!looksLikeVideo && !looksLikeImage) {
            val headReq = Request.Builder()
                .url(url)
                .head()
                .header("User-Agent", MOBILE_UA)
                .build()
            val headResp = runCatching { client.newCall(headReq).execute() }.getOrNull()
            headResp?.use { resp ->
                val contentType = resp.header("Content-Type")?.lowercase().orEmpty()
                val contentLength = resp.header("Content-Length")?.toLongOrNull() ?: 0L
                if (contentType.startsWith("video/")) {
                    return ResolvedMedia(
                        sourceUrl = url,
                        directMediaUrl = resp.request.url.toString(),
                        thumbnailUrl = null,
                        title = inferFilenameFromUrl(url, "Video"),
                        author = null,
                        platform = SocialPlatform.detectFromUrl(url),
                        mediaType = MediaType.VIDEO,
                        mimeType = contentType.substringBefore(";"),
                        watermarkFree = true,
                        estimatedBytes = contentLength
                    )
                } else if (contentType.startsWith("image/")) {
                    return ResolvedMedia(
                        sourceUrl = url,
                        directMediaUrl = resp.request.url.toString(),
                        thumbnailUrl = resp.request.url.toString(),
                        title = inferFilenameFromUrl(url, "Photo"),
                        author = null,
                        platform = SocialPlatform.detectFromUrl(url),
                        mediaType = MediaType.IMAGE,
                        mimeType = contentType.substringBefore(";"),
                        watermarkFree = true,
                        estimatedBytes = contentLength
                    )
                }
            }
            return null
        }

        val mediaType = if (looksLikeVideo) MediaType.VIDEO else MediaType.IMAGE
        val mime = when {
            lower.endsWith(".webm") -> "video/webm"
            lower.endsWith(".mov") -> "video/quicktime"
            looksLikeVideo -> "video/mp4"
            lower.endsWith(".png") -> "image/png"
            lower.endsWith(".webp") -> "image/webp"
            else -> "image/jpeg"
        }
        return ResolvedMedia(
            sourceUrl = url,
            directMediaUrl = url,
            thumbnailUrl = if (mediaType == MediaType.IMAGE) url else null,
            title = inferFilenameFromUrl(url, mediaType.label),
            author = null,
            platform = SocialPlatform.detectFromUrl(url),
            mediaType = mediaType,
            mimeType = mime,
            watermarkFree = true
        )
    }

    private fun resolveTikTok(
        url: String,
        preferredQuality: DownloadQuality,
        watermarkFree: Boolean
    ): ResolvedMedia {
        val encoded = URLEncoder.encode(url, "UTF-8")
        val hdFlag = if (preferredQuality == DownloadQuality.ORIGINAL || preferredQuality == DownloadQuality.HD_1080) "1" else "0"
        val apiUrl = "https://www.tikwm.com/api/?url=$encoded&hd=$hdFlag"
        val body = fetchText(apiUrl, MOBILE_UA)
        if (body != null) {
            val json = runCatching { JSONObject(body) }.getOrNull()
            val data = json?.optJSONObject("data")
            if (data != null) {
                val images = data.optJSONArray("images")
                if (images != null && images.length() > 0) {
                    val imgUrl = images.optString(0)
                    return ResolvedMedia(
                        sourceUrl = url,
                        directMediaUrl = imgUrl,
                        thumbnailUrl = data.optString("cover").ifBlank { imgUrl },
                        title = data.optString("title").ifBlank { "TikTok Photo" },
                        author = data.optJSONObject("author")?.optString("nickname"),
                        platform = SocialPlatform.TIKTOK,
                        mediaType = MediaType.IMAGE,
                        mimeType = "image/jpeg",
                        watermarkFree = watermarkFree
                    )
                }
                val videoUrl = when {
                    !watermarkFree && data.optString("wmplay").isNotBlank() -> data.optString("wmplay")
                    preferredQuality == DownloadQuality.ORIGINAL && data.optString("hdplay").isNotBlank() -> data.optString("hdplay")
                    data.optString("play").isNotBlank() -> data.optString("play")
                    else -> data.optString("wmplay")
                }
                if (videoUrl.isNotBlank()) {
                    return ResolvedMedia(
                        sourceUrl = url,
                        directMediaUrl = videoUrl,
                        thumbnailUrl = data.optString("cover").ifBlank { data.optString("origin_cover") },
                        title = data.optString("title").ifBlank { "TikTok Video" },
                        author = data.optJSONObject("author")?.optString("nickname"),
                        platform = SocialPlatform.TIKTOK,
                        mediaType = MediaType.VIDEO,
                        mimeType = "video/mp4",
                        watermarkFree = watermarkFree,
                        durationSeconds = data.optLong("duration", 0L),
                        estimatedBytes = data.optLong("hd_size", data.optLong("size", 0L))
                    )
                }
            }
        }
        return resolveGenericOpenGraph(url, SocialPlatform.TIKTOK, watermarkFree)
    }

    private fun resolveX(url: String, watermarkFree: Boolean): ResolvedMedia {
        val statusRegex = Regex("""(?:x|twitter)\.com/([^/]+)/status/(\d+)""", RegexOption.IGNORE_CASE)
        val match = statusRegex.find(url)
        if (match != null) {
            val user = match.groupValues[1]
            val id = match.groupValues[2]
            val apiBody = fetchText("https://api.fxtwitter.com/$user/status/$id", DESKTOP_UA)
            if (apiBody != null) {
                val tweet = runCatching { JSONObject(apiBody).optJSONObject("tweet") }.getOrNull()
                val media = tweet?.optJSONObject("media")
                val videos = media?.optJSONArray("videos")
                if (videos != null && videos.length() > 0) {
                    val videoObj = videos.getJSONObject(0)
                    val videoUrl = videoObj.optString("url")
                    if (videoUrl.isNotBlank()) {
                        return ResolvedMedia(
                            sourceUrl = url,
                            directMediaUrl = videoUrl,
                            thumbnailUrl = videoObj.optString("thumbnail_url").ifBlank { null },
                            title = tweet.optString("text").take(80).ifBlank { "X Video @$user" },
                            author = tweet.optJSONObject("author")?.optString("name") ?: "@$user",
                            platform = SocialPlatform.X,
                            mediaType = MediaType.VIDEO,
                            mimeType = "video/mp4",
                            watermarkFree = watermarkFree,
                            durationSeconds = videoObj.optDouble("duration", 0.0).toLong()
                        )
                    }
                }
                val photos = media?.optJSONArray("photos")
                if (photos != null && photos.length() > 0) {
                    val photoUrl = photos.getJSONObject(0).optString("url")
                    if (photoUrl.isNotBlank()) {
                        return ResolvedMedia(
                            sourceUrl = url,
                            directMediaUrl = photoUrl,
                            thumbnailUrl = photoUrl,
                            title = tweet.optString("text").take(80).ifBlank { "X Photo @$user" },
                            author = tweet.optJSONObject("author")?.optString("name") ?: "@$user",
                            platform = SocialPlatform.X,
                            mediaType = MediaType.IMAGE,
                            mimeType = "image/jpeg",
                            watermarkFree = watermarkFree
                        )
                    }
                }
            }
        }
        return resolveGenericOpenGraph(url, SocialPlatform.X, watermarkFree)
    }

    private fun resolveReddit(url: String, watermarkFree: Boolean): ResolvedMedia {
        val resolvedUrl = resolveRedirectUrl(url)
        val cleanBase = resolvedUrl.substringBefore("?").trimEnd('/')
        val jsonUrl = if (cleanBase.endsWith(".json")) cleanBase else "$cleanBase.json"
        val body = fetchText(jsonUrl, "android:com.aistudio.fluxvault:v1.0")
        if (body != null) {
            val post = runCatching {
                JSONArray(body)
                    .getJSONObject(0)
                    .getJSONObject("data")
                    .getJSONArray("children")
                    .getJSONObject(0)
                    .getJSONObject("data")
            }.getOrNull()

            if (post != null) {
                val title = post.optString("title").ifBlank { "Reddit Media" }
                val author = post.optString("author").takeIf { it.isNotBlank() }?.let { "u/$it" }
                val thumb = post.optString("thumbnail").takeIf { it.startsWith("http") }

                val redditVideo = post.optJSONObject("secure_media")?.optJSONObject("reddit_video")
                    ?: post.optJSONObject("media")?.optJSONObject("reddit_video")
                    ?: post.optJSONObject("preview")?.optJSONObject("reddit_video_preview")

                val fallbackVideoUrl = redditVideo?.optString("fallback_url")
                    ?.replace("&amp;", "&")
                    ?.takeIf { it.isNotBlank() }

                if (fallbackVideoUrl != null) {
                    return ResolvedMedia(
                        sourceUrl = url,
                        directMediaUrl = fallbackVideoUrl,
                        thumbnailUrl = thumb,
                        title = title,
                        author = author,
                        platform = SocialPlatform.REDDIT,
                        mediaType = MediaType.VIDEO,
                        mimeType = "video/mp4",
                        watermarkFree = watermarkFree,
                        durationSeconds = redditVideo.optLong("duration", 0L)
                    )
                }

                val directDest = post.optString("url_overridden_by_dest").replace("&amp;", "&")
                if (directDest.endsWith(".jpg") || directDest.endsWith(".jpeg") ||
                    directDest.endsWith(".png") || directDest.endsWith(".webp")
                ) {
                    return ResolvedMedia(
                        sourceUrl = url,
                        directMediaUrl = directDest,
                        thumbnailUrl = directDest,
                        title = title,
                        author = author,
                        platform = SocialPlatform.REDDIT,
                        mediaType = MediaType.IMAGE,
                        mimeType = if (directDest.endsWith(".png")) "image/png" else "image/jpeg",
                        watermarkFree = watermarkFree
                    )
                }
            }
        }
        return resolveGenericOpenGraph(resolvedUrl, SocialPlatform.REDDIT, watermarkFree)
    }

    private fun resolveYouTube(
        url: String,
        preferredQuality: DownloadQuality,
        watermarkFree: Boolean
    ): ResolvedMedia {
        val html = fetchText(url, MOBILE_UA)
            ?: throw IllegalStateException("Unable to reach YouTube. Check your connection.")
        val marker = "ytInitialPlayerResponse = "
        val idx = html.indexOf(marker)
        if (idx != -1) {
            val jsonStr = extractBalancedJson(html, idx + marker.length)
            if (jsonStr != null) {
                val root = runCatching { JSONObject(jsonStr) }.getOrNull()
                val videoDetails = root?.optJSONObject("videoDetails")
                val streamingData = root?.optJSONObject("streamingData")
                val formats = streamingData?.optJSONArray("formats")
                if (formats != null && formats.length() > 0) {
                    val candidates = buildList {
                        for (i in 0 until formats.length()) {
                            val f = formats.getJSONObject(i)
                            val streamUrl = f.optString("url")
                            if (streamUrl.isNotBlank() && f.optString("mimeType").contains("mp4")) {
                                add(f)
                            }
                        }
                    }
                    val targetHeight = when (preferredQuality) {
                        DownloadQuality.ORIGINAL, DownloadQuality.HD_1080 -> 1080
                        DownloadQuality.HD_720 -> 720
                        DownloadQuality.SD_480 -> 480
                    }
                    val chosen = candidates.minByOrNull { kotlin.math.abs(it.optInt("height", 720) - targetHeight) }
                        ?: candidates.firstOrNull()
                    if (chosen != null) {
                        val thumb = videoDetails?.optJSONObject("thumbnail")
                            ?.optJSONArray("thumbnails")
                            ?.let { arr -> if (arr.length() > 0) arr.getJSONObject(arr.length() - 1).optString("url") else null }
                        return ResolvedMedia(
                            sourceUrl = url,
                            directMediaUrl = chosen.getString("url"),
                            thumbnailUrl = thumb,
                            title = videoDetails?.optString("title").orEmpty().ifBlank { "YouTube Video" },
                            author = videoDetails?.optString("author"),
                            platform = SocialPlatform.YOUTUBE,
                            mediaType = MediaType.VIDEO,
                            mimeType = "video/mp4",
                            watermarkFree = watermarkFree,
                            durationSeconds = videoDetails?.optString("lengthSeconds")?.toLongOrNull() ?: 0L,
                            estimatedBytes = chosen.optString("contentLength").toLongOrNull() ?: 0L
                        )
                    }
                }
            }
        }
        return resolveGenericOpenGraph(url, SocialPlatform.YOUTUBE, watermarkFree)
    }

    private fun resolveInstagram(url: String, watermarkFree: Boolean): ResolvedMedia {
        val html = fetchText(url, DESKTOP_UA)
            ?: throw IllegalStateException("Could not load Instagram post.")
        val og = parseHtmlMediaHints(html)
        val videoUrl = og.videoUrl ?: extractRegexUrl(
            html,
            listOf(
                """"video_url"\s*:\s*"([^"]+)"""",
                """"contentUrl"\s*:\s*"([^"]+\.mp4[^"]*)""""
            )
        )
        if (videoUrl != null) {
            return ResolvedMedia(
                sourceUrl = url,
                directMediaUrl = unescapeJsonUrl(videoUrl),
                thumbnailUrl = og.imageUrl?.let(::unescapeJsonUrl),
                title = og.title ?: "Instagram Reel",
                author = og.author,
                platform = SocialPlatform.INSTAGRAM,
                mediaType = MediaType.VIDEO,
                mimeType = "video/mp4",
                watermarkFree = watermarkFree
            )
        }
        val imageUrl = og.imageUrl ?: extractRegexUrl(
            html,
            listOf(""""display_url"\s*:\s*"([^"]+)"""")
        )
        if (imageUrl != null) {
            return ResolvedMedia(
                sourceUrl = url,
                directMediaUrl = unescapeJsonUrl(imageUrl),
                thumbnailUrl = unescapeJsonUrl(imageUrl),
                title = og.title ?: "Instagram Photo",
                author = og.author,
                platform = SocialPlatform.INSTAGRAM,
                mediaType = MediaType.IMAGE,
                mimeType = "image/jpeg",
                watermarkFree = watermarkFree
            )
        }
        throw IllegalStateException("Instagram media is private or requires login verification.")
    }

    private fun resolvePinterest(url: String, watermarkFree: Boolean): ResolvedMedia {
        val resolvedUrl = resolveRedirectUrl(url)
        val html = fetchText(resolvedUrl, DESKTOP_UA)
            ?: throw IllegalStateException("Could not load Pinterest pin.")
        val og = parseHtmlMediaHints(html)
        val videoUrl = og.videoUrl ?: extractRegexUrl(
            html,
            listOf(""""url"\s*:\s*"(https://v[^"]*\.pinimg\.com/[^"]+\.mp4[^"]*)"""")
        )
        if (videoUrl != null) {
            return ResolvedMedia(
                sourceUrl = url,
                directMediaUrl = unescapeJsonUrl(videoUrl),
                thumbnailUrl = og.imageUrl?.let(::unescapeJsonUrl),
                title = og.title ?: "Pinterest Video",
                author = og.author,
                platform = SocialPlatform.PINTEREST,
                mediaType = MediaType.VIDEO,
                mimeType = "video/mp4",
                watermarkFree = watermarkFree
            )
        }
        val origImage = extractRegexUrl(
            html,
            listOf(""""(https://i\.pinimg\.com/originals/[^"]+)"""")
        ) ?: og.imageUrl
        if (origImage != null) {
            val upgraded = unescapeJsonUrl(origImage)
                .replace("/236x/", "/originals/")
                .replace("/474x/", "/originals/")
                .replace("/736x/", "/originals/")
            return ResolvedMedia(
                sourceUrl = url,
                directMediaUrl = upgraded,
                thumbnailUrl = upgraded,
                title = og.title ?: "Pinterest Pin",
                author = og.author,
                platform = SocialPlatform.PINTEREST,
                mediaType = MediaType.IMAGE,
                mimeType = "image/jpeg",
                watermarkFree = watermarkFree
            )
        }
        throw IllegalStateException("Could not find downloadable media on this Pinterest link.")
    }

    private fun resolveFacebook(url: String, watermarkFree: Boolean): ResolvedMedia {
        val html = fetchText(url, DESKTOP_UA)
            ?: throw IllegalStateException("Could not load Facebook post.")
        val og = parseHtmlMediaHints(html)
        val videoUrl = extractRegexUrl(
            html,
            listOf(
                """"browser_native_hd_url"\s*:\s*"([^"]+)"""",
                """"playable_url_quality_hd"\s*:\s*"([^"]+)"""",
                """"browser_native_sd_url"\s*:\s*"([^"]+)"""",
                """"playable_url"\s*:\s*"([^"]+)""""
            )
        ) ?: og.videoUrl
        if (videoUrl != null) {
            return ResolvedMedia(
                sourceUrl = url,
                directMediaUrl = unescapeJsonUrl(videoUrl),
                thumbnailUrl = og.imageUrl?.let(::unescapeJsonUrl),
                title = og.title ?: "Facebook Video",
                author = og.author,
                platform = SocialPlatform.FACEBOOK,
                mediaType = MediaType.VIDEO,
                mimeType = "video/mp4",
                watermarkFree = watermarkFree
            )
        }
        if (og.imageUrl != null) {
            val img = unescapeJsonUrl(og.imageUrl)
            return ResolvedMedia(
                sourceUrl = url,
                directMediaUrl = img,
                thumbnailUrl = img,
                title = og.title ?: "Facebook Photo",
                author = og.author,
                platform = SocialPlatform.FACEBOOK,
                mediaType = MediaType.IMAGE,
                mimeType = "image/jpeg",
                watermarkFree = watermarkFree
            )
        }
        throw IllegalStateException("Facebook video is private or restricted.")
    }

    private fun resolveSnapchat(url: String, watermarkFree: Boolean): ResolvedMedia {
        val html = fetchText(url, MOBILE_UA)
            ?: throw IllegalStateException("Could not load Snapchat Spotlight/Story.")
        val og = parseHtmlMediaHints(html)
        val videoUrl = og.videoUrl ?: extractRegexUrl(
            html,
            listOf(
                """"contentUrl"\s*:\s*"([^"]+)"""",
                """(https://cf-st\.sc-cdn\.net/[^"'\s]+\.mp4[^"'\s]*)"""
            )
        )
        if (videoUrl != null) {
            return ResolvedMedia(
                sourceUrl = url,
                directMediaUrl = unescapeJsonUrl(videoUrl),
                thumbnailUrl = og.imageUrl?.let(::unescapeJsonUrl),
                title = og.title ?: "Snapchat Spotlight",
                author = og.author,
                platform = SocialPlatform.SNAPCHAT,
                mediaType = MediaType.VIDEO,
                mimeType = "video/mp4",
                watermarkFree = watermarkFree
            )
        }
        if (og.imageUrl != null) {
            val img = unescapeJsonUrl(og.imageUrl)
            return ResolvedMedia(
                sourceUrl = url,
                directMediaUrl = img,
                thumbnailUrl = img,
                title = og.title ?: "Snapchat Snap",
                author = og.author,
                platform = SocialPlatform.SNAPCHAT,
                mediaType = MediaType.IMAGE,
                mimeType = "image/jpeg",
                watermarkFree = watermarkFree
            )
        }
        throw IllegalStateException("No public Snapchat video or photo stream found.")
    }

    private fun resolveGenericOpenGraph(
        url: String,
        platform: SocialPlatform,
        watermarkFree: Boolean
    ): ResolvedMedia {
        val html = fetchText(url, MOBILE_UA)
            ?: throw IllegalStateException("Failed to fetch URL. Verify your network or link.")
        val og = parseHtmlMediaHints(html)
        if (og.videoUrl != null) {
            return ResolvedMedia(
                sourceUrl = url,
                directMediaUrl = unescapeJsonUrl(og.videoUrl),
                thumbnailUrl = og.imageUrl?.let(::unescapeJsonUrl),
                title = og.title ?: "${platform.displayName} Video",
                author = og.author,
                platform = platform,
                mediaType = MediaType.VIDEO,
                mimeType = "video/mp4",
                watermarkFree = watermarkFree
            )
        }
        if (og.imageUrl != null) {
            val img = unescapeJsonUrl(og.imageUrl)
            return ResolvedMedia(
                sourceUrl = url,
                directMediaUrl = img,
                thumbnailUrl = img,
                title = og.title ?: "${platform.displayName} Photo",
                author = og.author,
                platform = platform,
                mediaType = MediaType.IMAGE,
                mimeType = "image/jpeg",
                watermarkFree = watermarkFree
            )
        }
        throw IllegalStateException(
            "No direct media stream found for this ${platform.displayName} link. Try a public post or direct media URL."
        )
    }

    private fun fetchText(url: String, userAgent: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Accept", "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()
        return runCatching {
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()
            }
        }.getOrNull()
    }

    private fun resolveRedirectUrl(url: String): String {
        val req = Request.Builder().url(url).head().header("User-Agent", MOBILE_UA).build()
        return runCatching {
            client.newCall(req).execute().use { it.request.url.toString() }
        }.getOrDefault(url)
    }

    private data class HtmlMediaHints(
        val videoUrl: String?,
        val imageUrl: String?,
        val title: String?,
        val author: String?
    )

    private fun parseHtmlMediaHints(html: String): HtmlMediaHints {
        val videoMeta = extractMetaContent(html, "og:video:secure_url")
            ?: extractMetaContent(html, "og:video:url")
            ?: extractMetaContent(html, "og:video")
            ?: extractMetaContent(html, "twitter:player:stream")
            ?: extractRegexUrl(html, listOf("""<video[^>]+src=["']([^"']+)["']"""))

        val imageMeta = extractMetaContent(html, "og:image:secure_url")
            ?: extractMetaContent(html, "og:image")
            ?: extractMetaContent(html, "twitter:image")

        val title = extractMetaContent(html, "og:title")
            ?: extractMetaContent(html, "twitter:title")
            ?: extractRegexUrl(html, listOf("""<title>([^<]+)</title>"""))

        val author = extractMetaContent(html, "author")
            ?: extractMetaContent(html, "twitter:creator")

        return HtmlMediaHints(videoMeta, imageMeta, title?.take(100), author)
    }

    private fun extractMetaContent(html: String, propertyOrName: String): String? {
        val escaped = Regex.escape(propertyOrName)
        val p1 = Regex(
            """<meta[^>]+(?:property|name)=["']$escaped["'][^>]+content=["']([^"']+)["']""",
            RegexOption.IGNORE_CASE
        )
        val p2 = Regex(
            """<meta[^>]+content=["']([^"']+)["'][^>]+(?:property|name)=["']$escaped["']""",
            RegexOption.IGNORE_CASE
        )
        return (p1.find(html) ?: p2.find(html))?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
    }

    private fun extractRegexUrl(html: String, patterns: List<String>): String? {
        for (pattern in patterns) {
            val match = Regex(pattern, RegexOption.IGNORE_CASE).find(html)
            val value = match?.groupValues?.getOrNull(1)
            if (!value.isNullOrBlank()) return value
        }
        return null
    }

    private fun extractBalancedJson(source: String, startIndex: Int): String? {
        if (startIndex >= source.length || source[startIndex] != '{') return null
        var depth = 0
        var inString = false
        var escaped = false
        for (i in startIndex until source.length) {
            val c = source[i]
            if (escaped) {
                escaped = false
                continue
            }
            when (c) {
                '\\' -> if (inString) escaped = true
                '"' -> inString = !inString
                '{' -> if (!inString) depth++
                '}' -> if (!inString) {
                    depth--
                    if (depth == 0) return source.substring(startIndex, i + 1)
                }
            }
        }
        return null
    }

    private fun unescapeJsonUrl(raw: String): String {
        return raw
            .replace("\\u0026", "&")
            .replace("\\u002F", "/")
            .replace("\\/", "/")
            .replace("&amp;", "&")
    }

    private fun inferFilenameFromUrl(url: String, fallback: String): String {
        val segment = url.substringBefore("?").substringAfterLast("/").substringBeforeLast(".")
        return segment.takeIf { it.isNotBlank() && it.length > 2 }?.take(60) ?: fallback
    }
}
