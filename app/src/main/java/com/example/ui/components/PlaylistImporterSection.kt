package com.example.ui.components

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.PlaylistMediaFilter
import com.example.WaviorViewModel
import com.example.data.formatDuration
import com.example.data.local.ImportedPlaylistWithItems
import com.example.ui.theme.LocalWaviorColors
import com.example.ui.theme.WaviorBadgeMonoStyle
import com.example.ui.theme.WaviorTabularTimerStyle

/**
 * Persistent M3U / M3U8 / PLS Playlist Importer & Manager for custom offline music and video streams.
 */
@Composable
fun PlaylistImporterSection(
    viewModel: WaviorViewModel,
    modifier: Modifier = Modifier
) {
    val colors = LocalWaviorColors.current
    val context = LocalContext.current

    val importState by viewModel.playlistImportState.collectAsStateWithLifecycle()
    val savedPlaylists by viewModel.importedPlaylists.collectAsStateWithLifecycle()

    var remoteUrlInput by rememberSaveable { mutableStateOf("") }
    var playlistPendingRename by remember { mutableStateOf<ImportedPlaylistWithItems?>(null) }

    val playlistFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val name = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            }.getOrNull() ?: "Local Playlist.m3u"
            viewModel.importLocalPlaylist(uri = uri, displayName = name)
        }
    }

    val activePlaylist = remember(savedPlaylists, importState.selectedPlaylistId) {
        savedPlaylists.firstOrNull { it.playlist.id == importState.selectedPlaylistId }
            ?: savedPlaylists.firstOrNull()
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.frostedSurface)
            .border(0.5.dp, colors.hairline, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Section Header + Sample M3U & PLS Triggers
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "M3U & PLS Playlist Manager",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                Text(
                    text = "Import local or remote .m3u, .m3u8 & .pls playlists for offline music & video streams",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }

        // Quick Sample Loaders (M3U + PLS)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(colors.accentCyan.copy(alpha = 0.12f))
                    .border(0.5.dp, colors.accentCyan.copy(alpha = 0.4f), RoundedCornerShape(50))
                    .clickable { viewModel.loadBuiltInSampleM3u() }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
                    .testTag("m3u_load_sample")
            ) {
                Text("+ Sample M3U", style = WaviorBadgeMonoStyle, color = colors.accentCyan)
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(colors.accentIndigo.copy(alpha = 0.14f))
                    .border(0.5.dp, colors.accentIndigo.copy(alpha = 0.45f), RoundedCornerShape(50))
                    .clickable { viewModel.loadBuiltInSamplePls() }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
                    .testTag("pls_load_sample")
            ) {
                Text("+ Sample PLS", style = WaviorBadgeMonoStyle, color = colors.accentIndigo)
            }
        }

        // Remote Playlist URL Import Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = remoteUrlInput,
                onValueChange = { remoteUrlInput = it },
                placeholder = {
                    Text(
                        text = "Remote .m3u, .m3u8, or .pls URL",
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accentCyan,
                    unfocusedBorderColor = colors.hairline,
                    focusedContainerColor = Color(0xCC000000),
                    unfocusedContainerColor = Color(0x99000000),
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("m3u_url_input")
            )
            Button(
                onClick = {
                    viewModel.importRemotePlaylist(remoteUrlInput)
                    remoteUrlInput = ""
                },
                enabled = remoteUrlInput.isNotBlank() && !importState.isLoading,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accentCyan,
                    contentColor = Color.Black
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("m3u_import_url")
            ) {
                Text("Import")
            }
        }

        // Local File Import Button (Zero-permission SAF Document Picker)
        OutlinedButton(
            onClick = { playlistFilePicker.launch(arrayOf("*/*")) },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("m3u_import_file")
        ) {
            Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Import Local .m3u / .m3u8 / .pls File")
        }

        if (importState.isLoading) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = colors.accentCyan,
                    strokeWidth = 2.dp
                )
                Text("Parsing & saving playlist…", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
            }
        }

        importState.error?.let { err ->
            Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }

        // Saved Imported Playlists Switcher Strip (Room-backed)
        if (savedPlaylists.isNotEmpty()) {
            WaviorHairlineDivider()

            Text(
                text = "SAVED PLAYLISTS (${savedPlaylists.size})",
                style = WaviorBadgeMonoStyle,
                color = colors.textMuted
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(savedPlaylists, key = { it.playlist.id }) { pl ->
                    val selected = activePlaylist?.playlist?.id == pl.playlist.id
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) colors.accentCyan.copy(alpha = 0.16f) else Color(0xB3000000))
                            .border(
                                0.5.dp,
                                if (selected) colors.accentCyan else colors.hairline,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { viewModel.selectImportedPlaylist(pl.playlist.id) }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("saved_playlist_chip_${pl.playlist.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    if (pl.playlist.format == "PLS") colors.accentIndigo.copy(alpha = 0.24f)
                                    else colors.accentCyan.copy(alpha = 0.20f)
                                )
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = pl.playlist.format,
                                style = WaviorBadgeMonoStyle,
                                color = if (pl.playlist.format == "PLS") colors.accentIndigo else colors.accentCyan
                            )
                        }
                        Text(
                            text = pl.playlist.name,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) colors.textPrimary else colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "(${pl.items.size})",
                            style = WaviorBadgeMonoStyle,
                            color = colors.textMuted
                        )
                    }
                }
            }
        }

        // Active Playlist Management Header + Filterable Entries
        activePlaylist?.let { current ->
            val ordered = remember(current) { current.orderedItems }
            val groups = remember(ordered) {
                listOf("All") + ordered.map { it.groupName }.distinct()
            }
            val visibleItems = remember(ordered, importState.selectedGroup, importState.mediaFilter, importState.searchQuery) {
                ordered.filter { item ->
                    val groupMatch = importState.selectedGroup == "All" || item.groupName == importState.selectedGroup
                    val mediaMatch = when (importState.mediaFilter) {
                        PlaylistMediaFilter.ALL -> true
                        PlaylistMediaFilter.VIDEO -> !item.isAudio
                        PlaylistMediaFilter.AUDIO -> item.isAudio
                    }
                    val queryMatch = importState.searchQuery.isBlank() ||
                        item.title.contains(importState.searchQuery, ignoreCase = true) ||
                        item.artist.contains(importState.searchQuery, ignoreCase = true) ||
                        item.groupName.contains(importState.searchQuery, ignoreCase = true)
                    groupMatch && mediaMatch && queryMatch
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0x99000000))
                    .border(0.5.dp, colors.hairline, RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Title + Management Icon Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = current.playlist.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = current.playlist.sourceType,
                                style = WaviorBadgeMonoStyle,
                                color = colors.textMuted
                            )
                        }
                        Text(
                            text = "${ordered.count { !it.isAudio }} video · ${ordered.count { it.isAudio }} audio · ${current.playlist.format}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                    IconButton(
                        onClick = { viewModel.refreshImportedPlaylist(current) },
                        modifier = Modifier.size(40.dp).testTag("playlist_refresh_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh playlist", tint = colors.accentCyan, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = { playlistPendingRename = current },
                        modifier = Modifier.size(40.dp).testTag("playlist_rename_button")
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = "Rename playlist", tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = { viewModel.deleteImportedPlaylist(current.playlist.id) },
                        modifier = Modifier.size(40.dp).testTag("playlist_delete_button")
                    ) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete playlist", tint = colors.textMuted, modifier = Modifier.size(18.dp))
                    }
                }

                // Quick Queue Action Bar: Play Video Queue, Play Music Queue, Save to Music Playlists
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.accentCyan)
                            .clickable { viewModel.playImportedPlaylistAll(current, audioOnly = false) }
                            .padding(horizontal = 10.dp, vertical = 9.dp)
                            .testTag("playlist_play_all_video"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Play All", style = MaterialTheme.typography.labelLarge, color = Color.Black, maxLines = 1)
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.accentIndigo.copy(alpha = 0.2f))
                            .border(0.5.dp, colors.accentIndigo.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                            .clickable { viewModel.playImportedPlaylistAll(current, audioOnly = true) }
                            .padding(horizontal = 10.dp, vertical = 9.dp)
                            .testTag("playlist_play_all_audio"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Filled.Headphones, contentDescription = null, tint = colors.accentIndigo, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Audio Queue", style = MaterialTheme.typography.labelLarge, color = colors.accentIndigo, maxLines = 1)
                    }
                    IconButton(
                        onClick = { viewModel.saveImportedToMusicPlaylist(current) },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.frostedSurface)
                            .border(0.5.dp, colors.hairline, RoundedCornerShape(10.dp))
                            .testTag("playlist_save_to_music")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.PlaylistAdd,
                            contentDescription = "Save to Music Playlists",
                            tint = colors.accentCyan,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Inline Search inside larger playlists (> 4 items)
                if (ordered.size > 4) {
                    OutlinedTextField(
                        value = importState.searchQuery,
                        onValueChange = viewModel::setImportedSearchQuery,
                        placeholder = { Text("Filter ${ordered.size} items…", color = colors.textMuted) },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (importState.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { viewModel.setImportedSearchQuery("") }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear search", tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                                }
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accentCyan,
                            unfocusedBorderColor = colors.hairline,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Media Type & Group Filter Chips
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(PlaylistMediaFilter.entries) { filter ->
                        val selected = importState.mediaFilter == filter
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (selected) colors.accentIndigo.copy(alpha = 0.22f) else Color(0xFF141824))
                                .clickable { viewModel.setImportedMediaFilter(filter) }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = filter.label,
                                style = WaviorBadgeMonoStyle,
                                color = if (selected) colors.accentIndigo else colors.textSecondary
                            )
                        }
                    }
                    if (groups.size > 2) {
                        items(groups) { grp ->
                            val selected = importState.selectedGroup == grp
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selected) colors.accentCyan.copy(alpha = 0.18f) else Color(0xFF141824))
                                    .clickable { viewModel.selectImportedGroup(grp) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = grp,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (selected) colors.accentCyan else colors.textSecondary
                                )
                            }
                        }
                    }
                }

                if (visibleItems.isEmpty()) {
                    Text(
                        text = "No matching entries in this playlist.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    visibleItems.take(40).forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    viewModel.playImportedPlaylistItem(
                                        item = item,
                                        visibleItems = visibleItems,
                                        playlistName = current.playlist.name,
                                        forceAudioOnly = false
                                    )
                                }
                                .padding(vertical = 7.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (item.isAudio) colors.accentIndigo.copy(alpha = 0.16f)
                                        else colors.accentCyan.copy(alpha = 0.14f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (item.isAudio) Icons.Filled.MusicNote else Icons.Filled.Videocam,
                                    contentDescription = if (item.isAudio) "Audio item" else "Video item",
                                    tint = if (item.isAudio) colors.accentIndigo else colors.accentCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = if (item.isLocalSource) "OFFLINE" else item.protocol,
                                        style = WaviorBadgeMonoStyle,
                                        color = if (item.isLocalSource) colors.accentCyan else colors.textMuted
                                    )
                                    Text(
                                        text = item.groupName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (item.durationMs > 0L) {
                                        Text(
                                            text = "· ${formatDuration(item.durationMs)}",
                                            style = WaviorTabularTimerStyle,
                                            color = colors.textMuted
                                        )
                                    }
                                }
                            }

                            if (!item.isAudio) {
                                IconButton(
                                    onClick = {
                                        viewModel.playImportedPlaylistItem(
                                            item = item,
                                            visibleItems = visibleItems,
                                            playlistName = current.playlist.name,
                                            forceAudioOnly = true
                                        )
                                    },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Headphones,
                                        contentDescription = "Play audio only",
                                        tint = colors.accentIndigo,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            IconButton(
                                onClick = { viewModel.removeImportedPlaylistItem(item.id) },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = "Remove item",
                                    tint = colors.textMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        WaviorHairlineDivider()
                    }
                    if (visibleItems.size > 40) {
                        Text(
                            text = "Showing 40 of ${visibleItems.size} items — use search or group filters to narrow down.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }
        }
    }

    // Rename Imported Playlist Dialog
    playlistPendingRename?.let { target ->
        var draftName by remember(target.playlist.id) { mutableStateOf(target.playlist.name) }
        AlertDialog(
            onDismissRequest = { playlistPendingRename = null },
            containerColor = Color(0xFF0A0C12),
            title = { Text("Rename Playlist", color = colors.textPrimary) },
            text = {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { draftName = it },
                    label = { Text("Playlist Name") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accentCyan,
                        unfocusedBorderColor = colors.hairline,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.renameImportedPlaylist(target.playlist.id, draftName)
                        playlistPendingRename = null
                    },
                    enabled = draftName.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentCyan, contentColor = Color.Black)
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { playlistPendingRename = null }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }
}
