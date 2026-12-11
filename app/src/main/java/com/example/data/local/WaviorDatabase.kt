package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        PlaybackProgressEntity::class,
        PlaylistEntity::class,
        PlaylistTrackEntity::class,
        StreamHistoryEntity::class,
        HiddenFolderEntity::class,
        NetworkShareEntity::class,
        ImportedPlaylistEntity::class,
        ImportedPlaylistItemEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class WaviorDatabase : RoomDatabase() {
    abstract fun playbackProgressDao(): PlaybackProgressDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun streamHistoryDao(): StreamHistoryDao
    abstract fun hiddenFolderDao(): HiddenFolderDao
    abstract fun networkShareDao(): NetworkShareDao
    abstract fun importedPlaylistDao(): ImportedPlaylistDao

    companion object {
        @Volatile
        private var INSTANCE: WaviorDatabase? = null

        fun getInstance(context: Context): WaviorDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    WaviorDatabase::class.java,
                    "wavior_local.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
