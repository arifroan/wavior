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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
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
import com.example.data.VideoFilterChip
import com.example.data.VideoItem
import com.example.data.VideoSortOption
import com.example.data.formatDuration
import com.example.data.formatFileSize
import com.example.data.local.PlaybackProgressEntity
import com.example.ui.components.WaviorHairlineDivider
import com.example.ui.components.WaviorWordmark
import com.example.ui.components.rememberVideoCoilImageLoader
import com.example.ui.theme.LocalWaviorColors
import com.example.ui.theme.WaviorBadgeMonoStyle
import com.example.ui.theme.WaviorTabularTimerStyle

@Composable
fun VideosScreen(
    viewModel: WaviorViewModel,
    hasMediaPermission: Boolean,
    onRequestMediaPermission: () -> Unit,
    bottomContentPadding: Dp
) {
    val colors = LocalWaviorColors.current
    val context = LocalContext.current
    val videos by viewModel.videos.collectAsStateWithLifecycle()
    val progressMap by viewModel.progressMap.collectAsStateWithLifecycle()
    val searchQuery by viewModel.videoSearchQuery.collectAsStateWithLifecycle()
    val sortOption by viewModel.videoSortOption.collectAsStateWithLifecycle()
    val selectedChip by viewModel.videoFilterChip.collectAsStateWithLifecycle()
    val isFolderView by viewModel.isFolderView.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var openedFolder by rememberSaveable { mutableStateOf<String?>(null) }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val fileName = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else null
                    }
            }.getOrNull() ?: "Local Video"
            viewModel.playerManager.playLocalUri(uri, fileName.substringBeforeLast('.'), isAudio = false)
        }
    }

    if (openedFolder != null) {
        BackHandler { openedFolder = null }
    }

    val isAllFoldersMode = isFolderView && openedFolder == null

    val filteredVideos = remember(videos, progressMap, searchQuery, sortOption, selectedChip, openedFolder, isAllFoldersMode) {
        val base = videos.filter { video ->
            val matchesFolder = openedFolder == null || video.folderName.equals(openedFolder, ignoreCase = true)
            val matchesQuery = searchQuery.isBlank() ||
                video.title.contains(searchQuery, ignoreCase = true) ||
                video.folderName.contains(searchQuery, ignoreCase = true)
            val matchesChip = if (isAllFoldersMode || openedFolder != null) {
                true
            } else {
                when (selectedChip) {
                    VideoFilterChip.ALL -> true
                    VideoFilterChip.CONTINUE_WATCHING -> {
                        val p = progressMap[video.uri]
                        p != null && p.progressFraction in 0.01f..0.96f
                    }
                    VideoFilterChip.CAMERA -> video.folderName.contains("Camera", ignoreCase = true) ||
                        video.folderName.contains("DCIM", ignoreCase = true)
                    VideoFilterChip.DOWNLOADS -> video.folderName.contains("Download", ignoreCase = true)
                    VideoFilterChip.MOVIES -> video.folderName.contains("Movie", ignoreCase = true) ||
                        video.folderName.contains("Cinema", ignoreCase = true) ||
                        video.folderName.contains("Film", ignoreCase = true)
                }
            }
            matchesFolder && matchesQuery && matchesChip
        }

        when (sortOption) {
            VideoSortOption.DATE -> base.sortedByDescending { it.dateAddedSec }
            VideoSortOption.NAME -> base.sortedBy { it.title.lowercase() }
            VideoSortOption.SIZE -> base.sortedByDescending { it.sizeBytes }
            VideoSortOption.DURATION -> base.sortedByDescending { it.durationMs }
        }
    }

    val folderGroups = remember(filteredVideos, sortOption) {
        val grouped = filteredVideos.groupBy { it.folderName }.entries.toList()
        when (sortOption) {
            VideoSortOption.DATE -> grouped.sortedByDescending { entry -> entry.value.maxOfOrNull { it.dateAddedSec } ?: 0L }
            VideoSortOption.NAME -> grouped.sortedBy { it.key.lowercase() }
            VideoSortOption.SIZE -> grouped.sortedByDescending { entry -> entry.value.sumOf { it.sizeBytes } }
            VideoSortOption.DURATION -> grouped.sortedByDescending { entry -> entry.value.sumOf { it.durationMs } }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding()
    ) {
        // Top App Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (openedFolder != null) {
                IconButton(
                    onClick = { openedFolder = null },
                    modifier = Modifier.testTag("videos_folder_back")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to all folders",
                        tint = colors.textPrimary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = openedFolder.orEmpty(),
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${filteredVideos.size} ${if (filteredVideos.size == 1) "video" else "videos"} · ${formatFileSize(filteredVideos.sumOf { it.sizeBytes })}",
                        style = WaviorTabularTimerStyle,
                        color = colors.textMuted
                    )
                }
                if (filteredVideos.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            viewModel.playerManager.playVideo(filteredVideos.first(), playlist = filteredVideos)
                        },
                        modifier = Modifier.testTag("videos_folder_play_all")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Play all videos in folder",
                            tint = colors.accentCyan
                        )
                    }
                }
            } else {
                WaviorWordmark(modifier = Modifier.weight(1f))
            }

            IconButton(
                onClick = {
                    searchExpanded = !searchExpanded
                    if (!searchExpanded) viewModel.setVideoSearchQuery("")
                },
                modifier = Modifier.testTag("videos_search_toggle")
            ) {
                Icon(
                    imageVector = if (searchExpanded) Icons.Filled.Close else Icons.Filled.Search,
                    contentDescription = "Search videos or folders",
                    tint = if (searchExpanded) colors.accentCyan else colors.textPrimary
                )
            }

            IconButton(
                onClick = { openDocumentLauncher.launch(arrayOf("video/*")) },
                modifier = Modifier.testTag("videos_open_file")
            ) {
                Icon(
                    imageVector = Icons.Filled.VideoFile,
                    contentDescription = "Open video file",
                    tint = colors.textPrimary
                )
            }

            Box {
                IconButton(
                    onClick = { sortMenuExpanded = true },
                    modifier = Modifier.testTag("videos_sort_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Sort,
                        contentDescription = "Sort folders or videos",
                        tint = colors.textPrimary
                    )
                }
                DropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = { sortMenuExpanded = false },
                    containerColor = colors.frostedSurface
                ) {
                    VideoSortOption.entries.forEach { option ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = option.label,
                                    color = if (sortOption == option) colors.accentCyan else colors.textPrimary
                                )
                            },
                            onClick = {
                                viewModel.setVideoSortOption(option)
                                sortMenuExpanded = false
                            }
                        )
                    }
                }
            }

            IconButton(
                onClick = {
                    openedFolder = null
                    viewModel.toggleFolderView()
                },
                modifier = Modifier.testTag("videos_view_toggle")
            ) {
                Icon(
                    imageVector = if (isFolderView) Icons.Filled.GridView else Icons.Filled.Folder,
                    contentDescription = if (isFolderView) "Switch to All Videos Grid" else "Switch to All Folders",
                    tint = if (isFolderView) colors.accentCyan else colors.textPrimary
                )
            }
        }

        // Inline Expandable Search Bar
        AnimatedVisibility(visible = searchExpanded) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { viewModel.setVideoSearchQuery(it) },
                placeholder = {
                    Text(
                        text = "Search videos or folders…",
                        color = colors.textMuted
                    )
                },
                singleLine = true,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = colors.accentCyan
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setVideoSearchQuery("") }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear search", tint = colors.textSecondary)
                        }
                    }
                },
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
                    .testTag("videos_search_input")
            )
        }

        // All Folders header summary OR Horizontal Filter Chips when in flat All Videos grid
        if (isAllFoldersMode) {
            val totalFolderBytes = remember(filteredVideos) { filteredVideos.sumOf { it.sizeBytes } }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.FolderOpen,
                        contentDescription = null,
                        tint = colors.accentCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "ALL FOLDERS",
                        style = WaviorBadgeMonoStyle,
                        color = colors.accentCyan
                    )
                }
                Text(
                    text = "${folderGroups.size} ${if (folderGroups.size == 1) "folder" else "folders"} · ${filteredVideos.size} ${if (filteredVideos.size == 1) "video" else "videos"} · ${formatFileSize(totalFolderBytes)}",
                    style = WaviorTabularTimerStyle,
                    color = colors.textMuted
                )
            }
        } else if (!isFolderView) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(VideoFilterChip.entries) { chip ->
                    val selected = selectedChip == chip
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (selected) colors.accentCyan.copy(alpha = 0.16f) else colors.frostedSurface
                            )
                            .border(
                                width = 0.5.dp,
                                color = if (selected) colors.accentCyan.copy(alpha = 0.65f) else colors.hairline,
                                shape = RoundedCornerShape(50)
                            )
                            .clickable {
                                openedFolder = null
                                viewModel.setVideoFilterChip(chip)
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                            .testTag("video_chip_${chip.name.lowercase()}")
                    ) {
                        Text(
                            text = chip.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) colors.accentCyan else colors.textSecondary
                        )
                    }
                }
            }
        }

        if (!hasMediaPermission) {
            PermissionInlineBanner(
                message = "Grant media access to scan device videos",
                onGrantClick = onRequestMediaPermission
            )
        }

        if (filteredVideos.isEmpty()) {
            VideosEmptyState(
                demoEnabled = settings.demoCatalogEnabled,
                onEnableDemo = { viewModel.setDemoCatalogEnabled(true) },
                onPickFile = { openDocumentLauncher.launch(arrayOf("video/*")) }
            )
        } else if (isAllFoldersMode) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 168.dp),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 6.dp,
                    bottom = bottomContentPadding + 20.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(folderGroups, key = { it.key }) { (folderName, folderVideos) ->
                    val latestResume = folderVideos.mapNotNull { progressMap[it.uri]?.progressFraction }
                        .filter { it in 0.01f..0.96f }
                        .maxOrNull() ?: 0f
                    VideoFolderTile(
                        folderName = folderName,
                        videos = folderVideos,
                        resumeFraction = latestResume,
                        onClick = { openedFolder = folderName },
                        onPlayFolder = {
                            folderVideos.firstOrNull()?.let { first ->
                                viewModel.playerManager.playVideo(first, playlist = folderVideos)
                            }
                        },
                        onHideFolder = { viewModel.hideVideoFolder(folderName) }
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 280.dp),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 6.dp,
                    bottom = bottomContentPadding + 20.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filteredVideos, key = { it.uri }) { video ->
                    BorderlessVideoItem(
                        video = video,
                        progress = progressMap[video.uri],
                        onClick = {
                            viewModel.playerManager.playVideo(video, playlist = filteredVideos)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun BorderlessVideoItem(
    video: VideoItem,
    progress: PlaybackProgressEntity?,
    onClick: () -> Unit
) {
    val colors = LocalWaviorColors.current
    val imageLoader = rememberVideoCoilImageLoader()
    val resumeFraction = progress?.progressFraction ?: 0f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("video_item_${video.id}")
    ) {
        // Borderless 16:9 rounded (12.dp) thumbnail
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF0E121B))
        ) {
            if (video.thumbnailUri != null) {
                AsyncImage(
                    model = video.thumbnailUri,
                    imageLoader = imageLoader,
                    contentDescription = video.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Image(
                    painter = painterResource(id = R.drawable.img_stream_hero_1796758404852),
                    contentDescription = video.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Subtle bottom gradient vignette for legibility
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color(0xCC000000))
                        )
                    )
            )

            // Translucent top-left resolution badge
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xA6000000))
                    .border(0.5.dp, Color(0x26FFFFFF), RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    text = video.resolutionLabel,
                    style = WaviorBadgeMonoStyle,
                    color = if (video.resolutionLabel == "4K") colors.accentCyan else colors.textPrimary
                )
            }

            // Bottom-right duration pill
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 8.dp, bottom = if (resumeFraction > 0.01f) 10.dp else 8.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xB8000000))
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    text = formatDuration(video.durationMs),
                    style = WaviorTabularTimerStyle,
                    color = colors.textPrimary
                )
            }

            // Flush 3.dp cyan resume progress bar along bottom edge
            if (resumeFraction > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .align(Alignment.BottomStart)
                        .background(Color(0x40FFFFFF))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(resumeFraction.coerceIn(0f, 1f))
                            .height(3.dp)
                            .background(
                                Brush.horizontalGradient(listOf(colors.accentCyan, colors.accentIndigo))
                            )
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = video.title,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(2.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = video.folderName,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            Text(text = "•", style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
            Text(
                text = formatFileSize(video.sizeBytes),
                style = WaviorTabularTimerStyle,
                color = colors.textMuted
            )
            if (video.isDemo) {
                Text(text = "•", style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
                Text(
                    text = "DEMO",
                    style = WaviorBadgeMonoStyle,
                    color = colors.accentIndigo
                )
            }
        }
    }
}

@Composable
private fun VideoFolderTile(
    folderName: String,
    videos: List<VideoItem>,
    resumeFraction: Float,
    onClick: () -> Unit,
    onPlayFolder: () -> Unit,
    onHideFolder: () -> Unit
) {
    val colors = LocalWaviorColors.current
    val imageLoader = rememberVideoCoilImageLoader()
    val totalSize = remember(videos) { videos.sumOf { it.sizeBytes } }
    val totalDurationMs = remember(videos) { videos.sumOf { it.durationMs } }
    val preview = videos.firstOrNull()?.thumbnailUri
    var menuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("video_folder_$folderName")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 10f)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.frostedSurface)
        ) {
            if (preview != null) {
                AsyncImage(
                    model = preview,
                    imageLoader = imageLoader,
                    contentDescription = folderName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0x4D000000), Color(0x88000000))
                            )
                        )
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(0xCC000000)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.FolderOpen,
                    contentDescription = null,
                    tint = colors.accentCyan,
                    modifier = Modifier.size(18.dp)
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(2.dp)
            ) {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("video_folder_menu_$folderName")
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = "Folder options for $folderName",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = colors.frostedSurface
                ) {
                    DropdownMenuItem(
                        text = { Text("Play folder", color = colors.textPrimary) },
                        leadingIcon = {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = colors.accentCyan)
                        },
                        onClick = {
                            menuExpanded = false
                            onPlayFolder()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Hide folder", color = colors.textSecondary) },
                        leadingIcon = {
                            Icon(Icons.Filled.FolderOff, contentDescription = null, tint = colors.textMuted)
                        },
                        onClick = {
                            menuExpanded = false
                            onHideFolder()
                        }
                    )
                }
            }

            // Bottom-left total folder duration badge
            if (totalDurationMs > 0L) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 8.dp, bottom = if (resumeFraction > 0.01f) 10.dp else 8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xB8000000))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = formatDuration(totalDurationMs),
                        style = WaviorTabularTimerStyle,
                        color = colors.textSecondary
                    )
                }
            }

            // Bottom-right clip count pill
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 8.dp, bottom = if (resumeFraction > 0.01f) 10.dp else 8.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xB8000000))
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "${videos.size} ${if (videos.size == 1) "video" else "videos"}",
                    style = WaviorBadgeMonoStyle,
                    color = colors.textPrimary
                )
            }

            // Subtle resume progress indicator if any video in this folder is in progress
            if (resumeFraction > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .align(Alignment.BottomStart)
                        .background(Color(0x40FFFFFF))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(resumeFraction.coerceIn(0f, 1f))
                            .height(3.dp)
                            .background(
                                Brush.horizontalGradient(listOf(colors.accentCyan, colors.accentIndigo))
                            )
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = folderName,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = formatFileSize(totalSize),
            style = WaviorTabularTimerStyle,
            color = colors.textMuted
        )
    }
}

@Composable
internal fun PermissionInlineBanner(
    message: String,
    onGrantClick: () -> Unit
) {
    val colors = LocalWaviorColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.frostedSurface)
            .border(0.5.dp, colors.accentCyan.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "Grant",
            style = MaterialTheme.typography.labelLarge,
            color = colors.accentCyan,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onGrantClick)
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .testTag("inline_permission_grant")
        )
    }
}

@Composable
private fun VideosEmptyState(
    demoEnabled: Boolean,
    onEnableDemo: () -> Unit,
    onPickFile: () -> Unit
) {
    val colors = LocalWaviorColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_stream_hero_1796758404852),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .clip(RoundedCornerShape(16.dp))
        )
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = "No videos match this filter",
            style = MaterialTheme.typography.titleLarge,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Open any local video file directly or enable the built-in Demo Catalog to test Wavior's gesture player.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onPickFile) {
                Icon(Icons.Filled.VideoFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Open File")
            }
            if (!demoEnabled) {
                Button(
                    onClick = onEnableDemo,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentCyan, contentColor = Color.Black)
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Load Demo")
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        WaviorHairlineDivider()
    }
}
