package com.example.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.AppLanguage
import com.example.model.AppStrings
import com.example.model.ConversionStage
import com.example.model.MainTab
import com.example.ui.components.FullscreenPlayerDialog
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.StudioScreen

@Composable
fun Ultra4KApp(
    viewModel: StudioViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val historyVideos by viewModel.historyVideos.collectAsStateWithLifecycle()
    val copy = AppStrings.forLanguage(uiState.language)
    val snackbarHostState = remember { SnackbarHostState() }

    // Zero-permission Photo Picker for videos (Play Policy compliant)
    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.onVideoSelected(uri)
        }
    }

    // SAF Document picker for large videos in Downloads/Drive/SD card
    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            viewModel.onVideoSelected(uri)
        }
    }

    // SAF CreateDocument launcher for "Save to Folder..."
    val saveAsDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("video/mp4")
    ) { destinationUri ->
        viewModel.completeSaveAs(destinationUri)
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    BackHandler(
        enabled = uiState.activeTab == MainTab.LIBRARY ||
            uiState.stage is ConversionStage.Completed ||
            uiState.stage is ConversionStage.Failed
    ) {
        when {
            uiState.activeTab == MainTab.LIBRARY -> viewModel.selectTab(MainTab.STUDIO)
            uiState.stage is ConversionStage.Completed ||
                uiState.stage is ConversionStage.Failed -> viewModel.resetToReady()
        }
    }

    val launchGalleryPicker = {
        videoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
        )
    }

    val launchDocumentPicker = {
        documentPickerLauncher.launch(arrayOf("video/*"))
    }

    val startConversionAction = {
        viewModel.start4KConversion()
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 700.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                Ultra4KTopBar(
                    language = uiState.language,
                    onToggleLanguage = viewModel::toggleLanguage
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        windowInsets = WindowInsets.navigationBars,
                        tonalElevation = 0.dp,
                        modifier = Modifier.border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
                        )
                    ) {
                        NavigationBarItem(
                            selected = uiState.activeTab == MainTab.STUDIO,
                            onClick = { viewModel.selectTab(MainTab.STUDIO) },
                            icon = {
                                Icon(
                                    imageVector = if (uiState.activeTab == MainTab.STUDIO) {
                                        Icons.Filled.AutoAwesome
                                    } else {
                                        Icons.Outlined.AutoAwesome
                                    },
                                    contentDescription = copy.studioTab
                                )
                            },
                            label = {
                                Text(
                                    text = copy.studioTab,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                            ),
                            modifier = Modifier.testTag("nav_studio_tab")
                        )

                        NavigationBarItem(
                            selected = uiState.activeTab == MainTab.LIBRARY,
                            onClick = { viewModel.selectTab(MainTab.LIBRARY) },
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (historyVideos.isNotEmpty()) {
                                            Badge(
                                                containerColor = MaterialTheme.colorScheme.secondary,
                                                contentColor = MaterialTheme.colorScheme.onSecondary
                                            ) {
                                                Text("${historyVideos.size}")
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (uiState.activeTab == MainTab.LIBRARY) {
                                            Icons.Filled.VideoLibrary
                                        } else {
                                            Icons.Outlined.VideoLibrary
                                        },
                                        contentDescription = copy.libraryTab
                                    )
                                }
                            },
                            label = {
                                Text(
                                    text = copy.libraryTab,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                            ),
                            modifier = Modifier.testTag("nav_library_tab")
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        NavigationRailItem(
                            selected = uiState.activeTab == MainTab.STUDIO,
                            onClick = { viewModel.selectTab(MainTab.STUDIO) },
                            icon = {
                                Icon(
                                    imageVector = if (uiState.activeTab == MainTab.STUDIO) {
                                        Icons.Filled.AutoAwesome
                                    } else {
                                        Icons.Outlined.AutoAwesome
                                    },
                                    contentDescription = copy.studioTab
                                )
                            },
                            label = { Text(copy.studioTab) },
                            modifier = Modifier.testTag("rail_studio_tab")
                        )
                        NavigationRailItem(
                            selected = uiState.activeTab == MainTab.LIBRARY,
                            onClick = { viewModel.selectTab(MainTab.LIBRARY) },
                            icon = {
                                Icon(
                                    imageVector = if (uiState.activeTab == MainTab.LIBRARY) {
                                        Icons.Filled.VideoLibrary
                                    } else {
                                        Icons.Outlined.VideoLibrary
                                    },
                                    contentDescription = copy.libraryTab
                                )
                            },
                            label = { Text(copy.libraryTab) },
                            modifier = Modifier.testTag("rail_library_tab")
                        )
                    }
                }

                when (uiState.activeTab) {
                    MainTab.STUDIO -> {
                        StudioScreen(
                            uiState = uiState,
                            copy = copy,
                            upscaleManager = viewModel.upscaleManager,
                            onPickFromGallery = launchGalleryPicker,
                            onBrowseFiles = launchDocumentPicker,
                            onToggleEnhancedPreview = viewModel::togglePreviewMode,
                            onSelectResolution = viewModel::setTargetResolution,
                            onSelectSpeedMode = viewModel::setSpeedMode,
                            onApplyPreset = viewModel::applyMasteringPreset,
                            onBgCleanChange = viewModel::updateBgClean,
                            onColorRestoreChange = viewModel::updateColorRestore,
                            onSharpnessChange = viewModel::updateSharpness,
                            onContrastChange = viewModel::updateContrast,
                            onSaturationChange = viewModel::updateSaturation,
                            onBrightnessChange = viewModel::updateBrightness,
                            onSelectCodec = viewModel::setCodec,
                            onSelectBitrate = viewModel::setBitrate,
                            onKeepAudioChange = viewModel::setKeepAudio,
                            onAutoDownloadChange = viewModel::setAutoDownload,
                            onStartConversion = startConversionAction,
                            onCancelConversion = {
                                viewModel.cancelConversion(copy.conversionCancelledMsg)
                            },
                            onRetryConversion = startConversionAction,
                            onConvertAnother = {
                                viewModel.clearSourceVideo()
                                launchGalleryPicker()
                            },
                            onPlayOutput = viewModel::openPlayer,
                            onDownloadOutput = viewModel::downloadVideo,
                            onSaveAsFolder = { uri, fileName ->
                                viewModel.prepareSaveAs(uri)
                                saveAsDocumentLauncher.launch(fileName)
                            },
                            onShareUri = { uri -> shareVideoUri(context, uri) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    MainTab.LIBRARY -> {
                        LibraryScreen(
                            videos = historyVideos,
                            downloadedUris = uiState.downloadedUris,
                            copy = copy,
                            onPlayVideo = viewModel::openPlayer,
                            onDownloadVideo = viewModel::downloadVideo,
                            onShareVideo = { uri -> shareVideoUri(context, uri) },
                            onDeleteVideo = viewModel::deleteHistoryItem,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }

    uiState.playingVideo?.let { payload ->
        FullscreenPlayerDialog(
            payload = payload,
            onShare = { shareVideoUri(context, payload.uri) },
            onDismiss = viewModel::closePlayer
        )
    }
}

@Composable
private fun Ultra4KTopBar(
    language: AppLanguage,
    onToggleLanguage: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                            RoundedCornerShape(10.dp)
                        )
                ) {
                    Text(
                        text = "4K",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = "Ultra4K",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = "TURBO",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(50))
                    .clickable(onClick = onToggleLanguage)
                    .testTag("language_toggle_button")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Translate,
                        contentDescription = "Switch language",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (language == AppLanguage.BN) "বাংলা / EN" else "EN / বাংলা",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

private fun shareVideoUri(context: Context, uri: Uri) {
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "video/mp4"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(shareIntent, "Share 4K Video"))
}
