package com.example.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(tableName = "playback_progress")
data class PlaybackProgressEntity(
    @PrimaryKey val mediaUri: String,
    val positionMs: Long,
    val durationMs: Long,
    val lastPlayedAt: Long,
    val mediaKind: String,
    val title: String,
    val artworkUri: String? = null
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "playlist_tracks",
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["playlistId"])]
)
data class PlaylistTrackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val playlistId: Long,
    val trackUri: String,
    val title: String,
    val artist: String,
    val album: String,
    val artworkUri: String?,
    val durationMs: Long,
    val addedAt: Long = System.currentTimeMillis()
)

data class PlaylistWithTracks(
    @Embedded val playlist: PlaylistEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "playlistId"
    )
    val tracks: List<PlaylistTrackEntity>
)

@Entity(tableName = "stream_history")
data class StreamHistoryEntity(
    @PrimaryKey val url: String,
    val title: String,
    val protocol: String,
    val lastPlayedAt: Long,
    val audioOnly: Boolean = false
)

@Entity(tableName = "hidden_folders")
data class HiddenFolderEntity(
    @PrimaryKey val folderName: String,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "network_shares")
data class NetworkShareEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val protocol: String,
    val hostUrl: String,
    val sharePath: String = "",
    val username: String = "",
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "imported_playlists")
data class ImportedPlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val format: String,           // "M3U", "M3U8", "PLS"
    val sourceType: String,       // "LOCAL" or "REMOTE"
    val sourceUri: String,        // Remote URL or local file display/URI reference
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "imported_playlist_items",
    foreignKeys = [
        ForeignKey(
            entity = ImportedPlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["playlistId"])]
)
data class ImportedPlaylistItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val playlistId: Long,
    val orderIndex: Int,
    val title: String,
    val artist: String,
    val url: String,
    val groupName: String,
    val logoUrl: String?,
    val durationMs: Long,
    val protocol: String,
    val isAudio: Boolean,
    val isLocalSource: Boolean
)

data class ImportedPlaylistWithItems(
    @Embedded val playlist: ImportedPlaylistEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "playlistId"
    )
    val items: List<ImportedPlaylistItemEntity>
) {
    val orderedItems: List<ImportedPlaylistItemEntity>
        get() = items.sortedBy { it.orderIndex }
}
