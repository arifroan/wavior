package com.example.data

import java.io.File
import java.net.URL
import java.util.Locale

enum class PlaylistFileFormat(val badge: String) {
    M3U("M3U"),
    M3U8("M3U8"),
    PLS("PLS")
}

data class ParsedPlaylistEntry(
    val title: String,
    val artist: String,
    val url: String,
    val group: String,
    val logoUrl: String?,
    val durationMs: Long,
    val protocol: StreamProtocol,
    val isAudio: Boolean,
    val isLocalSource: Boolean
)

data class ParsedPlaylistResult(
    val format: PlaylistFileFormat,
    val suggestedName: String?,
    val entries: List<ParsedPlaylistEntry>
)

/**
 * Unified parser for M3U, M3U8 (extended IPTV & offline media playlists), and PLS (INI [playlist])
 * files. Supports remote URL resolution, offline local paths, and matching relative filenames
 * against indexed device MediaStore audio/video libraries.
 */
object PlaylistFileParser {

    private val logoRegex = Regex("""tvg-logo="([^"]+)"""", RegexOption.IGNORE_CASE)
    private val groupRegex = Regex("""group-title="([^"]+)"""", RegexOption.IGNORE_CASE)
    private val tvgNameRegex = Regex("""tvg-name="([^"]+)"""", RegexOption.IGNORE_CASE)
    private val extInfDurationRegex = Regex("""^#EXTINF\s*:\s*(-?\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)
    private val plsEntryRegex = Regex("""^(File|Title|Length|Group)(\d+)\s*=\s*(.*)$""", RegexOption.IGNORE_CASE)

    private val videoExtensions = setOf("mp4", "mkv", "webm", "mov", "m4v", "avi", "ts", "flv", "3gp", "mpd")
    private val audioExtensions = setOf("mp3", "wav", "flac", "aac", "ogg", "opus", "m4a", "wma", "amr", "aiff")

    fun parse(
        rawText: String,
        fileNameOrUrl: String? = null,
        baseUrl: String? = null,
        localAudioIndex: List<AudioTrack> = emptyList(),
        localVideoIndex: List<VideoItem> = emptyList()
    ): ParsedPlaylistResult {
        val cleaned = rawText.removePrefix("\uFEFF").trim()
        if (cleaned.isEmpty()) {
            return ParsedPlaylistResult(
                format = detectFormat(cleaned, fileNameOrUrl),
                suggestedName = null,
                entries = emptyList()
            )
        }

        val format = detectFormat(cleaned, fileNameOrUrl)
        return when (format) {
            PlaylistFileFormat.PLS -> parsePls(cleaned, baseUrl, localAudioIndex, localVideoIndex)
            PlaylistFileFormat.M3U, PlaylistFileFormat.M3U8 ->
                parseM3u(cleaned, format, fileNameOrUrl, baseUrl, localAudioIndex, localVideoIndex)
        }
    }

    fun detectFormat(rawText: String, fileNameOrUrl: String?): PlaylistFileFormat {
        val lowerHint = fileNameOrUrl.orEmpty().lowercase(Locale.US).substringBefore("?")
        val lowerBody = rawText.take(512).lowercase(Locale.US)
        return when {
            lowerHint.endsWith(".pls") ||
                lowerBody.contains("[playlist]") ||
                lowerBody.lines().any { it.trim().startsWith("file1=") } -> PlaylistFileFormat.PLS
            lowerHint.endsWith(".m3u8") -> PlaylistFileFormat.M3U8
            else -> PlaylistFileFormat.M3U
        }
    }

    private fun parsePls(
        rawText: String,
        baseUrl: String?,
        localAudioIndex: List<AudioTrack>,
        localVideoIndex: List<VideoItem>
    ): ParsedPlaylistResult {
        val files = sortedMapOf<Int, String>()
        val titles = mutableMapOf<Int, String>()
        val lengths = mutableMapOf<Int, Long>()
        val groups = mutableMapOf<Int, String>()
        var suggestedName: String? = null

        for (rawLine in rawText.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith(";") || line.startsWith("#")) continue
            if (line.equals("[playlist]", ignoreCase = true)) continue

            if (line.startsWith("PlaylistName=", ignoreCase = true) || line.startsWith("X-GNOME-Title=", ignoreCase = true)) {
                suggestedName = line.substringAfter('=').trim().ifBlank { null }
                continue
            }

            val match = plsEntryRegex.matchEntire(line) ?: continue
            val key = match.groupValues[1].lowercase(Locale.US)
            val index = match.groupValues[2].toIntOrNull() ?: continue
            val value = match.groupValues[3].trim()
            if (value.isEmpty()) continue

            when (key) {
                "file" -> files[index] = value
                "title" -> titles[index] = value
                "length" -> {
                    val secs = value.toLongOrNull() ?: -1L
                    lengths[index] = if (secs > 0L) secs * 1000L else 0L
                }
                "group" -> groups[index] = value
            }
        }

        val entries = mutableListOf<ParsedPlaylistEntry>()
        files.forEach { (idx, rawTarget) ->
            val resolved = resolveEntryTarget(rawTarget, baseUrl, localAudioIndex, localVideoIndex)
            val rawTitle = titles[idx]?.takeIf { it.isNotBlank() }
                ?: resolved.matchedTitle
                ?: extractFallbackTitle(resolved.uri, "Station $idx")
            val (artist, title) = splitArtistAndTitle(rawTitle, resolved.matchedArtist)
            val group = groups[idx]?.takeIf { it.isNotBlank() }
                ?: if (resolved.isLocal) "Offline Library" else "PLS Radio"
            val isAudio = classifyIsAudio(
                uri = resolved.uri,
                group = group,
                title = title,
                format = PlaylistFileFormat.PLS,
                matchedIsAudio = resolved.matchedIsAudio
            )
            val protocol = if (isAudio && detectStreamProtocol(resolved.uri) == StreamProtocol.STREAM) {
                StreamProtocol.AUDIO
            } else {
                detectStreamProtocol(resolved.uri)
            }

            entries.add(
                ParsedPlaylistEntry(
                    title = title,
                    artist = artist,
                    url = resolved.uri,
                    group = group,
                    logoUrl = resolved.matchedArtwork,
                    durationMs = lengths[idx]?.takeIf { it > 0L } ?: resolved.matchedDurationMs,
                    protocol = protocol,
                    isAudio = isAudio,
                    isLocalSource = resolved.isLocal
                )
            )
        }

        return ParsedPlaylistResult(
            format = PlaylistFileFormat.PLS,
            suggestedName = suggestedName,
            entries = entries
        )
    }

    private fun parseM3u(
        rawText: String,
        format: PlaylistFileFormat,
        fileNameOrUrl: String?,
        baseUrl: String?,
        localAudioIndex: List<AudioTrack>,
        localVideoIndex: List<VideoItem>
    ): ParsedPlaylistResult {
        val lines = rawText.lines().map { it.trim() }.filter { it.isNotEmpty() }

        // If this remote .m3u8 is an actual HLS media/master manifest (not a multi-channel playlist),
        // wrap the manifest URL itself as a single playable HLS stream entry.
        val isHlsManifest = baseUrl != null && lines.any {
            it.startsWith("#EXT-X-TARGETDURATION", ignoreCase = true) ||
                it.startsWith("#EXT-X-MEDIA-SEQUENCE", ignoreCase = true) ||
                it.startsWith("#EXT-X-STREAM-INF", ignoreCase = true)
        }
        if (isHlsManifest && baseUrl != null) {
            val streamTitle = fileNameOrUrl
                ?.substringAfterLast('/')
                ?.substringBefore('?')
                ?.substringBeforeLast('.')
                ?.replace('_', ' ')
                ?.replace('-', ' ')
                ?.ifBlank { null }
                ?: "HLS Live Stream"
            return ParsedPlaylistResult(
                format = PlaylistFileFormat.M3U8,
                suggestedName = streamTitle,
                entries = listOf(
                    ParsedPlaylistEntry(
                        title = streamTitle,
                        artist = "HLS Stream",
                        url = baseUrl,
                        group = "HLS Streams",
                        logoUrl = null,
                        durationMs = 0L,
                        protocol = StreamProtocol.HLS,
                        isAudio = false,
                        isLocalSource = false
                    )
                )
            )
        }

        val entries = mutableListOf<ParsedPlaylistEntry>()
        var suggestedName: String? = null
        var pendingTitle: String? = null
        var pendingArtist: String? = null
        var pendingGroup = "General"
        var pendingLogo: String? = null
        var pendingDurationMs = 0L

        for (line in lines) {
            when {
                line.startsWith("#PLAYLIST:", ignoreCase = true) -> {
                    suggestedName = line.substringAfter(':').trim().ifBlank { null }
                }
                line.startsWith("#EXTGRP:", ignoreCase = true) -> {
                    pendingGroup = line.substringAfter(':').trim().ifBlank { "General" }
                }
                line.startsWith("#EXTART:", ignoreCase = true) -> {
                    pendingArtist = line.substringAfter(':').trim().ifBlank { null }
                }
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    val durSec = extInfDurationRegex.find(line)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                    pendingDurationMs = if (durSec != null && durSec > 0.0) (durSec * 1000.0).toLong() else 0L
                    pendingLogo = logoRegex.find(line)?.groupValues?.getOrNull(1)
                    val parsedGroup = groupRegex.find(line)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
                    if (parsedGroup != null) {
                        pendingGroup = parsedGroup
                    }
                    val commaTitle = line.substringAfterLast(',', "").trim().ifBlank { null }
                    val tvgName = tvgNameRegex.find(line)?.groupValues?.getOrNull(1)?.trim()?.ifBlank { null }
                    pendingTitle = commaTitle ?: tvgName
                }
                !line.startsWith("#") -> {
                    val resolved = resolveEntryTarget(line, baseUrl, localAudioIndex, localVideoIndex)
                    val rawTitle = pendingTitle
                        ?: resolved.matchedTitle
                        ?: extractFallbackTitle(resolved.uri, "Item ${entries.size + 1}")
                    val (parsedArtist, cleanTitle) = splitArtistAndTitle(
                        rawTitle = rawTitle,
                        explicitArtist = pendingArtist ?: resolved.matchedArtist
                    )
                    val group = if (pendingGroup == "General" && resolved.isLocal) "Offline Library" else pendingGroup
                    val isAudio = classifyIsAudio(
                        uri = resolved.uri,
                        group = group,
                        title = cleanTitle,
                        format = format,
                        matchedIsAudio = resolved.matchedIsAudio
                    )
                    val protocol = if (isAudio && detectStreamProtocol(resolved.uri) == StreamProtocol.STREAM) {
                        StreamProtocol.AUDIO
                    } else {
                        detectStreamProtocol(resolved.uri)
                    }

                    entries.add(
                        ParsedPlaylistEntry(
                            title = cleanTitle,
                            artist = parsedArtist,
                            url = resolved.uri,
                            group = group,
                            logoUrl = pendingLogo ?: resolved.matchedArtwork,
                            durationMs = pendingDurationMs.takeIf { it > 0L } ?: resolved.matchedDurationMs,
                            protocol = protocol,
                            isAudio = isAudio,
                            isLocalSource = resolved.isLocal
                        )
                    )

                    pendingTitle = null
                    pendingArtist = null
                    pendingGroup = "General"
                    pendingLogo = null
                    pendingDurationMs = 0L
                }
            }
        }

        return ParsedPlaylistResult(
            format = format,
            suggestedName = suggestedName,
            entries = entries
        )
    }

    private data class ResolvedTarget(
        val uri: String,
        val isLocal: Boolean,
        val matchedTitle: String? = null,
        val matchedArtist: String? = null,
        val matchedArtwork: String? = null,
        val matchedDurationMs: Long = 0L,
        val matchedIsAudio: Boolean? = null
    )

    private fun resolveEntryTarget(
        rawPath: String,
        baseUrl: String?,
        localAudioIndex: List<AudioTrack>,
        localVideoIndex: List<VideoItem>
    ): ResolvedTarget {
        val trimmed = rawPath.trim()
        val lower = trimmed.lowercase(Locale.US)

        // Direct network URI
        if (lower.startsWith("http://") || lower.startsWith("https://") ||
            lower.startsWith("rtsp://") || lower.startsWith("rtmp://")
        ) {
            return ResolvedTarget(uri = trimmed, isLocal = false)
        }

        // Direct Android content:// or file:// URI
        if (lower.startsWith("content://") || lower.startsWith("file://")) {
            return ResolvedTarget(uri = trimmed, isLocal = true)
        }

        // Relative entry inside a remote playlist
        if (!baseUrl.isNullOrBlank() && (baseUrl.startsWith("http://", true) || baseUrl.startsWith("https://", true))) {
            val resolved = runCatching { URL(URL(baseUrl), trimmed).toString() }.getOrElse { trimmed }
            return ResolvedTarget(uri = resolved, isLocal = false)
        }

        // Local filesystem path or relative filename exported from desktop/Android players:
        // First check direct file existence, then match filename/stem against device MediaStore index.
        val normalizedSlashes = trimmed.replace('\\', '/')
        val fileCandidate = File(normalizedSlashes)
        if (fileCandidate.isAbsolute && fileCandidate.exists()) {
            return ResolvedTarget(uri = android.net.Uri.fromFile(fileCandidate).toString(), isLocal = true)
        }

        val targetFileName = normalizedSlashes.substringAfterLast('/').trim()
        val targetStem = targetFileName.substringBeforeLast('.').trim()

        val matchedAudio = localAudioIndex.firstOrNull { track ->
            val trackFile = track.uri.substringAfterLast('/').substringBefore('?')
            trackFile.equals(targetFileName, ignoreCase = true) ||
                track.title.equals(targetStem, ignoreCase = true) ||
                track.title.equals(targetFileName, ignoreCase = true)
        }
        if (matchedAudio != null) {
            return ResolvedTarget(
                uri = matchedAudio.uri,
                isLocal = true,
                matchedTitle = matchedAudio.title,
                matchedArtist = matchedAudio.artist,
                matchedArtwork = matchedAudio.artworkUri,
                matchedDurationMs = matchedAudio.durationMs,
                matchedIsAudio = true
            )
        }

        val matchedVideo = localVideoIndex.firstOrNull { video ->
            val videoFile = video.uri.substringAfterLast('/').substringBefore('?')
            videoFile.equals(targetFileName, ignoreCase = true) ||
                video.title.equals(targetStem, ignoreCase = true) ||
                video.title.equals(targetFileName, ignoreCase = true)
        }
        if (matchedVideo != null) {
            return ResolvedTarget(
                uri = matchedVideo.uri,
                isLocal = true,
                matchedTitle = matchedVideo.title,
                matchedArtist = matchedVideo.folderName,
                matchedArtwork = matchedVideo.thumbnailUri,
                matchedDurationMs = matchedVideo.durationMs,
                matchedIsAudio = false
            )
        }

        val fallbackUri = if (normalizedSlashes.startsWith("/")) {
            "file://$normalizedSlashes"
        } else {
            trimmed
        }
        return ResolvedTarget(uri = fallbackUri, isLocal = true)
    }

    private fun splitArtistAndTitle(rawTitle: String, explicitArtist: String?): Pair<String, String> {
        if (!explicitArtist.isNullOrBlank()) {
            return explicitArtist to rawTitle
        }
        val sepIndex = rawTitle.indexOf(" - ")
        return if (sepIndex in 1 until rawTitle.length - 3) {
            val artist = rawTitle.substring(0, sepIndex).trim()
            val title = rawTitle.substring(sepIndex + 3).trim()
            artist to title
        } else {
            "Playlist Stream" to rawTitle
        }
    }

    private fun classifyIsAudio(
        uri: String,
        group: String,
        title: String,
        format: PlaylistFileFormat,
        matchedIsAudio: Boolean?
    ): Boolean {
        if (matchedIsAudio != null) return matchedIsAudio
        val ext = uri.substringBefore('?').substringBefore('#').substringAfterLast('.', "").lowercase(Locale.US)
        if (ext in audioExtensions) return true
        if (ext in videoExtensions || ext == "m3u8") return false

        val hintText = "$group $title".lowercase(Locale.US)
        if (hintText.contains("radio") || hintText.contains("music") ||
            hintText.contains("audio") || hintText.contains("podcast") ||
            hintText.contains("fm") || hintText.contains("lossless")
        ) {
            return true
        }
        if (hintText.contains("cinema") || hintText.contains("video") ||
            hintText.contains("tv") || hintText.contains("movie") || hintText.contains("4k")
        ) {
            return false
        }
        // PLS files are overwhelmingly audio/radio playlists unless a video extension is present
        return format == PlaylistFileFormat.PLS
    }

    private fun extractFallbackTitle(uri: String, fallback: String): String {
        val last = uri.substringAfterLast('/').substringBefore('?').substringBefore('#')
        val decoded = runCatching { java.net.URLDecoder.decode(last, "UTF-8") }.getOrDefault(last)
        return decoded.substringBeforeLast('.').ifBlank { fallback }
    }
}
