package com.example.data

import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.protocol.commons.EnumWithValue
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.DiskShare
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.util.EnumSet
import java.util.Locale
import java.util.concurrent.TimeUnit

class SmbNetworkClient {

    private fun createClient(): SMBClient {
        val config = SmbConfig.builder()
            .withTimeout(6, TimeUnit.SECONDS)
            .withSoTimeout(10, TimeUnit.SECONDS)
            .build()
        return SMBClient(config)
    }

    private fun buildAuth(config: SmbConnectionConfig): AuthenticationContext {
        return when {
            config.isGuest && config.username.isBlank() -> AuthenticationContext.guest()
            config.username.isBlank() -> AuthenticationContext.anonymous()
            else -> AuthenticationContext(
                config.username.trim(),
                config.password.toCharArray(),
                config.domain.trim().ifBlank { null }
            )
        }
    }

    /**
     * Connects to an SMB2/SMB3 host and probes commonly used share names when the user
     * wants to discover accessible shares on a detected Windows/Samba/NAS server.
     */
    suspend fun probeAccessibleShares(
        host: String,
        port: Int = 445,
        username: String = "",
        password: String = "",
        domain: String = "",
        isGuest: Boolean = true
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanHost = sanitizeHost(host)
            val candidates = listOf(
                "Public", "Media", "Videos", "Movies", "Music",
                "Shared", "Share", "Downloads", "Data", "Files", "Users"
            )
            val found = mutableListOf<String>()
            val authConfig = SmbConnectionConfig(
                displayName = cleanHost,
                host = cleanHost,
                port = port,
                shareName = "",
                username = username,
                password = password,
                domain = domain,
                isGuest = isGuest
            )
            createClient().use { client ->
                client.connect(cleanHost, port).use { connection ->
                    val session = connection.authenticate(buildAuth(authConfig))
                    session.use { activeSession ->
                        for (candidate in candidates) {
                            runCatching {
                                val share = activeSession.connectShare(candidate)
                                if (share is DiskShare) {
                                    share.use {
                                        found.add(candidate)
                                    }
                                } else {
                                    runCatching { share.close() }
                                }
                            }
                        }
                    }
                }
            }
            found
        }
    }

    /**
     * Lists folders and playable media files inside an SMB2/SMB3 share path.
     */
    suspend fun listDirectory(
        config: SmbConnectionConfig,
        relativePath: String = ""
    ): Result<List<LanBrowseItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanHost = sanitizeHost(config.host)
            val cleanShare = config.shareName.trim().trim('/', '\\')
            require(cleanShare.isNotBlank()) { "Please enter an SMB share name (e.g., Media or Public)" }
            val normalizedPath = relativePath.trim().trim('/', '\\').replace('/', '\\')

            createClient().use { client ->
                client.connect(cleanHost, config.port).use { connection ->
                    connection.authenticate(buildAuth(config)).use { session ->
                        val rawShare = session.connectShare(cleanShare)
                        val diskShare = rawShare as? DiskShare
                            ?: error("Share \"$cleanShare\" is not a browsable disk share")

                        diskShare.use { share ->
                            val entries = share.list(normalizedPath)
                            val results = mutableListOf<LanBrowseItem>()
                            for (entry in entries) {
                                val name = entry.fileName ?: continue
                                if (name == "." || name == "..") continue
                                val isDir = EnumWithValue.EnumUtils.isSet(
                                    entry.fileAttributes,
                                    FileAttributes.FILE_ATTRIBUTE_DIRECTORY
                                )
                                val childPath = if (normalizedPath.isBlank()) name else "$normalizedPath\\$name"
                                val kind = if (isDir) null else classifyMediaExtension(name)
                                if (!isDir && kind == null && !name.lowercase(Locale.US).endsWith(".m3u") && !name.lowercase(Locale.US).endsWith(".m3u8")) {
                                    continue
                                }
                                results.add(
                                    LanBrowseItem(
                                        id = "smb://$cleanHost/$cleanShare/$childPath",
                                        title = name,
                                        uri = "smb://$cleanHost/$cleanShare/${childPath.replace('\\', '/')}",
                                        isDirectory = isDir,
                                        mimeType = guessMimeType(name),
                                        sizeBytes = if (isDir) 0L else entry.endOfFile,
                                        mediaKind = kind,
                                        smbRelativePath = childPath
                                    )
                                )
                            }
                            results.sortedWith(
                                compareByDescending<LanBrowseItem> { it.isDirectory }
                                    .thenBy { it.title.lowercase(Locale.US) }
                            )
                        }
                    }
                }
            }
        }
    }

    /**
     * Queries exact file length and streams a byte range directly from an SMB2/SMB3 file
     * into the provided HTTP OutputStream for Media3 ExoPlayer playback & seeking.
     */
    fun getFileLength(config: SmbConnectionConfig, relativePath: String): Long {
        val cleanHost = sanitizeHost(config.host)
        val cleanShare = config.shareName.trim().trim('/', '\\')
        val normalizedPath = relativePath.trim().trim('/', '\\').replace('/', '\\')
        createClient().use { client ->
            client.connect(cleanHost, config.port).use { connection ->
                connection.authenticate(buildAuth(config)).use { session ->
                    val share = session.connectShare(cleanShare) as? DiskShare
                        ?: error("Unable to open SMB share $cleanShare")
                    share.use { diskShare ->
                        diskShare.openFile(
                            normalizedPath,
                            EnumSet.of(AccessMask.GENERIC_READ),
                            null,
                            SMB2ShareAccess.ALL,
                            SMB2CreateDisposition.FILE_OPEN,
                            null
                        ).use { smbFile ->
                            return smbFile.fileInformation.standardInformation.endOfFile
                        }
                    }
                }
            }
        }
    }

    fun streamFileRange(
        config: SmbConnectionConfig,
        relativePath: String,
        startOffset: Long,
        byteCount: Long,
        output: OutputStream
    ) {
        val cleanHost = sanitizeHost(config.host)
        val cleanShare = config.shareName.trim().trim('/', '\\')
        val normalizedPath = relativePath.trim().trim('/', '\\').replace('/', '\\')
        createClient().use { client ->
            client.connect(cleanHost, config.port).use { connection ->
                connection.authenticate(buildAuth(config)).use { session ->
                    val share = session.connectShare(cleanShare) as? DiskShare
                        ?: error("Unable to open SMB share $cleanShare")
                    share.use { diskShare ->
                        diskShare.openFile(
                            normalizedPath,
                            EnumSet.of(AccessMask.GENERIC_READ),
                            null,
                            SMB2ShareAccess.ALL,
                            SMB2CreateDisposition.FILE_OPEN,
                            null
                        ).use { smbFile ->
                            val buffer = ByteArray(65_536)
                            var currentOffset = startOffset
                            var remaining = byteCount
                            while (remaining > 0L) {
                                val toRead = minOf(buffer.size.toLong(), remaining).toInt()
                                val bytesRead = smbFile.read(buffer, currentOffset, 0, toRead)
                                if (bytesRead <= 0) break
                                output.write(buffer, 0, bytesRead)
                                currentOffset += bytesRead
                                remaining -= bytesRead
                            }
                            output.flush()
                        }
                    }
                }
            }
        }
    }

    companion object {
        fun sanitizeHost(raw: String): String {
            return raw.trim()
                .removePrefix("smb://")
                .removePrefix("SMB://")
                .removePrefix("\\\\")
                .substringBefore("/")
                .substringBefore("\\")
                .substringBefore(":")
                .trim()
        }

        fun classifyMediaExtension(name: String): MediaKind? {
            val lower = name.lowercase(Locale.US).substringBefore("?")
            val videoExts = listOf(".mp4", ".mkv", ".webm", ".mov", ".m4v", ".avi", ".ts", ".flv", ".wmv", ".3gp")
            val audioExts = listOf(".mp3", ".flac", ".aac", ".m4a", ".ogg", ".opus", ".wav", ".wma")
            return when {
                videoExts.any { lower.endsWith(it) } -> MediaKind.VIDEO
                audioExts.any { lower.endsWith(it) } -> MediaKind.AUDIO
                else -> null
            }
        }

        fun guessMimeType(fileName: String): String {
            val lower = fileName.lowercase(Locale.US)
            return when {
                lower.endsWith(".mp4") || lower.endsWith(".m4v") -> "video/mp4"
                lower.endsWith(".mkv") -> "video/x-matroska"
                lower.endsWith(".webm") -> "video/webm"
                lower.endsWith(".mov") -> "video/quicktime"
                lower.endsWith(".avi") -> "video/x-msvideo"
                lower.endsWith(".ts") -> "video/mp2t"
                lower.endsWith(".mp3") -> "audio/mpeg"
                lower.endsWith(".flac") -> "audio/flac"
                lower.endsWith(".aac") || lower.endsWith(".m4a") -> "audio/mp4"
                lower.endsWith(".ogg") || lower.endsWith(".opus") -> "audio/ogg"
                lower.endsWith(".wav") -> "audio/wav"
                else -> "application/octet-stream"
            }
        }
    }
}
