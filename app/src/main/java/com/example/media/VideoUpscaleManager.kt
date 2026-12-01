package com.example.media

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.example.model.ConversionResultInfo
import com.example.model.EnhancementConfig
import com.example.model.ProcessingSpeedMode
import com.example.model.SourceVideoInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(UnstableApi::class)
class VideoUpscaleManager(private val context: Context) {

    private var activeTransformer: Transformer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var progressRunnable: Runnable? = null
    private var tempOutputFile: File? = null
    private var startDelayJob: Job? = null

    fun buildPreviewEffects(config: EnhancementConfig): List<Effect> {
        val restorer = CinemaRestoreGlEffect(
            sharpness = config.sharpness,
            bgClean = config.bgClean,
            colorRestore = config.colorRestore,
            contrast = config.contrast,
            saturationDelta = config.saturation,
            brightness = config.brightness
        )
        return if (restorer.isNoOp(1920, 1080)) emptyList() else listOf(restorer)
    }

    fun buildExportEffects(
        source: SourceVideoInfo,
        config: EnhancementConfig
    ): Pair<List<Effect>, Pair<Int, Int>> {
        val (targetW, targetH) = VideoMetadataHelper.computeTargetDimensions(
            sourceWidth = source.effectiveWidth,
            sourceHeight = source.effectiveHeight,
            target = config.targetResolution
        )
        val effects = mutableListOf<Effect>()
        // Run color restoration & bilateral denoise at source resolution first (much faster & lower GPU RAM),
        // then scale cleanly to target 4K resolution.
        effects.addAll(buildPreviewEffects(config))
        effects.add(
            Presentation.createForWidthAndHeight(
                targetW,
                targetH,
                Presentation.LAYOUT_SCALE_TO_FIT
            )
        )
        return effects to (targetW to targetH)
    }

