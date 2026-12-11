package com.example.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.AudioTrack
import com.example.data.LocalDemoMediaGenerator
import com.example.data.MediaKind
import com.example.data.VideoItem
import com.example.data.detectStreamProtocol
import com.example.data.local.PlaybackProgressDao
import com.example.data.local.PlaybackProgressEntity
import com.example.data.local.StreamHistoryDao
import com.example.data.local.StreamHistoryEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class ActiveMediaItem(
    val uri: String,
    val title: String,
    val artist: String,
    val album: String,
    val artworkUri: String?,
    val mediaKind: MediaKind,
    val isAudioOnlyMode: Boolean
)

data class TrackOption(
    val id: String,
    val label: String,
    val language: String?,
    val groupIndex: Int,
    val trackIndex: Int,
    val isSelected: Boolean
)

data class QueueItem(
    val index: Int,
    val uri: String,
    val title: String,
    val artist: String,
    val artworkUri: String?,
    val mediaKind: MediaKind
)

data class PlaybackUiState(
    val activeMedia: ActiveMediaItem? = null,
    val isVideoPlayerOpen: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val shuffleEnabled: Boolean = false,
    val queue: List<QueueItem> = emptyList(),
    val currentQueueIndex: Int = 0,
    val audioTracks: List<TrackOption> = emptyList(),
    val subtitleTracks: List<TrackOption> = emptyList(),
    val externalSubtitleLabel: String? = null,
    val sleepTimerRemainingMs: Long? = null,
    val sleepTimerEndOfTrack: Boolean = false,
    val eqState: EqualizerUiState = EqualizerUiState(),
    val errorMessage: String? = null
) {
    val showMiniPlayer: Boolean
        get() = activeMedia != null && !isVideoPlayerOpen

    val progressFraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

@OptIn(UnstableApi::class)
class WaviorPlayerManager(
    private val context: Context,
    private val progressDao: PlaybackProgressDao,
    private val streamHistoryDao: StreamHistoryDao,
    private val demoMediaGenerator: LocalDemoMediaGenerator
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val audioEffectsEngine = WaviorAudioEffectsEngine()

    private val _playbackState = MutableStateFlow(PlaybackUiState())
    val playbackState: StateFlow<PlaybackUiState> = _playbackState.asStateFlow()

    private val _controllerFlow = MutableStateFlow<MediaController?>(null)
    val controllerFlow: StateFlow<MediaController?> = _controllerFlow.asStateFlow()

    private var controller: MediaController? = null
    private var pollingJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var lastSavedProgressMs: Long = 0L
    private var resumePlaybackEnabled: Boolean = true
    private var autoPlayNextEnabled: Boolean = true
    private var currentTracks: Tracks = Tracks.EMPTY

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _playbackState.update { it.copy(isPlaying = isPlaying) }
            if (!isPlaying) {
                persistCurrentProgress(force = true)
            } else {
                attachAudioEffectsIfReady()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val isBuffering = playbackState == Player.STATE_BUFFERING
            _playbackState.update {
                it.copy(
                    isBuffering = isBuffering,
                    durationMs = controller?.duration?.coerceAtLeast(0L) ?: it.durationMs
                )
            }
            if (playbackState == Player.STATE_READY) {
                attachAudioEffectsIfReady()
            }
            if (playbackState == Player.STATE_ENDED) {
                if (_playbackState.value.sleepTimerEndOfTrack) {
                    cancelSleepTimer()
                    controller?.pause()
                }
                persistCurrentProgress(force = true)
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (_playbackState.value.sleepTimerEndOfTrack &&
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
            ) {
                controller?.pause()
                cancelSleepTimer()
            }
            syncFromPlayer()
        }

        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
            syncQueueFromPlayer()
        }

        override fun onTracksChanged(tracks: Tracks) {
            currentTracks = tracks
            parseTracks(tracks)
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _playbackState.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _playbackState.update { it.copy(repeatMode = repeatMode) }
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            _playbackState.update { it.copy(playbackSpeed = playbackParameters.speed) }
        }

        override fun onPlayerError(error: PlaybackException) {
            val httpCause = generateSequence(error.cause) { it.cause }
                .filterIsInstance<androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException>()
                .firstOrNull()
            val friendlyMessage = when {
                httpCause != null -> "Stream rejected by server (HTTP ${httpCause.responseCode}). Try another source."
                else -> error.localizedMessage ?: "Unable to play this media stream"
            }
            _playbackState.update {
                it.copy(
                    isBuffering = false,
                    isPlaying = false,
                    errorMessage = friendlyMessage
                )
            }
        }
    }

    init {
        connectController()
    }

    fun updatePreferences(
        resumePlayback: Boolean,
        autoPlayNext: Boolean,
        eqEnabled: Boolean,
        eqPresetName: String,
        bassBoostStrength: Int
    ) {
        resumePlaybackEnabled = resumePlayback
        autoPlayNextEnabled = autoPlayNext
        val currentEq = _playbackState.value.eqState
        if (currentEq.enabled != eqEnabled || currentEq.presetName != eqPresetName || currentEq.bassBoostStrength != bassBoostStrength) {
            val presetGains = EqualizerUiState.presetGains[eqPresetName]
            val bands = if (presetGains != null) {
                currentEq.bands.mapIndexed { idx, band ->
                    band.copy(levelDb = presetGains.getOrElse(idx) { 0f })
                }
            } else {
                currentEq.bands
            }
            val nextEq = currentEq.copy(
                enabled = eqEnabled,
                presetName = eqPresetName,
                bassBoostStrength = bassBoostStrength,
                bands = bands
            )
            audioEffectsEngine.applyState(nextEq)
            _playbackState.update { it.copy(eqState = nextEq) }
        }
    }

    private fun connectController() {
        scope.launch {
            runCatching {
                val token = SessionToken(context, ComponentName(context, WaviorPlaybackService::class.java))
                val built = MediaController.Builder(context, token).buildAsync().await()
                controller = built
                _controllerFlow.value = built
                built.addListener(playerListener)
                syncFromPlayer()
                startPositionPolling()
            }
        }
    }

    private suspend fun ensureController(): MediaController? {
        controller?.let { return it }
        return runCatching {
            val token = SessionToken(context, ComponentName(context, WaviorPlaybackService::class.java))
            val built = MediaController.Builder(context, token).buildAsync().await()
            controller = built
            _controllerFlow.value = built
            built.addListener(playerListener)
            startPositionPolling()
            built
        }.getOrNull()
    }

    private fun startPositionPolling() {
        pollingJob?.cancel()
        pollingJob = scope.launch {
            var tick = 0
            while (isActive) {
                val player = controller
                if (player != null && player.mediaItemCount > 0) {
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    val dur = player.duration.coerceAtLeast(0L)
                    _playbackState.update {
                        it.copy(
                            positionMs = pos,
                            durationMs = if (dur > 0L) dur else it.durationMs,
                            isPlaying = player.isPlaying
                        )
                    }
                    tick++
                    if (tick % 12 == 0 && player.isPlaying) {
                        persistCurrentProgress(force = false)
                    }
                }
                delay(250L)
            }
        }
    }

    fun playVideo(video: VideoItem, playlist: List<VideoItem> = listOf(video), startPositionMs: Long? = null) {
        scope.launch {
            _playbackState.update {
                it.copy(
                    activeMedia = ActiveMediaItem(
                        uri = video.uri,
                        title = video.title,
                        artist = video.folderName,
                        album = video.resolutionLabel,
                        artworkUri = video.thumbnailUri,
                        mediaKind = MediaKind.VIDEO,
                        isAudioOnlyMode = false
                    ),
                    isVideoPlayerOpen = true,
                    isBuffering = true,
                    externalSubtitleLabel = null,
                    errorMessage = null
                )
            }

            if (video.isDemo) {
                demoMediaGenerator.ensureVideoFileReadyByUri(video.uri)
            }

            val player = ensureController() ?: return@launch
            val savedPosition = startPositionMs ?: if (resumePlaybackEnabled) {
                progressDao.getProgress(video.uri)?.let { entity ->
                    if (entity.progressFraction < 0.96f) entity.positionMs else 0L
                } ?: 0L
            } else 0L

            val queueList = if (autoPlayNextEnabled && playlist.size > 1 && !video.isDemo) {
                playlist
            } else {
                listOf(video)
            }
            val startIndex = queueList.indexOfFirst { it.uri == video.uri }.coerceAtLeast(0)
            val mediaItems = queueList.map { item -> buildVideoMediaItem(item) }

            setVideoTrackEnabled(player, enabled = true)
            player.setMediaItems(mediaItems, startIndex, savedPosition)
            player.prepare()
            player.play()
            syncQueueFromPlayer()
        }
    }

    fun playAudioQueue(tracks: List<AudioTrack>, startIndex: Int = 0, shuffle: Boolean = false) {
        if (tracks.isEmpty()) return
        scope.launch {
            val player = ensureController() ?: return@launch
            val safeIndex = startIndex.coerceIn(0, tracks.lastIndex)
            val mediaItems = tracks.map { track -> buildAudioMediaItem(track) }

            setVideoTrackEnabled(player, enabled = false)
            player.shuffleModeEnabled = shuffle
            player.setMediaItems(mediaItems, safeIndex, 0L)
            player.prepare()
            player.play()

            val active = tracks[safeIndex]
            _playbackState.update {
                it.copy(
                    activeMedia = ActiveMediaItem(
                        uri = active.uri,
                        title = active.title,
                        artist = active.artist,
                        album = active.album,
                        artworkUri = active.artworkUri,
                        mediaKind = MediaKind.AUDIO,
                        isAudioOnlyMode = true
                    ),
                    isVideoPlayerOpen = false,
                    shuffleEnabled = shuffle,
                    errorMessage = null
                )
            }
            syncQueueFromPlayer()
        }
    }

    fun playStream(url: String, title: String? = null, audioOnly: Boolean = false) {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) return
        scope.launch {
            val player = ensureController() ?: return@launch
            val protocol = detectStreamProtocol(cleanUrl)
            val resolvedTitle = title?.takeIf { it.isNotBlank() }
                ?: cleanUrl.substringAfterLast('/').substringBefore('?').ifBlank { "Network Stream" }
            val effectiveAudioOnly = audioOnly || protocol.badge == "AUDIO"

            streamHistoryDao.upsertStream(
                StreamHistoryEntity(
                    url = cleanUrl,
                    title = resolvedTitle,
                    protocol = protocol.badge,
                    lastPlayedAt = System.currentTimeMillis(),
                    audioOnly = effectiveAudioOnly
                )
            )

            val savedPosition = if (resumePlaybackEnabled && protocol.badge != "HLS" && protocol.badge != "DASH") {
                progressDao.getProgress(cleanUrl)?.let { if (it.progressFraction < 0.95f) it.positionMs else 0L } ?: 0L
            } else 0L

            val mediaItem = buildStreamMediaItem(cleanUrl, resolvedTitle, protocol.badge, effectiveAudioOnly)
            setVideoTrackEnabled(player, enabled = !effectiveAudioOnly)
            player.setMediaItem(mediaItem, savedPosition)
            player.prepare()
            player.play()

            _playbackState.update {
                it.copy(
                    activeMedia = ActiveMediaItem(
                        uri = cleanUrl,
                        title = resolvedTitle,
                        artist = "${protocol.badge} Network Stream",
                        album = if (effectiveAudioOnly) "Audio Mode" else "Live Stream",
                        artworkUri = null,
                        mediaKind = MediaKind.STREAM,
                        isAudioOnlyMode = effectiveAudioOnly
                    ),
                    isVideoPlayerOpen = !effectiveAudioOnly,
                    externalSubtitleLabel = null,
                    errorMessage = null
                )
            }
            syncQueueFromPlayer()
        }
    }

    fun playLocalUri(uri: Uri, title: String, isAudio: Boolean) {
        scope.launch {
            val player = ensureController() ?: return@launch
            val extras = Bundle().apply {
                putString(EXTRA_MEDIA_KIND, if (isAudio) MediaKind.AUDIO.name else MediaKind.VIDEO.name)
                putString(EXTRA_URI, uri.toString())
            }
            val mediaItem = MediaItem.Builder()
                .setMediaId(uri.toString())
                .setUri(uri)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(title)
                        .setArtist(if (isAudio) "Local Audio" else "Local Video")
                        .setExtras(extras)
                        .build()
                )
                .build()

            setVideoTrackEnabled(player, enabled = !isAudio)
            player.setMediaItem(mediaItem)
            player.prepare()
            player.play()

            _playbackState.update {
                it.copy(
                    activeMedia = ActiveMediaItem(
                        uri = uri.toString(),
                        title = title,
                        artist = if (isAudio) "Local Audio" else "Local Video",
                        album = "Device File",
                        artworkUri = null,
                        mediaKind = if (isAudio) MediaKind.AUDIO else MediaKind.VIDEO,
                        isAudioOnlyMode = isAudio
                    ),
                    isVideoPlayerOpen = !isAudio,
                    errorMessage = null
                )
            }
            syncQueueFromPlayer()
        }
    }

    fun switchToAudioOnlyBackground() {
        val player = controller ?: return
        setVideoTrackEnabled(player, enabled = false)
        _playbackState.update { state ->
            state.copy(
                isVideoPlayerOpen = false,
                activeMedia = state.activeMedia?.copy(isAudioOnlyMode = true)
            )
        }
    }

    fun openVideoPlayerSurface() {
        val player = controller ?: return
        setVideoTrackEnabled(player, enabled = true)
        _playbackState.update { state ->
            state.copy(
                isVideoPlayerOpen = true,
                activeMedia = state.activeMedia?.copy(isAudioOnlyMode = false)
            )
        }
    }

    fun closeVideoPlayer(pauseIfVideo: Boolean = true) {
        persistCurrentProgress(force = true)
        if (pauseIfVideo) {
            controller?.pause()
        }
        _playbackState.update { it.copy(isVideoPlayerOpen = false) }
    }

    fun togglePlayPause() {
        val player = controller ?: return
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) {
                player.seekTo(0L)
            }
            player.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val player = controller ?: return
        val clamped = positionMs.coerceAtLeast(0L)
        player.seekTo(clamped)
        _playbackState.update { it.copy(positionMs = clamped) }
    }

    fun seekBy(deltaMs: Long) {
        val player = controller ?: return
        val duration = player.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
        val target = (player.currentPosition + deltaMs).coerceIn(0L, duration)
        player.seekTo(target)
        _playbackState.update { it.copy(positionMs = target) }
    }

    fun skipNext() {
        val player = controller ?: return
        if (player.hasNextMediaItem()) {
            player.seekToNextMediaItem()
        }
    }

    fun skipPrevious() {
        val player = controller ?: return
        if (player.currentPosition > 3_000L) {
            player.seekTo(0L)
        } else if (player.hasPreviousMediaItem()) {
            player.seekToPreviousMediaItem()
        } else {
            player.seekTo(0L)
        }
    }

    fun jumpToQueueIndex(index: Int) {
        val player = controller ?: return
        if (index in 0 until player.mediaItemCount) {
            player.seekTo(index, 0L)
            player.play()
            syncFromPlayer()
        }
    }

    fun removeFromQueue(index: Int) {
        val player = controller ?: return
        if (index in 0 until player.mediaItemCount && player.mediaItemCount > 1) {
            player.removeMediaItem(index)
            syncQueueFromPlayer()
        }
    }

    fun toggleShuffle() {
        val player = controller ?: return
        val next = !player.shuffleModeEnabled
        player.shuffleModeEnabled = next
        _playbackState.update { it.copy(shuffleEnabled = next) }
    }

    fun cycleRepeatMode() {
        val player = controller ?: return
        val next = when (player.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        player.repeatMode = next
        _playbackState.update { it.copy(repeatMode = next) }
    }

    fun setPlaybackSpeed(speed: Float) {
        val player = controller ?: return
        player.setPlaybackSpeed(speed)
        _playbackState.update { it.copy(playbackSpeed = speed) }
    }

    fun selectAudioTrack(option: TrackOption) {
        val player = controller ?: return
        val group = currentTracks.groups.getOrNull(option.groupIndex) ?: return
        val params = player.trackSelectionParameters.buildUpon()
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
            .build()
        player.trackSelectionParameters = params
    }

    fun selectSubtitleTrack(option: TrackOption?) {
        val player = controller ?: return
        if (option == null) {
            val params = player.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
            player.trackSelectionParameters = params
        } else {
            val group = currentTracks.groups.getOrNull(option.groupIndex) ?: return
            val params = player.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
                .build()
            player.trackSelectionParameters = params
        }
    }

    fun attachExternalSubtitle(subtitleUri: Uri, fileName: String) {
        val player = controller ?: return
        val currentItem = player.currentMediaItem ?: return
        val currentPos = player.currentPosition.coerceAtLeast(0L)
        val wasPlaying = player.isPlaying

        val mimeType = when {
            fileName.endsWith(".ass", ignoreCase = true) || fileName.endsWith(".ssa", ignoreCase = true) ->
                MimeTypes.TEXT_SSA
            fileName.endsWith(".vtt", ignoreCase = true) -> MimeTypes.TEXT_VTT
            else -> MimeTypes.APPLICATION_SUBRIP
        }

        val subtitleConfig = MediaItem.SubtitleConfiguration.Builder(subtitleUri)
            .setMimeType(mimeType)
            .setLanguage("und")
            .setLabel(fileName)
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
            .build()

        val updatedItem = currentItem.buildUpon()
            .setSubtitleConfigurations(listOf(subtitleConfig))
            .build()

        val index = player.currentMediaItemIndex
        player.replaceMediaItem(index, updatedItem)
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .build()
        player.seekTo(index, currentPos)
        if (wasPlaying) player.play()

        _playbackState.update { it.copy(externalSubtitleLabel = fileName) }
    }

    fun setSleepTimerMinutes(minutes: Int) {
        sleepTimerJob?.cancel()
        if (minutes <= 0) {
            _playbackState.update { it.copy(sleepTimerRemainingMs = null, sleepTimerEndOfTrack = false) }
            return
        }
        val targetMs = minutes * 60_000L
        _playbackState.update { it.copy(sleepTimerRemainingMs = targetMs, sleepTimerEndOfTrack = false) }
        sleepTimerJob = scope.launch {
            var remaining = targetMs
            while (remaining > 0L && isActive) {
                delay(1000L)
                remaining -= 1000L
                _playbackState.update { it.copy(sleepTimerRemainingMs = remaining.coerceAtLeast(0L)) }
            }
            if (isActive) {
                controller?.pause()
                _playbackState.update { it.copy(sleepTimerRemainingMs = null, sleepTimerEndOfTrack = false) }
            }
        }
    }

    fun setSleepTimerEndOfTrack() {
        sleepTimerJob?.cancel()
        _playbackState.update { it.copy(sleepTimerRemainingMs = null, sleepTimerEndOfTrack = true) }
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        _playbackState.update { it.copy(sleepTimerRemainingMs = null, sleepTimerEndOfTrack = false) }
    }

    fun setEqEnabled(enabled: Boolean) {
        val next = _playbackState.value.eqState.copy(enabled = enabled)
        applyEq(next)
    }

    fun selectEqPreset(presetName: String) {
        val gains = EqualizerUiState.presetGains[presetName] ?: return
        val current = _playbackState.value.eqState
        val nextBands = current.bands.mapIndexed { idx, band ->
            band.copy(levelDb = gains.getOrElse(idx) { 0f })
        }
        val next = current.copy(
            enabled = true,
            presetName = presetName,
            bands = nextBands
        )
        applyEq(next)
    }

    fun updateEqBand(bandIndex: Int, levelDb: Float) {
        val current = _playbackState.value.eqState
        val nextBands = current.bands.map { band ->
            if (band.index == bandIndex) band.copy(levelDb = levelDb.coerceIn(-12f, 12f)) else band
        }
        val next = current.copy(
            enabled = true,
            presetName = "Custom",
            bands = nextBands
        )
        applyEq(next)
    }

    fun updateBassBoost(strength: Int) {
        val current = _playbackState.value.eqState
        val next = current.copy(
            enabled = true,
            bassBoostStrength = strength.coerceIn(0, 1000)
        )
        applyEq(next)
    }

    fun clearError() {
        _playbackState.update { it.copy(errorMessage = null) }
    }

    private fun applyEq(state: EqualizerUiState) {
        val sessionId = WaviorPlaybackService.activeExoPlayer?.audioSessionId ?: C.AUDIO_SESSION_ID_UNSET
        val attachedState = if (sessionId != C.AUDIO_SESSION_ID_UNSET && sessionId != 0) {
            audioEffectsEngine.attachToSession(sessionId, state)
        } else {
            audioEffectsEngine.applyState(state)
            state
        }
        _playbackState.update { it.copy(eqState = attachedState) }
    }

    private fun attachAudioEffectsIfReady() {
        val sessionId = WaviorPlaybackService.activeExoPlayer?.audioSessionId ?: C.AUDIO_SESSION_ID_UNSET
        if (sessionId != C.AUDIO_SESSION_ID_UNSET && sessionId != 0) {
            val attached = audioEffectsEngine.attachToSession(sessionId, _playbackState.value.eqState)
            _playbackState.update { it.copy(eqState = attached) }
        }
    }

    private fun setVideoTrackEnabled(player: Player, enabled: Boolean) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !enabled)
            .build()
    }

    private fun syncFromPlayer() {
        val player = controller ?: return
        val item = player.currentMediaItem
        if (item != null) {
            val meta = item.mediaMetadata
            val extras = meta.extras
            val kindName = extras?.getString(EXTRA_MEDIA_KIND) ?: MediaKind.AUDIO.name
            val mediaKind = runCatching { MediaKind.valueOf(kindName) }.getOrDefault(MediaKind.AUDIO)
            val uriStr = extras?.getString(EXTRA_URI) ?: item.mediaId
            val currentAudioOnly = _playbackState.value.activeMedia?.isAudioOnlyMode
                ?: (mediaKind == MediaKind.AUDIO)

            _playbackState.update {
                it.copy(
                    activeMedia = ActiveMediaItem(
                        uri = uriStr,
                        title = meta.title?.toString() ?: "Untitled",
                        artist = meta.artist?.toString() ?: "Wavior",
                        album = meta.albumTitle?.toString() ?: "",
                        artworkUri = meta.artworkUri?.toString(),
                        mediaKind = mediaKind,
                        isAudioOnlyMode = currentAudioOnly
                    ),
                    isPlaying = player.isPlaying,
                    positionMs = player.currentPosition.coerceAtLeast(0L),
                    durationMs = player.duration.coerceAtLeast(0L),
                    playbackSpeed = player.playbackParameters.speed,
                    repeatMode = player.repeatMode,
                    shuffleEnabled = player.shuffleModeEnabled,
                    currentQueueIndex = player.currentMediaItemIndex.coerceAtLeast(0)
                )
            }
        }
        syncQueueFromPlayer()
    }

    private fun syncQueueFromPlayer() {
        val player = controller ?: return
        val count = player.mediaItemCount
        val items = List(count) { idx ->
            val mediaItem = player.getMediaItemAt(idx)
            val meta = mediaItem.mediaMetadata
            val kindName = meta.extras?.getString(EXTRA_MEDIA_KIND) ?: MediaKind.AUDIO.name
            QueueItem(
                index = idx,
                uri = meta.extras?.getString(EXTRA_URI) ?: mediaItem.mediaId,
                title = meta.title?.toString() ?: "Track ${idx + 1}",
                artist = meta.artist?.toString() ?: "Unknown",
                artworkUri = meta.artworkUri?.toString(),
                mediaKind = runCatching { MediaKind.valueOf(kindName) }.getOrDefault(MediaKind.AUDIO)
            )
        }
        _playbackState.update {
            it.copy(
                queue = items,
                currentQueueIndex = player.currentMediaItemIndex.coerceAtLeast(0)
            )
        }
    }

    private fun parseTracks(tracks: Tracks) {
        val audioList = mutableListOf<TrackOption>()
        val subList = mutableListOf<TrackOption>()

        tracks.groups.forEachIndexed { groupIdx, group ->
            when (group.type) {
                C.TRACK_TYPE_AUDIO -> {
                    for (trackIdx in 0 until group.length) {
                        val format = group.getTrackFormat(trackIdx)
                        val lang = format.language?.uppercase() ?: "UND"
                        val channels = if (format.channelCount > 0) "${format.channelCount}ch" else ""
                        val label = listOfNotNull(
                            format.label?.takeIf { it.isNotBlank() },
                            "Audio ${audioList.size + 1} ($lang)",
                            channels.takeIf { it.isNotBlank() }
                        ).distinct().joinToString(" · ")
                        audioList.add(
                            TrackOption(
                                id = "a_${groupIdx}_$trackIdx",
                                label = label,
                                language = format.language,
                                groupIndex = groupIdx,
                                trackIndex = trackIdx,
                                isSelected = group.isTrackSelected(trackIdx)
                            )
                        )
                    }
                }
                C.TRACK_TYPE_TEXT -> {
                    for (trackIdx in 0 until group.length) {
                        val format = group.getTrackFormat(trackIdx)
                        val lang = format.language?.uppercase() ?: "CC"
                        val label = format.label?.takeIf { it.isNotBlank() }
                            ?: "Subtitle ${subList.size + 1} ($lang)"
                        subList.add(
                            TrackOption(
                                id = "s_${groupIdx}_$trackIdx",
                                label = label,
                                language = format.language,
                                groupIndex = groupIdx,
                                trackIndex = trackIdx,
                                isSelected = group.isTrackSelected(trackIdx)
                            )
                        )
                    }
                }
            }
        }

        _playbackState.update {
            it.copy(audioTracks = audioList, subtitleTracks = subList)
        }
    }

    private fun persistCurrentProgress(force: Boolean) {
        val player = controller ?: return
        val active = _playbackState.value.activeMedia ?: return
        val pos = player.currentPosition.coerceAtLeast(0L)
        val dur = player.duration.coerceAtLeast(0L)
        if (dur <= 0L) return
        if (!force && kotlin.math.abs(pos - lastSavedProgressMs) < 2_000L) return
        lastSavedProgressMs = pos

        scope.launch(Dispatchers.IO) {
            progressDao.upsertProgress(
                PlaybackProgressEntity(
                    mediaUri = active.uri,
                    positionMs = pos,
                    durationMs = dur,
                    lastPlayedAt = System.currentTimeMillis(),
                    mediaKind = active.mediaKind.name,
                    title = active.title,
                    artworkUri = active.artworkUri
                )
            )
        }
    }

    private fun buildVideoMediaItem(video: VideoItem): MediaItem {
        val extras = Bundle().apply {
            putString(EXTRA_MEDIA_KIND, MediaKind.VIDEO.name)
            putString(EXTRA_URI, video.uri)
        }
        return MediaItem.Builder()
            .setMediaId(video.uri)
            .setUri(video.uri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(video.title)
                    .setArtist(video.folderName)
                    .setAlbumTitle(video.resolutionLabel)
                    .setArtworkUri(video.thumbnailUri?.let { Uri.parse(it) })
                    .setExtras(extras)
                    .build()
            )
            .build()
    }

    private fun buildAudioMediaItem(track: AudioTrack): MediaItem {
        val extras = Bundle().apply {
            putString(EXTRA_MEDIA_KIND, MediaKind.AUDIO.name)
            putString(EXTRA_URI, track.uri)
        }
        return MediaItem.Builder()
            .setMediaId(track.uri)
            .setUri(track.uri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setAlbumTitle(track.album)
                    .setArtworkUri(track.artworkUri?.let { Uri.parse(it) })
                    .setExtras(extras)
                    .build()
            )
            .build()
    }

    private fun buildStreamMediaItem(
        url: String,
        title: String,
        protocolBadge: String,
        audioOnly: Boolean
    ): MediaItem {
        val extras = Bundle().apply {
            putString(EXTRA_MEDIA_KIND, MediaKind.STREAM.name)
            putString(EXTRA_URI, url)
        }
        val builder = MediaItem.Builder()
            .setMediaId(url)
            .setUri(url)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist("$protocolBadge Stream")
                    .setAlbumTitle(if (audioOnly) "Audio Only" else "Network Stream")
                    .setExtras(extras)
                    .build()
            )

        when (protocolBadge) {
            "HLS" -> builder.setMimeType(MimeTypes.APPLICATION_M3U8)
            "DASH" -> builder.setMimeType(MimeTypes.APPLICATION_MPD)
        }
        return builder.build()
    }

    fun release() {
        persistCurrentProgress(force = true)
        pollingJob?.cancel()
        sleepTimerJob?.cancel()
        audioEffectsEngine.release()
        controller?.removeListener(playerListener)
        controller?.release()
        controller = null
        _controllerFlow.value = null
        scope.cancel()
    }

    companion object {
        private const val EXTRA_MEDIA_KIND = "wavior_media_kind"
        private const val EXTRA_URI = "wavior_uri"
    }
}
