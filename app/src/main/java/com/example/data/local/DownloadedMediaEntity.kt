package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.domain.MediaType
import com.example.domain.SocialPlatform

@Entity(tableName = "downloaded_media")
data class DownloadedMediaEntity(
    @PrimaryKey val id: String,
    val title: String,
    val author: String?,
    val sourceUrl: String,
    val platformName: String,
    val mediaTypeName: String,
    val mimeType: String,
    val playbackUri: String,
    val galleryUri: String?,
    val localFilePath: String?,
    val thumbnailUrl: String?,
    val fileSizeBytes: Long,
    val durationMs: Long,
    val qualityLabel: String,
    val watermarkFree: Boolean,
    val savedToGallery: Boolean,
    val createdAt: Long
) {
    val platform: SocialPlatform
        get() = runCatching { SocialPlatform.valueOf(platformName) }.getOrDefault(SocialPlatform.DIRECT)

    val mediaType: MediaType
        get() = runCatching { MediaType.valueOf(mediaTypeName) }.getOrDefault(MediaType.VIDEO)
}
