package com.eldermedia.editor.media

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import java.io.File

data class ExportSuccess(
    val savedUri: Uri,
    val fileName: String,
    val folderHint: String
)

@OptIn(UnstableApi::class)
class MediaProcessor(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeTransformer: Transformer? = null
    private var progressRunnable: Runnable? = null

    fun cancel() {
        stopProgressPolling()
        mainHandler.post {
            activeTransformer?.cancel()
            activeTransformer = null
        }
    }

    fun trimAudio(
        uri: Uri,
        startMs: Long,
        endMs: Long,
        onProgress: (Int) -> Unit,
        onSuccess: (ExportSuccess) -> Unit,
        onError: (String) -> Unit
    ) {
        val clipped = buildClippedMediaItem(uri, startMs, endMs)
        val edited = EditedMediaItem.Builder(clipped)
            .setRemoveVideo(true)
            .build()
        val fileName = MediaUtils.generateOutputName("音频裁剪", "m4a")
        runSingleItem(
            editedMediaItem = edited,
            isVideo = false,
            fileName = fileName,
            onProgress = onProgress,
            onSuccess = onSuccess,
            onError = onError
        )
    }

    fun mergeAudios(
        uris: List<Uri>,
        onProgress: (Int) -> Unit,
        onSuccess: (ExportSuccess) -> Unit,
        onError: (String) -> Unit
    ) {
        val editedItems = uris.map { uri ->
            EditedMediaItem.Builder(MediaItem.fromUri(uri))
                .setRemoveVideo(true)
                .build()
        }
        val sequence = EditedMediaItemSequence(editedItems)
        val composition = Composition.Builder(sequence).build()
        val fileName = MediaUtils.generateOutputName("音频合并", "m4a")
        runComposition(
            composition = composition,
            isVideo = false,
            fileName = fileName,
            onProgress = onProgress,
            onSuccess = onSuccess,
            onError = onError
        )
    }

    fun trimVideo(
        uri: Uri,
        startMs: Long,
        endMs: Long,
        onProgress: (Int) -> Unit,
        onSuccess: (ExportSuccess) -> Unit,
        onError: (String) -> Unit
    ) {
        val clipped = buildClippedMediaItem(uri, startMs, endMs)
        val edited = EditedMediaItem.Builder(clipped).build()
        val fileName = MediaUtils.generateOutputName("视频裁剪", "mp4")
        runSingleItem(
            editedMediaItem = edited,
            isVideo = true,
            fileName = fileName,
            onProgress = onProgress,
            onSuccess = onSuccess,
            onError = onError
        )
    }

    fun mergeVideos(
        uris: List<Uri>,
        onProgress: (Int) -> Unit,
        onSuccess: (ExportSuccess) -> Unit,
        onError: (String) -> Unit
    ) {
        val editedItems = uris.map { uri ->
            EditedMediaItem.Builder(MediaItem.fromUri(uri)).build()
        }
        val sequence = EditedMediaItemSequence(editedItems)
        val composition = Composition.Builder(sequence).build()
        val fileName = MediaUtils.generateOutputName("视频合并", "mp4")
        runComposition(
            composition = composition,
            isVideo = true,
            fileName = fileName,
            onProgress = onProgress,
            onSuccess = onSuccess,
            onError = onError
        )
    }

    fun extractAudioFromVideo(
        uri: Uri,
        onProgress: (Int) -> Unit,
        onSuccess: (ExportSuccess) -> Unit,
        onError: (String) -> Unit
    ) {
        val edited = EditedMediaItem.Builder(MediaItem.fromUri(uri))
            .setRemoveVideo(true)
            .build()
        val fileName = MediaUtils.generateOutputName("提取音频", "m4a")
        runSingleItem(
            editedMediaItem = edited,
            isVideo = false,
            fileName = fileName,
            onProgress = onProgress,
            onSuccess = onSuccess,
            onError = onError
        )
    }

    private fun buildClippedMediaItem(uri: Uri, startMs: Long, endMs: Long): MediaItem {
        val safeStart = startMs.coerceAtLeast(0L)
        val safeEnd = endMs.coerceAtLeast(safeStart + 500L)
        val clipping = MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(safeStart)
            .setEndPositionMs(safeEnd)
            .build()
        return MediaItem.Builder()
            .setUri(uri)
            .setClippingConfiguration(clipping)
            .build()
    }

    private fun createTempOutputFile(fileName: String): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        return File(dir, fileName).apply {
            if (exists()) delete()
        }
    }

    private fun runSingleItem(
        editedMediaItem: EditedMediaItem,
        isVideo: Boolean,
        fileName: String,
        onProgress: (Int) -> Unit,
        onSuccess: (ExportSuccess) -> Unit,
        onError: (String) -> Unit
    ) {
        executeTransformer(
            isVideo = isVideo,
            fileName = fileName,
            onProgress = onProgress,
            onSuccess = onSuccess,
            onError = onError
        ) { transformer, outputPath ->
            transformer.start(editedMediaItem, outputPath)
        }
    }

    private fun runComposition(
        composition: Composition,
        isVideo: Boolean,
        fileName: String,
        onProgress: (Int) -> Unit,
        onSuccess: (ExportSuccess) -> Unit,
        onError: (String) -> Unit
    ) {
        executeTransformer(
            isVideo = isVideo,
            fileName = fileName,
            onProgress = onProgress,
            onSuccess = onSuccess,
            onError = onError
        ) { transformer, outputPath ->
            transformer.start(composition, outputPath)
        }
    }

    private fun executeTransformer(
        isVideo: Boolean,
        fileName: String,
        onProgress: (Int) -> Unit,
        onSuccess: (ExportSuccess) -> Unit,
        onError: (String) -> Unit,
        starter: (Transformer, String) -> Unit
    ) {
        mainHandler.post {
            val tempFile = createTempOutputFile(fileName)
            val builder = Transformer.Builder(context)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
            if (isVideo) {
                builder.setVideoMimeType(MimeTypes.VIDEO_H264)
            }

            val transformer = builder.addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    stopProgressPolling()
                    activeTransformer = null
                    onProgress(100)
                    Thread {
                        val savedUri = MediaUtils.saveToMediaStore(
                            context = context,
                            tempFile = tempFile,
                            isVideo = isVideo,
                            displayName = fileName
                        )
                        tempFile.delete()
                        mainHandler.post {
                            if (savedUri != null) {
                                val folderHint = if (isVideo) {
                                    "手机相册 / Movies / 简剪助手"
                                } else {
                                    "音乐文件夹 / Music / 简剪助手"
                                }
                                onSuccess(ExportSuccess(savedUri, fileName, folderHint))
                            } else {
                                onError("保存文件失败，请检查手机存储空间或权限")
                            }
                        }
                    }.start()
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    stopProgressPolling()
                    activeTransformer = null
                    tempFile.delete()
                    onError("处理失败：${exportException.localizedMessage ?: "不支持的文件格式"}")
                }
            }).build()

            activeTransformer = transformer
            starter(transformer, tempFile.absolutePath)
            startProgressPolling(transformer, onProgress)
        }
    }

    private fun startProgressPolling(transformer: Transformer, onProgress: (Int) -> Unit) {
        stopProgressPolling()
        val holder = ProgressHolder()
        val runnable = object : Runnable {
            override fun run() {
                val state = transformer.getProgress(holder)
                if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                    onProgress(holder.progress.coerceIn(0, 99))
                }
                mainHandler.postDelayed(this, 200L)
            }
        }
        progressRunnable = runnable
        mainHandler.postDelayed(runnable, 200L)
    }

    private fun stopProgressPolling() {
        progressRunnable?.let { mainHandler.removeCallbacks(it) }
        progressRunnable = null
    }
}
