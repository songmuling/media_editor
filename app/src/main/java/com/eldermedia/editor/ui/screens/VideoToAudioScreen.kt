package com.eldermedia.editor.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.eldermedia.editor.media.ExportSuccess
import com.eldermedia.editor.media.MediaFileItem
import com.eldermedia.editor.media.MediaProcessor
import com.eldermedia.editor.media.MediaUtils
import com.eldermedia.editor.ui.components.BigActionButton
import com.eldermedia.editor.ui.components.ElderTopBar
import com.eldermedia.editor.ui.components.ExportResultDialog
import com.eldermedia.editor.ui.components.MediaPreviewCard
import com.eldermedia.editor.ui.components.ProcessingDialog
import com.eldermedia.editor.ui.components.StepHeader
import com.eldermedia.editor.ui.theme.BackgroundWarm
import com.eldermedia.editor.ui.theme.BluePrimary
import com.eldermedia.editor.ui.theme.GreenAction
import kotlinx.coroutines.delay

@Composable
fun VideoToAudioScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val processor = remember { MediaProcessor(context) }
    val player = remember { ExoPlayer.Builder(context).build() }

    var selectedFile by remember { mutableStateOf<MediaFileItem?>(null) }
    var currentPosMs by remember { mutableLongStateOf(0L) }
    var isPlaying by remember { mutableStateOf(false) }

    var isProcessing by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    var exportSuccess by remember { mutableStateOf<ExportSuccess?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
        }
        player.addListener(listener)
        onDispose {
            processor.cancel()
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            currentPosMs = player.currentPosition.coerceAtLeast(0L)
            delay(200L)
        }
    }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val item = MediaUtils.loadMediaFileItem(context, uri)
            selectedFile = item
            currentPosMs = 0L
            player.setMediaItem(MediaItem.fromUri(uri))
            player.prepare()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundWarm)
    ) {
        ElderTopBar(title = "视频转音频", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(18.dp)
        ) {
            StepHeader(stepNumber = 1, title = "选择要提取声音的视频")
            Spacer(modifier = Modifier.height(8.dp))

            BigActionButton(
                text = if (selectedFile == null) "点这里选视频" else "换一个视频",
                icon = Icons.Rounded.FolderOpen,
                containerColor = BluePrimary,
                onClick = { picker.launch(arrayOf("video/*")) }
            )

            selectedFile?.let { file ->
                Spacer(modifier = Modifier.height(16.dp))
                MediaPreviewCard(
                    player = player,
                    isVideo = true,
                    fileName = file.name,
                    isPlaying = isPlaying,
                    currentPosMs = currentPosMs,
                    durationMs = file.durationMs,
                    onTogglePlay = {
                        if (player.isPlaying) player.pause() else player.play()
                    }
                )

                Spacer(modifier = Modifier.height(22.dp))
                StepHeader(stepNumber = 2, title = "提取声音并保存")
                Spacer(modifier = Modifier.height(8.dp))

                BigActionButton(
                    text = "一键提取音频",
                    icon = Icons.Rounded.Audiotrack,
                    containerColor = GreenAction,
                    onClick = {
                        player.pause()
                        isProcessing = true
                        progress = 0
                        processor.extractAudioFromVideo(
                            uri = file.uri,
                            onProgress = { progress = it },
                            onSuccess = {
                                isProcessing = false
                                exportSuccess = it
                            },
                            onError = {
                                isProcessing = false
                                errorMessage = it
                            }
                        )
                    }
                )
            }
        }
    }

    if (isProcessing) {
        ProcessingDialog(
            progress = progress,
            onCancel = {
                processor.cancel()
                isProcessing = false
            }
        )
    }

    if (exportSuccess != null || errorMessage != null) {
        ExportResultDialog(
            success = exportSuccess,
            errorMessage = errorMessage,
            isVideo = false,
            onDismiss = {
                exportSuccess = null
                errorMessage = null
            },
            onBackHome = {
                exportSuccess = null
                errorMessage = null
                onBack()
            }
        )
    }
}
