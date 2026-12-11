package com.example.data

import java.util.Locale

enum class MediaKind {
    VIDEO,
    AUDIO,
    STREAM
}

enum class DecoderPreference(val label: String, val subtitle: String) {
    AUTO_FALLBACK("Auto Fallback", "Prefer hardware MediaCodec, seamlessly fall back to software"),
    HARDWARE("Hardware MediaCodec", "Lowest battery usage with GPU-accelerated decoding"),
    SOFTWARE("Software", "Maximum format compatibility via CPU decoding")
}

enum class AppThemeMode(val label: String) {
    AMOLED("Pure AMOLED Black"),
    DYNAMIC("Dynamic Material You"),
    SYSTEM("System Default")
}

enum class VideoSortOption(val label: String) {
    DATE("Date Added"),
    NAME("Name"),
    SIZE("File Size"),
    DURATION("Duration")
}

enum class VideoFilterChip(val label: String) {
    ALL("All"),
    CONTINUE_WATCHING("Continue Watching"),
    CAMERA("Camera"),
    DOWNLOADS("Downloads"),
    MOVIES("Movies")
}

enum class VideoAspectMode(val label: String) {
    FIT("Fit"),
    FILL("Fill"),
    STRETCH("Stretch")
}

enum class StreamProtocol(val badge: String) {
    HLS("HLS"),
    DASH("DASH"),
    MP4("MP4"),
    MKV("MKV"),
    AUDIO("AUDIO"),
    STREAM("NET")
}

enum class ShareProtocol(val label: String) {
    DLNA("DLNA / UPnP"),
    WEBDAV("WebDAV"),
    HTTP("HTTP Index"),
    SMB("SMB / Samba")
}

data class VideoItem(
    val id: Long,
    val title: String,
    val uri: String,
    val folderName: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val mimeType: String,
    val dateAddedSec: Long,
    val thumbnailUri: String? = null,
    val isDemo: Boolean = false
) {
    val resolutionLabel: String
        get() {
            val maxDim = maxOf(width, height)
            val minDim = minOf(width, height)
            return when {
                maxDim >= 3840 || minDim >= 2160 -> "4K"
                maxDim >= 2560 || minDim >= 1440 -> "1440p"
                maxDim >= 1920 || minDim >= 1080 -> "1080p"
                maxDim >= 1280 || minDim >= 720 -> "720p"
                maxDim >= 854 || minDim >= 480 -> "480p"
                maxDim > 0 -> "${minDim}p"
                else -> "HD"
            }
        }
}

data class AudioTrack(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val uri: String,
    val artworkUri: String?,
    val durationMs: Long,
    val folderName: String,
    val dateAddedSec: Long,
    val sizeBytes: Long,
    val isDemo: Boolean = false
)

data class AlbumGroup(
    val albumId: Long,
    val name: String,
    val artist: String,
    val artworkUri: String?,
    val tracks: List<AudioTrack>
)

data class ArtistGroup(
    val name: String,
    val albumCount: Int,
    val tracks: List<AudioTrack>
)

data class M3uChannel(
    val id: String,
    val title: String,
    val url: String,
    val group: String,
    val logoUrl: String?,
    val protocol: StreamProtocol
)

data class DlnaDevice(
    val udn: String,
    val friendlyName: String,
    val locationUrl: String,
    val controlUrl: String?,
    val manufacturer: String,
    val ipAddress: String = "",
    val modelName: String = ""
)

data class SmbHost(
    val hostName: String,
    val ipAddress: String,
    val port: Int = 445,
    val discoverySource: String = "LAN"
)

data class SmbConnectionConfig(
    val displayName: String,
    val host: String,
    val port: Int = 445,
    val shareName: String,
    val username: String = "",
    val password: String = "",
    val domain: String = "",
    val isGuest: Boolean = true
)

data class LanBrowseItem(
    val id: String,
    val title: String,
    val uri: String,
    val isDirectory: Boolean,
    val mimeType: String? = null,
    val sizeBytes: Long = 0L,
    val mediaKind: MediaKind? = null,
    val smbRelativePath: String? = null
)

data class UserSettings(
    val decoderPreference: DecoderPreference = DecoderPreference.AUTO_FALLBACK,
    val resumePlayback: Boolean = true,
    val seekIntervalSeconds: Int = 10,
    val autoPlayNext: Boolean = true,
    val themeMode: AppThemeMode = AppThemeMode.AMOLED,
    val demoCatalogEnabled: Boolean = true,
    val defaultVideosFolderView: Boolean = true,
    val eqEnabled: Boolean = false,
    val eqPresetName: String = "Flat",
    val bassBoostStrength: Int = 0
)

fun formatDuration(durationMs: Long): String {
    if (durationMs <= 0L) return "0:00"
    val totalSeconds = durationMs / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "—"
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    return when {
        bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
        bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
        bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
        else -> "$bytes B"
    }
}

fun detectStreamProtocol(url: String): StreamProtocol {
    val lower = url.lowercase(Locale.US).substringBefore("?")
    return when {
        lower.endsWith(".m3u8") || lower.contains("/hls/") -> StreamProtocol.HLS
        lower.endsWith(".mpd") || lower.contains("/dash/") -> StreamProtocol.DASH
        lower.endsWith(".mp4") || lower.endsWith(".m4v") || lower.endsWith(".mov") -> StreamProtocol.MP4
        lower.endsWith(".mkv") || lower.endsWith(".webm") -> StreamProtocol.MKV
        lower.endsWith(".mp3") || lower.endsWith(".aac") || lower.endsWith(".flac") ||
            lower.endsWith(".ogg") || lower.endsWith(".opus") || lower.endsWith(".wav") ||
            lower.endsWith(".m4a") -> StreamProtocol.AUDIO
        else -> StreamProtocol.STREAM
    }
}

fun isLikelyAudioUrl(url: String): Boolean {
    return detectStreamProtocol(url) == StreamProtocol.AUDIO
}
