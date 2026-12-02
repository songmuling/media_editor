package com.eldermedia.editor.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.eldermedia.editor.ui.theme.OrangeWarm
import kotlinx.coroutines.delay

@Composable
fun TrimScreen(
    isVideo: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val processor = remember { MediaProcessor(context) }
    val player = remember { ExoPlayer.Builder(context).build() }

    var selectedFile by remember { mutableStateOf<MediaFileItem?>(null) }
    var startMs by remember { mutableLongStateOf(0L) }
    var endMs by remember { mutableLongStateOf(0L) }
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
            startMs = 0L
            endMs = item.durationMs.coerceAtLeast(1000L)
            currentPosMs = 0L
            player.setMediaItem(MediaItem.fromUri(uri))
            player.prepare()
        }
    }

    val title = if (isVideo) "视频裁剪" else "音频裁剪"
    val mimeFilter = if (isVideo) arrayOf("video/*") else arrayOf("audio/*")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundWarm)
    ) {
        ElderTopBar(title = title, onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(18.dp)
        ) {
            StepHeader(stepNumber = 1, title = if (isVideo) "选择要裁剪的视频" else "选择要裁剪的音频")
            Spacer(modifier = Modifier.height(8.dp))

            BigActionButton(
                text = if (selectedFile == null) {
                    if (isVideo) "点这里选视频" else "点这里选音频"
                } else {
                    "换一个文件"
                },
                icon = Icons.Rounded.FolderOpen,
                containerColor = if (isVideo) OrangeWarm else BluePrimary,
                onClick = { picker.launch(mimeFilter) }
            )

            selectedFile?.let { file ->
                Spacer(modifier = Modifier.height(16.dp))
                MediaPreviewCard(
                    player = player,
                    isVideo = isVideo,
                    fileName = file.name,
                    isPlaying = isPlaying,
                    currentPosMs = currentPosMs,
                    durationMs = file.durationMs,
                    onTogglePlay = {
                        if (player.isPlaying) {
                            player.pause()
                        } else {
                            if (player.currentPosition >= file.durationMs - 200) {
                                player.seekTo(startMs)
                            }
                            player.play()
                        }
                    }
                )

                Spacer(modifier = Modifier.height(18.dp))
                StepHeader(stepNumber = 2, title = "设置保留的时间段")
                Spacer(modifier = Modifier.height(8.dp))

                val maxDuration = file.durationMs.coerceAtLeast(1000L).toFloat()
                var sliderStart by remember(file.uri) { mutableFloatStateOf(0f) }
                var sliderEnd by remember(file.uri) { mutableFloatStateOf(maxDuration) }

                LaunchedEffect(startMs, endMs) {
                    sliderStart = startMs.toFloat().coerceIn(0f, maxDuration)
                    sliderEnd = endMs.toFloat().coerceIn(sliderStart, maxDuration)
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(18.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "保留长度：${MediaUtils.formatTimeMs((endMs - startMs).coerceAtLeast(0L))}",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = BluePrimary
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        RangeSlider(
                            value = sliderStart..sliderEnd,
                            onValueChange = { range ->
                                val newStart = range.start.toLong()
                                val newEnd = range.endInclusive.toLong()
                                if (newEnd - newStart >= 1000L) {
                                    startMs = newStart
                                    endMs = newEnd
                                }
                            },
                            valueRange = 0f..maxDuration
                        )

                        Spacer(modifier = Modifier.height(10.dp))
                        TimeAdjustBlock(
                            label = "开始时间：${MediaUtils.formatTimeMs(startMs)}",
                            onDelta = { delta ->
                                val next = (startMs + delta).coerceIn(0L, (endMs - 1000L).coerceAtLeast(0L))
                                startMs = next
                                player.seekTo(next)
                                currentPosMs = next
                            },
                            onSetCurrent = {
                                val pos = player.currentPosition.coerceIn(0L, (endMs - 1000L).coerceAtLeast(0L))
                                startMs = pos
                            }
                        )

                        Spacer(modifier = Modifier.height(14.dp))
                        TimeAdjustBlock(
                            label = "结束时间：${MediaUtils.formatTimeMs(endMs)}",
                            onDelta = { delta ->
                                val next = (endMs + delta).coerceIn((startMs + 1000L).coerceAtMost(file.durationMs), file.durationMs)
                                endMs = next
                                player.seekTo((next - 2000L).coerceAtLeast(startMs))
                                currentPosMs = player.currentPosition
                            },
                            onSetCurrent = {
                                val pos = player.currentPosition.coerceIn((startMs + 1000L).coerceAtMost(file.durationMs), file.durationMs)
                                endMs = pos
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))
                StepHeader(stepNumber = 3, title = "保存裁剪结果")
                Spacer(modifier = Modifier.height(8.dp))

                BigActionButton(
                    text = "开始裁剪并保存",
                    icon = Icons.Rounded.ContentCut,
                    containerColor = GreenAction,
                    onClick = {
                        player.pause()
                        isProcessing = true
                        progress = 0
                        if (isVideo) {
                            processor.trimVideo(
                                uri = file.uri,
                                startMs = startMs,
                                endMs = endMs,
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
                        } else {
                            processor.trimAudio(
                                uri = file.uri,
                                startMs = startMs,
                                endMs = endMs,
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
                    }
                )
                Spacer(modifier = Modifier.height(24.dp))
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
            isVideo = isVideo,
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

@Composable
private fun TimeAdjustBlock(
    label: String,
    onDelta: (Long) -> Unit,
    onSetCurrent: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium
            )
            OutlinedButton(
                onClick = onSetCurrent,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("设为当前位置", fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val deltas = listOf(-5000L to "-5秒", -1000L to "-1秒", 1000L to "+1秒", 5000L to "+5秒")
            deltas.forEach { (ms, text) ->
                OutlinedButton(
                    onClick = { onDelta(ms) },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
