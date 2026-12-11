package com.example.ui.screens

import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.WaviorViewModel
import com.example.data.AlbumGroup
import com.example.data.ArtistGroup
import com.example.data.AudioTrack
import com.example.data.formatDuration
import com.example.data.local.PlaylistWithTracks
import com.example.ui.components.AnimatedEqualizerBars
import com.example.ui.components.WaviorHairlineDivider
import com.example.ui.theme.LocalWaviorColors
import com.example.ui.theme.WaviorTabularTimerStyle

private enum class MusicSubTab(val label: String) {
    SONGS("Songs"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    PLAYLISTS("Playlists")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicScreen(
    viewModel: WaviorViewModel,
    hasMediaPermission: Boolean,
    onRequestMediaPermission: () -> Unit,
    bottomContentPadding: Dp
) {
    val colors = LocalWaviorColors.current
    val context = LocalContext.current
    val tracks by viewModel.audioTracks.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val artists by viewModel.artists.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val playbackState by viewModel.playerManager.playbackState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.musicSearchQuery.collectAsStateWithLifecycle()

    var selectedTab by rememberSaveable { mutableStateOf(MusicSubTab.SONGS) }
    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    var selectedAlbumName by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedArtistName by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedPlaylistId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var trackPendingPlaylistAdd by remember { mutableStateOf<AudioTrack?>(null) }

    val importMusicPlaylistLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val name = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            }.getOrNull() ?: "Imported Playlist.m3u"
            viewModel.importLocalPlaylist(
                uri = uri,
                displayName = name,
                alsoSaveToMusicPlaylists = true
            )
        }
    }

    val openAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val fileName = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
            }.getOrNull() ?: "Local Audio"
            viewModel.playerManager.playLocalUri(uri, fileName.substringBeforeLast('.'), isAudio = true)
        }
    }

    if (selectedAlbumName != null || selectedArtistName != null || selectedPlaylistId != null) {
        BackHandler {
            selectedAlbumName = null
            selectedArtistName = null
            selectedPlaylistId = null
        }
    }

    val filteredTracks = remember(tracks, searchQuery) {
        if (searchQuery.isBlank()) tracks
        else tracks.filter {
            it.title.contains(searchQuery, true) ||
                it.artist.contains(searchQuery, true) ||
                it.album.contains(searchQuery, true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding()
    ) {
        // Top Bar: Title / Drill-down back + Search + Audio File + Shuffle All pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val activeDetailTitle = selectedAlbumName
                ?: selectedArtistName
                ?: playlists.firstOrNull { it.playlist.id == selectedPlaylistId }?.playlist?.name

            if (activeDetailTitle != null) {
                IconButton(
                    onClick = {
                        selectedAlbumName = null
                        selectedArtistName = null
                        selectedPlaylistId = null
                    },
                    modifier = Modifier.testTag("music_detail_back")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.textPrimary
                    )
                }
                Text(
                    text = activeDetailTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            } else {
                Text(
                    text = "Music",
                    style = MaterialTheme.typography.headlineLarge,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
            }

            IconButton(
                onClick = {
                    searchExpanded = !searchExpanded
                    if (!searchExpanded) viewModel.setMusicSearchQuery("")
                },
                modifier = Modifier.testTag("music_search_toggle")
            ) {
                Icon(
                    imageVector = if (searchExpanded) Icons.Filled.Close else Icons.Filled.Search,
                    contentDescription = "Search music",
                    tint = if (searchExpanded) colors.accentCyan else colors.textPrimary
                )
            }

            IconButton(
                onClick = { openAudioLauncher.launch(arrayOf("audio/*")) },
                modifier = Modifier.testTag("music_open_file")
            ) {
                Icon(
                    imageVector = Icons.Filled.AudioFile,
                    contentDescription = "Open audio file",
                    tint = colors.textPrimary
                )
            }

            // Shuffle All Pill Button
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(
                        Brush.horizontalGradient(listOf(colors.accentCyan, colors.accentIndigo))
                    )
                    .clickable(enabled = filteredTracks.isNotEmpty()) {
                        viewModel.playerManager.playAudioQueue(
                            tracks = filteredTracks,
                            startIndex = (filteredTracks.indices).random(),
                            shuffle = true
                        )
                    }
                    .padding(horizontal = 14.dp, vertical = 9.dp)
                    .testTag("music_shuffle_all"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Shuffle,
                    contentDescription = "Shuffle All",
                    tint = Color.Black,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Shuffle All",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.Black
                )
            }
        }

        AnimatedVisibility(visible = searchExpanded) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { viewModel.setMusicSearchQuery(it) },
                placeholder = { Text("Search songs, albums, artists…", color = colors.textMuted) },
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = colors.accentCyan) },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accentCyan,
                    unfocusedBorderColor = colors.hairline,
                    focusedContainerColor = colors.frostedSurface,
                    unfocusedContainerColor = colors.frostedSurface,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .testTag("music_search_input")
            )
        }

        // Sub-tabs: Songs, Albums, Artists, Playlists
        if (selectedAlbumName == null && selectedArtistName == null && selectedPlaylistId == null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MusicSubTab.entries.forEach { tab ->
                    val selected = selectedTab == tab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) colors.accentCyan.copy(alpha = 0.16f) else colors.frostedSurface)
                            .border(
                                0.5.dp,
                                if (selected) colors.accentCyan.copy(alpha = 0.65f) else colors.hairline,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { selectedTab = tab }
                            .padding(vertical = 10.dp)
                            .testTag("music_tab_${tab.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) colors.accentCyan else colors.textSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        if (!hasMediaPermission) {
            PermissionInlineBanner(
                message = "Grant media access to scan device music",
                onGrantClick = onRequestMediaPermission
            )
        }

        val activeUri = playbackState.activeMedia?.uri

        // Drill-down views
        val activeAlbum = albums.firstOrNull { it.name == selectedAlbumName }
        val activeArtist = artists.firstOrNull { it.name == selectedArtistName }
        val activePlaylist = playlists.firstOrNull { it.playlist.id == selectedPlaylistId }

        when {
            activeAlbum != null -> {
                TrackListContent(
                    tracks = activeAlbum.tracks,
                    activeUri = activeUri,
                    isPlaying = playbackState.isPlaying,
                    bottomPadding = bottomContentPadding,
                    onPlayTrack = { idx -> viewModel.playerManager.playAudioQueue(activeAlbum.tracks, idx) },
                    onAddToPlaylist = { trackPendingPlaylistAdd = it }
                )
            }
            activeArtist != null -> {
                TrackListContent(
                    tracks = activeArtist.tracks,
                    activeUri = activeUri,
                    isPlaying = playbackState.isPlaying,
                    bottomPadding = bottomContentPadding,
                    onPlayTrack = { idx -> viewModel.playerManager.playAudioQueue(activeArtist.tracks, idx) },
                    onAddToPlaylist = { trackPendingPlaylistAdd = it }
                )
            }
            activePlaylist != null -> {
                PlaylistDetailContent(
                    playlistWithTracks = activePlaylist,
                    activeUri = activeUri,
                    isPlaying = playbackState.isPlaying,
                    bottomPadding = bottomContentPadding,
                    onPlayAll = { shuffle -> viewModel.playPlaylist(activePlaylist, shuffle) },
                    onPlayTrackAt = { idx ->
                        val converted = activePlaylist.tracks.mapIndexed { i, e ->
                            AudioTrack(
                                id = e.id,
                                title = e.title,
                                artist = e.artist,
                                album = e.album,
                                albumId = i.toLong(),
                                uri = e.trackUri,
                                artworkUri = e.artworkUri,
                                durationMs = e.durationMs,
                                folderName = activePlaylist.playlist.name,
                                dateAddedSec = e.addedAt / 1000L,
                                sizeBytes = 0L
                            )
                        }
                        viewModel.playerManager.playAudioQueue(converted, idx)
                    },
                    onRemoveEntry = { entryId -> viewModel.removeTrackFromPlaylist(entryId) }
                )
            }
            selectedTab == MusicSubTab.SONGS -> {
                TrackListContent(
                    tracks = filteredTracks,
                    activeUri = activeUri,
                    isPlaying = playbackState.isPlaying,
                    bottomPadding = bottomContentPadding,
                    onPlayTrack = { idx -> viewModel.playerManager.playAudioQueue(filteredTracks, idx) },
                    onAddToPlaylist = { trackPendingPlaylistAdd = it }
                )
            }
            selectedTab == MusicSubTab.ALBUMS -> {
                AlbumsGridContent(
                    albums = albums,
                    bottomPadding = bottomContentPadding,
                    onSelectAlbum = { selectedAlbumName = it.name }
                )
            }
            selectedTab == MusicSubTab.ARTISTS -> {
                ArtistsListContent(
                    artists = artists,
                    bottomPadding = bottomContentPadding,
                    onSelectArtist = { selectedArtistName = it.name }
                )
            }
            selectedTab == MusicSubTab.PLAYLISTS -> {
                PlaylistsListContent(
                    playlists = playlists,
                    bottomPadding = bottomContentPadding,
                    onCreateNew = { showCreatePlaylistDialog = true },
                    onImportPlaylistFile = { importMusicPlaylistLauncher.launch(arrayOf("*/*")) },
                    onOpenPlaylist = { selectedPlaylistId = it.playlist.id },
                    onPlayPlaylist = { viewModel.playPlaylist(it) },
                    onDeletePlaylist = { viewModel.deletePlaylist(it.playlist.id) }
                )
            }
        }
    }

    if (showCreatePlaylistDialog) {
        var nameInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreatePlaylistDialog = false },
            containerColor = colors.frostedSurface,
            title = { Text("New Playlist", color = colors.textPrimary) },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    placeholder = { Text("Late Night Acoustics", color = colors.textMuted) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accentCyan,
                        unfocusedBorderColor = colors.hairline,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    ),
                    modifier = Modifier.testTag("playlist_name_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.createPlaylist(nameInput)
                        showCreatePlaylistDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentCyan, contentColor = Color.Black)
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylistDialog = false }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    trackPendingPlaylistAdd?.let { track ->
        ModalBottomSheet(
            onDismissRequest = { trackPendingPlaylistAdd = null },
            containerColor = colors.frostedSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Text(
                    text = "Add to Playlist",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.accentCyan.copy(alpha = 0.14f))
                        .clickable {
                            trackPendingPlaylistAdd = null
                            showCreatePlaylistDialog = true
                        }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, tint = colors.accentCyan)
                    Text("Create New Playlist", style = MaterialTheme.typography.titleSmall, color = colors.accentCyan)
                }

                Spacer(modifier = Modifier.height(10.dp))

                playlists.forEach { pl ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                viewModel.addTrackToPlaylist(pl.playlist.id, track)
                                trackPendingPlaylistAdd = null
                            }
                            .padding(vertical = 12.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.PlaylistPlay,
                            contentDescription = null,
                            tint = colors.accentIndigo
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = pl.playlist.name,
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${pl.tracks.size}",
                            style = WaviorTabularTimerStyle,
                            color = colors.textMuted
                        )
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun TrackListContent(
    tracks: List<AudioTrack>,
    activeUri: String?,
    isPlaying: Boolean,
    bottomPadding: Dp,
    onPlayTrack: (Int) -> Unit,
    onAddToPlaylist: (AudioTrack) -> Unit
) {
    val colors = LocalWaviorColors.current
    if (tracks.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "No songs found in this view",
                style = MaterialTheme.typography.bodyLarge,
                color = colors.textSecondary
            )
        }
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(top = 4.dp, bottom = bottomPadding + 20.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        itemsIndexed(tracks, key = { idx, t -> "${t.uri}_$idx" }) { index, track ->
            val isCurrent = activeUri == track.uri
            BorderlessTrackRow(
                title = track.title,
                artist = track.artist,
                artworkUri = track.artworkUri,
                durationMs = track.durationMs,
                isActive = isCurrent,
                isPlaying = isCurrent && isPlaying,
                onClick = { onPlayTrack(index) },
                trailingAction = {
                    IconButton(
                        onClick = { onAddToPlaylist(track) },
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                            contentDescription = "Add to playlist",
                            tint = colors.textMuted
                        )
                    }
                }
            )
            WaviorHairlineDivider(modifier = Modifier.padding(start = 76.dp, end = 16.dp))
        }
    }
}

