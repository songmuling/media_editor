package com.eldermedia.editor.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.naman14.androidlame.AndroidLame
import com.naman14.androidlame.LameBuilder
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteOrder
import kotlin.math.roundToInt

class Mp3AudioEngine(private val context: Context) {

    companion object {
        private const val TARGET_SAMPLE_RATE = 44100
        private const val TARGET_CHANNELS = 2
        private const val MP3_BITRATE_KBPS = 192
    }

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var cancelled = false

    fun cancel() {
        cancelled = true
    }

    fun trimOrExtractToMp3(
        uri: Uri,
        startMs: Long,
        endMs: Long,
        fileName: String,
        onProgress: (Int) -> Unit,
        onSuccess: (ExportSuccess) -> Unit,
        onError: (String) -> Unit
    ) {
        cancelled = false
        Thread {
            val tempFile = createTempFile(fileName)
            try {
                val lame = createLame()
                FileOutputStream(tempFile).use { out ->
                    decodeSegmentToLame(
                        uri = uri,
                        startMs = startMs,
                        endMs = endMs,
                        lame = lame,
                        out = out,
                        onSegmentProgress = { pct -> mainHandler.post { onProgress(pct.coerceIn(0, 99)) } }
                    )
                    if (!cancelled) {
                        val flushBuf = ByteArray(8192)
                        val flushed = lame.flush(flushBuf)
                        if (flushed > 0) out.write(flushBuf, 0, flushed)
                    }
                    lame.close()
                }
                finishExport(tempFile, fileName, onProgress, onSuccess, onError)
            } catch (e: Exception) {
                tempFile.delete()
                if (!cancelled) {
                    mainHandler.post {
                        onError("处理音频失败：${e.localizedMessage ?: "不支持该文件格式"}")
                    }
                }
            }
        }.start()
    }

    fun mergeToMp3(
        uris: List<Uri>,
        fileName: String,
        onProgress: (Int) -> Unit,
        onSuccess: (ExportSuccess) -> Unit,
        onError: (String) -> Unit
    ) {
        cancelled = false
        Thread {
            val tempFile = createTempFile(fileName)
            try {
                val lame = createLame()
                val total = uris.size.coerceAtLeast(1)
                FileOutputStream(tempFile).use { out ->
                    uris.forEachIndexed { index, uri ->
                        if (cancelled) return@forEachIndexed
                        val duration = MediaUtils.getMediaDurationMs(context, uri)
                        decodeSegmentToLame(
                            uri = uri,
                            startMs = 0L,
                            endMs = if (duration > 0L) duration else Long.MAX_VALUE / 2000L,
                            lame = lame,
                            out = out,
                            onSegmentProgress = { segPct ->
                                val overall = ((index * 100 + segPct) / total).coerceIn(0, 99)
                                mainHandler.post { onProgress(overall) }
                            }
                        )
                    }
                    if (!cancelled) {
                        val flushBuf = ByteArray(8192)
                        val flushed = lame.flush(flushBuf)
                        if (flushed > 0) out.write(flushBuf, 0, flushed)
                    }
                    lame.close()
                }
                finishExport(tempFile, fileName, onProgress, onSuccess, onError)
            } catch (e: Exception) {
                tempFile.delete()
                if (!cancelled) {
                    mainHandler.post {
                        onError("合并音频失败：${e.localizedMessage ?: "部分文件格式不兼容"}")
                    }
                }
            }
        }.start()
    }

