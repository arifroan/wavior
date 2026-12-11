package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaybackProgressDao {
    @Query("SELECT * FROM playback_progress ORDER BY lastPlayedAt DESC")
    fun observeAllProgress(): Flow<List<PlaybackProgressEntity>>

    @Query("SELECT * FROM playback_progress WHERE mediaUri = :uri LIMIT 1")
    suspend fun getProgress(uri: String): PlaybackProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProgress(entity: PlaybackProgressEntity)

    @Query("DELETE FROM playback_progress WHERE mediaUri = :uri")
    suspend fun deleteProgress(uri: String)

    @Query("DELETE FROM playback_progress")
    suspend fun clearAll()
}

@Dao
interface PlaylistDao {
    @Transaction
    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    fun observePlaylistsWithTracks(): Flow<List<PlaylistWithTracks>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrack(track: PlaylistTrackEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTracks(tracks: List<PlaylistTrackEntity>)

    @Query("DELETE FROM playlist_tracks WHERE id = :entryId")
    suspend fun removeTrack(entryId: Long)
}

@Dao
interface StreamHistoryDao {
    @Query("SELECT * FROM stream_history ORDER BY lastPlayedAt DESC LIMIT 100")
    fun observeHistory(): Flow<List<StreamHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStream(entry: StreamHistoryEntity)

    @Query("DELETE FROM stream_history WHERE url = :url")
    suspend fun deleteStream(url: String)

    @Query("DELETE FROM stream_history")
    suspend fun clearHistory()
}

@Dao
interface HiddenFolderDao {
    @Query("SELECT * FROM hidden_folders ORDER BY folderName ASC")
    fun observeHiddenFolders(): Flow<List<HiddenFolderEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addHiddenFolder(folder: HiddenFolderEntity)

    @Query("DELETE FROM hidden_folders WHERE folderName = :folderName")
    suspend fun removeHiddenFolder(folderName: String)
}

@Dao
interface NetworkShareDao {
    @Query("SELECT * FROM network_shares ORDER BY addedAt DESC")
    fun observeShares(): Flow<List<NetworkShareEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertShare(share: NetworkShareEntity): Long

    @Query("DELETE FROM network_shares WHERE id = :id")
    suspend fun deleteShare(id: Long)
}

@Dao
interface ImportedPlaylistDao {
    @Transaction
    @Query("SELECT * FROM imported_playlists ORDER BY updatedAt DESC")
    fun observeImportedPlaylists(): Flow<List<ImportedPlaylistWithItems>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: ImportedPlaylistEntity): Long

    @Query("UPDATE imported_playlists SET name = :name, updatedAt = :updatedAt WHERE id = :playlistId")
    suspend fun renamePlaylist(playlistId: Long, name: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE imported_playlists SET format = :format, updatedAt = :updatedAt WHERE id = :playlistId")
    suspend fun updatePlaylistMeta(playlistId: Long, format: String, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM imported_playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<ImportedPlaylistItemEntity>)

    @Query("DELETE FROM imported_playlist_items WHERE playlistId = :playlistId")
    suspend fun clearItemsForPlaylist(playlistId: Long)

    @Query("DELETE FROM imported_playlist_items WHERE id = :itemId")
    suspend fun deleteItem(itemId: Long)

    @Transaction
    suspend fun replacePlaylistItems(
        playlistId: Long,
        format: String,
        items: List<ImportedPlaylistItemEntity>
    ) {
        clearItemsForPlaylist(playlistId)
        insertItems(items)
        updatePlaylistMeta(playlistId, format)
    }
}
