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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import com.eldermedia.editor.media.ExportSuccess
import com.eldermedia.editor.media.MediaFileItem
import com.eldermedia.editor.media.MediaProcessor
import com.eldermedia.editor.media.MediaUtils
import com.eldermedia.editor.ui.components.BigActionButton
import com.eldermedia.editor.ui.components.ElderTopBar
import com.eldermedia.editor.ui.components.ExportResultDialog
import com.eldermedia.editor.ui.components.ProcessingDialog
import com.eldermedia.editor.ui.components.StepHeader
import com.eldermedia.editor.ui.theme.BackgroundWarm
import com.eldermedia.editor.ui.theme.GreenAction
import com.eldermedia.editor.ui.theme.PurpleRich
import com.eldermedia.editor.ui.theme.RedDanger
import com.eldermedia.editor.ui.theme.TealDeep
import com.eldermedia.editor.ui.theme.TextSecondary

@Composable
fun MergeScreen(
    isVideo: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val processor = remember { MediaProcessor(context) }
    val selectedFiles = remember { mutableStateListOf<MediaFileItem>() }

    var isProcessing by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    var exportSuccess by remember { mutableStateOf<ExportSuccess?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose { processor.cancel() }
    }

    val multiPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        uris.forEach { uri ->
            selectedFiles.add(MediaUtils.loadMediaFileItem(context, uri))
        }
    }

    val title = if (isVideo) "视频合并" else "音频合并"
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
            StepHeader(stepNumber = 1, title = if (isVideo) "添加要合并的视频（至少2个）" else "添加要合并的音频（至少2个）")
            Spacer(modifier = Modifier.height(8.dp))

            BigActionButton(
                text = if (selectedFiles.isEmpty()) {
                    if (isVideo) "点这里选视频" else "点这里选音频"
                } else {
                    "继续添加文件"
                },
                icon = Icons.Rounded.Add,
                containerColor = if (isVideo) PurpleRich else TealDeep,
                onClick = { multiPicker.launch(mimeFilter) }
            )

            Spacer(modifier = Modifier.height(18.dp))
            StepHeader(stepNumber = 2, title = "确认播放顺序（共 ${selectedFiles.size} 个）")
            Spacer(modifier = Modifier.height(8.dp))

            if (selectedFiles.isEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "还没有选择文件。\n您可以一次选多个，也可以分次点击上面的按钮添加。",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextSecondary,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            } else {
                selectedFiles.forEachIndexed { index, item ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(16.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "第 ${index + 1} 个：${item.name}",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 2
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "时长：${MediaUtils.formatTimeMs(item.durationMs)}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        if (index > 0) {
                                            val moved = selectedFiles.removeAt(index)
                                            selectedFiles.add(index - 1, moved)
                                        }
                                    },
                                    enabled = index > 0,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.ArrowUpward, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("上移", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        if (index < selectedFiles.lastIndex) {
                                            val moved = selectedFiles.removeAt(index)
                                            selectedFiles.add(index + 1, moved)
                                        }
                                    },
                                    enabled = index < selectedFiles.lastIndex,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.ArrowDownward, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("下移", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = { selectedFiles.removeAt(index) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = null,
                                        tint = RedDanger
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        "删除",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = RedDanger
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
            StepHeader(stepNumber = 3, title = "合成并保存")
            Spacer(modifier = Modifier.height(8.dp))

            BigActionButton(
                text = if (selectedFiles.size < 2) "请至少选 2 个文件" else "开始合并并保存",
                icon = Icons.Rounded.MergeType,
                containerColor = GreenAction,
                enabled = selectedFiles.size >= 2,
                onClick = {
                    val uris = selectedFiles.map { it.uri }
                    isProcessing = true
                    progress = 0
                    if (isVideo) {
                        processor.mergeVideos(
                            uris = uris,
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
                        processor.mergeAudios(
                            uris = uris,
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
