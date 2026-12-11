package com.example.data

import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Lightweight local loopback HTTP/1.1 media server (127.0.0.1) supporting HTTP Range requests:
 *  1) Serves local demo HTTP sample streams & sample M3U playlists
 *  2) Bridges SMB2/SMB3 files (/smb/<token>/<name>) to Media3 ExoPlayer with full 206 Partial Content seeking
 */
class WaviorLocalHttpServer(
    private val demoGenerator: LocalDemoMediaGenerator,
    private val smbClient: SmbNetworkClient
) {
    private data class SmbStreamEntry(
        val config: SmbConnectionConfig,
        val relativePath: String,
        val fileName: String,
        val mimeType: String,
        val knownSizeBytes: Long
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val smbRegistry = ConcurrentHashMap<String, SmbStreamEntry>()
    private var serverSocket: ServerSocket? = null

    @Volatile
    var port: Int = 0
        private set

    fun start() {
        if (serverSocket != null) return
        runCatching {
            val socket = ServerSocket(0, 24, InetAddress.getByName("127.0.0.1"))
            serverSocket = socket
            port = socket.localPort
            scope.launch {
                while (isActive && !socket.isClosed) {
                    val client = runCatching { socket.accept() }.getOrNull() ?: break
                    launch { handleClient(client) }
                }
            }
        }
    }

    fun baseUrl(): String {
        if (port == 0) start()
        return "http://127.0.0.1:$port"
    }

    /**
     * Registers an SMB2/SMB3 file and returns a local loopback HTTP URL playable & seekable by ExoPlayer.
     */
    fun registerSmbStreamUrl(
        config: SmbConnectionConfig,
        relativePath: String,
        fileName: String,
        knownSizeBytes: Long = 0L
    ): String {
        val token = UUID.randomUUID().toString().replace("-", "")
        smbRegistry[token] = SmbStreamEntry(
            config = config,
            relativePath = relativePath,
            fileName = fileName,
            mimeType = SmbNetworkClient.guessMimeType(fileName),
            knownSizeBytes = knownSizeBytes
        )
        val encodedName = Uri.encode(fileName)
        return "${baseUrl()}/smb/$token/$encodedName"
    }

    fun sampleStreamUrls(): List<Pair<String, String>> {
        val base = baseUrl()
        return listOf(
            "Neon Horizon (HTTP MP4)" to "$base/media/${LocalDemoMediaGenerator.DEMO_CINEMA_FILE}",
            "Obsidian Pulse (HTTP MP4)" to "$base/media/${LocalDemoMediaGenerator.DEMO_PULSE_FILE}",
            "Midnight Radio (HTTP Audio)" to "$base/media/${LocalDemoMediaGenerator.DEMO_RADIO_1_FILE}",
            "Electric Pulse (HTTP Audio)" to "$base/media/${LocalDemoMediaGenerator.DEMO_RADIO_2_FILE}"
        )
    }

    fun sampleM3uPlaylistText(): String {
        val base = baseUrl()
        return """
            #EXTM3U
            #PLAYLIST:Wavior Cinema & Radio (M3U)
            #EXTINF:45 group-title="OLED Cinema",Wavior Studio - Neon Horizon (4K HTTP MP4)
            $base/media/${LocalDemoMediaGenerator.DEMO_CINEMA_FILE}
            #EXTINF:35 group-title="OLED Cinema",Wavior Studio - Obsidian Pulse (1080p HTTP MP4)
            $base/media/${LocalDemoMediaGenerator.DEMO_PULSE_FILE}
            #EXTINF:32 group-title="Wavior Radio",Waveform Sessions - Midnight Horizon (Lossless Audio)
            $base/media/${LocalDemoMediaGenerator.DEMO_RADIO_1_FILE}
            #EXTINF:28 group-title="Wavior Radio",Waveform Sessions - Electric Pulse (Lossless Audio)
            $base/media/${LocalDemoMediaGenerator.DEMO_RADIO_2_FILE}
        """.trimIndent()
    }

    fun samplePlsPlaylistText(): String {
        val base = baseUrl()
        return """
            [playlist]
            PlaylistName=Wavior Hi-Res Radio & Video (PLS)
            File1=$base/media/${LocalDemoMediaGenerator.DEMO_RADIO_1_FILE}
            Title1=Waveform Sessions - Midnight Horizon
            Length1=32
            Group1=Hi-Res Radio
            File2=$base/media/${LocalDemoMediaGenerator.DEMO_RADIO_2_FILE}
            Title2=Waveform Sessions - Electric Pulse
            Length2=28
            Group2=Hi-Res Radio
            File3=$base/media/${LocalDemoMediaGenerator.DEMO_CINEMA_FILE}
            Title3=Wavior Cinema - Neon Horizon 4K
            Length3=45
            Group3=Video Streams
            NumberOfEntries=3
            Version=2
        """.trimIndent()
    }

    private suspend fun handleClient(client: Socket) {
        client.use { socket ->
            socket.soTimeout = 15_000
            val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0]
            val path = parts[1].substringBefore("?")

            var rangeHeader: String? = null
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
                if (line.startsWith("Range:", ignoreCase = true)) {
                    rangeHeader = line.substringAfter(":").trim()
                }
            }

            val out = socket.getOutputStream()

            if (path.startsWith("/smb/")) {
                handleSmbRequest(path, method, rangeHeader, out)
                return
            }

            val fileName = path.removePrefix("/media/").trim('/')
            val file: File? = when {
                fileName.endsWith(".mp4") -> demoGenerator.ensureVideoFileReadyByName(fileName)
                fileName.endsWith(".wav") -> demoGenerator.ensureAudioFileReadyByName(fileName)
                else -> null
            }

            if (file == null || !file.exists()) {
                writeStatusOnly(out, "404 Not Found")
                return
            }

            val totalLen = file.length()
            val contentType = if (fileName.endsWith(".mp4")) "video/mp4" else "audio/wav"
            val (start, end, isPartial) = parseByteRange(rangeHeader, totalLen)
            val contentLength = (end - start + 1L).coerceAtLeast(0L)

            writeRangeHeaders(out, contentType, start, end, totalLen, contentLength, isPartial)

            if (method.equals("GET", ignoreCase = true) && contentLength > 0L) {
                RandomAccessFile(file, "r").use { raf ->
                    raf.seek(start)
                    val buffer = ByteArray(16_384)
                    var remaining = contentLength
                    while (remaining > 0L) {
                        val toRead = minOf(buffer.size.toLong(), remaining).toInt()
                        val read = raf.read(buffer, 0, toRead)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        remaining -= read
                    }
                }
            }
            out.flush()
        }
    }

    private fun handleSmbRequest(
        path: String,
        method: String,
        rangeHeader: String?,
        out: OutputStream
    ) {
        val segments = path.removePrefix("/smb/").split("/")
        val token = segments.firstOrNull().orEmpty()
        val entry = smbRegistry[token]
        if (entry == null) {
            writeStatusOnly(out, "404 Not Found")
            return
        }

        val totalLen = runCatching {
            if (entry.knownSizeBytes > 0L) entry.knownSizeBytes
            else smbClient.getFileLength(entry.config, entry.relativePath)
        }.getOrElse {
            writeStatusOnly(out, "502 Bad Gateway")
            return
        }

        val (start, end, isPartial) = parseByteRange(rangeHeader, totalLen)
        val contentLength = (end - start + 1L).coerceAtLeast(0L)
        writeRangeHeaders(out, entry.mimeType, start, end, totalLen, contentLength, isPartial)

        if (method.equals("GET", ignoreCase = true) && contentLength > 0L) {
            runCatching {
                smbClient.streamFileRange(
                    config = entry.config,
                    relativePath = entry.relativePath,
                    startOffset = start,
                    byteCount = contentLength,
                    output = out
                )
            }
        }
        runCatching { out.flush() }
    }

    private fun parseByteRange(rangeHeader: String?, totalLen: Long): Triple<Long, Long, Boolean> {
        var start = 0L
        var end = (totalLen - 1L).coerceAtLeast(0L)
        var isPartial = false
        if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
            val rangeSpec = rangeHeader.removePrefix("bytes=").substringBefore(",")
            val bounds = rangeSpec.split("-")
            val parsedStart = bounds.getOrNull(0)?.toLongOrNull()
            val parsedEnd = bounds.getOrNull(1)?.toLongOrNull()
            if (parsedStart != null) {
                start = parsedStart.coerceIn(0L, (totalLen - 1L).coerceAtLeast(0L))
                end = (parsedEnd ?: (totalLen - 1L)).coerceIn(start, (totalLen - 1L).coerceAtLeast(0L))
                isPartial = true
            }
        }
        return Triple(start, end, isPartial)
    }

    private fun writeRangeHeaders(
        out: OutputStream,
        contentType: String,
        start: Long,
        end: Long,
        totalLen: Long,
        contentLength: Long,
        isPartial: Boolean
    ) {
        val statusLine = if (isPartial) "HTTP/1.1 206 Partial Content" else "HTTP/1.1 200 OK"
        val headers = buildString {
            append("$statusLine\r\n")
            append("Content-Type: $contentType\r\n")
            append("Accept-Ranges: bytes\r\n")
            append("Content-Length: $contentLength\r\n")
            if (isPartial) {
                append("Content-Range: bytes $start-$end/$totalLen\r\n")
            }
            append("Connection: close\r\n\r\n")
        }
        out.write(headers.toByteArray(Charsets.US_ASCII))
    }

    private fun writeStatusOnly(out: OutputStream, status: String) {
        val resp = "HTTP/1.1 $status\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
        out.write(resp.toByteArray(Charsets.US_ASCII))
        out.flush()
    }

    fun stop() {
        smbRegistry.clear()
        runCatching { serverSocket?.close() }
        serverSocket = null
        scope.cancel()
    }
}
