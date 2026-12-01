package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.media.VideoMetadataHelper
import com.example.media.VideoUpscaleManager
import com.example.model.BitratePreset
import com.example.model.ConversionStage
import com.example.model.LocalizedCopy
import com.example.model.MasteringPreset
import com.example.model.ProcessingSpeedMode
import com.example.model.ResolutionTarget
import com.example.model.VideoCodecOption
import com.example.ui.PlayingVideoPayload
import com.example.ui.StudioUiState
import com.example.ui.components.VideoPlayerBox

@Composable
fun StudioScreen(
    uiState: StudioUiState,
    copy: LocalizedCopy,
    upscaleManager: VideoUpscaleManager,
    onPickFromGallery: () -> Unit,
    onBrowseFiles: () -> Unit,
    onToggleEnhancedPreview: (Boolean) -> Unit,
    onSelectResolution: (ResolutionTarget) -> Unit,
    onSelectSpeedMode: (ProcessingSpeedMode) -> Unit,
    onApplyPreset: (MasteringPreset) -> Unit,
    onBgCleanChange: (Float) -> Unit,
    onColorRestoreChange: (Float) -> Unit,
    onSharpnessChange: (Float) -> Unit,
    onContrastChange: (Float) -> Unit,
    onSaturationChange: (Float) -> Unit,
    onBrightnessChange: (Float) -> Unit,
    onSelectCodec: (VideoCodecOption) -> Unit,
    onSelectBitrate: (BitratePreset) -> Unit,
    onKeepAudioChange: (Boolean) -> Unit,
    onAutoDownloadChange: (Boolean) -> Unit,
    onStartConversion: () -> Unit,
    onCancelConversion: () -> Unit,
    onRetryConversion: () -> Unit,
    onConvertAnother: () -> Unit,
    onPlayOutput: (PlayingVideoPayload) -> Unit,
    onDownloadOutput: (Uri, String) -> Unit,
    onSaveAsFolder: (Uri, String) -> Unit,
    onShareUri: (Uri) -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        val isWideTwoPane = maxWidth >= 840.dp && uiState.sourceVideo != null &&
            uiState.stage is ConversionStage.Ready

        if (isWideTwoPane) {
            val source = uiState.sourceVideo!!
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.Top
            ) {
                SourcePreviewPane(
                    uiState = uiState,
                    copy = copy,
                    upscaleManager = upscaleManager,
                    onPickFromGallery = onPickFromGallery,
                    onToggleEnhancedPreview = onToggleEnhancedPreview,
                    modifier = Modifier.weight(1f)
                )
                StudioControlsSection(
                    source = source,
                    config = uiState.config,
                    copy = copy,
                    onSelectResolution = onSelectResolution,
                    onSelectSpeedMode = onSelectSpeedMode,
                    onApplyPreset = onApplyPreset,
                    onBgCleanChange = onBgCleanChange,
                    onColorRestoreChange = onColorRestoreChange,
                    onSharpnessChange = onSharpnessChange,
                    onContrastChange = onContrastChange,
                    onSaturationChange = onSaturationChange,
                    onBrightnessChange = onBrightnessChange,
                    onSelectCodec = onSelectCodec,
                    onSelectBitrate = onSelectBitrate,
                    onKeepAudioChange = onKeepAudioChange,
                    onAutoDownloadChange = onAutoDownloadChange,
                    onStartConversion = onStartConversion,
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 620.dp)
                ) {
                    when (val stage = uiState.stage) {
                        is ConversionStage.Idle -> {
                            HeroPickerCard(
                                copy = copy,
                                onPickFromGallery = onPickFromGallery,
                                onBrowseFiles = onBrowseFiles
                            )
                        }

                        is ConversionStage.Inspecting -> {
                            InspectingVideoCard(copy = copy)
                        }

                        is ConversionStage.Ready -> {
                            val source = uiState.sourceVideo
                            if (source != null) {
                                SourcePreviewPane(
                                    uiState = uiState,
                                    copy = copy,
                                    upscaleManager = upscaleManager,
                                    onPickFromGallery = onPickFromGallery,
                                    onToggleEnhancedPreview = onToggleEnhancedPreview
                                )
                                StudioControlsSection(
                                    source = source,
                                    config = uiState.config,
                                    copy = copy,
                                    onSelectResolution = onSelectResolution,
                                    onSelectSpeedMode = onSelectSpeedMode,
                                    onApplyPreset = onApplyPreset,
                                    onBgCleanChange = onBgCleanChange,
                                    onColorRestoreChange = onColorRestoreChange,
                                    onSharpnessChange = onSharpnessChange,
                                    onContrastChange = onContrastChange,
                                    onSaturationChange = onSaturationChange,
                                    onBrightnessChange = onBrightnessChange,
                                    onSelectCodec = onSelectCodec,
                                    onSelectBitrate = onSelectBitrate,
                                    onKeepAudioChange = onKeepAudioChange,
                                    onAutoDownloadChange = onAutoDownloadChange,
                                    onStartConversion = onStartConversion
                                )
                            } else {
                                HeroPickerCard(
                                    copy = copy,
                                    onPickFromGallery = onPickFromGallery,
                                    onBrowseFiles = onBrowseFiles
                                )
                            }
                        }

                        is ConversionStage.Converting -> {
                            ConvertingProgressCard(
                                stage = stage,
                                copy = copy,
                                onCancel = onCancelConversion
                            )
                        }

                        is ConversionStage.Completed -> {
                            val isDownloaded = uiState.downloadedUris.contains(stage.result.outputUri.toString())
                            CompletedResultCard(
                                result = stage.result,
                                isDownloaded = isDownloaded,
                                copy = copy,
                                onPlay4k = {
                                    onPlayOutput(
                                        PlayingVideoPayload(
                                            uri = stage.result.outputUri,
                                            title = stage.result.fileName,
                                            resolutionLabel = "${stage.result.outputWidth}×${stage.result.outputHeight} 4K",
                                            codecLabel = stage.result.codecLabel
                                        )
                                    )
                                },
                                onDownload = {
                                    onDownloadOutput(stage.result.outputUri, stage.result.fileName)
                                },
                                onSaveAsFolder = {
                                    onSaveAsFolder(stage.result.outputUri, stage.result.fileName)
                                },
                                onShare = { onShareUri(stage.result.outputUri) },
                                onConvertAnother = onConvertAnother
                            )
                        }

                        is ConversionStage.Failed -> {
                            FailedConversionCard(
                                message = stage.message,
                                copy = copy,
                                onRetry = onRetryConversion,
                                onPickNew = onPickFromGallery
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun SourcePreviewPane(
    uiState: StudioUiState,
    copy: LocalizedCopy,
    upscaleManager: VideoUpscaleManager,
    onPickFromGallery: () -> Unit,
    onToggleEnhancedPreview: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val source = uiState.sourceVideo ?: return
    val cfg = uiState.config
    val effectsSignature = "${cfg.sharpness}_${cfg.bgClean}_${cfg.colorRestore}_${cfg.contrast}_${cfg.saturation}_${cfg.brightness}"
    val previewEffects = remember(effectsSignature) {
        upscaleManager.buildPreviewEffects(cfg)
    }
    val aspectRatio = if (source.effectiveHeight > 0) {
        source.effectiveWidth.toFloat() / source.effectiveHeight.toFloat()
    } else {
        16f / 9f
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        VideoPlayerBox(
            videoUri = source.uri,
            durationMs = source.durationMs,
            aspectRatio = aspectRatio,
            previewEffects = previewEffects,
            effectsSignature = effectsSignature,
            showEnhanced = uiState.showEnhancedPreview,
            originalLabel = copy.previewOriginal,
            enhancedLabel = copy.preview4kFilter,
            onToggleEnhanced = onToggleEnhancedPreview
        )

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Text(
                        text = source.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val fpsText = source.frameRate?.let { "${it.toInt()} fps • " } ?: ""
                    Text(
                        text = "${source.effectiveWidth}×${source.effectiveHeight} • $fpsText${
                            VideoMetadataHelper.formatFileSize(source.fileSizeBytes)
                        }",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                TextButton(
                    onClick = onPickFromGallery,
                    modifier = Modifier.testTag("change_video_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.SwapHoriz,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = copy.changeVideo,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                }
            }
        }
    }
}
