package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.muxer.Mp4Muxer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class LocalDemoMediaGenerator(context: Context) {

    private val demoDir = File(context.applicationContext.filesDir, "wavior_demo_v4").apply {
        File(context.applicationContext.filesDir, "wavior_demo_v2").deleteRecursively()
        File(context.applicationContext.filesDir, "wavior_demo_v3").deleteRecursively()
        if (!exists()) mkdirs()
    }
    private val encodeLocks = ConcurrentHashMap<Long, Mutex>()

    private data class VideoSpec(
        val id: Long,
        val fileName: String,
        val title: String,
        val folderName: String,
        val durationSec: Int,
        val displayWidth: Int,
        val displayHeight: Int,
        val primaryColor: Int,
        val secondaryColor: Int,
        val baseFreqHz: Double,
        val dateAddedSec: Long
    )

    private data class AudioSpec(
        val id: Long,
        val fileName: String,
        val artFileName: String,
        val title: String,
        val artist: String,
        val album: String,
        val albumId: Long,
        val folderName: String,
        val durationSec: Int,
        val rootFreqHz: Double,
        val tempoBpm: Double,
        val primaryColor: Int,
        val secondaryColor: Int,
        val dateAddedSec: Long
    )

    private val videoSpecs = listOf(
        VideoSpec(
            id = -1001L,
            fileName = "demo_neon_horizon.mp4",
            title = "Neon Horizon — OLED Cinema",
            folderName = "Movies",
            durationSec = 10,
            displayWidth = 3840,
            displayHeight = 2160,
            primaryColor = 0xFF38BDF8.toInt(),
            secondaryColor = 0xFF818CF8.toInt(),
            baseFreqHz = 220.0,
            dateAddedSec = 1_760_000_000L
        ),
        VideoSpec(
            id = -1002L,
            fileName = "demo_obsidian_pulse.mp4",
            title = "Obsidian Pulse — HDR Motion",
            folderName = "Movies",
            durationSec = 10,
            displayWidth = 1920,
            displayHeight = 1080,
            primaryColor = 0xFF22D3EE.toInt(),
            secondaryColor = 0xFF6366F1.toInt(),
            baseFreqHz = 261.63,
            dateAddedSec = 1_759_900_000L
        ),
        VideoSpec(
            id = -1003L,
            fileName = "demo_aurora_drift.mp4",
            title = "Aurora Drift — Night Reel",
            folderName = "Downloads",
            durationSec = 10,
            displayWidth = 1920,
            displayHeight = 1080,
            primaryColor = 0xFF34D399.toInt(),
            secondaryColor = 0xFF38BDF8.toInt(),
            baseFreqHz = 196.0,
            dateAddedSec = 1_759_800_000L
        ),
        VideoSpec(
            id = -1004L,
            fileName = "demo_velvet_orbit.mp4",
            title = "Velvet Orbit — Studio Cut",
            folderName = "Camera",
            durationSec = 8,
            displayWidth = 1280,
            displayHeight = 720,
            primaryColor = 0xFFA78BFA.toInt(),
            secondaryColor = 0xFFF472B6.toInt(),
            baseFreqHz = 293.66,
            dateAddedSec = 1_759_700_000L
        ),
        VideoSpec(
            id = -1005L,
            fileName = "demo_prism_waves.mp4",
            title = "Prism Waves — Acoustic Loop",
            folderName = "Downloads",
            durationSec = 8,
            displayWidth = 1920,
            displayHeight = 1080,
            primaryColor = 0xFF38BDF8.toInt(),
            secondaryColor = 0xFF2DD4BF.toInt(),
            baseFreqHz = 246.94,
            dateAddedSec = 1_759_600_000L
        ),
        VideoSpec(
            id = -1006L,
            fileName = "demo_amber_skyline.mp4",
            title = "Amber Skyline — Dusk Lapse",
            folderName = "Camera",
            durationSec = 8,
            displayWidth = 1280,
            displayHeight = 720,
            primaryColor = 0xFFFB923C.toInt(),
            secondaryColor = 0xFFF43F5E.toInt(),
            baseFreqHz = 174.61,
            dateAddedSec = 1_759_500_000L
        )
    )

    private val audioSpecs = listOf(
        AudioSpec(
            id = -2001L,
            fileName = "track_midnight_horizon.wav",
            artFileName = "art_midnight_horizon.png",
            title = "Midnight Horizon",
            artist = "Wavior Acoustics",
            album = "OLED Nocturnes",
            albumId = -3001L,
            folderName = "Music",
            durationSec = 24,
            rootFreqHz = 220.0,
            tempoBpm = 92.0,
            primaryColor = 0xFF38BDF8.toInt(),
            secondaryColor = 0xFF818CF8.toInt(),
            dateAddedSec = 1_760_000_000L
        ),
        AudioSpec(
            id = -2002L,
            fileName = "track_electric_pulse.wav",
            artFileName = "art_electric_pulse.png",
            title = "Electric Pulse",
            artist = "Wavior Acoustics",
            album = "OLED Nocturnes",
            albumId = -3001L,
            folderName = "Music",
            durationSec = 24,
            rootFreqHz = 261.63,
            tempoBpm = 110.0,
            primaryColor = 0xFF06B6D4.toInt(),
            secondaryColor = 0xFF6366F1.toInt(),
            dateAddedSec = 1_759_950_000L
        ),
        AudioSpec(
            id = -2003L,
            fileName = "track_emerald_echo.wav",
            artFileName = "art_emerald_echo.png",
            title = "Emerald Echo",
            artist = "Aether Labs",
            album = "Waveform Sessions",
            albumId = -3002L,
            folderName = "Music",
            durationSec = 24,
            rootFreqHz = 196.0,
            tempoBpm = 84.0,
            primaryColor = 0xFF10B981.toInt(),
            secondaryColor = 0xFF38BDF8.toInt(),
            dateAddedSec = 1_759_900_000L
        ),
        AudioSpec(
            id = -2004L,
            fileName = "track_indigo_resonance.wav",
            artFileName = "art_indigo_resonance.png",
            title = "Indigo Resonance",
            artist = "Aether Labs",
            album = "Waveform Sessions",
            albumId = -3002L,
            folderName = "Music",
            durationSec = 24,
            rootFreqHz = 293.66,
            tempoBpm = 98.0,
            primaryColor = 0xFF8B5CF6.toInt(),
            secondaryColor = 0xFFEC4899.toInt(),
            dateAddedSec = 1_759_850_000L
        ),
        AudioSpec(
            id = -2005L,
            fileName = "track_subzero_bassline.wav",
            artFileName = "art_subzero_bassline.png",
            title = "Subzero Bassline",
            artist = "Kinetix Studio",
            album = "Deep Obsidian",
            albumId = -3003L,
            folderName = "Downloads",
            durationSec = 24,
            rootFreqHz = 164.81,
            tempoBpm = 118.0,
            primaryColor = 0xFFF97316.toInt(),
            secondaryColor = 0xFF6366F1.toInt(),
            dateAddedSec = 1_759_800_000L
        )
    )

    suspend fun getDemoVideos(): List<VideoItem> = withContext(Dispatchers.IO) {
        videoSpecs.map { spec ->
            val thumbFile = File(demoDir, "thumb_${spec.fileName}.png")
            if (!thumbFile.exists()) {
                renderVideoThumbnail(spec, thumbFile)
            }
            val videoFile = File(demoDir, spec.fileName)
            val size = if (videoFile.exists()) videoFile.length() else (spec.durationSec * 140_000L)
            VideoItem(
                id = spec.id,
                title = spec.title,
                uri = Uri.fromFile(videoFile).toString(),
                folderName = spec.folderName,
                durationMs = spec.durationSec * 1_000L,
                width = spec.displayWidth,
                height = spec.displayHeight,
                sizeBytes = size,
                mimeType = "video/mp4",
                dateAddedSec = spec.dateAddedSec,
                thumbnailUri = Uri.fromFile(thumbFile).toString(),
                isDemo = true
            )
        }
    }

    suspend fun getDemoAudioTracks(): List<AudioTrack> = withContext(Dispatchers.IO) {
        audioSpecs.map { spec ->
            val artFile = File(demoDir, spec.artFileName)
            if (!artFile.exists()) {
                renderAlbumArt(spec, artFile)
            }
            val wavFile = File(demoDir, spec.fileName)
            if (!wavFile.exists() || wavFile.length() < 1024L) {
                writeSynthesizedWav(
                    outFile = wavFile,
                    durationSec = spec.durationSec,
                    rootFreqHz = spec.rootFreqHz,
                    tempoBpm = spec.tempoBpm
                )
            }
            AudioTrack(
                id = spec.id,
                title = spec.title,
                artist = spec.artist,
                album = spec.album,
                albumId = spec.albumId,
                uri = Uri.fromFile(wavFile).toString(),
                artworkUri = Uri.fromFile(artFile).toString(),
                durationMs = spec.durationSec * 1_000L,
                folderName = spec.folderName,
                dateAddedSec = spec.dateAddedSec,
                sizeBytes = wavFile.length(),
                isDemo = true
            )
        }
    }

    suspend fun ensureVideoFileReadyByUri(uriString: String): File? = withContext(Dispatchers.IO) {
        val spec = videoSpecs.firstOrNull { Uri.fromFile(File(demoDir, it.fileName)).toString() == uriString }
            ?: return@withContext null
        ensureVideoFileReady(spec)
    }

    suspend fun ensureVideoFileReadyByName(fileName: String): File? = withContext(Dispatchers.IO) {
        val spec = videoSpecs.firstOrNull { it.fileName == fileName } ?: return@withContext null
        ensureVideoFileReady(spec)
    }

    suspend fun ensureAudioFileReadyByName(fileName: String): File? = withContext(Dispatchers.IO) {
        val spec = audioSpecs.firstOrNull { it.fileName == fileName } ?: return@withContext null
        val wavFile = File(demoDir, spec.fileName)
        if (!wavFile.exists() || wavFile.length() < 1024L) {
            writeSynthesizedWav(wavFile, spec.durationSec, spec.rootFreqHz, spec.tempoBpm)
        }
        wavFile
    }

    suspend fun prewarmPrimaryDemoVideo() = withContext(Dispatchers.IO) {
        videoSpecs.firstOrNull()?.let { ensureVideoFileReady(it) }
    }

    private suspend fun ensureVideoFileReady(spec: VideoSpec): File {
        val lock = encodeLocks.getOrPut(spec.id) { Mutex() }
        return lock.withLock {
            val outFile = File(demoDir, spec.fileName)
            if (outFile.exists() && outFile.length() > 4096L) {
                return@withLock outFile
            }
            val tmpFile = File(demoDir, "${spec.fileName}.tmp")
            val encoded = runCatching {
                encodeAnimatedMp4(spec, tmpFile)
            }.getOrDefault(false)

            if (encoded && tmpFile.exists() && tmpFile.length() > 4096L) {
                tmpFile.renameTo(outFile)
                outFile
            } else {
                tmpFile.delete()
                // Guaranteed playable fallback: synthesize WAV so ExoPlayer never throws an error
                writeSynthesizedWav(outFile, spec.durationSec, spec.baseFreqHz, 96.0)
                outFile
            }
        }
    }

    private data class EncodedSample(
        val data: ByteArray,
        val presentationTimeUs: Long,
        val flags: Int
    )

    private fun encodeAnimatedMp4(spec: VideoSpec, outFile: File): Boolean {
        val width = 640
        val height = 360
        val fps = 20
        val totalFrames = spec.durationSec * fps

        // 1) Encode H.264 video frames via Surface + Canvas into memory buffer
        val videoSamples = mutableListOf<EncodedSample>()
        var videoOutputFormat: MediaFormat? = null

        val videoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 900_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val videoCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        try {
            videoCodec.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = videoCodec.createInputSurface()
            videoCodec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            for (frameIdx in 0 until totalFrames) {
                val canvas = inputSurface.lockCanvas(null)
                try {
                    drawVideoFrame(
                        canvas = canvas,
                        width = width,
                        height = height,
                        spec = spec,
                        progress = frameIdx.toFloat() / totalFrames.toFloat(),
                        timeSec = frameIdx.toFloat() / fps.toFloat()
                    )
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }
                drainEncoder(videoCodec, bufferInfo, videoSamples) { fmt -> videoOutputFormat = fmt }
            }
            videoCodec.signalEndOfInputStream()
            drainEncoderUntilEos(videoCodec, bufferInfo, videoSamples) { fmt -> videoOutputFormat = fmt }
            inputSurface.release()
        } finally {
            runCatching { videoCodec.stop() }
            runCatching { videoCodec.release() }
        }

        val resolvedVideoFormat = videoOutputFormat ?: return false
        if (videoSamples.isEmpty()) return false

        // 2) Encode matching AAC audio track (optional — gracefully skipped if unavailable)
        val audioSamples = mutableListOf<EncodedSample>()
        var audioOutputFormat: MediaFormat? = null
        runCatching {
            val sampleRate = 44100
            val channelCount = 1
            val aacFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channelCount).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 64_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
            }
            val audioCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            try {
                audioCodec.configure(aacFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                audioCodec.start()

                val pcmShorts = generateMonoMusicSamples(spec.durationSec, sampleRate, spec.baseFreqHz, 96.0)
                val info = MediaCodec.BufferInfo()
                var offset = 0
                var eosQueued = false
                var eosIdleAttempts = 0

                while (eosIdleAttempts < 40) {
                    if (!eosQueued) {
                        val inIdx = audioCodec.dequeueInputBuffer(10_000L)
                        if (inIdx >= 0) {
                            val inBuf = audioCodec.getInputBuffer(inIdx)!!
                            inBuf.clear()
                            val remainingShorts = pcmShorts.size - offset
                            if (remainingShorts <= 0) {
                                audioCodec.queueInputBuffer(
                                    inIdx,
                                    0,
                                    0,
                                    (offset.toLong() * 1_000_000L) / sampleRate,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                eosQueued = true
                            } else {
                                val chunkShorts = minOf(remainingShorts, inBuf.capacity() / 2)
                                val ptsUs = (offset.toLong() * 1_000_000L) / sampleRate
                                for (i in 0 until chunkShorts) {
                                    val s = pcmShorts[offset + i].toInt()
                                    inBuf.put((s and 0xFF).toByte())
                                    inBuf.put(((s shr 8) and 0xFF).toByte())
                                }
                                offset += chunkShorts
                                audioCodec.queueInputBuffer(inIdx, 0, chunkShorts * 2, ptsUs, 0)
                            }
                        }
                    }

                    val outIdx = audioCodec.dequeueOutputBuffer(info, 10_000L)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            audioOutputFormat = audioCodec.outputFormat
                        }
                        outIdx >= 0 -> {
                            eosIdleAttempts = 0
                            val outBuf = audioCodec.getOutputBuffer(outIdx)
                            if (outBuf != null && info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                                val bytes = ByteArray(info.size)
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                outBuf.get(bytes)
                                audioSamples.add(EncodedSample(bytes, info.presentationTimeUs, info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME))
                            }
                            audioCodec.releaseOutputBuffer(outIdx, false)
                            if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        }
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER && eosQueued -> {
                            eosIdleAttempts++
                        }
                    }
                }
            } finally {
                runCatching { audioCodec.stop() }
                runCatching { audioCodec.release() }
            }
        }

        // 3) Mux cleanly with pure-Java Media3 Mp4Muxer (eliminates platform MPEG4Writer native errors)
        return muxWithMedia3Mp4Muxer(
            outFile = outFile,
            width = width,
            height = height,
            fps = fps,
            resolvedVideoFormat = resolvedVideoFormat,
            videoSamples = videoSamples,
            audioOutputFormat = audioOutputFormat,
            audioSamples = audioSamples
        )
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    private fun muxWithMedia3Mp4Muxer(
        outFile: File,
        width: Int,
        height: Int,
        fps: Int,
        resolvedVideoFormat: MediaFormat,
        videoSamples: List<EncodedSample>,
        audioOutputFormat: MediaFormat?,
        audioSamples: List<EncodedSample>
    ): Boolean {
        val videoCsd = extractCsdBuffers(resolvedVideoFormat)
        if (videoCsd.isEmpty() || videoSamples.isEmpty()) return false

        val m3VideoFormat = Format.Builder()
            .setSampleMimeType(MimeTypes.VIDEO_H264)
            .setWidth(width)
            .setHeight(height)
            .setFrameRate(fps.toFloat())
            .setInitializationData(videoCsd)
            .build()

        val audioCsd = audioOutputFormat?.let { extractCsdBuffers(it) }.orEmpty()
        val m3AudioFormat = if (audioCsd.isNotEmpty() && audioSamples.isNotEmpty()) {
            Format.Builder()
                .setSampleMimeType(MimeTypes.AUDIO_AAC)
                .setSampleRate(44100)
                .setChannelCount(1)
                .setInitializationData(audioCsd)
                .build()
        } else null

        FileOutputStream(outFile).use { fos ->
            val muxer = Mp4Muxer.Builder(fos).build()
            try {
                val videoTrackToken = muxer.addTrack(/* sortKey= */ 0, m3VideoFormat)
                val audioTrackToken = m3AudioFormat?.let { muxer.addTrack(/* sortKey= */ 1, it) }

                val frameDurationUs = 1_000_000L / fps
                val writeInfo = MediaCodec.BufferInfo()

                videoSamples.forEachIndexed { idx, sample ->
                    val pts = idx.toLong() * frameDurationUs
                    val isKey = (sample.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0
                    val flags = if (isKey) C.BUFFER_FLAG_KEY_FRAME else 0
                    writeInfo.set(0, sample.data.size, pts, flags)
                    muxer.writeSampleData(videoTrackToken, ByteBuffer.wrap(sample.data), writeInfo)
                }

                if (audioTrackToken != null) {
                    var lastAudioPts = -1L
                    audioSamples.forEach { sample ->
                        val pts = if (sample.presentationTimeUs <= lastAudioPts) lastAudioPts + 1L else sample.presentationTimeUs
                        lastAudioPts = pts
                        writeInfo.set(0, sample.data.size, pts, 0)
                        muxer.writeSampleData(audioTrackToken, ByteBuffer.wrap(sample.data), writeInfo)
                    }
                }
            } finally {
                muxer.close()
            }
        }
        return true
    }

    private fun extractCsdBuffers(format: MediaFormat): List<ByteArray> {
        val list = mutableListOf<ByteArray>()
        for (i in 0..3) {
            val key = "csd-$i"
            if (format.containsKey(key)) {
                val buf = format.getByteBuffer(key) ?: continue
                val dup = buf.duplicate()
                val bytes = ByteArray(dup.remaining())
                dup.get(bytes)
                if (bytes.isNotEmpty()) {
                    list.add(bytes)
                }
            }
        }
        return list
    }

    private fun drainEncoder(
        codec: MediaCodec,
        info: MediaCodec.BufferInfo,
        outList: MutableList<EncodedSample>,
        onFormat: (MediaFormat) -> Unit
    ) {
        while (true) {
            val outIdx = codec.dequeueOutputBuffer(info, 0L)
            when {
                outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> onFormat(codec.outputFormat)
                outIdx >= 0 -> {
                    val buf = codec.getOutputBuffer(outIdx)
                    if (buf != null && info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                        val bytes = ByteArray(info.size)
                        buf.position(info.offset)
                        buf.limit(info.offset + info.size)
                        buf.get(bytes)
                        outList.add(EncodedSample(bytes, info.presentationTimeUs, info.flags))
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                }
                else -> break
            }
        }
    }

    private fun drainEncoderUntilEos(
        codec: MediaCodec,
        info: MediaCodec.BufferInfo,
        outList: MutableList<EncodedSample>,
        onFormat: (MediaFormat) -> Unit
    ) {
        var idleAttempts = 0
        while (idleAttempts < 40) {
            val outIdx = codec.dequeueOutputBuffer(info, 15_000L)
            when {
                outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> onFormat(codec.outputFormat)
                outIdx >= 0 -> {
                    idleAttempts = 0
                    val buf = codec.getOutputBuffer(outIdx)
                    if (buf != null && info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                        val bytes = ByteArray(info.size)
                        buf.position(info.offset)
                        buf.limit(info.offset + info.size)
                        buf.get(bytes)
                        outList.add(EncodedSample(bytes, info.presentationTimeUs, info.flags))
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
                else -> idleAttempts++
            }
        }
    }

    private fun renderVideoThumbnail(spec: VideoSpec, outFile: File) {
        val bmp = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawVideoFrame(canvas, 640, 360, spec, progress = 0.35f, timeSec = 3.5f)
        FileOutputStream(outFile).use { fos ->
            bmp.compress(Bitmap.CompressFormat.PNG, 90, fos)
        }
        bmp.recycle()
    }

    private fun drawVideoFrame(
        canvas: Canvas,
        width: Int,
        height: Int,
        spec: VideoSpec,
        progress: Float,
        timeSec: Float
    ) {
        val w = width.toFloat()
        val h = height.toFloat()
        canvas.drawColor(0xFF050608.toInt())

        // Moving radial ambient OLED glow
        val glowX = w * (0.3f + 0.4f * sin(timeSec * 0.7f + 0.5f).toFloat())
        val glowY = h * (0.45f + 0.18f * cos(timeSec * 0.5f).toFloat())
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                glowX,
                glowY,
                w * 0.65f,
                intArrayOf(
                    Color.argb(120, Color.red(spec.primaryColor), Color.green(spec.primaryColor), Color.blue(spec.primaryColor)),
                    Color.argb(70, Color.red(spec.secondaryColor), Color.green(spec.secondaryColor), Color.blue(spec.secondaryColor)),
                    0x00050608
                ),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w, h, glowPaint)

        // Glowing fluid audio waveform ribbons across center horizon
        val ribbonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            shader = LinearGradient(0f, 0f, w, 0f, spec.primaryColor, spec.secondaryColor, Shader.TileMode.CLAMP)
        }

        for (layer in 0..2) {
            ribbonPaint.strokeWidth = (5f - layer * 1.2f)
            ribbonPaint.alpha = 230 - layer * 55
            val path = Path()
            val amp = h * (0.14f - layer * 0.03f)
            val freq = 2.4f + layer * 0.8f
            val phase = timeSec * (2.2f + layer * 0.7f) + layer * 1.1f
            val steps = 48
            for (s in 0..steps) {
                val x = (s.toFloat() / steps) * w
                val norm = s.toFloat() / steps
                val envelope = sin(norm * PI).toFloat()
                val y = h * 0.5f + sin(norm * freq * 2.0 * PI + phase).toFloat() * amp * envelope
                if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            canvas.drawPath(path, ribbonPaint)
        }

        // Orbiting light rings
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = spec.primaryColor
            alpha = 90
        }
        val radius = 58f + 16f * sin(timeSec * 1.8f).toFloat()
        canvas.drawCircle(w * 0.5f, h * 0.5f, radius, ringPaint)
        ringPaint.color = spec.secondaryColor
        ringPaint.alpha = 65
        canvas.drawCircle(w * 0.5f, h * 0.5f, radius * 1.45f, ringPaint)

        // Crisp OLED studio watermark & live playback progress indicator
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF8FAFC.toInt()
            textSize = 24f
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(spec.title, w * 0.5f, h * 0.84f, titlePaint)

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = spec.primaryColor
            textSize = 14f
            textAlign = Paint.Align.CENTER
        }
        val secInt = timeSec.toInt()
        canvas.drawText("WAVIOR OLED STUDIO  ·  0:${secInt.toString().padStart(2, '0')}", w * 0.5f, h * 0.91f, subPaint)

        // Subtle progress hairline along top edge
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = spec.primaryColor
            alpha = 180
        }
        canvas.drawRect(0f, 0f, w * progress.coerceIn(0f, 1f), 4f, barPaint)
    }

    private fun renderAlbumArt(spec: AudioSpec, outFile: File) {
        val size = 512
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val s = size.toFloat()

        canvas.drawColor(0xFF050608.toInt())
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                s * 0.5f,
                s * 0.48f,
                s * 0.62f,
                intArrayOf(spec.primaryColor, spec.secondaryColor, 0xFF050608.toInt()),
                floatArrayOf(0f, 0.42f, 1f),
                Shader.TileMode.CLAMP
            )
            alpha = 155
        }
        canvas.drawRect(0f, 0f, s, s, bgPaint)

        // Concentric acoustic rings
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f
            shader = LinearGradient(0f, 0f, s, s, spec.primaryColor, spec.secondaryColor, Shader.TileMode.CLAMP)
        }
        for (i in 1..6) {
            ringPaint.alpha = 240 - i * 32
            canvas.drawCircle(s * 0.5f, s * 0.5f, i * 36f, ringPaint)
        }

        // Center luminous core
        val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = spec.primaryColor
        }
        canvas.drawCircle(s * 0.5f, s * 0.5f, 16f, corePaint)

        FileOutputStream(outFile).use { fos ->
            bmp.compress(Bitmap.CompressFormat.PNG, 90, fos)
        }
        bmp.recycle()
    }

    private fun generateMonoMusicSamples(
        durationSec: Int,
        sampleRate: Int,
        rootFreqHz: Double,
        tempoBpm: Double
    ): ShortArray {
        val totalSamples = durationSec * sampleRate
        val samples = ShortArray(totalSamples)
        val chordRatios = arrayOf(
            doubleArrayOf(1.0, 1.25, 1.5, 2.0),
            doubleArrayOf(0.89, 1.125, 1.333, 1.78),
            doubleArrayOf(0.75, 1.0, 1.25, 1.5),
            doubleArrayOf(0.8, 1.0, 1.2, 1.6)
        )
        val beatSec = 60.0 / tempoBpm
        val barSec = beatSec * 4.0

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate
            val barIdx = ((t / barSec).toInt()) % chordRatios.size
            val chord = chordRatios[barIdx]
            val beatPhase = (t % beatSec) / beatSec
            val arpNote = chord[((t / (beatSec * 0.5)).toInt()) % chord.size]

            // Warm ambient pad
            val pad = (sin(2.0 * PI * rootFreqHz * chord[0] * t) +
                0.7 * sin(2.0 * PI * rootFreqHz * chord[1] * t) +
                0.6 * sin(2.0 * PI * rootFreqHz * chord[2] * t)) * 0.18

            // Sub bass pulse
            val subEnv = Math.exp(-beatPhase * 3.5)
            val bass = sin(2.0 * PI * (rootFreqHz * 0.5 * chord[0]) * t) * 0.28 * subEnv

            // Plucky melodic arpeggio
            val arpPhase = (t % (beatSec * 0.5)) / (beatSec * 0.5)
            val arpEnv = Math.exp(-arpPhase * 5.0)
            val arp = sin(2.0 * PI * (rootFreqHz * 2.0 * arpNote) * t) * 0.22 * arpEnv

            // Fade in/out envelope
            val fadeIn = (t / 0.4).coerceIn(0.0, 1.0)
            val fadeOut = ((durationSec - t) / 0.6).coerceIn(0.0, 1.0)
            val mixed = ((pad + bass + arp) * fadeIn * fadeOut).coerceIn(-0.95, 0.95)
            samples[i] = (mixed * Short.MAX_VALUE).toInt().toShort()
        }
        return samples
    }

    private fun writeSynthesizedWav(
        outFile: File,
        durationSec: Int,
        rootFreqHz: Double,
        tempoBpm: Double
    ) {
        val sampleRate = 22050
        val channels = 2
        val bitsPerSample = 16
        val totalFrames = durationSec * sampleRate
        val dataBytes = totalFrames * channels * (bitsPerSample / 8)
        val tmpFile = File(outFile.parentFile, "${outFile.name}.tmp")

        val chordRatios = arrayOf(
            doubleArrayOf(1.0, 1.25, 1.5, 1.875),
            doubleArrayOf(0.89, 1.125, 1.333, 1.68),
            doubleArrayOf(0.75, 1.0, 1.25, 1.5),
            doubleArrayOf(0.8, 1.0, 1.2, 1.6)
        )
        val beatSec = 60.0 / tempoBpm
        val barSec = beatSec * 4.0

        FileOutputStream(tmpFile).use { fos ->
            // 44-byte RIFF WAVE header
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray(Charsets.US_ASCII))
                putInt(36 + dataBytes)
                put("WAVE".toByteArray(Charsets.US_ASCII))
                put("fmt ".toByteArray(Charsets.US_ASCII))
                putInt(16)
                putShort(1) // PCM
                putShort(channels.toShort())
                putInt(sampleRate)
                putInt(sampleRate * channels * (bitsPerSample / 8))
                putShort((channels * (bitsPerSample / 8)).toShort())
                putShort(bitsPerSample.toShort())
                put("data".toByteArray(Charsets.US_ASCII))
                putInt(dataBytes)
            }
            fos.write(header.array())

            val chunkFrames = 2048
            val buf = ByteArray(chunkFrames * 4)
            var frame = 0
            while (frame < totalFrames) {
                val count = minOf(chunkFrames, totalFrames - frame)
                var bIdx = 0
                for (k in 0 until count) {
                    val idx = frame + k
                    val t = idx.toDouble() / sampleRate
                    val barIdx = ((t / barSec).toInt()) % chordRatios.size
                    val chord = chordRatios[barIdx]
                    val beatPhase = (t % beatSec) / beatSec
                    val arpNote = chord[((t / (beatSec * 0.5)).toInt()) % chord.size]

                    val padL = (sin(2.0 * PI * rootFreqHz * chord[0] * t) +
                        0.65 * sin(2.0 * PI * rootFreqHz * chord[1] * t) +
                        0.55 * sin(2.0 * PI * rootFreqHz * chord[2] * t)) * 0.18
                    val padR = (sin(2.0 * PI * (rootFreqHz * chord[0] + 0.8) * t) +
                        0.65 * sin(2.0 * PI * (rootFreqHz * chord[1] - 0.6) * t) +
                        0.55 * sin(2.0 * PI * (rootFreqHz * chord[3]) * t)) * 0.18

                    val subEnv = Math.exp(-beatPhase * 3.8)
                    val bass = sin(2.0 * PI * (rootFreqHz * 0.5 * chord[0]) * t) * 0.30 * subEnv

                    val arpPhase = (t % (beatSec * 0.5)) / (beatSec * 0.5)
                    val arpEnv = Math.exp(-arpPhase * 4.8)
                    val pan = 0.5 + 0.35 * sin(t * 1.4)
                    val arp = sin(2.0 * PI * (rootFreqHz * 2.0 * arpNote) * t) * 0.24 * arpEnv

                    val fadeIn = (t / 0.35).coerceIn(0.0, 1.0)
                    val fadeOut = ((durationSec - t) / 0.5).coerceIn(0.0, 1.0)
                    val env = fadeIn * fadeOut

                    val left = ((padL + bass + arp * (1.0 - pan * 0.4)) * env).coerceIn(-0.95, 0.95)
                    val right = ((padR + bass + arp * (0.6 + pan * 0.4)) * env).coerceIn(-0.95, 0.95)

                    val sL = (left * Short.MAX_VALUE).toInt()
                    val sR = (right * Short.MAX_VALUE).toInt()
                    buf[bIdx++] = (sL and 0xFF).toByte()
                    buf[bIdx++] = ((sL shr 8) and 0xFF).toByte()
                    buf[bIdx++] = (sR and 0xFF).toByte()
                    buf[bIdx++] = ((sR shr 8) and 0xFF).toByte()
                }
                fos.write(buf, 0, count * 4)
                frame += count
            }
        }
        tmpFile.renameTo(outFile)
    }

    companion object {
        const val DEMO_CINEMA_FILE = "demo_neon_horizon.mp4"
        const val DEMO_PULSE_FILE = "demo_obsidian_pulse.mp4"
        const val DEMO_RADIO_1_FILE = "track_midnight_horizon.wav"
        const val DEMO_RADIO_2_FILE = "track_electric_pulse.wav"
    }
}