    fun startConversion(
        scope: CoroutineScope,
        source: SourceVideoInfo,
        config: EnhancementConfig,
        onProgress: (percent: Int, elapsedMs: Long, etaMs: Long?, stageKey: String) -> Unit,
        onCompleted: (ConversionResultInfo) -> Unit,
        onError: (String) -> Unit
    ) {
        cancelConversion()

        val startTimeMs = System.currentTimeMillis()
        onProgress(1, 0L, null, "decoding")

        startDelayJob = scope.launch(Dispatchers.Main) {
            // Give ExoPlayer preview a brief moment to release its hardware MediaCodec decoder cleanly
            delay(150L)

            try {
                val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
                val tempFile = File(exportDir, "ultra4k_temp_${startTimeMs}.mp4")
                tempOutputFile = tempFile

                val (videoEffects, requestedSize) = buildExportEffects(source, config)
                val inputMediaItem = MediaItem.fromUri(source.uri)
                val editedMediaItem = EditedMediaItem.Builder(inputMediaItem)
                    .setRemoveAudio(!config.keepAudio)
                    .setEffects(Effects(emptyList(), videoEffects))
                    .build()

                val targetBitrateBps = when (config.speedMode) {
                    ProcessingSpeedMode.TURBO_FAST -> config.bitratePreset.bps.coerceAtMost(35_000_000)
                    ProcessingSpeedMode.BALANCED -> config.bitratePreset.bps
                    ProcessingSpeedMode.STUDIO_ULTRA -> maxOf(config.bitratePreset.bps, 55_000_000)
                }

                val encoderFactory = DefaultEncoderFactory.Builder(context)
                    .setEnableFallback(true)
                    .setRequestedVideoEncoderSettings(
                        VideoEncoderSettings.Builder()
                            .setBitrate(targetBitrateBps)
                            .build()
                    )
                    .build()

                val transformerListener = object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        stopProgressPolling()
                        val elapsedMs = System.currentTimeMillis() - startTimeMs
                        onProgress(98, elapsedMs, 1000L, "saving")

                        scope.launch {
                            try {
                                val savedResult = publishToGalleryAndDownloads(
                                    tempFile = tempFile,
                                    source = source,
                                    config = config,
                                    exportResult = exportResult,
                                    requestedSize = requestedSize,
                                    targetBitrateBps = targetBitrateBps,
                                    conversionTimeMs = elapsedMs
                                )
                                activeTransformer = null
                                onCompleted(savedResult)
                            } catch (t: Throwable) {
                                activeTransformer = null
                                cleanupTempFile()
                                onError(t.localizedMessage ?: "Failed to save 4K video.")
                            }
                        }
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        stopProgressPolling()
                        activeTransformer = null
                        cleanupTempFile()
                        onError(
                            exportException.localizedMessage
                                ?: "Hardware encoder could not process this video."
                        )
                    }
                }

                val transformer = Transformer.Builder(context)
                    .setVideoMimeType(config.codec.mimeType)
                    .setEncoderFactory(encoderFactory)
                    .setMaxDelayBetweenMuxerSamplesMs(C.TIME_UNSET)
                    .addListener(transformerListener)
                    .build()

                activeTransformer = transformer
                transformer.start(editedMediaItem, tempFile.absolutePath)

                val progressHolder = ProgressHolder()
                val runnable = object : Runnable {
                    override fun run() {
                        val currentTransformer = activeTransformer ?: return
                        val state = currentTransformer.getProgress(progressHolder)
                        val elapsed = System.currentTimeMillis() - startTimeMs
                        if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                            val pct = progressHolder.progress.coerceIn(1, 96)
                            val etaMs = if (pct >= 4 && elapsed > 1200L) {
                                ((elapsed.toDouble() / pct.toDouble()) * (100 - pct)).toLong()
                            } else {
                                null
                            }
                            val stageKey = when {
                                pct < 12 -> "decoding"
                                pct < 65 -> "upscaling"
                                else -> "encoding"
                            }
                            onProgress(pct, elapsed, etaMs, stageKey)
                        } else if (state == Transformer.PROGRESS_STATE_WAITING_FOR_AVAILABILITY) {
                            onProgress(2, elapsed, null, "decoding")
                        }
                        if (state != Transformer.PROGRESS_STATE_NOT_STARTED) {
                            mainHandler.postDelayed(this, 250L)
                        }
                    }
                }
                progressRunnable = runnable
                mainHandler.postDelayed(runnable, 250L)
            } catch (t: Throwable) {
                stopProgressPolling()
                activeTransformer = null
                cleanupTempFile()
                onError(t.localizedMessage ?: "Could not start 4K conversion.")
            }
        }
    }

    fun cancelConversion() {
        startDelayJob?.cancel()
        startDelayJob = null
        stopProgressPolling()
        runCatching { activeTransformer?.cancel() }
        activeTransformer = null
        cleanupTempFile()
    }

    suspend fun downloadToDownloadsFolder(
        sourceUri: Uri,
        fileName: String
    ): Uri = withContext(Dispatchers.IO) {
        val cleanName = if (fileName.endsWith(".mp4", ignoreCase = true)) fileName else "$fileName.mp4"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, cleanName)
                put(MediaStore.Downloads.MIME_TYPE, "video/mp4")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Ultra4K")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val insertedUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create Downloads entry")

            resolver.openOutputStream(insertedUri)?.use { out ->
                resolver.openInputStream(sourceUri)?.use { input ->
                    input.copyTo(out, bufferSize = 256 * 1024)
                } ?: throw IllegalStateException("Source video stream unavailable")
            } ?: throw IllegalStateException("Could not open Downloads output stream")

            val publish = ContentValues().apply {
                put(MediaStore.Downloads.IS_PENDING, 0)
            }
            resolver.update(insertedUri, publish, null, null)
            insertedUri
        } else {
            @Suppress("DEPRECATION")
            val downloadsDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "Ultra4K"
            ).apply { mkdirs() }
            val destFile = File(downloadsDir, cleanName)
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                destFile.outputStream().use { out ->
                    input.copyTo(out, bufferSize = 256 * 1024)
                }
            } ?: throw IllegalStateException("Source video stream unavailable")

            MediaScannerConnection.scanFile(
                context,
                arrayOf(destFile.absolutePath),
                arrayOf("video/mp4"),
                null
            )
            Uri.fromFile(destFile)
        }
    }

    suspend fun copyToCustomUri(sourceUri: Uri, destinationUri: Uri) = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        resolver.openOutputStream(destinationUri)?.use { out ->
            resolver.openInputStream(sourceUri)?.use { input ->
                input.copyTo(out, bufferSize = 256 * 1024)
            } ?: throw IllegalStateException("Source video unavailable")
        } ?: throw IllegalStateException("Could not write to selected folder")
    }

    private fun stopProgressPolling() {
        progressRunnable?.let { mainHandler.removeCallbacks(it) }
        progressRunnable = null
    }

    private fun cleanupTempFile() {
        runCatching { tempOutputFile?.delete() }
        tempOutputFile = null
    }

    private suspend fun publishToGalleryAndDownloads(
        tempFile: File,
        source: SourceVideoInfo,
        config: EnhancementConfig,
        exportResult: ExportResult,
        requestedSize: Pair<Int, Int>,
        targetBitrateBps: Int,
        conversionTimeMs: Long
    ): ConversionResultInfo = withContext(Dispatchers.IO) {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val baseName = source.displayName.substringBeforeLast('.')
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
            .take(28)
            .ifBlank { "video" }
        val outputFileName = "Ultra4K_${baseName}_$stamp.mp4"

        val finalSizeBytes = tempFile.length().coerceAtLeast(exportResult.fileSizeBytes)
        val outWidth = if (exportResult.width > 0) exportResult.width else requestedSize.first
        val outHeight = if (exportResult.height > 0) exportResult.height else requestedSize.second
        val avgBitrate = if (exportResult.averageVideoBitrate > 0) {
            exportResult.averageVideoBitrate
        } else {
            targetBitrateBps
        }

        val galleryUri: Uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, outputFileName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(
                    MediaStore.Video.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_MOVIES}/Ultra4K"
                )
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val insertedUri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create MediaStore entry")

            resolver.openOutputStream(insertedUri)?.use { out ->
                FileInputStream(tempFile).use { input ->
                    input.copyTo(out, bufferSize = 256 * 1024)
                }
            } ?: throw IllegalStateException("Could not open MediaStore output stream")

            val publishValues = ContentValues().apply {
                put(MediaStore.Video.Media.IS_PENDING, 0)
            }
            resolver.update(insertedUri, publishValues, null, null)
            insertedUri
        } else {
            @Suppress("DEPRECATION")
            val moviesDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                "Ultra4K"
            ).apply { mkdirs() }
            val destFile = File(moviesDir, outputFileName)
            tempFile.copyTo(destFile, overwrite = true)
            MediaScannerConnection.scanFile(
                context,
                arrayOf(destFile.absolutePath),
                arrayOf("video/mp4"),
                null
            )
            Uri.fromFile(destFile)
        }

        var downloadedUri: Uri? = null
        if (config.autoDownloadToDownloads) {
            downloadedUri = runCatching {
                downloadToDownloadsFromTemp(tempFile, outputFileName)
            }.getOrNull()
        }

        cleanupTempFile()

        ConversionResultInfo(
            outputUri = galleryUri,
            downloadedUri = downloadedUri,
            fileName = outputFileName,
            sourceWidth = source.effectiveWidth,
            sourceHeight = source.effectiveHeight,
            outputWidth = outWidth,
            outputHeight = outHeight,
            sourceSizeBytes = source.fileSizeBytes,
            outputSizeBytes = finalSizeBytes,
            durationMs = if (exportResult.durationMs > 0) exportResult.durationMs else source.durationMs,
            codecLabel = config.codec.shortLabel,
            averageBitrateBps = avgBitrate,
            conversionTimeMs = conversionTimeMs
        )
    }

    private fun downloadToDownloadsFromTemp(tempFile: File, outputFileName: String): Uri {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, outputFileName)
                put(MediaStore.Downloads.MIME_TYPE, "video/mp4")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Ultra4K")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val insertedUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create Downloads entry")
            resolver.openOutputStream(insertedUri)?.use { out ->
                FileInputStream(tempFile).use { input ->
                    input.copyTo(out, bufferSize = 256 * 1024)
                }
            }
            val publish = ContentValues().apply {
                put(MediaStore.Downloads.IS_PENDING, 0)
            }
            resolver.update(insertedUri, publish, null, null)
            insertedUri
        } else {
            @Suppress("DEPRECATION")
            val downloadsDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "Ultra4K"
            ).apply { mkdirs() }
            val destFile = File(downloadsDir, outputFileName)
            tempFile.copyTo(destFile, overwrite = true)
            MediaScannerConnection.scanFile(
                context,
                arrayOf(destFile.absolutePath),
                arrayOf("video/mp4"),
                null
            )
            Uri.fromFile(destFile)
        }
    }
}
