package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.ConvertedVideoEntity
import com.example.data.VideoHistoryRepository
import com.example.media.VideoMetadataHelper
import com.example.media.VideoUpscaleManager
import com.example.model.AppLanguage
import com.example.model.AppStrings
import com.example.model.BitratePreset
import com.example.model.ConversionStage
import com.example.model.EnhancementConfig
import com.example.model.MainTab
import com.example.model.MasteringPreset
import com.example.model.ProcessingSpeedMode
import com.example.model.ResolutionTarget
import com.example.model.SourceVideoInfo
import com.example.model.VideoCodecOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StudioUiState(
    val activeTab: MainTab = MainTab.STUDIO,
    val language: AppLanguage = AppLanguage.BN,
    val sourceVideo: SourceVideoInfo? = null,
    val config: EnhancementConfig = EnhancementConfig(),
    val stage: ConversionStage = ConversionStage.Idle,
    val showEnhancedPreview: Boolean = true,
    val playingVideo: PlayingVideoPayload? = null,
    val pendingSaveAsSourceUri: Uri? = null,
    val downloadedUris: Set<String> = emptySet(),
    val snackbarMessage: String? = null
)

data class PlayingVideoPayload(
    val uri: Uri,
    val title: String,
    val resolutionLabel: String,
    val codecLabel: String
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getInstance(application)
    private val repository = VideoHistoryRepository(database.convertedVideoDao())
    val upscaleManager = VideoUpscaleManager(application)

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    val historyVideos: StateFlow<List<ConvertedVideoEntity>> = repository.convertedVideos
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    fun selectTab(tab: MainTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun toggleLanguage() {
        _uiState.update { state ->
            val next = if (state.language == AppLanguage.BN) AppLanguage.EN else AppLanguage.BN
            state.copy(language = next)
        }
    }

    fun onVideoSelected(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(stage = ConversionStage.Inspecting) }
            try {
                val info = VideoMetadataHelper.inspectVideo(getApplication(), uri)
                _uiState.update {
                    it.copy(
                        sourceVideo = info,
                        stage = ConversionStage.Ready,
                        showEnhancedPreview = true
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        stage = ConversionStage.Failed(
                            e.localizedMessage ?: "Unable to read selected video."
                        )
                    )
                }
            }
        }
    }

    fun clearSourceVideo() {
        upscaleManager.cancelConversion()
        _uiState.update {
            it.copy(
                sourceVideo = null,
                stage = ConversionStage.Idle
            )
        }
    }

    fun togglePreviewMode(enhanced: Boolean) {
        _uiState.update { it.copy(showEnhancedPreview = enhanced) }
    }

    fun setTargetResolution(target: ResolutionTarget) {
        _uiState.update { it.copy(config = it.config.copy(targetResolution = target)) }
    }

    fun setSpeedMode(mode: ProcessingSpeedMode) {
        val suggestedCodec = when (mode) {
            ProcessingSpeedMode.TURBO_FAST -> VideoCodecOption.AVC
            ProcessingSpeedMode.BALANCED -> _uiState.value.config.codec
            ProcessingSpeedMode.STUDIO_ULTRA -> VideoCodecOption.HEVC
        }
        val suggestedBitrate = when (mode) {
            ProcessingSpeedMode.TURBO_FAST -> BitratePreset.BALANCED
            ProcessingSpeedMode.BALANCED -> BitratePreset.HIGH
            ProcessingSpeedMode.STUDIO_ULTRA -> BitratePreset.CINEMA_ULTRA
        }
        _uiState.update {
            it.copy(
                config = it.config.copy(
                    speedMode = mode,
                    codec = suggestedCodec,
                    bitratePreset = suggestedBitrate
                )
            )
        }
    }

    fun setCodec(codec: VideoCodecOption) {
        _uiState.update { it.copy(config = it.config.copy(codec = codec)) }
    }

    fun setBitrate(preset: BitratePreset) {
        _uiState.update { it.copy(config = it.config.copy(bitratePreset = preset)) }
    }

    fun setKeepAudio(keep: Boolean) {
        _uiState.update { it.copy(config = it.config.copy(keepAudio = keep)) }
    }

    fun setAutoDownload(enabled: Boolean) {
        _uiState.update { it.copy(config = it.config.copy(autoDownloadToDownloads = enabled)) }
    }

    fun applyMasteringPreset(preset: MasteringPreset) {
        _uiState.update {
            it.copy(
                config = it.config.copy(
                    activePreset = preset,
                    sharpness = preset.sharpness,
                    bgClean = preset.bgClean,
                    colorRestore = preset.colorRestore,
                    contrast = preset.contrast,
                    saturation = preset.saturation,
                    brightness = preset.brightness
                )
            )
        }
    }

    fun updateBgClean(value: Float) {
        _uiState.update {
            it.copy(
                config = it.config.copy(
                    activePreset = MasteringPreset.CUSTOM,
                    bgClean = value.coerceIn(0f, 1f)
                )
            )
        }
    }

    fun updateColorRestore(value: Float) {
        _uiState.update {
            it.copy(
                config = it.config.copy(
                    activePreset = MasteringPreset.CUSTOM,
                    colorRestore = value.coerceIn(0f, 1f)
                )
            )
        }
    }

    fun updateSharpness(value: Float) {
        _uiState.update {
            it.copy(
                config = it.config.copy(
                    activePreset = MasteringPreset.CUSTOM,
                    sharpness = value.coerceIn(0f, 1f)
                )
            )
        }
    }

    fun updateContrast(value: Float) {
        _uiState.update {
            it.copy(
                config = it.config.copy(
                    activePreset = MasteringPreset.CUSTOM,
                    contrast = value.coerceIn(-0.25f, 0.35f)
                )
            )
        }
    }

    fun updateSaturation(value: Float) {
        _uiState.update {
            it.copy(
                config = it.config.copy(
                    activePreset = MasteringPreset.CUSTOM,
                    saturation = value.coerceIn(-30f, 45f)
                )
            )
        }
    }

    fun updateBrightness(value: Float) {
        _uiState.update {
            it.copy(
                config = it.config.copy(
                    activePreset = MasteringPreset.CUSTOM,
                    brightness = value.coerceIn(-0.15f, 0.15f)
                )
            )
        }
    }

    fun start4KConversion() {
        val currentState = _uiState.value
        val source = currentState.sourceVideo ?: return
        val config = currentState.config

        _uiState.update {
            it.copy(stage = ConversionStage.Converting(1, 0L, null, "decoding"))
        }

        upscaleManager.startConversion(
            scope = viewModelScope,
            source = source,
            config = config,
            onProgress = { percent, elapsedMs, etaMs, stageKey ->
                _uiState.update {
                    it.copy(stage = ConversionStage.Converting(percent, elapsedMs, etaMs, stageKey))
                }
            },
            onCompleted = { result ->
                viewModelScope.launch {
                    repository.saveConvertedVideo(
                        ConvertedVideoEntity(
                            fileName = result.fileName,
                            outputUri = result.outputUri.toString(),
                            sourceWidth = result.sourceWidth,
                            sourceHeight = result.sourceHeight,
                            outputWidth = result.outputWidth,
                            outputHeight = result.outputHeight,
                            sourceSizeBytes = result.sourceSizeBytes,
                            outputSizeBytes = result.outputSizeBytes,
                            durationMs = result.durationMs,
                            codecLabel = result.codecLabel,
                            averageBitrateBps = result.averageBitrateBps
                        )
                    )
                }
                _uiState.update { state ->
                    val updatedDownloads = if (result.downloadedUri != null) {
                        state.downloadedUris + result.outputUri.toString()
                    } else {
                        state.downloadedUris
                    }
                    state.copy(
                        stage = ConversionStage.Completed(result),
                        downloadedUris = updatedDownloads
                    )
                }
            },
            onError = { errorMsg ->
                _uiState.update { it.copy(stage = ConversionStage.Failed(errorMsg)) }
            }
        )
    }

    fun downloadVideo(sourceUri: Uri, fileName: String) {
        val copy = AppStrings.forLanguage(_uiState.value.language)
        viewModelScope.launch {
            try {
                upscaleManager.downloadToDownloadsFolder(sourceUri, fileName)
                _uiState.update {
                    it.copy(
                        downloadedUris = it.downloadedUris + sourceUri.toString(),
                        snackbarMessage = copy.downloadSuccessMsg
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(snackbarMessage = "${copy.downloadFailedMsg} ${e.localizedMessage.orEmpty()}")
                }
            }
        }
    }

    fun prepareSaveAs(sourceUri: Uri) {
        _uiState.update { it.copy(pendingSaveAsSourceUri = sourceUri) }
    }

    fun completeSaveAs(destinationUri: Uri?) {
        val sourceUri = _uiState.value.pendingSaveAsSourceUri
        _uiState.update { it.copy(pendingSaveAsSourceUri = null) }
        if (sourceUri == null || destinationUri == null) return

        val copy = AppStrings.forLanguage(_uiState.value.language)
        viewModelScope.launch {
            try {
                upscaleManager.copyToCustomUri(sourceUri, destinationUri)
                _uiState.update {
                    it.copy(
                        downloadedUris = it.downloadedUris + sourceUri.toString(),
                        snackbarMessage = copy.downloadSuccessMsg
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(snackbarMessage = "${copy.downloadFailedMsg} ${e.localizedMessage.orEmpty()}")
                }
            }
        }
    }

    fun cancelConversion(cancelledMessage: String) {
        upscaleManager.cancelConversion()
        _uiState.update {
            it.copy(
                stage = if (it.sourceVideo != null) ConversionStage.Ready else ConversionStage.Idle,
                snackbarMessage = cancelledMessage
            )
        }
    }

    fun resetToReady() {
        _uiState.update {
            it.copy(stage = if (it.sourceVideo != null) ConversionStage.Ready else ConversionStage.Idle)
        }
    }

    fun openPlayer(payload: PlayingVideoPayload) {
        _uiState.update { it.copy(playingVideo = payload) }
    }

    fun closePlayer() {
        _uiState.update { it.copy(playingVideo = null) }
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch {
            repository.deleteById(id)
        }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        upscaleManager.cancelConversion()
    }
}
