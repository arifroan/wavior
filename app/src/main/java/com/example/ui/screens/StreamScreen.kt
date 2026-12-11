package com.example.ui.screens

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.UploadFile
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.WaviorViewModel
import com.example.data.detectStreamProtocol
import com.example.ui.components.LocalNetworkBrowserSection
import com.example.ui.components.WaviorHairlineDivider
import com.example.ui.theme.LocalWaviorColors
import com.example.ui.theme.WaviorBadgeMonoStyle
import com.example.ui.theme.WaviorTabularTimerStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun StreamScreen(
    viewModel: WaviorViewModel,
    bottomContentPadding: Dp
) {
    val colors = LocalWaviorColors.current
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current

    val streamHistory by viewModel.streamHistory.collectAsStateWithLifecycle()
    val m3uState by viewModel.m3uState.collectAsStateWithLifecycle()

    var directUrl by rememberSaveable { mutableStateOf("") }
    var m3uUrlInput by rememberSaveable { mutableStateOf("") }

    val m3uFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val name = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            }.getOrNull() ?: "Local Playlist.m3u"
            viewModel.importLocalM3u(uri, name)
        }
    }

    val dateFormatter = remember { SimpleDateFormat("MMM d · HH:mm", Locale.US) }

    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 10.dp,
            bottom = bottomContentPadding + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding()
    ) {
        item {
            Text(
                text = "Stream",
                style = MaterialTheme.typography.headlineLarge,
                color = colors.textPrimary
            )
            Text(
                text = "Direct HLS / DASH / MP4 URLs, M3U playlists, and local Wi-Fi DLNA & LAN shares",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }

        // Direct Network Playback Hero Box
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .border(0.5.dp, colors.hairline, RoundedCornerShape(18.dp))
                    .background(colors.frostedSurface)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_stream_hero_1796758404852),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alpha = 0.28f,
                    modifier = Modifier.matchParentSize()
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "DIRECT NETWORK PLAYBACK",
                        style = WaviorBadgeMonoStyle,
                        color = colors.accentCyan
                    )

                    OutlinedTextField(
                        value = directUrl,
                        onValueChange = { directUrl = it },
                        placeholder = {
                            Text(
                                text = "https://… (.m3u8, .mpd, .mp4, .mkv, .mp3, .aac)",
                                color = colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        singleLine = true,
                        leadingIcon = {
                            Icon(Icons.Filled.Link, contentDescription = null, tint = colors.accentCyan)
                        },
                        trailingIcon = {
                            if (directUrl.isNotEmpty()) {
                                IconButton(onClick = { directUrl = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear URL", tint = colors.textSecondary)
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accentCyan,
                            unfocusedBorderColor = colors.hairline,
                            focusedContainerColor = Color(0xCC000000),
                            unfocusedContainerColor = Color(0xB3000000),
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("stream_url_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val pasted = clipboardManager.getText()?.text?.trim().orEmpty()
                                if (pasted.isNotBlank()) {
                                    directUrl = pasted
                                } else {
                                    viewModel.showMessage("Clipboard is empty")
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("stream_paste_button")
                        ) {
                            Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Paste")
                        }

                        Button(
                            onClick = { viewModel.playerManager.playStream(directUrl, audioOnly = false) },
                            enabled = directUrl.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accentCyan,
                                contentColor = Color.Black
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("stream_play_button")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Play Stream")
                        }

                        IconButton(
                            onClick = { viewModel.playerManager.playStream(directUrl, audioOnly = true) },
                            enabled = directUrl.isNotBlank(),
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.accentIndigo.copy(alpha = 0.2f))
                                .testTag("stream_play_audio_only")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Headphones,
                                contentDescription = "Play stream as Audio Only",
                                tint = colors.accentIndigo
                            )
                        }
                    }

                    // Instant Quick-Test Streams (Local HTTP Loopback)
                    val quickStreams = remember { viewModel.sampleStreams }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(quickStreams) { (label, url) ->
                            val proto = detectStreamProtocol(url)
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(Color(0xB3000000))
                                    .border(0.5.dp, colors.hairline, RoundedCornerShape(50))
                                    .clickable {
                                        directUrl = url
                                        viewModel.playerManager.playStream(url, title = label)
                                    }
                                    .padding(horizontal = 11.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(proto.badge, style = WaviorBadgeMonoStyle, color = colors.accentCyan)
                                Text(label.substringBefore(" ("), style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                            }
                        }
                    }
                }
            }
        }

        // M3U Playlist Importer Section
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.frostedSurface)
                    .border(0.5.dp, colors.hairline, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("M3U / M3U8 Playlist Importer", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        Text("Parse remote IPTV/radio URLs or local .m3u files", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                    }
                    TextButton(
                        onClick = { viewModel.loadBuiltInSampleM3u() },
                        modifier = Modifier.testTag("m3u_load_sample")
                    ) {
                        Text("Sample", color = colors.accentIndigo)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = m3uUrlInput,
                        onValueChange = { m3uUrlInput = it },
                        placeholder = { Text("Remote .m3u / .m3u8 URL", color = colors.textMuted) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accentCyan,
                            unfocusedBorderColor = colors.hairline,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("m3u_url_input")
                    )
                    Button(
                        onClick = { viewModel.importRemoteM3u(m3uUrlInput) },
                        enabled = m3uUrlInput.isNotBlank() && !m3uState.isLoading,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accentCyan, contentColor = Color.Black),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("m3u_import_url")
                    ) {
                        Text("Load")
                    }
                }

                OutlinedButton(
                    onClick = { m3uFilePicker.launch(arrayOf("*/*")) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("m3u_import_file")
                ) {
                    Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Import Local .m3u / .m3u8 File")
                }

                if (m3uState.isLoading) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = colors.accentCyan, strokeWidth = 2.dp)
                        Text("Parsing playlist…", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                    }
                }

                m3uState.error?.let { err ->
                    Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }

                if (m3uState.channels.isNotEmpty()) {
                    val groups = remember(m3uState.channels) {
                        listOf("All") + m3uState.channels.map { it.group }.distinct()
                    }
                    val visibleChannels = remember(m3uState.channels, m3uState.selectedGroup) {
                        if (m3uState.selectedGroup == "All") m3uState.channels
                        else m3uState.channels.filter { it.group == m3uState.selectedGroup }
                    }

                    Text(
                        text = "${m3uState.playlistName} (${visibleChannels.size} channels)",
                        style = WaviorBadgeMonoStyle,
                        color = colors.accentCyan
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(groups) { grp ->
                            val selected = m3uState.selectedGroup == grp
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selected) colors.accentCyan.copy(alpha = 0.18f) else Color(0xFF171C28))
                                    .clickable { viewModel.selectM3uGroup(grp) }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = grp,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (selected) colors.accentCyan else colors.textSecondary
                                )
                            }
                        }
                    }

                    visibleChannels.take(25).forEach { channel ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    viewModel.playerManager.playStream(channel.url, title = channel.title)
                                }
                                .padding(vertical = 8.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ProtocolBadge(badge = channel.protocol.badge)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = channel.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = channel.group,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textMuted
                                )
                            }
                            IconButton(
                                onClick = {
                                    viewModel.playerManager.playStream(channel.url, title = channel.title, audioOnly = true)
                                }
                            ) {
                                Icon(
                                    Icons.Filled.Headphones,
                                    contentDescription = "Play channel audio only",
                                    tint = colors.accentIndigo,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        WaviorHairlineDivider()
                    }
                }
            }
        }

        // Local Network (Live DLNA / UPnP + SMB2/3 Discovery & Hierarchical Browser)
        item {
            LocalNetworkBrowserSection(viewModel = viewModel)
        }

        // Stream History Section (Room)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Stream History",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                if (streamHistory.isNotEmpty()) {
                    TextButton(onClick = { viewModel.clearStreamHistory() }) {
                        Text("Clear All", color = colors.textMuted)
                    }
                }
            }
        }

        if (streamHistory.isEmpty()) {
            item {
                Text(
                    text = "Recently played network streams will appear here with one-tap Audio Only replay.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            }
        } else {
            items(streamHistory, key = { it.url }) { entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.frostedSurface)
                        .border(0.5.dp, colors.hairline, RoundedCornerShape(14.dp))
                        .clickable {
                            viewModel.playerManager.playStream(entry.url, title = entry.title, audioOnly = entry.audioOnly)
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ProtocolBadge(badge = entry.protocol)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = entry.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = dateFormatter.format(Date(entry.lastPlayedAt)),
                            style = WaviorTabularTimerStyle,
                            color = colors.textMuted
                        )
                    }
                    IconButton(
                        onClick = {
                            viewModel.playerManager.playStream(entry.url, title = entry.title, audioOnly = true)
                        },
                        modifier = Modifier.testTag("history_audio_only_${entry.protocol}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Headphones,
                            contentDescription = "Play as Audio Only",
                            tint = colors.accentCyan
                        )
                    }
                    IconButton(onClick = { viewModel.deleteStreamHistoryEntry(entry.url) }) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Delete history entry",
                            tint = colors.textMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProtocolBadge(badge: String) {
    val colors = LocalWaviorColors.current
    val tint = when (badge) {
        "HLS" -> colors.accentCyan
        "DASH" -> colors.accentIndigo
        "AUDIO" -> Color(0xFF34D399)
        "DLNA" -> colors.accentCyan
        else -> colors.textSecondary
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(tint.copy(alpha = 0.16f))
            .border(0.5.dp, tint.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(text = badge, style = WaviorBadgeMonoStyle, color = tint)
    }
}
