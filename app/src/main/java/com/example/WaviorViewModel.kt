package com.example

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AlbumGroup
import com.example.data.AppThemeMode
import com.example.data.ArtistGroup
import com.example.data.AudioTrack
import com.example.data.DecoderPreference
import com.example.data.DlnaDevice
import com.example.data.LanBrowseItem
import com.example.data.LocalDemoMediaGenerator
import com.example.data.MediaKind
import com.example.data.MediaStoreRepository
import com.example.data.NetworkMediaRepository
import com.example.data.ParsedPlaylistResult
import com.example.data.SettingsDataStore
import com.example.data.ShareProtocol
import com.example.data.SmbConnectionConfig
import com.example.data.SmbHost
import com.example.data.SmbNetworkClient
import com.example.data.UserSettings
import com.example.data.VideoFilterChip
import com.example.data.VideoItem
import com.example.data.VideoSortOption
import com.example.data.WaviorLocalHttpServer
import com.example.data.local.HiddenFolderEntity
import com.example.data.local.ImportedPlaylistEntity
import com.example.data.local.ImportedPlaylistItemEntity
import com.example.data.local.ImportedPlaylistWithItems
import com.example.data.local.NetworkShareEntity
import com.example.data.local.PlaybackProgressEntity
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistTrackEntity
import com.example.data.local.PlaylistWithTracks
import com.example.data.local.StreamHistoryEntity
import com.example.data.local.WaviorDatabase
import com.example.player.WaviorCacheManager
import com.example.player.WaviorPlayerManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LanBrowserState(
    val isScanningNetwork: Boolean = false,
    val scanStage: String = "",
    val localIpAddress: String? = null,
    val dlnaDevices: List<DlnaDevice> = emptyList(),
    val smbHosts: List<SmbHost> = emptyList(),
    val smbPromptDraft: SmbConnectionConfig? = null,
    val isProbingSmbShares: Boolean = false,
    val probedSmbShares: List<String> = emptyList(),
    val probeError: String? = null,
    val activeProtocol: ShareProtocol? = null,
    val activeBrowseTitle: String? = null,
    val activeBrowseItems: List<LanBrowseItem> = emptyList(),
    val activeDlnaControlUrl: String? = null,
    val activeHttpUrl: String? = null,
    val activeHttpPreferWebDav: Boolean = false,
    val activeSmbConfig: SmbConnectionConfig? = null,
    val activeSmbPath: String = "",
    val browseBreadcrumb: List<Pair<String, String>> = emptyList(),
    val isBrowsing: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

enum class PlaylistMediaFilter(val label: String) {
    ALL("All"),
    VIDEO("Video"),
    AUDIO("Audio")
}

data class PlaylistImportState(
    val isLoading: Boolean = false,
    val selectedPlaylistId: Long? = null,
    val selectedGroup: String = "All",
    val mediaFilter: PlaylistMediaFilter = PlaylistMediaFilter.ALL,
    val searchQuery: String = "",
    val error: String? = null
)

class WaviorViewModel(application: Application) : AndroidViewModel(application) {

    private val database = WaviorDatabase.getInstance(application)
    private val demoMediaGenerator = LocalDemoMediaGenerator(application)
    private val networkRepo = NetworkMediaRepository(application)
    private val localHttpServer = WaviorLocalHttpServer(demoMediaGenerator, networkRepo.smbClient).apply { start() }
    private val mediaStoreRepo = MediaStoreRepository(application, demoMediaGenerator)
    private val settingsStore = SettingsDataStore(application)

    val sampleStreams: List<Pair<String, String>>
        get() = localHttpServer.sampleStreamUrls()

    val playerManager = WaviorPlayerManager(
        context = application,
        progressDao = database.playbackProgressDao(),
        streamHistoryDao = database.streamHistoryDao(),
        demoMediaGenerator = demoMediaGenerator
    )

    val settings: StateFlow<UserSettings> = settingsStore.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = UserSettings()
    )

    val progressMap: StateFlow<Map<String, PlaybackProgressEntity>> = database
        .playbackProgressDao()
        .observeAllProgress()
        .combine(MutableStateFlow(Unit)) { list, _ -> list.associateBy { it.mediaUri } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyMap())

    val playlists: StateFlow<List<PlaylistWithTracks>> = database
        .playlistDao()
        .observePlaylistsWithTracks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val streamHistory: StateFlow<List<StreamHistoryEntity>> = database
        .streamHistoryDao()
        .observeHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val hiddenFolders: StateFlow<List<HiddenFolderEntity>> = database
        .hiddenFolderDao()
        .observeHiddenFolders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val savedShares: StateFlow<List<NetworkShareEntity>> = database
        .networkShareDao()
        .observeShares()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val importedPlaylists: StateFlow<List<ImportedPlaylistWithItems>> = database
        .importedPlaylistDao()
        .observeImportedPlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    private val _videos = MutableStateFlow<List<VideoItem>>(emptyList())
    val videos: StateFlow<List<VideoItem>> = _videos.asStateFlow()

    private val _audioTracks = MutableStateFlow<List<AudioTrack>>(emptyList())
    val audioTracks: StateFlow<List<AudioTrack>> = _audioTracks.asStateFlow()

    private val _availableFolders = MutableStateFlow<List<String>>(emptyList())
    val availableFolders: StateFlow<List<String>> = _availableFolders.asStateFlow()

    private val _isScanningLibrary = MutableStateFlow(false)
    val isScanningLibrary: StateFlow<Boolean> = _isScanningLibrary.asStateFlow()

    private val _videoSearchQuery = MutableStateFlow("")
    val videoSearchQuery: StateFlow<String> = _videoSearchQuery.asStateFlow()

    private val _videoSortOption = MutableStateFlow(VideoSortOption.DATE)
    val videoSortOption: StateFlow<VideoSortOption> = _videoSortOption.asStateFlow()

    private val _videoFilterChip = MutableStateFlow(VideoFilterChip.ALL)
    val videoFilterChip: StateFlow<VideoFilterChip> = _videoFilterChip.asStateFlow()

    private val _isFolderView = MutableStateFlow(true)
    val isFolderView: StateFlow<Boolean> = _isFolderView.asStateFlow()

    private val _musicSearchQuery = MutableStateFlow("")
    val musicSearchQuery: StateFlow<String> = _musicSearchQuery.asStateFlow()

    private val _playlistImportState = MutableStateFlow(PlaylistImportState())
    val playlistImportState: StateFlow<PlaylistImportState> = _playlistImportState.asStateFlow()

    private val _lanState = MutableStateFlow(LanBrowserState())
    val lanState: StateFlow<LanBrowserState> = _lanState.asStateFlow()

    private val _cacheSizeBytes = MutableStateFlow(0L)
    val cacheSizeBytes: StateFlow<Long> = _cacheSizeBytes.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    val albums: StateFlow<List<AlbumGroup>> = _audioTracks
        .combine(_musicSearchQuery) { tracks, query ->
            val filtered = if (query.isBlank()) tracks else tracks.filter {
                it.album.contains(query, true) || it.artist.contains(query, true)
            }
            filtered.groupBy { it.album }.map { (albumName, groupTracks) ->
                AlbumGroup(
                    albumId = groupTracks.first().albumId,
                    name = albumName,
                    artist = groupTracks.first().artist,
                    artworkUri = groupTracks.firstNotNullOfOrNull { it.artworkUri },
                    tracks = groupTracks
                )
            }.sortedBy { it.name }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val artists: StateFlow<List<ArtistGroup>> = _audioTracks
        .combine(_musicSearchQuery) { tracks, query ->
            val filtered = if (query.isBlank()) tracks else tracks.filter {
                it.artist.contains(query, true)
            }
            filtered.groupBy { it.artist }.map { (artistName, groupTracks) ->
                ArtistGroup(
                    name = artistName,
                    albumCount = groupTracks.map { it.album }.distinct().size,
                    tracks = groupTracks
                )
            }.sortedBy { it.name }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    init {
        viewModelScope.launch {
            combine(settings, hiddenFolders) { userSettings, hidden ->
                userSettings to hidden.map { it.folderName }.toSet()
            }.collect { (userSettings, hiddenSet) ->
                playerManager.updatePreferences(
                    resumePlayback = userSettings.resumePlayback,
                    autoPlayNext = userSettings.autoPlayNext,
                    eqEnabled = userSettings.eqEnabled,
                    eqPresetName = userSettings.eqPresetName,
                    bassBoostStrength = userSettings.bassBoostStrength
                )
                refreshLibraryInternal(hiddenSet, userSettings.demoCatalogEnabled)
            }
        }
        var initialViewApplied = false
        viewModelScope.launch {
            settingsStore.settingsFlow.collect { userSettings ->
                if (!initialViewApplied) {
                    _isFolderView.value = userSettings.defaultVideosFolderView
                    initialViewApplied = true
                }
            }
        }
        refreshCacheSize()
        _lanState.update { it.copy(localIpAddress = networkRepo.getLocalWifiIpv4()) }
        viewModelScope.launch {
            demoMediaGenerator.prewarmPrimaryDemoVideo()
        }
    }

    fun rescanLibrary() {
        viewModelScope.launch {
            val hiddenSet = hiddenFolders.value.map { it.folderName }.toSet()
            refreshLibraryInternal(hiddenSet, settings.value.demoCatalogEnabled)
            showMessage("Library refreshed")
        }
    }

    private suspend fun refreshLibraryInternal(hiddenSet: Set<String>, includeDemo: Boolean) {
        _isScanningLibrary.value = true
        _videos.value = mediaStoreRepo.queryVideos(hiddenSet, includeDemo)
        _audioTracks.value = mediaStoreRepo.queryAudioTracks(hiddenSet, includeDemo)
        _availableFolders.value = mediaStoreRepo.queryAllFolderNames()
        _isScanningLibrary.value = false
    }

    fun setVideoSearchQuery(query: String) {
        _videoSearchQuery.value = query
    }

    fun setVideoSortOption(option: VideoSortOption) {
        _videoSortOption.value = option
    }

    fun setVideoFilterChip(chip: VideoFilterChip) {
        _videoFilterChip.value = chip
    }

    fun toggleFolderView() {
        _isFolderView.update { !it }
    }

    fun setMusicSearchQuery(query: String) {
        _musicSearchQuery.value = query
    }

    fun createPlaylist(name: String) {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch {
            database.playlistDao().insertPlaylist(PlaylistEntity(name = trimmed))
            showMessage("Playlist \"$trimmed\" created")
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            database.playlistDao().deletePlaylist(playlistId)
            showMessage("Playlist removed")
        }
    }

    fun addTrackToPlaylist(playlistId: Long, track: AudioTrack) {
        viewModelScope.launch {
            database.playlistDao().insertTrack(
                PlaylistTrackEntity(
                    playlistId = playlistId,
                    trackUri = track.uri,
                    title = track.title,
                    artist = track.artist,
                    album = track.album,
                    artworkUri = track.artworkUri,
                    durationMs = track.durationMs
                )
            )
            showMessage("Added \"${track.title}\" to playlist")
        }
    }

    fun removeTrackFromPlaylist(entryId: Long) {
        viewModelScope.launch {
            database.playlistDao().removeTrack(entryId)
        }
    }

    fun playPlaylist(playlistWithTracks: PlaylistWithTracks, shuffle: Boolean = false) {
        val tracks = playlistWithTracks.tracks.mapIndexed { idx, entry ->
            AudioTrack(
                id = entry.id,
                title = entry.title,
                artist = entry.artist,
                album = entry.album,
                albumId = idx.toLong(),
                uri = entry.trackUri,
                artworkUri = entry.artworkUri,
                durationMs = entry.durationMs,
                folderName = playlistWithTracks.playlist.name,
                dateAddedSec = entry.addedAt / 1000L,
                sizeBytes = 0L
            )
        }
        playerManager.playAudioQueue(tracks, startIndex = 0, shuffle = shuffle)
    }

    // Unified M3U / M3U8 / PLS Playlist Importer & Persistent Manager
    fun importRemotePlaylist(url: String, customName: String? = null) {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch {
            _playlistImportState.update { it.copy(isLoading = true, error = null) }
            val result = networkRepo.parseRemotePlaylist(
                url = trimmed,
                localAudioIndex = _audioTracks.value,
                localVideoIndex = _videos.value
            )
            result.onSuccess { parsed ->
                if (parsed.entries.isEmpty()) {
                    _playlistImportState.update {
                        it.copy(isLoading = false, error = "No playable entries found in remote playlist")
                    }
                    return@onSuccess
                }
                val fallbackName = trimmed.substringAfterLast('/').substringBefore('?')
                    .substringBeforeLast('.').ifBlank { "Remote ${parsed.format.badge}" }
                val finalName = customName?.trim()?.takeIf { it.isNotBlank() }
                    ?: parsed.suggestedName
                    ?: fallbackName
                val newId = persistImportedPlaylist(
                    name = finalName,
                    sourceType = "REMOTE",
                    sourceUri = trimmed,
                    parsed = parsed
                )
                _playlistImportState.value = PlaylistImportState(
                    isLoading = false,
                    selectedPlaylistId = newId,
                    selectedGroup = "All",
                    mediaFilter = PlaylistMediaFilter.ALL,
                    searchQuery = ""
                )
                showMessage("Imported \"$finalName\" (${parsed.entries.size} items · ${parsed.format.badge})")
            }.onFailure { err ->
                _playlistImportState.update {
                    it.copy(isLoading = false, error = err.message ?: "Failed to fetch playlist")
                }
            }
        }
    }

    fun importLocalPlaylist(
        uri: Uri,
        displayName: String,
        alsoSaveToMusicPlaylists: Boolean = false
    ) {
        viewModelScope.launch {
            _playlistImportState.update { it.copy(isLoading = true, error = null) }
            val result = networkRepo.parseLocalPlaylist(
                uri = uri,
                fileName = displayName,
                localAudioIndex = _audioTracks.value,
                localVideoIndex = _videos.value
            )
            result.onSuccess { parsed ->
                if (parsed.entries.isEmpty()) {
                    _playlistImportState.update {
                        it.copy(isLoading = false, error = "No playable entries found in $displayName")
                    }
                    return@onSuccess
                }
                val cleanName = parsed.suggestedName
                    ?: displayName.substringBeforeLast('.').ifBlank { displayName }
                val newId = persistImportedPlaylist(
                    name = cleanName,
                    sourceType = "LOCAL",
                    sourceUri = uri.toString(),
                    parsed = parsed
                )
                if (alsoSaveToMusicPlaylists) {
                    saveParsedEntriesToMusicPlaylist(cleanName, parsed)
                }
                _playlistImportState.value = PlaylistImportState(
                    isLoading = false,
                    selectedPlaylistId = newId,
                    selectedGroup = "All",
                    mediaFilter = PlaylistMediaFilter.ALL,
                    searchQuery = ""
                )
                val suffix = if (alsoSaveToMusicPlaylists) " & added to Music Playlists" else ""
                showMessage("Imported \"$cleanName\" (${parsed.entries.size} items · ${parsed.format.badge})$suffix")
            }.onFailure { err ->
                _playlistImportState.update {
                    it.copy(isLoading = false, error = err.message ?: "Failed to read playlist file")
                }
            }
        }
    }

    fun loadBuiltInSampleM3u() {
        viewModelScope.launch {
            val sampleText = localHttpServer.sampleM3uPlaylistText()
            val parsed = networkRepo.parsePlaylistText(
                rawText = sampleText,
                fileNameOrUrl = "wavior_sample.m3u",
                localAudioIndex = _audioTracks.value,
                localVideoIndex = _videos.value
            )
            val name = parsed.suggestedName ?: "Wavior Cinema & Radio (M3U)"
            val newId = persistImportedPlaylist(
                name = name,
                sourceType = "LOCAL",
                sourceUri = "sample://wavior_sample.m3u",
                parsed = parsed
            )
            _playlistImportState.value = PlaylistImportState(
                isLoading = false,
                selectedPlaylistId = newId,
                selectedGroup = "All"
            )
            showMessage("Loaded sample M3U playlist (${parsed.entries.size} items)")
        }
    }

    fun loadBuiltInSamplePls() {
        viewModelScope.launch {
            val sampleText = localHttpServer.samplePlsPlaylistText()
            val parsed = networkRepo.parsePlaylistText(
                rawText = sampleText,
                fileNameOrUrl = "wavior_radio.pls",
                localAudioIndex = _audioTracks.value,
                localVideoIndex = _videos.value
            )
            val name = parsed.suggestedName ?: "Wavior Hi-Res Radio & Video (PLS)"
            val newId = persistImportedPlaylist(
                name = name,
                sourceType = "LOCAL",
                sourceUri = "sample://wavior_radio.pls",
                parsed = parsed
            )
            _playlistImportState.value = PlaylistImportState(
                isLoading = false,
                selectedPlaylistId = newId,
                selectedGroup = "All"
            )
            showMessage("Loaded sample PLS playlist (${parsed.entries.size} items)")
        }
    }

    fun refreshImportedPlaylist(playlistWithItems: ImportedPlaylistWithItems) {
        val meta = playlistWithItems.playlist
        viewModelScope.launch {
            _playlistImportState.update { it.copy(isLoading = true, error = null) }
            val result = when {
                meta.sourceType == "REMOTE" -> networkRepo.parseRemotePlaylist(
                    url = meta.sourceUri,
                    localAudioIndex = _audioTracks.value,
                    localVideoIndex = _videos.value
                )
                meta.sourceUri == "sample://wavior_sample.m3u" -> Result.success(
                    networkRepo.parsePlaylistText(
                        localHttpServer.sampleM3uPlaylistText(),
                        "wavior_sample.m3u",
                        localAudioIndex = _audioTracks.value,
                        localVideoIndex = _videos.value
                    )
                )
                meta.sourceUri == "sample://wavior_radio.pls" -> Result.success(
                    networkRepo.parsePlaylistText(
                        localHttpServer.samplePlsPlaylistText(),
                        "wavior_radio.pls",
                        localAudioIndex = _audioTracks.value,
                        localVideoIndex = _videos.value
                    )
                )
                meta.sourceUri.startsWith("content://") -> networkRepo.parseLocalPlaylist(
                    uri = Uri.parse(meta.sourceUri),
                    fileName = meta.name,
                    localAudioIndex = _audioTracks.value,
                    localVideoIndex = _videos.value
                )
                else -> Result.failure(IllegalStateException("This local playlist cannot be refreshed automatically"))
            }

            result.onSuccess { parsed ->
                if (parsed.entries.isNotEmpty()) {
                    val entities = parsed.entries.mapIndexed { idx, entry ->
                        ImportedPlaylistItemEntity(
                            playlistId = meta.id,
                            orderIndex = idx,
                            title = entry.title,
                            artist = entry.artist,
                            url = entry.url,
                            groupName = entry.group,
                            logoUrl = entry.logoUrl,
                            durationMs = entry.durationMs,
                            protocol = entry.protocol.badge,
                            isAudio = entry.isAudio,
                            isLocalSource = entry.isLocalSource
                        )
                    }
                    database.importedPlaylistDao().replacePlaylistItems(
                        playlistId = meta.id,
                        format = parsed.format.badge,
                        items = entities
                    )
                    showMessage("Refreshed \"${meta.name}\" (${entities.size} items)")
                } else {
                    _playlistImportState.update { it.copy(error = "Refresh returned no playable entries") }
                }
                _playlistImportState.update { it.copy(isLoading = false) }
            }.onFailure { err ->
                _playlistImportState.update {
                    it.copy(isLoading = false, error = err.message ?: "Refresh failed")
                }
            }
        }
    }

    fun renameImportedPlaylist(playlistId: Long, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch {
            database.importedPlaylistDao().renamePlaylist(playlistId, trimmed)
            showMessage("Renamed playlist to \"$trimmed\"")
        }
    }

    fun deleteImportedPlaylist(playlistId: Long) {
        viewModelScope.launch {
            database.importedPlaylistDao().deletePlaylist(playlistId)
            _playlistImportState.update { state ->
                if (state.selectedPlaylistId == playlistId) {
                    state.copy(selectedPlaylistId = null, selectedGroup = "All", searchQuery = "")
                } else {
                    state
                }
            }
            showMessage("Playlist deleted")
        }
    }

    fun removeImportedPlaylistItem(itemId: Long) {
        viewModelScope.launch {
            database.importedPlaylistDao().deleteItem(itemId)
        }
    }

    fun selectImportedPlaylist(playlistId: Long?) {
        _playlistImportState.update {
            it.copy(
                selectedPlaylistId = playlistId,
                selectedGroup = "All",
                mediaFilter = PlaylistMediaFilter.ALL,
                searchQuery = "",
                error = null
            )
        }
    }

    fun selectImportedGroup(group: String) {
        _playlistImportState.update { it.copy(selectedGroup = group) }
    }

    fun setImportedMediaFilter(filter: PlaylistMediaFilter) {
        _playlistImportState.update { it.copy(mediaFilter = filter) }
    }

    fun setImportedSearchQuery(query: String) {
        _playlistImportState.update { it.copy(searchQuery = query) }
    }

    fun playImportedPlaylistItem(
        item: ImportedPlaylistItemEntity,
        visibleItems: List<ImportedPlaylistItemEntity>,
        playlistName: String,
        forceAudioOnly: Boolean = false
    ) {
        if (forceAudioOnly || item.isAudio) {
            val queueSource = if (forceAudioOnly) visibleItems else visibleItems.filter { it.isAudio }.ifEmpty { listOf(item) }
            val startIdx = queueSource.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
            val tracks = queueSource.mapIndexed { idx, entry ->
                AudioTrack(
                    id = entry.id,
                    title = entry.title,
                    artist = entry.artist.ifBlank { entry.groupName },
                    album = playlistName,
                    albumId = idx.toLong(),
                    uri = entry.url,
                    artworkUri = entry.logoUrl,
                    durationMs = entry.durationMs,
                    folderName = entry.groupName,
                    dateAddedSec = System.currentTimeMillis() / 1000L,
                    sizeBytes = 0L
                )
            }
            playerManager.playAudioQueue(tracks, startIndex = startIdx, shuffle = false)
            if (!item.isLocalSource) {
                viewModelScope.launch {
                    database.streamHistoryDao().upsertStream(
                        StreamHistoryEntity(
                            url = item.url,
                            title = item.title,
                            protocol = item.protocol,
                            lastPlayedAt = System.currentTimeMillis(),
                            audioOnly = true
                        )
                    )
                }
            }
        } else {
            val videoItems = visibleItems.filter { !it.isAudio }.ifEmpty { listOf(item) }
            val converted = videoItems.map { entry ->
                VideoItem(
                    id = entry.id,
                    title = entry.title,
                    uri = entry.url,
                    folderName = playlistName,
                    durationMs = entry.durationMs,
                    width = 1920,
                    height = 1080,
                    sizeBytes = 0L,
                    mimeType = "video/*",
                    dateAddedSec = System.currentTimeMillis() / 1000L,
                    thumbnailUri = entry.logoUrl
                )
            }
            val selected = converted.firstOrNull { it.id == item.id } ?: converted.first()
            playerManager.playVideo(selected, playlist = converted)
            if (!item.isLocalSource) {
                viewModelScope.launch {
                    database.streamHistoryDao().upsertStream(
                        StreamHistoryEntity(
                            url = item.url,
                            title = item.title,
                            protocol = item.protocol,
                            lastPlayedAt = System.currentTimeMillis(),
                            audioOnly = false
                        )
                    )
                }
            }
        }
    }

    fun playImportedPlaylistAll(
        playlist: ImportedPlaylistWithItems,
        audioOnly: Boolean,
        shuffle: Boolean = false
    ) {
        val items = playlist.orderedItems
        if (items.isEmpty()) {
            showMessage("Playlist has no playable items")
            return
        }
        if (audioOnly) {
            val tracks = items.mapIndexed { idx, entry ->
                AudioTrack(
                    id = entry.id,
                    title = entry.title,
                    artist = entry.artist.ifBlank { entry.groupName },
                    album = playlist.playlist.name,
                    albumId = idx.toLong(),
                    uri = entry.url,
                    artworkUri = entry.logoUrl,
                    durationMs = entry.durationMs,
                    folderName = entry.groupName,
                    dateAddedSec = System.currentTimeMillis() / 1000L,
                    sizeBytes = 0L
                )
            }
            playerManager.playAudioQueue(tracks, startIndex = 0, shuffle = shuffle)
        } else {
            val candidates = items.filter { !it.isAudio }.ifEmpty { items }
            val videos = candidates.map { entry ->
                VideoItem(
                    id = entry.id,
                    title = entry.title,
                    uri = entry.url,
                    folderName = playlist.playlist.name,
                    durationMs = entry.durationMs,
                    width = 1920,
                    height = 1080,
                    sizeBytes = 0L,
                    mimeType = "video/*",
                    dateAddedSec = System.currentTimeMillis() / 1000L,
                    thumbnailUri = entry.logoUrl
                )
            }
            val ordered = if (shuffle) videos.shuffled() else videos
            playerManager.playVideo(ordered.first(), playlist = ordered)
        }
    }

    fun saveImportedToMusicPlaylist(playlistWithItems: ImportedPlaylistWithItems) {
        val items = playlistWithItems.orderedItems
        if (items.isEmpty()) return
        viewModelScope.launch {
            val newPlaylistId = database.playlistDao().insertPlaylist(
                PlaylistEntity(name = playlistWithItems.playlist.name)
            )
            val audioCandidates = items.filter { it.isAudio }.ifEmpty { items }
            val tracks = audioCandidates.map { entry ->
                PlaylistTrackEntity(
                    playlistId = newPlaylistId,
                    trackUri = entry.url,
                    title = entry.title,
                    artist = entry.artist.ifBlank { entry.groupName },
                    album = playlistWithItems.playlist.name,
                    artworkUri = entry.logoUrl,
                    durationMs = entry.durationMs
                )
            }
            database.playlistDao().insertTracks(tracks)
            showMessage("Saved ${tracks.size} tracks to Music Playlists as \"${playlistWithItems.playlist.name}\"")
        }
    }

    private suspend fun persistImportedPlaylist(
        name: String,
        sourceType: String,
        sourceUri: String,
        parsed: ParsedPlaylistResult
    ): Long {
        val playlistId = database.importedPlaylistDao().insertPlaylist(
            ImportedPlaylistEntity(
                name = name,
                format = parsed.format.badge,
                sourceType = sourceType,
                sourceUri = sourceUri
            )
        )
        val itemEntities = parsed.entries.mapIndexed { idx, entry ->
            ImportedPlaylistItemEntity(
                playlistId = playlistId,
                orderIndex = idx,
                title = entry.title,
                artist = entry.artist,
                url = entry.url,
                groupName = entry.group,
                logoUrl = entry.logoUrl,
                durationMs = entry.durationMs,
                protocol = entry.protocol.badge,
                isAudio = entry.isAudio,
                isLocalSource = entry.isLocalSource
            )
        }
        database.importedPlaylistDao().insertItems(itemEntities)
        return playlistId
    }

    private suspend fun saveParsedEntriesToMusicPlaylist(
        name: String,
        parsed: ParsedPlaylistResult
    ) {
        val playlistId = database.playlistDao().insertPlaylist(PlaylistEntity(name = name))
        val audioEntries = parsed.entries.filter { it.isAudio }.ifEmpty { parsed.entries }
        val tracks = audioEntries.map { entry ->
            PlaylistTrackEntity(
                playlistId = playlistId,
                trackUri = entry.url,
                title = entry.title,
                artist = entry.artist.ifBlank { entry.group },
                album = name,
                artworkUri = entry.logoUrl,
                durationMs = entry.durationMs
            )
        }
        database.playlistDao().insertTracks(tracks)
    }

    fun deleteStreamHistoryEntry(url: String) {
        viewModelScope.launch {
            database.streamHistoryDao().deleteStream(url)
        }
    }

    fun clearStreamHistory() {
        viewModelScope.launch {
            database.streamHistoryDao().clearHistory()
            showMessage("Stream history cleared")
        }
    }

    // DLNA / UPnP, SMB2/3 & LAN Shares
    fun scanLocalNetwork() {
        if (_lanState.value.isScanningNetwork) return
        viewModelScope.launch {
            val localIp = withContext(Dispatchers.IO) { networkRepo.getLocalWifiIpv4() }
            _lanState.update {
                it.copy(
                    isScanningNetwork = true,
                    localIpAddress = localIp,
                    scanStage = if (localIp != null) {
                        "Scanning ${localIp.substringBeforeLast('.')}.0/24 via SSDP, mDNS & SMB :445…"
                    } else {
                        "Listening for DLNA MediaServers & mDNS SMB hosts…"
                    },
                    statusMessage = null,
                    errorMessage = null
                )
            }

            val dlnaDeferred = async { networkRepo.discoverDlnaDevices() }
            val smbDeferred = async { networkRepo.discoverSmbHosts() }
            val dlnaList = dlnaDeferred.await()
            val smbList = smbDeferred.await()

            val summary = when {
                dlnaList.isEmpty() && smbList.isEmpty() -> {
                    "No DLNA MediaServers or SMB (:445) hosts responded on this Wi-Fi subnet. Add a manual SMB, WebDAV, or HTTP share below."
                }
                else -> {
                    "Discovered ${dlnaList.size} DLNA server(s) and ${smbList.size} SMB host(s)"
                }
            }

            _lanState.update {
                it.copy(
                    isScanningNetwork = false,
                    scanStage = "",
                    dlnaDevices = dlnaList,
                    smbHosts = smbList,
                    statusMessage = summary
                )
            }
        }
    }

    fun openSmbConnectPrompt(host: SmbHost) {
        _lanState.update {
            it.copy(
                smbPromptDraft = SmbConnectionConfig(
                    displayName = host.hostName,
                    host = host.ipAddress,
                    port = host.port,
                    shareName = "",
                    isGuest = true
                ),
                probedSmbShares = emptyList(),
                probeError = null,
                isProbingSmbShares = false,
                errorMessage = null
            )
        }
    }

    fun openSmbConnectPromptForBookmark(share: NetworkShareEntity) {
        val cleanHost = SmbNetworkClient.sanitizeHost(share.hostUrl)
        val shareName = share.sharePath.trim().trim('/', '\\').substringBefore('/').substringBefore('\\')
        _lanState.update {
            it.copy(
                smbPromptDraft = SmbConnectionConfig(
                    displayName = share.name,
                    host = cleanHost,
                    port = 445,
                    shareName = shareName,
                    username = share.username,
                    password = "",
                    isGuest = share.username.isBlank()
                ),
                probedSmbShares = emptyList(),
                probeError = null,
                isProbingSmbShares = false,
                errorMessage = null
            )
        }
    }

    fun dismissSmbConnectPrompt() {
        _lanState.update {
            it.copy(
                smbPromptDraft = null,
                isProbingSmbShares = false,
                probedSmbShares = emptyList(),
                probeError = null
            )
        }
    }

    fun probeSmbShares(
        host: String,
        port: Int,
        username: String,
        password: String,
        domain: String,
        isGuest: Boolean
    ) {
        val cleanHost = SmbNetworkClient.sanitizeHost(host)
        if (cleanHost.isBlank()) {
            _lanState.update { it.copy(probeError = "Enter a valid SMB host or IP address") }
            return
        }
        viewModelScope.launch {
            _lanState.update {
                it.copy(
                    isProbingSmbShares = true,
                    probedSmbShares = emptyList(),
                    probeError = null
                )
            }
            val result = networkRepo.smbClient.probeAccessibleShares(
                host = cleanHost,
                port = port,
                username = username,
                password = password,
                domain = domain,
                isGuest = isGuest
            )
            result.onSuccess { shares ->
                _lanState.update {
                    it.copy(
                        isProbingSmbShares = false,
                        probedSmbShares = shares,
                        probeError = if (shares.isEmpty()) {
                            "Connected to $cleanHost, but no common share names matched. Enter your exact share name manually."
                        } else null
                    )
                }
            }.onFailure { err ->
                _lanState.update {
                    it.copy(
                        isProbingSmbShares = false,
                        probeError = err.message ?: "Unable to authenticate with $cleanHost"
                    )
                }
            }
        }
    }

    fun connectAndBrowseSmb(
        config: SmbConnectionConfig,
        relativePath: String = "",
        saveBookmark: Boolean = false,
        resetRoot: Boolean = true
    ) {
        val cleanHost = SmbNetworkClient.sanitizeHost(config.host)
        val cleanShare = config.shareName.trim().trim('/', '\\')
        if (cleanHost.isBlank() || cleanShare.isBlank()) {
            _lanState.update { it.copy(errorMessage = "Host and Share Name are required for SMB") }
            return
        }
        val normalizedConfig = config.copy(
            displayName = config.displayName.trim().ifBlank { "$cleanHost/$cleanShare" },
            host = cleanHost,
            shareName = cleanShare
        )
        viewModelScope.launch {
            _lanState.update { it.copy(isBrowsing = true, statusMessage = null, errorMessage = null) }
            val result = networkRepo.smbClient.listDirectory(normalizedConfig, relativePath)
            result.onSuccess { items ->
                if (saveBookmark) {
                    database.networkShareDao().insertShare(
                        NetworkShareEntity(
                            name = normalizedConfig.displayName,
                            protocol = ShareProtocol.SMB.name,
                            hostUrl = "smb://$cleanHost",
                            sharePath = cleanShare,
                            username = if (normalizedConfig.isGuest) "" else normalizedConfig.username.trim()
                        )
                    )
                }
                val rootLabel = "${normalizedConfig.displayName} (/$cleanShare)"
                val folderTitle = relativePath.trim('\\', '/').substringAfterLast('\\').substringAfterLast('/').ifBlank { rootLabel }
                _lanState.update { prev ->
                    val crumbs = if (resetRoot || relativePath.isBlank()) {
                        listOf(rootLabel to "")
                    } else {
                        val existingIdx = prev.browseBreadcrumb.indexOfFirst { it.second == relativePath }
                        if (existingIdx >= 0) prev.browseBreadcrumb.take(existingIdx + 1)
                        else prev.browseBreadcrumb + (folderTitle to relativePath)
                    }
                    prev.copy(
                        isBrowsing = false,
                        smbPromptDraft = null,
                        activeProtocol = ShareProtocol.SMB,
                        activeBrowseTitle = folderTitle,
                        activeBrowseItems = items,
                        activeDlnaControlUrl = null,
                        activeHttpUrl = null,
                        activeSmbConfig = normalizedConfig,
                        activeSmbPath = relativePath,
                        browseBreadcrumb = crumbs,
                        statusMessage = if (items.isEmpty()) "No playable media files or subfolders in this SMB folder" else null,
                        errorMessage = null
                    )
                }
            }.onFailure { err ->
                _lanState.update {
                    it.copy(
                        isBrowsing = false,
                        errorMessage = err.message ?: "SMB connection failed for $cleanHost/$cleanShare"
                    )
                }
            }
        }
    }

    fun browseDlnaDevice(
        device: DlnaDevice,
        objectId: String = "0",
        title: String = device.friendlyName
    ) {
        val controlUrl = device.controlUrl
        if (controlUrl.isNullOrBlank()) {
            showMessage("Server does not expose a UPnP ContentDirectory")
            return
        }
        browseDlnaContainerInternal(
            controlUrl = controlUrl,
            objectId = objectId,
            title = title,
            rootLabel = device.friendlyName,
            resetRoot = objectId == "0"
        )
    }

    private fun browseDlnaContainerInternal(
        controlUrl: String,
        objectId: String,
        title: String,
        rootLabel: String = title,
        resetRoot: Boolean = false
    ) {
        viewModelScope.launch {
            _lanState.update { it.copy(isBrowsing = true, statusMessage = null, errorMessage = null) }
            val result = networkRepo.browseDlnaContainer(controlUrl, objectId)
            result.onSuccess { items ->
                _lanState.update { prev ->
                    val crumbs = if (resetRoot) {
                        listOf(rootLabel to objectId)
                    } else {
                        val existingIdx = prev.browseBreadcrumb.indexOfFirst { it.second == objectId }
                        if (existingIdx >= 0) prev.browseBreadcrumb.take(existingIdx + 1)
                        else prev.browseBreadcrumb + (title to objectId)
                    }
                    prev.copy(
                        isBrowsing = false,
                        activeProtocol = ShareProtocol.DLNA,
                        activeBrowseTitle = title,
                        activeBrowseItems = items,
                        activeDlnaControlUrl = controlUrl,
                        activeHttpUrl = null,
                        activeSmbConfig = null,
                        activeSmbPath = "",
                        browseBreadcrumb = crumbs,
                        statusMessage = if (items.isEmpty()) "DLNA container is empty" else null,
                        errorMessage = null
                    )
                }
            }.onFailure { err ->
                _lanState.update {
                    it.copy(isBrowsing = false, errorMessage = err.message ?: "DLNA browse failed")
                }
            }
        }
    }

    fun browseSavedShare(share: NetworkShareEntity) {
        when (share.protocol) {
            ShareProtocol.WEBDAV.name -> {
                val url = buildHttpTargetUrl(share)
                browseHttpDirectory(share.name, url, preferWebDav = true, resetRoot = true)
            }
            ShareProtocol.HTTP.name -> {
                val url = buildHttpTargetUrl(share)
                browseHttpDirectory(share.name, url, preferWebDav = false, resetRoot = true)
            }
            ShareProtocol.SMB.name -> {
                if (share.username.isBlank() && share.sharePath.isNotBlank()) {
                    val cleanHost = SmbNetworkClient.sanitizeHost(share.hostUrl)
                    val shareName = share.sharePath.trim().trim('/', '\\').substringBefore('/').substringBefore('\\')
                    val subPath = share.sharePath.trim().trim('/', '\\').substringAfter('/', "").substringAfter('\\', "")
                    connectAndBrowseSmb(
                        config = SmbConnectionConfig(
                            displayName = share.name,
                            host = cleanHost,
                            port = 445,
                            shareName = shareName,
                            isGuest = true
                        ),
                        relativePath = subPath,
                        saveBookmark = false,
                        resetRoot = true
                    )
                } else {
                    openSmbConnectPromptForBookmark(share)
                }
            }
            else -> browseHttpDirectory(share.name, buildHttpTargetUrl(share), preferWebDav = false, resetRoot = true)
        }
    }

    private fun buildHttpTargetUrl(share: NetworkShareEntity): String {
        val base = share.hostUrl.trim().trimEnd('/')
        val path = share.sharePath.trim().trimStart('/')
        return if (path.isNotBlank()) "$base/$path" else base
    }

    fun browseHttpDirectory(
        title: String,
        url: String,
        preferWebDav: Boolean = _lanState.value.activeHttpPreferWebDav,
        resetRoot: Boolean = false
    ) {
        viewModelScope.launch {
            _lanState.update { it.copy(isBrowsing = true, statusMessage = null, errorMessage = null) }
            val result = networkRepo.browseHttpOrWebDav(url, preferWebDav = preferWebDav)
            result.onSuccess { items ->
                _lanState.update { prev ->
                    val crumbs = if (resetRoot || prev.browseBreadcrumb.isEmpty()) {
                        listOf(title to url)
                    } else {
                        val existingIdx = prev.browseBreadcrumb.indexOfFirst { it.second == url }
                        if (existingIdx >= 0) prev.browseBreadcrumb.take(existingIdx + 1)
                        else prev.browseBreadcrumb + (title to url)
                    }
                    prev.copy(
                        isBrowsing = false,
                        activeProtocol = if (preferWebDav) ShareProtocol.WEBDAV else ShareProtocol.HTTP,
                        activeBrowseTitle = title,
                        activeBrowseItems = items,
                        activeDlnaControlUrl = null,
                        activeHttpUrl = url,
                        activeHttpPreferWebDav = preferWebDav,
                        activeSmbConfig = null,
                        activeSmbPath = "",
                        browseBreadcrumb = crumbs,
                        statusMessage = if (items.isEmpty()) "No playable media files listed at $url" else null,
                        errorMessage = null
                    )
                }
            }.onFailure { err ->
                _lanState.update {
                    it.copy(isBrowsing = false, errorMessage = err.message ?: "Connection failed")
                }
            }
        }
    }

    fun navigateLanBreadcrumb(index: Int) {
        val state = _lanState.value
        val target = state.browseBreadcrumb.getOrNull(index) ?: return
        val trimmed = state.browseBreadcrumb.take(index + 1)
        _lanState.update { it.copy(browseBreadcrumb = trimmed) }
        when (state.activeProtocol) {
            ShareProtocol.DLNA -> {
                val controlUrl = state.activeDlnaControlUrl ?: return
                browseDlnaContainerInternal(
                    controlUrl = controlUrl,
                    objectId = target.second,
                    title = target.first,
                    resetRoot = false
                )
            }
            ShareProtocol.SMB -> {
                val cfg = state.activeSmbConfig ?: return
                connectAndBrowseSmb(
                    config = cfg,
                    relativePath = target.second,
                    saveBookmark = false,
                    resetRoot = index == 0
                )
            }
            ShareProtocol.WEBDAV, ShareProtocol.HTTP -> {
                browseHttpDirectory(
                    title = target.first,
                    url = target.second,
                    preferWebDav = state.activeHttpPreferWebDav,
                    resetRoot = false
                )
            }
            null -> closeLanBrowser()
        }
    }

    fun navigateLanUp() {
        val crumbs = _lanState.value.browseBreadcrumb
        if (crumbs.size <= 1) {
            closeLanBrowser()
        } else {
            navigateLanBreadcrumb(crumbs.lastIndex - 1)
        }
    }

    fun openLanItem(item: LanBrowseItem, audioOnly: Boolean = false) {
        val state = _lanState.value
        if (item.isDirectory) {
            when (state.activeProtocol) {
                ShareProtocol.DLNA -> {
                    val controlUrl = state.activeDlnaControlUrl ?: return
                    browseDlnaContainerInternal(
                        controlUrl = controlUrl,
                        objectId = item.uri,
                        title = item.title,
                        resetRoot = false
                    )
                }
                ShareProtocol.SMB -> {
                    val cfg = state.activeSmbConfig ?: return
                    val nextPath = item.smbRelativePath ?: item.title
                    connectAndBrowseSmb(
                        config = cfg,
                        relativePath = nextPath,
                        saveBookmark = false,
                        resetRoot = false
                    )
                }
                else -> browseHttpDirectory(item.title, item.uri, state.activeHttpPreferWebDav, resetRoot = false)
            }
        } else {
            val playAsAudio = audioOnly || item.mediaKind == MediaKind.AUDIO
            val smbCfg = state.activeSmbConfig
            if (state.activeProtocol == ShareProtocol.SMB && smbCfg != null && !item.smbRelativePath.isNullOrBlank()) {
                val proxyUrl = localHttpServer.registerSmbStreamUrl(
                    config = smbCfg,
                    relativePath = item.smbRelativePath,
                    fileName = item.title,
                    knownSizeBytes = item.sizeBytes
                )
                playerManager.playStream(proxyUrl, title = item.title, audioOnly = playAsAudio)
            } else {
                playerManager.playStream(item.uri, title = item.title, audioOnly = playAsAudio)
            }
        }
    }

    fun closeLanBrowser() {
        _lanState.update {
            it.copy(
                activeProtocol = null,
                activeBrowseTitle = null,
                activeBrowseItems = emptyList(),
                activeDlnaControlUrl = null,
                activeHttpUrl = null,
                activeSmbConfig = null,
                activeSmbPath = "",
                browseBreadcrumb = emptyList(),
                errorMessage = null
            )
        }
    }

    fun addNetworkShare(name: String, protocol: ShareProtocol, hostUrl: String, sharePath: String, username: String) {
        val cleanName = name.trim()
        val cleanHost = hostUrl.trim()
        if (cleanName.isBlank() || cleanHost.isBlank()) return
        viewModelScope.launch {
            database.networkShareDao().insertShare(
                NetworkShareEntity(
                    name = cleanName,
                    protocol = protocol.name,
                    hostUrl = cleanHost,
                    sharePath = sharePath.trim(),
                    username = username.trim()
                )
            )
            showMessage("Saved ${protocol.label} share \"$cleanName\"")
        }
    }

    fun deleteNetworkShare(id: Long) {
        viewModelScope.launch {
            database.networkShareDao().deleteShare(id)
        }
    }

    // Settings
    fun setDecoderPreference(pref: DecoderPreference) {
        viewModelScope.launch { settingsStore.setDecoderPreference(pref) }
    }

    fun setResumePlayback(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setResumePlayback(enabled) }
    }

    fun setSeekInterval(seconds: Int) {
        viewModelScope.launch { settingsStore.setSeekInterval(seconds) }
    }

    fun setAutoPlayNext(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setAutoPlayNext(enabled) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { settingsStore.setThemeMode(mode) }
    }

    fun setDemoCatalogEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setDemoCatalogEnabled(enabled) }
    }

    fun setDefaultVideosFolderView(enabled: Boolean) {
        _isFolderView.value = enabled
        viewModelScope.launch { settingsStore.setDefaultVideosFolderView(enabled) }
    }

    fun hideVideoFolder(folderName: String) {
        val clean = folderName.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            database.hiddenFolderDao().addHiddenFolder(HiddenFolderEntity(clean))
            showMessage("Hidden folder \"$clean\" (manage in Settings)")
        }
    }

    fun toggleHiddenFolder(folderName: String) {
        viewModelScope.launch {
            val isHidden = hiddenFolders.value.any { it.folderName == folderName }
            if (isHidden) {
                database.hiddenFolderDao().removeHiddenFolder(folderName)
            } else {
                database.hiddenFolderDao().addHiddenFolder(HiddenFolderEntity(folderName))
            }
        }
    }

    fun addCustomHiddenFolder(folderName: String) {
        val clean = folderName.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            database.hiddenFolderDao().addHiddenFolder(HiddenFolderEntity(clean))
            showMessage("Excluded folder \"$clean\"")
        }
    }

    fun refreshCacheSize() {
        viewModelScope.launch {
            val size = withContext(Dispatchers.IO) {
                WaviorCacheManager.getCacheSizeBytes(getApplication())
            }
            _cacheSizeBytes.value = size
        }
    }

    fun clearStreamCache() {
        viewModelScope.launch {
            val remaining = withContext(Dispatchers.IO) {
                WaviorCacheManager.clearCache(getApplication())
            }
            _cacheSizeBytes.value = remaining
            showMessage("ExoPlayer stream cache cleared")
        }
    }

    fun persistEqSettings(enabled: Boolean, presetName: String, bassStrength: Int) {
        viewModelScope.launch {
            settingsStore.setEqSettings(enabled, presetName, bassStrength)
        }
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    override fun onCleared() {
        localHttpServer.stop()
        playerManager.release()
        super.onCleared()
    }
}
