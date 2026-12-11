package com.example.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MediaStoreRepository(
    private val context: Context,
    private val demoMediaGenerator: LocalDemoMediaGenerator
) {

    suspend fun queryVideos(
        hiddenFolders: Set<String>,
        includeDemoCatalog: Boolean
    ): List<VideoItem> = withContext(Dispatchers.IO) {
        val deviceVideos = queryDeviceVideos(hiddenFolders)
        if (includeDemoCatalog) {
            val filteredDemos = demoMediaGenerator.getDemoVideos()
                .filterNot { it.folderName in hiddenFolders }
            deviceVideos + filteredDemos
        } else {
            deviceVideos
        }
    }

    suspend fun queryAudioTracks(
        hiddenFolders: Set<String>,
        includeDemoCatalog: Boolean
    ): List<AudioTrack> = withContext(Dispatchers.IO) {
        val deviceTracks = queryDeviceAudio(hiddenFolders)
        if (includeDemoCatalog) {
            val filteredDemos = demoMediaGenerator.getDemoAudioTracks()
                .filterNot { it.folderName in hiddenFolders }
            deviceTracks + filteredDemos
        } else {
            deviceTracks
        }
    }

    suspend fun queryAllFolderNames(): List<String> = withContext(Dispatchers.IO) {
        val folders = linkedSetOf<String>()
        folders.addAll(queryDeviceVideos(emptySet()).map { it.folderName })
        folders.addAll(queryDeviceAudio(emptySet()).map { it.folderName })
        folders.addAll(listOf("Movies", "Downloads", "Camera", "Music", "WhatsApp Video", "WhatsApp Voice Notes", "Statuses", "Recordings"))
        folders.sorted()
    }

    private fun queryDeviceVideos(hiddenFolders: Set<String>): List<VideoItem> {
        val results = mutableListOf<VideoItem>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.TITLE,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.DATE_ADDED
        )

        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                null,
                null,
                "${MediaStore.Video.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val displayNameCol = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
                val titleCol = cursor.getColumnIndex(MediaStore.Video.Media.TITLE)
                val bucketCol = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                val durationCol = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
                val widthCol = cursor.getColumnIndex(MediaStore.Video.Media.WIDTH)
                val heightCol = cursor.getColumnIndex(MediaStore.Video.Media.HEIGHT)
                val sizeCol = cursor.getColumnIndex(MediaStore.Video.Media.SIZE)
                val mimeCol = cursor.getColumnIndex(MediaStore.Video.Media.MIME_TYPE)
                val dateCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_ADDED)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val folder = (if (bucketCol >= 0) cursor.getString(bucketCol) else null)
                        ?.takeIf { it.isNotBlank() } ?: "Videos"
                    if (folder in hiddenFolders) continue

                    val rawTitle = (if (titleCol >= 0) cursor.getString(titleCol) else null)
                        ?.takeIf { it.isNotBlank() }
                        ?: (if (displayNameCol >= 0) cursor.getString(displayNameCol) else null)
                            ?.substringBeforeLast('.')
                        ?: "Video $id"

                    val contentUri = ContentUris.withAppendedId(collection, id).toString()
                    results.add(
                        VideoItem(
                            id = id,
                            title = rawTitle,
                            uri = contentUri,
                            folderName = folder,
                            durationMs = if (durationCol >= 0) cursor.getLong(durationCol) else 0L,
                            width = if (widthCol >= 0) cursor.getInt(widthCol) else 1920,
                            height = if (heightCol >= 0) cursor.getInt(heightCol) else 1080,
                            sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L,
                            mimeType = (if (mimeCol >= 0) cursor.getString(mimeCol) else null)
                                ?: "video/mp4",
                            dateAddedSec = if (dateCol >= 0) cursor.getLong(dateCol) else 0L,
                            thumbnailUri = contentUri,
                            isDemo = false
                        )
                    )
                }
            }
        }
        return results
    }

    private fun queryDeviceAudio(hiddenFolders: Set<String>): List<AudioTrack> {
        val results = mutableListOf<AudioTrack>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.SIZE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projection.add(MediaStore.Audio.Media.BUCKET_DISPLAY_NAME)
        }

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.DURATION} >= 15000"

        runCatching {
            context.contentResolver.query(
                collection,
                projection.toTypedArray(),
                selection,
                null,
                "${MediaStore.Audio.Media.TITLE} ASC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                val dateCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
                val sizeCol = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
                val bucketCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.BUCKET_DISPLAY_NAME)
                } else -1

                val albumArtBase = Uri.parse("content://media/external/audio/albumart")

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val folder = (if (bucketCol >= 0) cursor.getString(bucketCol) else null)
                        ?.takeIf { it.isNotBlank() } ?: "Music"
                    if (folder in hiddenFolders) continue

                    val albumId = if (albumIdCol >= 0) cursor.getLong(albumIdCol) else 0L
                    val artworkUri = if (albumId > 0L) {
                        ContentUris.withAppendedId(albumArtBase, albumId).toString()
                    } else null

                    val contentUri = ContentUris.withAppendedId(collection, id).toString()
                    val artist = (if (artistCol >= 0) cursor.getString(artistCol) else null)
                        ?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown Artist"
                    val album = (if (albumCol >= 0) cursor.getString(albumCol) else null)
                        ?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Singles"

                    results.add(
                        AudioTrack(
                            id = id,
                            title = (if (titleCol >= 0) cursor.getString(titleCol) else null)
                                ?.takeIf { it.isNotBlank() } ?: "Track $id",
                            artist = artist,
                            album = album,
                            albumId = albumId,
                            uri = contentUri,
                            artworkUri = artworkUri,
                            durationMs = if (durationCol >= 0) cursor.getLong(durationCol) else 0L,
                            folderName = folder,
                            dateAddedSec = if (dateCol >= 0) cursor.getLong(dateCol) else 0L,
                            sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L,
                            isDemo = false
                        )
                    )
                }
            }
        }
        return results
    }
}