@Composable
private fun BorderlessTrackRow(
    title: String,
    artist: String,
    artworkUri: String?,
    durationMs: Long,
    isActive: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    trailingAction: @Composable () -> Unit
) {
    val colors = LocalWaviorColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF141824))
        ) {
            if (artworkUri != null) {
                AsyncImage(
                    model = artworkUri,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Image(
                    painter = painterResource(id = R.drawable.img_album_placeholder_1796758400072),
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (isActive) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x99000000)),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedEqualizerBars(isPlaying = isPlaying)
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = if (isActive) colors.accentCyan else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Text("•", style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
                Text(
                    text = formatDuration(durationMs),
                    style = WaviorTabularTimerStyle,
                    color = colors.textMuted
                )
            }
        }

        if (isActive) {
            AnimatedEqualizerBars(
                isPlaying = isPlaying,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
        }

        trailingAction()
    }
}

@Composable
private fun AlbumsGridContent(
    albums: List<AlbumGroup>,
    bottomPadding: Dp,
    onSelectAlbum: (AlbumGroup) -> Unit
) {
    val colors = LocalWaviorColors.current
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 156.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding + 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(albums, key = { it.name }) { album ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectAlbum(album) }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.frostedSurface)
                ) {
                    if (album.artworkUri != null) {
                        AsyncImage(
                            model = album.artworkUri,
                            contentDescription = album.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Image(
                            painter = painterResource(id = R.drawable.img_album_placeholder_1796758400072),
                            contentDescription = album.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = album.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${album.artist} · ${album.tracks.size} tracks",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ArtistsListContent(
    artists: List<ArtistGroup>,
    bottomPadding: Dp,
    onSelectArtist: (ArtistGroup) -> Unit
) {
    val colors = LocalWaviorColors.current
    LazyColumn(
        contentPadding = PaddingValues(top = 6.dp, bottom = bottomPadding + 20.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(artists, key = { it.name }) { artist ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .clickable { onSelectArtist(artist) }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(colors.accentIndigo.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Person,
                        contentDescription = null,
                        tint = colors.accentIndigo
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = artist.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${artist.albumCount} album(s) · ${artist.tracks.size} tracks",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
            WaviorHairlineDivider(modifier = Modifier.padding(start = 76.dp, end = 16.dp))
        }
    }
}

@Composable
private fun PlaylistsListContent(
    playlists: List<PlaylistWithTracks>,
    bottomPadding: Dp,
    onCreateNew: () -> Unit,
    onImportPlaylistFile: () -> Unit,
    onOpenPlaylist: (PlaylistWithTracks) -> Unit,
    onPlayPlaylist: (PlaylistWithTracks) -> Unit,
    onDeletePlaylist: (PlaylistWithTracks) -> Unit
) {
    val colors = LocalWaviorColors.current
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding + 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.accentCyan.copy(alpha = 0.12f))
                        .border(0.5.dp, colors.accentCyan.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .clickable(onClick = onCreateNew)
                        .padding(horizontal = 14.dp, vertical = 14.dp)
                        .testTag("create_playlist_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, tint = colors.accentCyan)
                    Column {
                        Text("New Playlist", style = MaterialTheme.typography.titleSmall, color = colors.accentCyan)
                        Text("Local Room mix", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                    }
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.accentIndigo.copy(alpha = 0.14f))
                        .border(0.5.dp, colors.accentIndigo.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .clickable(onClick = onImportPlaylistFile)
                        .padding(horizontal = 14.dp, vertical = 14.dp)
                        .testTag("music_import_m3u_pls_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Filled.UploadFile, contentDescription = null, tint = colors.accentIndigo)
                    Column {
                        Text("Import M3U/PLS", style = MaterialTheme.typography.titleSmall, color = colors.accentIndigo)
                        Text("Local .m3u / .pls", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                    }
                }
            }
        }

        if (playlists.isEmpty()) {
            item {
                Text(
                    text = "No custom playlists yet. Tap the playlist icon on any song to build your first mix.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(vertical = 20.dp)
                )
            }
        } else {
            items(playlists, key = { it.playlist.id }) { pl ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.frostedSurface)
                        .border(0.5.dp, colors.hairline, RoundedCornerShape(14.dp))
                        .clickable { onOpenPlaylist(pl) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.accentIndigo.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
                            contentDescription = null,
                            tint = colors.accentIndigo
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = pl.playlist.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${pl.tracks.size} track(s)",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                    if (pl.tracks.isNotEmpty()) {
                        IconButton(onClick = { onPlayPlaylist(pl) }) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = "Play playlist", tint = colors.accentCyan)
                        }
                    }
                    IconButton(onClick = { onDeletePlaylist(pl) }) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete playlist", tint = colors.textMuted)
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistDetailContent(
    playlistWithTracks: PlaylistWithTracks,
    activeUri: String?,
    isPlaying: Boolean,
    bottomPadding: Dp,
    onPlayAll: (Boolean) -> Unit,
    onPlayTrackAt: (Int) -> Unit,
    onRemoveEntry: (Long) -> Unit
) {
    val colors = LocalWaviorColors.current
    LazyColumn(
        contentPadding = PaddingValues(top = 6.dp, bottom = bottomPadding + 20.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { onPlayAll(false) },
                    enabled = playlistWithTracks.tracks.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentCyan, contentColor = Color.Black),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Play All")
                }
                Button(
                    onClick = { onPlayAll(true) },
                    enabled = playlistWithTracks.tracks.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.frostedSurface, contentColor = colors.textPrimary),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Shuffle, contentDescription = null, tint = colors.accentIndigo)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Shuffle")
                }
            }
        }
        itemsIndexed(playlistWithTracks.tracks, key = { _, e -> e.id }) { idx, entry ->
            val isCurrent = activeUri == entry.trackUri
            BorderlessTrackRow(
                title = entry.title,
                artist = entry.artist,
                artworkUri = entry.artworkUri,
                durationMs = entry.durationMs,
                isActive = isCurrent,
                isPlaying = isCurrent && isPlaying,
                onClick = { onPlayTrackAt(idx) },
                trailingAction = {
                    IconButton(onClick = { onRemoveEntry(entry.id) }) {
                        Icon(Icons.Filled.Close, contentDescription = "Remove from playlist", tint = colors.textMuted)
                    }
                }
            )
            WaviorHairlineDivider(modifier = Modifier.padding(start = 76.dp, end = 16.dp))
        }
    }
}
