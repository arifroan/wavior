package com.example.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stream
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Stream
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.WaviorViewModel
import com.example.data.MediaKind
import com.example.player.PlaybackUiState
import com.example.ui.components.AnimatedEqualizerBars
import com.example.ui.components.rememberVideoCoilImageLoader
import com.example.ui.screens.MusicScreen
import com.example.ui.screens.NowPlayingSheet
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StreamScreen
import com.example.ui.screens.VideoPlayerScreen
import com.example.ui.screens.VideosScreen
import com.example.ui.theme.LocalWaviorColors

enum class WaviorDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    VIDEOS("videos", "Videos", Icons.Filled.VideoLibrary, Icons.Outlined.VideoLibrary),
    MUSIC("music", "Music", Icons.Filled.MusicNote, Icons.Outlined.MusicNote),
    STREAM("stream", "Stream", Icons.Filled.Stream, Icons.Outlined.Stream),
    SETTINGS("settings", "Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
}

@Composable
fun WaviorApp(
    viewModel: WaviorViewModel,
    hasMediaPermission: Boolean,
    onRequestMediaPermission: () -> Unit
) {
    val colors = LocalWaviorColors.current
    val playbackState by viewModel.playerManager.playbackState.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var currentDestination by rememberSaveable { mutableStateOf(WaviorDestination.VIDEOS) }
    var showNowPlayingSheet by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    LaunchedEffect(playbackState.errorMessage) {
        playbackState.errorMessage?.let { err ->
            snackbarHostState.showSnackbar(err)
            viewModel.playerManager.clearError()
        }
    }

    val navItemColors = NavigationSuiteDefaults.itemColors(
        navigationBarItemColors = NavigationBarItemDefaults.colors(
            selectedIconColor = colors.accentCyan,
            selectedTextColor = colors.accentCyan,
            indicatorColor = colors.accentCyan.copy(alpha = 0.14f),
            unselectedIconColor = colors.textMuted,
            unselectedTextColor = colors.textMuted
        ),
        navigationRailItemColors = NavigationRailItemDefaults.colors(
            selectedIconColor = colors.accentCyan,
            selectedTextColor = colors.accentCyan,
            indicatorColor = colors.accentCyan.copy(alpha = 0.14f),
            unselectedIconColor = colors.textMuted,
            unselectedTextColor = colors.textMuted
        ),
        navigationDrawerItemColors = NavigationDrawerItemDefaults.colors(
            selectedContainerColor = colors.accentCyan.copy(alpha = 0.14f),
            unselectedContainerColor = Color.Transparent,
            selectedIconColor = colors.accentCyan,
            selectedTextColor = colors.accentCyan,
            unselectedIconColor = colors.textMuted,
            unselectedTextColor = colors.textMuted
        )
    )

    val suiteColors = NavigationSuiteDefaults.colors(
        navigationBarContainerColor = colors.canvas,
        navigationBarContentColor = colors.textPrimary,
        navigationRailContainerColor = colors.canvas,
        navigationRailContentColor = colors.textPrimary,
        navigationDrawerContainerColor = colors.canvas,
        navigationDrawerContentColor = colors.textPrimary
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
    ) {
        NavigationSuiteScaffold(
            navigationSuiteColors = suiteColors,
            containerColor = colors.canvas,
            contentColor = colors.textPrimary,
            navigationSuiteItems = {
                WaviorDestination.entries.forEach { destination ->
                    val isSelected = currentDestination == destination
                    item(
                        selected = isSelected,
                        onClick = { currentDestination = destination },
                        icon = {
                            Icon(
                                imageVector = if (isSelected) destination.selectedIcon else destination.unselectedIcon,
                                contentDescription = destination.label
                            )
                        },
                        label = {
                            Text(
                                text = destination.label,
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        colors = navItemColors,
                        modifier = Modifier.testTag("nav_${destination.route}")
                    )
                }
            }
        ) {
            Scaffold(
                containerColor = colors.canvas,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = {
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier.padding(
                            bottom = if (playbackState.showMiniPlayer) 80.dp else 12.dp
                        )
                    )
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    val bottomOverlayPadding = if (playbackState.showMiniPlayer) 84.dp else 12.dp

                    when (currentDestination) {
                        WaviorDestination.VIDEOS -> VideosScreen(
                            viewModel = viewModel,
                            hasMediaPermission = hasMediaPermission,
                            onRequestMediaPermission = onRequestMediaPermission,
                            bottomContentPadding = bottomOverlayPadding
                        )
                        WaviorDestination.MUSIC -> MusicScreen(
                            viewModel = viewModel,
                            hasMediaPermission = hasMediaPermission,
                            onRequestMediaPermission = onRequestMediaPermission,
                            bottomContentPadding = bottomOverlayPadding
                        )
                        WaviorDestination.STREAM -> StreamScreen(
                            viewModel = viewModel,
                            bottomContentPadding = bottomOverlayPadding
                        )
                        WaviorDestination.SETTINGS -> SettingsScreen(
                            viewModel = viewModel,
                            bottomContentPadding = bottomOverlayPadding
                        )
                    }

                    // Global Floating Mini-Player Pill docked above bottom navigation
                    AnimatedVisibility(
                        visible = playbackState.showMiniPlayer,
                        enter = slideInVertically(
                            initialOffsetY = { it },
                            animationSpec = spring()
                        ) + fadeIn(),
                        exit = slideOutVertically(
                            targetOffsetY = { it },
                            animationSpec = spring()
                        ) + fadeOut(),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .widthIn(max = 600.dp)
                    ) {
                        WaviorMiniPlayer(
                            playbackState = playbackState,
                            onTogglePlayPause = { viewModel.playerManager.togglePlayPause() },
                            onReturnToVideo = { viewModel.playerManager.openVideoPlayerSurface() },
                            onExpandNowPlaying = { showNowPlayingSheet = true }
                        )
                    }
                }
            }
        }

        // Expanded Now Playing Modal Bottom Sheet
        if (showNowPlayingSheet && playbackState.activeMedia != null) {
            NowPlayingSheet(
                viewModel = viewModel,
                onDismiss = { showNowPlayingSheet = false }
            )
        }

        // Full-Screen Gesture Video Player Overlay
        if (playbackState.isVideoPlayerOpen) {
            BackHandler {
                viewModel.playerManager.closeVideoPlayer(pauseIfVideo = true)
            }
            VideoPlayerScreen(
                viewModel = viewModel,
                onExitPlayer = { viewModel.playerManager.closeVideoPlayer(pauseIfVideo = true) },
                onSwitchAudioOnly = { viewModel.playerManager.switchToAudioOnlyBackground() }
            )
        }
    }
}

@Composable
fun WaviorMiniPlayer(
    playbackState: PlaybackUiState,
    onTogglePlayPause: () -> Unit,
    onReturnToVideo: () -> Unit,
    onExpandNowPlaying: () -> Unit,
    modifier: Modifier = Modifier
) {
    val active = playbackState.activeMedia ?: return
    val colors = LocalWaviorColors.current
    val imageLoader = rememberVideoCoilImageLoader()
    val shape = RoundedCornerShape(18.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.frostedSurface)
            .border(0.5.dp, colors.hairline, shape)
            .clickable(onClick = onExpandNowPlaying)
            .testTag("wavior_mini_player")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.canvas)
            ) {
                if (active.artworkUri != null) {
                    AsyncImage(
                        model = active.artworkUri,
                        imageLoader = imageLoader,
                        contentDescription = active.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.img_album_placeholder_1796758400072),
                        contentDescription = active.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (playbackState.isPlaying) {
                        AnimatedEqualizerBars(isPlaying = true)
                    }
                    Text(
                        text = active.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = if (active.mediaKind == MediaKind.VIDEO || active.mediaKind == MediaKind.STREAM) {
                        "Background Audio · ${active.artist}"
                    } else {
                        active.artist
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (active.mediaKind == MediaKind.VIDEO || active.mediaKind == MediaKind.STREAM) {
                IconButton(
                    onClick = onReturnToVideo,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("mini_player_video_return")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Videocam,
                        contentDescription = "Return to video player",
                        tint = colors.accentIndigo
                    )
                }
            }

            IconButton(
                onClick = onTogglePlayPause,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(colors.accentCyan.copy(alpha = 0.14f))
                    .testTag("mini_player_play_pause")
            ) {
                Icon(
                    imageVector = if (playbackState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                    tint = colors.accentCyan
                )
            }
        }

        // Flush thin cyan progress bar along bottom edge
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.5.dp)
                .background(colors.hairline)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(playbackState.progressFraction.coerceIn(0f, 1f))
                    .height(2.5.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(colors.accentCyan, colors.accentIndigo)
                        )
                    )
            )
        }
    }
}
