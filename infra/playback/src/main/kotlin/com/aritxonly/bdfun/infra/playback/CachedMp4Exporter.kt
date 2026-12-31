package com.aritxonly.bdfun.infra.playback

import android.content.ContentResolver
import android.net.Uri
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import kotlin.coroutines.coroutineContext

/** 将已缓存的 DASH 视频/音频轨无损复用成单文件 MP4；不解码、不重编码。 */
class CachedMp4Exporter(
    private val resolver: ContentResolver,
    private val temporaryDirectory: File,
) {
    suspend fun export(videoPath: String, audioPath: String, destination: Uri) = withContext(Dispatchers.IO) {
        require(videoPath.isNotBlank() && File(videoPath).isFile) { "缓存视频文件不存在" }
        require(audioPath.isNotBlank() && File(audioPath).isFile) { "缓存音频文件不存在" }
        val output = File.createTempFile("bdfun-export-", ".mp4", temporaryDirectory)
        try {
            muxTracks(videoPath, audioPath, output)
            resolver.openOutputStream(destination, "w")?.use { stream ->
                output.inputStream().use { input -> input.copyTo(stream, bufferSize = COPY_BUFFER_SIZE) }
            } ?: throw IOException("无法打开目标文件")
        } catch (failure: Exception) {
            // CreateDocument 返回的是本次新建的目标；复制失败时清掉可能只写了一部分的 MP4。
            runCatching { resolver.delete(destination, null, null) }
            throw failure
        } finally {
            output.delete()
        }
    }

    private suspend fun muxTracks(videoPath: String, audioPath: String, output: File) {
        val video = TrackReader(videoPath, "video/")
        val audio = TrackReader(audioPath, "audio/")
        var muxer: MediaMuxer? = null
        var started = false
        try {
            muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val videoTrack = muxer.addTrack(video.format)
            val audioTrack = muxer.addTrack(audio.format)
            muxer.start()
            started = true
            var videoSample = video.readNext()
            var audioSample = audio.readNext()
            while (videoSample != null || audioSample != null) {
                coroutineContext.ensureActive()
                val writeVideo = when {
                    audioSample == null -> true
                    videoSample == null -> false
                    else -> videoSample.presentationTimeUs <= audioSample.presentationTimeUs
                }
                val sample = if (writeVideo) videoSample!! else audioSample!!
                val track = if (writeVideo) videoTrack else audioTrack
                val info = MediaCodec.BufferInfo().apply {
                    set(0, sample.size, sample.presentationTimeUs, sample.flags)
                }
                muxer.writeSampleData(track, sample.data, info)
                if (writeVideo) videoSample = video.readNext() else audioSample = audio.readNext()
            }
            muxer.stop()
            started = false
        } finally {
            if (started) runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            video.close()
            audio.close()
        }
    }

    private class TrackReader(path: String, mimePrefix: String) {
        private val extractor = MediaExtractor()
        val format: MediaFormat
        private val trackIndex: Int

        init {
            try {
                extractor.setDataSource(path)
                trackIndex = (0 until extractor.trackCount).firstOrNull { index ->
                    extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith(mimePrefix) == true
                } ?: throw IOException("缓存轨道格式无法识别")
                format = extractor.getTrackFormat(trackIndex)
                extractor.selectTrack(trackIndex)
            } catch (failure: Throwable) {
                extractor.release()
                throw failure
            }
        }

        fun readNext(): Sample? {
            val size = extractor.sampleSize
            if (size < 0L) return null
            require(size <= Int.MAX_VALUE) { "单个媒体样本过大" }
            val buffer = ByteBuffer.allocate(size.toInt().coerceAtLeast(1))
            val read = extractor.readSampleData(buffer, 0)
            if (read < 0) return null
            buffer.position(0)
            buffer.limit(read)
            return Sample(buffer, read, extractor.sampleTime, extractor.sampleFlags)
                .also { extractor.advance() }
        }

        fun close() = extractor.release()
    }

    private data class Sample(val data: ByteBuffer, val size: Int, val presentationTimeUs: Long, val flags: Int)

    private companion object {
        const val COPY_BUFFER_SIZE = 1024 * 1024
    }
}

fun cachedMp4DisplayName(title: String, bvid: String): String {
    val safe = title.trim()
        .replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]"), "_")
        .trimEnd('.', ' ')
        .take(100)
        .ifBlank { bvid }
    return "$safe.mp4"
}
