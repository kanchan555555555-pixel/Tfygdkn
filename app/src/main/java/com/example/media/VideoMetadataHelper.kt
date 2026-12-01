package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import com.example.model.ResolutionTarget
import com.example.model.SourceVideoInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

object VideoMetadataHelper {

    suspend fun inspectVideo(context: Context, uri: Uri): SourceVideoInfo = withContext(Dispatchers.IO) {
        var displayName = "video_clip.mp4"
        var fileSizeBytes = 0L

        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                if (sizeIdx >= 0) fileSizeBytes = cursor.getLong(sizeIdx)
            }
        }

        val retriever = MediaMetadataRetriever()
        var width = 1280
        var height = 720
        var rotation = 0
        var durationMs = 0L
        var bitrateBps: Int? = null
        var frameRate: Float? = null
        var thumbnail: Bitmap? = null

        try {
            retriever.setDataSource(context, uri)
            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 1280
            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 720
            rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            bitrateBps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                ?.toIntOrNull()
            frameRate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)
                    ?.toFloatOrNull()
            } else {
                null
            }
            if (frameRate == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && durationMs > 0L) {
                val frameCount = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)
                    ?.toLongOrNull()
                if (frameCount != null && frameCount > 0L) {
                    frameRate = (frameCount * 1000f) / durationMs.toFloat()
                }
            }
            thumbnail = retriever.getFrameAtTime(
                (durationMs * 1000L / 4L).coerceAtLeast(0L),
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC
            )
        } finally {
            runCatching { retriever.release() }
        }

        SourceVideoInfo(
            uri = uri,
            displayName = displayName,
            width = width,
            height = height,
            rotationDegrees = rotation,
            durationMs = durationMs,
            fileSizeBytes = fileSizeBytes,
            frameRate = frameRate,
            bitrateBps = bitrateBps,
            thumbnail = thumbnail
        )
    }

    fun computeTargetDimensions(
        sourceWidth: Int,
        sourceHeight: Int,
        target: ResolutionTarget
    ): Pair<Int, Int> {
        val safeW = sourceWidth.coerceAtLeast(2)
        val safeH = sourceHeight.coerceAtLeast(2)
        val targetShort = target.shortSidePx

        val rawW: Int
        val rawH: Int
        if (safeW >= safeH) {
            // Landscape or square: height is short side (e.g. 2160 -> 3840x2160 for 16:9)
            val scale = targetShort.toDouble() / safeH.toDouble()
            rawH = targetShort
            rawW = (safeW * scale).roundToInt()
        } else {
            // Portrait: width is short side (e.g. 2160 -> 2160x3840 for 9:16)
            val scale = targetShort.toDouble() / safeW.toDouble()
            rawW = targetShort
            rawH = (safeH * scale).roundToInt()
        }

        // Hardware video encoders require even (divisible by 2) dimensions
        val evenW = (rawW + 1) and 1.inv()
        val evenH = (rawH + 1) and 1.inv()
        return evenW.coerceAtLeast(2) to evenH.coerceAtLeast(2)
    }

    fun formatDuration(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "—"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            else -> String.format(Locale.US, "%.0f KB", kb)
        }
    }

    fun formatBitrate(bps: Int?): String {
        if (bps == null || bps <= 0) return "—"
        val mbps = bps / 1_000_000.0
        return if (mbps >= 1.0) {
            String.format(Locale.US, "%.1f Mbps", mbps)
        } else {
            String.format(Locale.US, "%d Kbps", bps / 1000)
        }
    }
}
