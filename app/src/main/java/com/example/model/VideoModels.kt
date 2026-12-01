package com.example.model

import android.graphics.Bitmap
import android.net.Uri
import androidx.media3.common.MimeTypes

enum class ResolutionTarget(
    val shortSidePx: Int,
    val label: String,
    val badge: String,
    val standardDims: String
) {
    UHD_4K(2160, "4K UHD", "4K", "3840 × 2160"),
    QHD_2K(1440, "2K QHD", "2K", "2560 × 1440"),
    FHD_1080(1080, "Full HD", "FHD", "1920 × 1080")
}

enum class ProcessingSpeedMode(
    val defaultBitrateBps: Int
) {
    TURBO_FAST(32_000_000),
    BALANCED(45_000_000),
    STUDIO_ULTRA(65_000_000)
}

enum class VideoCodecOption(
    val label: String,
    val shortLabel: String,
    val mimeType: String
) {
    HEVC("H.265 / HEVC", "HEVC", MimeTypes.VIDEO_H265),
    AVC("H.264 / AVC", "H.264", MimeTypes.VIDEO_H264)
}

enum class BitratePreset(
    val bps: Int,
    val label: String
) {
    BALANCED(32_000_000, "32 Mbps"),
    HIGH(45_000_000, "45 Mbps"),
    CINEMA_ULTRA(65_000_000, "65 Mbps")
}

enum class MasteringPreset(
    val sharpness: Float,
    val bgClean: Float,
    val colorRestore: Float,
    val contrast: Float,
    val saturation: Float,
    val brightness: Float
) {
    OLD_VIDEO_RESTORE(
        sharpness = 0.72f,
        bgClean = 0.75f,
        colorRestore = 0.85f,
        contrast = 0.16f,
        saturation = 22f,
        brightness = 0.04f
    ),
    CINEMA_4K(
        sharpness = 0.65f,
        bgClean = 0.45f,
        colorRestore = 0.50f,
        contrast = 0.14f,
        saturation = 14f,
        brightness = 0.02f
    ),
    CRISP_DAYLIGHT(
        sharpness = 0.80f,
        bgClean = 0.55f,
        colorRestore = 0.65f,
        contrast = 0.10f,
        saturation = 18f,
        brightness = 0.05f
    ),
    VIVID_SOCIAL(
        sharpness = 0.70f,
        bgClean = 0.50f,
        colorRestore = 0.75f,
        contrast = 0.20f,
        saturation = 28f,
        brightness = 0.04f
    ),
    NATURAL(
        sharpness = 0.40f,
        bgClean = 0.20f,
        colorRestore = 0.15f,
        contrast = 0.0f,
        saturation = 0f,
        brightness = 0.0f
    ),
    CUSTOM(
        sharpness = 0.5f,
        bgClean = 0.4f,
        colorRestore = 0.4f,
        contrast = 0.0f,
        saturation = 0f,
        brightness = 0.0f
    )
}

data class EnhancementConfig(
    val targetResolution: ResolutionTarget = ResolutionTarget.UHD_4K,
    val speedMode: ProcessingSpeedMode = ProcessingSpeedMode.TURBO_FAST,
    val codec: VideoCodecOption = VideoCodecOption.AVC,
    val bitratePreset: BitratePreset = BitratePreset.BALANCED,
    val activePreset: MasteringPreset = MasteringPreset.OLD_VIDEO_RESTORE,
    val sharpness: Float = MasteringPreset.OLD_VIDEO_RESTORE.sharpness,
    val bgClean: Float = MasteringPreset.OLD_VIDEO_RESTORE.bgClean,
    val colorRestore: Float = MasteringPreset.OLD_VIDEO_RESTORE.colorRestore,
    val contrast: Float = MasteringPreset.OLD_VIDEO_RESTORE.contrast,
    val saturation: Float = MasteringPreset.OLD_VIDEO_RESTORE.saturation,
    val brightness: Float = MasteringPreset.OLD_VIDEO_RESTORE.brightness,
    val keepAudio: Boolean = true,
    val autoDownloadToDownloads: Boolean = true
)

data class SourceVideoInfo(
    val uri: Uri,
    val displayName: String,
    val width: Int,
    val height: Int,
    val rotationDegrees: Int,
    val durationMs: Long,
    val fileSizeBytes: Long,
    val frameRate: Float?,
    val bitrateBps: Int?,
    val thumbnail: Bitmap?
) {
    val effectiveWidth: Int
        get() = if (rotationDegrees == 90 || rotationDegrees == 270) height else width

    val effectiveHeight: Int
        get() = if (rotationDegrees == 90 || rotationDegrees == 270) width else height

    val qualityTag: String
        get() {
            val shortSide = minOf(effectiveWidth, effectiveHeight)
            return when {
                shortSide >= 2100 -> "4K UHD"
                shortSide >= 1400 -> "2K QHD"
                shortSide >= 1000 -> "1080p FHD"
                shortSide >= 700 -> "720p HD"
                shortSide > 0 -> "${shortSide}p SD"
                else -> "SD"
            }
        }
}

data class ConversionResultInfo(
    val outputUri: Uri,
    val downloadedUri: Uri?,
    val fileName: String,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val outputWidth: Int,
    val outputHeight: Int,
    val sourceSizeBytes: Long,
    val outputSizeBytes: Long,
    val durationMs: Long,
    val codecLabel: String,
    val averageBitrateBps: Int,
    val conversionTimeMs: Long
)

sealed interface ConversionStage {
    data object Idle : ConversionStage
    data object Inspecting : ConversionStage
    data object Ready : ConversionStage
    data class Converting(
        val progressPercent: Int,
        val elapsedMs: Long,
        val etaMs: Long?,
        val stageKey: String
    ) : ConversionStage
    data class Completed(val result: ConversionResultInfo) : ConversionStage
    data class Failed(val message: String) : ConversionStage
}

enum class AppLanguage {
    BN, EN
}

enum class MainTab {
    STUDIO, LIBRARY
}