    private fun createTempFile(fileName: String): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        return File(dir, fileName).apply { if (exists()) delete() }
    }

    private fun createLame(): AndroidLame {
        return LameBuilder()
            .setInSampleRate(TARGET_SAMPLE_RATE)
            .setOutSampleRate(TARGET_SAMPLE_RATE)
            .setOutChannels(TARGET_CHANNELS)
            .setOutBitrate(MP3_BITRATE_KBPS)
            .setQuality(2)
            .build()
    }

    private fun finishExport(
        tempFile: File,
        fileName: String,
        onProgress: (Int) -> Unit,
        onSuccess: (ExportSuccess) -> Unit,
        onError: (String) -> Unit
    ) {
        if (cancelled) {
            tempFile.delete()
            return
        }
        mainHandler.post { onProgress(100) }
        val savedUri = MediaUtils.saveToMediaStore(
            context = context,
            tempFile = tempFile,
            isVideo = false,
            displayName = fileName
        )
        tempFile.delete()
        mainHandler.post {
            if (savedUri != null) {
                onSuccess(ExportSuccess(savedUri, fileName, "音乐文件夹 / Music / 简剪助手"))
            } else {
                onError("保存 MP3 失败，请检查手机存储空间或权限")
            }
        }
    }

    private fun decodeSegmentToLame(
        uri: Uri,
        startMs: Long,
        endMs: Long,
        lame: AndroidLame,
        out: FileOutputStream,
        onSegmentProgress: (Int) -> Unit
    ) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            var audioTrackIndex = -1
            var trackFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    trackFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || trackFormat == null) {
                throw IllegalStateException("该文件中没有找到音轨")
            }

            extractor.selectTrack(audioTrackIndex)
            val mime = trackFormat.getString(MediaFormat.KEY_MIME)!!
            var sampleRate = if (trackFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                trackFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else {
                TARGET_SAMPLE_RATE
            }
            var channels = if (trackFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                trackFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else {
                TARGET_CHANNELS
            }
            val trackDurationUs = if (trackFormat.containsKey(MediaFormat.KEY_DURATION)) {
                trackFormat.getLong(MediaFormat.KEY_DURATION)
            } else {
                0L
            }

            val startUs = startMs.coerceAtLeast(0L) * 1000L
            val endUs = if (endMs > startMs && endMs < Long.MAX_VALUE / 2000L) {
                endMs * 1000L
            } else if (trackDurationUs > 0L) {
                trackDurationUs
            } else {
                Long.MAX_VALUE
            }
            val spanUs = (endUs - startUs).coerceAtLeast(1L)

            if (startUs > 0L) {
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(trackFormat, null, null, 0)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            val mp3Buf = ByteArray(32768)

            while (!outputDone && !cancelled) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)!!
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val pts = extractor.sampleTime
                            codec.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                            extractor.advance()
                            if (pts > endUs) {
                                inputDone = true
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val newFmt = codec.outputFormat
                        if (newFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = newFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (newFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channels = newFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            val pts = bufferInfo.presentationTimeUs
                            if (pts >= startUs && pts <= endUs) {
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                                val rawShorts = ShortArray(shortBuf.remaining())
                                shortBuf.get(rawShorts)

                                val stereoShorts = normalizeToTargetStereo(rawShorts, channels, sampleRate)
                                val frameCount = stereoShorts.size / TARGET_CHANNELS
                                if (frameCount > 0) {
                                    val left = ShortArray(frameCount)
                                    val right = ShortArray(frameCount)
                                    for (i in 0 until frameCount) {
                                        left[i] = stereoShorts[i * 2]
                                        right[i] = stereoShorts[i * 2 + 1]
                                    }
                                    val neededSize = (1.25 * frameCount + 7200).roundToInt()
                                    val encBuf = if (neededSize > mp3Buf.size) ByteArray(neededSize) else mp3Buf
                                    val encoded = lame.encode(left, right, frameCount, encBuf)
                                    if (encoded > 0) {
                                        out.write(encBuf, 0, encoded)
                                    }
                                }

                                if (endUs < Long.MAX_VALUE) {
                                    val pct = (((pts - startUs) * 100L) / spanUs).toInt()
                                    onSegmentProgress(pct)
                                }
                            }
                            if (pts > endUs) {
                                outputDone = true
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }
        } finally {
            try {
                codec?.stop()
                codec?.release()
            } catch (_: Exception) {
            }
            try {
                extractor.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun normalizeToTargetStereo(
        input: ShortArray,
        inChannels: Int,
        inSampleRate: Int
    ): ShortArray {
        val ch = inChannels.coerceAtLeast(1)
        val inFrames = input.size / ch
        if (inFrames == 0) return ShortArray(0)

        // First convert any channel count to stereo
        val stereo = if (ch == 2) {
            input
        } else {
            ShortArray(inFrames * 2).apply {
                for (i in 0 until inFrames) {
                    val sample = input[i * ch]
                    this[i * 2] = sample
                    this[i * 2 + 1] = if (ch > 1) input[i * ch + 1] else sample
                }
            }
        }

        if (inSampleRate == TARGET_SAMPLE_RATE || inSampleRate <= 0) {
            return stereo
        }

        // Linear resampling to 44100Hz so mixed audio/video tracks play at normal speed & pitch
        val outFrames = ((inFrames.toLong() * TARGET_SAMPLE_RATE) / inSampleRate).toInt().coerceAtLeast(1)
        val resampled = ShortArray(outFrames * 2)
        val ratio = inSampleRate.toDouble() / TARGET_SAMPLE_RATE.toDouble()
        for (i in 0 until outFrames) {
            val srcPos = i * ratio
            val idx0 = srcPos.toInt().coerceIn(0, inFrames - 1)
            val idx1 = (idx0 + 1).coerceIn(0, inFrames - 1)
            val frac = srcPos - idx0

            val l0 = stereo[idx0 * 2].toDouble()
            val l1 = stereo[idx1 * 2].toDouble()
            val r0 = stereo[idx0 * 2 + 1].toDouble()
            val r1 = stereo[idx1 * 2 + 1].toDouble()

            resampled[i * 2] = (l0 + (l1 - l0) * frac).roundToInt().coerceIn(-32768, 32767).toShort()
            resampled[i * 2 + 1] = (r0 + (r1 - r0) * frac).roundToInt().coerceIn(-32768, 32767).toShort()
        }
        return resampled
    }
}
