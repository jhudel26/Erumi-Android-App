package com.erumi.nativeapp.features.player

import android.app.Application
import android.net.Uri
import androidx.annotation.OptIn
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.erumi.nativeapp.ErumiApplication
import com.erumi.nativeapp.core.download.ErumiDownloadUtil
import com.erumi.nativeapp.core.network.ErumiDataSourceFactory
import com.erumi.nativeapp.domain.model.DownloadStatus
import com.erumi.nativeapp.domain.model.Episode
import com.erumi.nativeapp.domain.model.StreamSource
import com.erumi.nativeapp.domain.model.SubtitleTrack
import com.erumi.nativeapp.domain.model.UserSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlayerUiState(
    val animeTitle: String,
    val currentEpisodeNumber: Int,
    val totalEpisodes: Int = 0,
    val episodes: List<Episode> = emptyList(),
    val currentStream: StreamSource? = null,
    val availableSubtitles: List<SubtitleTrack> = emptyList(),
    val selectedSubtitleLang: String = "en",
    val selectedSubtitleId: String = "off",
    val selectedAudio: String = "sub",
    val playbackSpeed: Float = 1.0f,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = true,
    val durationMs: Long = 0L,
    val error: String? = null,
    val showSkipIntro: Boolean = false,
    val downloadStatus: DownloadStatus? = null,
    val showAutoPlayCountdown: Boolean = false
)

@OptIn(UnstableApi::class)
class PlayerViewModel(
    application: Application,
    val animeTitle: String,
    initialEpisodeNumber: Int,
    private val resumeTimeMs: Long = 0L,
    val animeId: String? = null,
    val initialPoster: String? = null
) : AndroidViewModel(application) {

    val resolvedAnimeId: String = if (!animeId.isNullOrBlank()) animeId else "anime_${animeTitle.hashCode()}"

    private val container = ErumiApplication.container(application)
    private val animeRepo = container.animeRepository
    private val libraryRepo = container.userLibraryRepository
    private val preferencesDataStore = container.userPreferencesDataStore

    private var userSettings: UserSettings = UserSettings()
    private var animePoster: String? = initialPoster

    private val _uiState = MutableStateFlow(
        PlayerUiState(
            animeTitle = animeTitle,
            currentEpisodeNumber = initialEpisodeNumber
        )
    )
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    // Isolated 5Hz position flow so PlayerScreen root does not recompose 5x/sec
    private val _playbackPositionMs = MutableStateFlow(resumeTimeMs.coerceAtLeast(0L))
    val playbackPositionMs: StateFlow<Long> = _playbackPositionMs.asStateFlow()

    private val _bufferedPositionMs = MutableStateFlow(0L)
    val bufferedPositionMs: StateFlow<Long> = _bufferedPositionMs.asStateFlow()

    private val initialEpisodeNumberForResume: Int = initialEpisodeNumber

    var exoPlayer: ExoPlayer? = null
        private set

    private var progressTrackerJob: Job? = null
    private var streamLoadJob: Job? = null
    private var allEpisodes: List<Episode> = emptyList()
    private var lastSavedPositionMs: Long = 0L
    private var hasSkippedIntroForEpisode: Boolean = false
    private val saveScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        initPlayer()
        observePreferencesAndLoad(initialEpisodeNumber)
        observeDownloads()
    }

    private fun observePreferencesAndLoad(initialEp: Int) {
        viewModelScope.launch {
            try {
                userSettings = preferencesDataStore.userSettingsFlow.first()
                val defaultSub = userSettings.defaultSubtitleLang
                _uiState.update {
                    it.copy(
                        selectedAudio = userSettings.defaultAudio,
                        selectedSubtitleId = if (defaultSub.equals("off", ignoreCase = true)) "off" else "",
                        selectedSubtitleLang = defaultSub
                    )
                }
                exoPlayer?.let { player ->
                    val disableText = userSettings.defaultSubtitleLang.equals("off", ignoreCase = true)
                    val maxVideoHeight = when (userSettings.preferredQuality.lowercase()) {
                        "1080p", "fhd" -> 1080
                        "720p", "hd" -> 720
                        "480p", "sd" -> 480
                        "360p" -> 360
                        else -> Int.MAX_VALUE
                    }
                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, disableText)
                        .apply {
                            if (!disableText) {
                                setPreferredTextLanguage(userSettings.defaultSubtitleLang)
                            }
                            if (maxVideoHeight < Int.MAX_VALUE) {
                                setMaxVideoSize(Int.MAX_VALUE, maxVideoHeight)
                            } else {
                                clearVideoSizeConstraints()
                            }
                        }
                        .build()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep default
            }

            if (animePoster.isNullOrBlank()) {
                val cached = libraryRepo.getPosterForAnime(resolvedAnimeId)
                if (!cached.isNullOrBlank()) {
                    animePoster = cached
                } else {
                    try {
                        val details = animeRepo.getAnimeDetails(animeTitle)
                        val poster = details?.poster
                        if (!poster.isNullOrBlank()) {
                            animePoster = poster
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // Offline fallback
                    }
                }
            }

            loadEpisodesAndStream(initialEp)
        }
    }

    private fun observeDownloads() {
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(
                libraryRepo.downloadsFlow,
                _uiState.map { it.currentEpisodeNumber }.distinctUntilChanged()
            ) { list, curEp ->
                list.firstOrNull {
                    it.id == "${resolvedAnimeId}_$curEp" ||
                        (it.animeTitle.equals(animeTitle, ignoreCase = true) && it.episodeNumber == curEp)
                }?.status
            }.collect { status ->
                _uiState.update { it.copy(downloadStatus = status) }
            }
        }
    }

    fun ensurePlayerInitialized(): ExoPlayer {
        val existing = exoPlayer
        if (existing != null) return existing
        initPlayer()
        return exoPlayer!!
    }

    private fun initPlayer() {
        exoPlayer?.release()
        val audioAttributes = androidx.media3.common.AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        val player = ExoPlayer.Builder(getApplication())
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setSeekForwardIncrementMs(10_000)
            .setSeekBackIncrementMs(10_000)
            .build()
        player.setPlaybackSpeed(_uiState.value.playbackSpeed)

        val initialDisableText = userSettings.defaultSubtitleLang.equals("off", ignoreCase = true)
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, initialDisableText)
            .apply {
                if (!initialDisableText) {
                    setPreferredTextLanguage(userSettings.defaultSubtitleLang)
                }
            }
            .setPreferredVideoMimeTypes(MimeTypes.VIDEO_H264, MimeTypes.VIDEO_H265, MimeTypes.VIDEO_AV1)
            .build()

        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> {
                        _uiState.update { it.copy(isBuffering = true) }
                    }
                    Player.STATE_READY -> {
                        _uiState.update {
                            it.copy(
                                isBuffering = false,
                                durationMs = player.duration.coerceAtLeast(0L)
                            )
                        }
                    }
                    Player.STATE_ENDED -> {
                        _uiState.update { it.copy(isPlaying = false) }
                        persistProgressNow()
                        handleAutoNext()
                    }
                    Player.STATE_IDLE -> {
                        _uiState.update { it.copy(isBuffering = false) }
                    }
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _uiState.update { it.copy(isPlaying = isPlaying) }
                if (!isPlaying) {
                    persistProgressNow()
                }
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                val cur = _uiState.value
                animeRepo.invalidateStreamCache(animeTitle, cur.currentEpisodeNumber, cur.selectedAudio)
                _uiState.update {
                    it.copy(
                        isBuffering = false,
                        error = "Playback error: ${error.localizedMessage ?: "Source unavailable"}"
                    )
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                val extracted = mutableListOf<SubtitleTrack>()
                for ((groupIndex, group) in tracks.groups.withIndex()) {
                    if (group.type == C.TRACK_TYPE_TEXT) {
                        val trackGroup = group.mediaTrackGroup
                        for (trackIndex in 0 until trackGroup.length) {
                            val format = trackGroup.getFormat(trackIndex)
                            val lang = format.language ?: "und"
                            val label = format.label ?: if (lang != "und") lang.uppercase() else "Subtitles ${extracted.size + 1}"
                            val isSelected = group.isTrackSelected(trackIndex)
                            extracted.add(
                                SubtitleTrack(
                                    label = label,
                                    url = "",
                                    language = lang,
                                    groupIndex = groupIndex,
                                    trackIndex = trackIndex,
                                    isSelected = isSelected
                                )
                            )
                        }
                    }
                }
                if (extracted.isNotEmpty()) {
                    _uiState.update { current ->
                        val externalSubs = current.availableSubtitles.filter { it.url.isNotBlank() }
                        val embeddedSubs = extracted.filter { emb ->
                            externalSubs.none { ext ->
                                ext.id == emb.id ||
                                    (ext.label.equals(emb.label, ignoreCase = true) &&
                                        ext.language.equals(emb.language, ignoreCase = true))
                            }
                        }
                        val merged = externalSubs + embeddedSubs

                        if (current.selectedSubtitleId == "off") {
                            current.copy(
                                availableSubtitles = merged.map { it.copy(isSelected = false) },
                                selectedSubtitleId = "off"
                            )
                        } else {
                            val updatedMerged = merged.map { sub ->
                                if (sub.url.isNotBlank()) {
                                    sub.copy(isSelected = sub.id == current.selectedSubtitleId)
                                } else {
                                    sub
                                }
                            }
                            val active = updatedMerged.firstOrNull { it.isSelected }
                            val prefLang = current.selectedSubtitleLang
                            val langMatch = if (!prefLang.isNullOrBlank() && !prefLang.equals("off", ignoreCase = true)) {
                                updatedMerged.firstOrNull { it.language.equals(prefLang, ignoreCase = true) }
                            } else null
                            val finalSelectedId = active?.id
                                ?: updatedMerged.firstOrNull { it.id == current.selectedSubtitleId }?.id
                                ?: langMatch?.id
                                ?: "off"
                            val finalMerged = updatedMerged.map { sub ->
                                sub.copy(isSelected = sub.id == finalSelectedId)
                            }
                            current.copy(
                                availableSubtitles = finalMerged,
                                selectedSubtitleId = finalSelectedId
                            )
                        }
                    }
                }
            }
        })

        exoPlayer = player
        startProgressTracker()
    }

    private fun loadEpisodesAndStream(
        episodeNumber: Int,
        preservePositionMs: Long? = null
    ) {
        hasSkippedIntroForEpisode = false
        streamLoadJob?.cancel()
        val startPos = preservePositionMs
            ?: if (episodeNumber == initialEpisodeNumberForResume) resumeTimeMs else 0L
        _playbackPositionMs.value = startPos.coerceAtLeast(0L)
        lastSavedPositionMs = 0L

        streamLoadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBuffering = true,
                    error = null,
                    currentEpisodeNumber = episodeNumber,
                    durationMs = 0L,
                    showSkipIntro = false,
                    showAutoPlayCountdown = false,
                    availableSubtitles = emptyList()
                )
            }

            if (allEpisodes.isEmpty()) {
                val downloadedEps = runCatching {
                    libraryRepo.downloadsFlow.firstOrNull()
                        ?.filter {
                            it.animeId == resolvedAnimeId ||
                                it.animeTitle.equals(animeTitle, ignoreCase = true)
                        }
                        ?.map { Episode(episodeNumber = it.episodeNumber, title = "Episode ${it.episodeNumber}") }
                        ?.sortedBy { it.episodeNumber }
                        .orEmpty()
                }.getOrDefault(emptyList())

                try {
                    val fetched = animeRepo.getEpisodes(animeTitle)
                    allEpisodes = if (fetched.isNotEmpty()) fetched else downloadedEps
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    allEpisodes = downloadedEps
                }

                val maxEp = maxOf(
                    allEpisodes.maxOfOrNull { it.episodeNumber } ?: 0,
                    downloadedEps.maxOfOrNull { it.episodeNumber } ?: 0,
                    episodeNumber
                )
                val episodeList = if (allEpisodes.isNotEmpty()) {
                    allEpisodes
                } else {
                    (1..maxEp).map { Episode(episodeNumber = it, title = "Episode $it") }
                }
                _uiState.update {
                    it.copy(
                        totalEpisodes = maxOf(allEpisodes.size, maxEp),
                        episodes = episodeList
                    )
                }
            }

            val audioPref = _uiState.value.selectedAudio

            val downloaded = libraryRepo.getDownloadByEpisode(animeTitle, episodeNumber)
                ?: (animeId?.let { libraryRepo.getDownloadById("${it}_$episodeNumber") })
                ?: libraryRepo.getDownloadById("${resolvedAnimeId}_$episodeNumber")

            val useOfflineForAudio = downloaded != null &&
                downloaded.status == DownloadStatus.COMPLETED &&
                downloaded.streamUrl.isNotBlank() &&
                audioPref.equals(userSettings.defaultAudio, ignoreCase = true)

            val stream = if (useOfflineForAudio && downloaded != null) {
                StreamSource(
                    provider = "OfflineCache",
                    url = downloaded.streamUrl,
                    quality = "Offline",
                    audio = audioPref,
                    isHls = downloaded.streamUrl.contains(".m3u8", ignoreCase = true),
                    referer = ErumiDataSourceFactory.defaultRefererFor(downloaded.streamUrl),
                    subtitles = downloaded.subtitles
                )
            } else {
                val online = try {
                    animeRepo.resolveStream(animeTitle, episodeNumber, audioPref)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                // Fall back to completed offline copy if online resolution fails
                online ?: if (downloaded != null && downloaded.status == DownloadStatus.COMPLETED && downloaded.streamUrl.isNotBlank()) {
                    StreamSource(
                        provider = "OfflineCache",
                        url = downloaded.streamUrl,
                        quality = "Offline",
                        audio = userSettings.defaultAudio,
                        isHls = downloaded.streamUrl.contains(".m3u8", ignoreCase = true),
                        referer = ErumiDataSourceFactory.defaultRefererFor(downloaded.streamUrl),
                        subtitles = downloaded.subtitles
                    )
                } else null
            }

            if (stream == null) {
                _uiState.update {
                    it.copy(
                        isBuffering = false,
                        error = "Could not resolve playable stream for Episode $episodeNumber."
                    )
                }
                return@launch
            }

            _uiState.update { current ->
                val currentSelectedId = current.selectedSubtitleId
                val currentSelectedLang = current.selectedSubtitleLang
                val resolvedSelectedId = if (currentSelectedLang.equals("off", ignoreCase = true)) {
                    "off"
                } else if (currentSelectedId != "off" && stream.subtitles.any { sub -> sub.id == currentSelectedId }) {
                    currentSelectedId
                } else {
                    val langMatch = stream.subtitles.firstOrNull { it.language.equals(currentSelectedLang, ignoreCase = true) }
                    langMatch?.id ?: stream.subtitles.firstOrNull()?.id ?: "off"
                }
                current.copy(
                    currentStream = stream,
                    availableSubtitles = stream.subtitles.map { sub ->
                        sub.copy(isSelected = sub.id == resolvedSelectedId)
                    },
                    selectedSubtitleId = resolvedSelectedId,
                    selectedAudio = stream.audio
                )
            }

            playStream(stream, startPos)
        }
    }

    private fun buildSubtitleConfigs(
        subtitles: List<SubtitleTrack>,
        selectedId: String
    ): List<MediaItem.SubtitleConfiguration> {
        return subtitles.mapNotNull { sub ->
            if (sub.url.isBlank()) return@mapNotNull null
            val cleanSubPath = sub.url.substringBefore('?').substringBefore('#')
            val mimeType = when {
                cleanSubPath.endsWith(".srt", ignoreCase = true) -> MimeTypes.APPLICATION_SUBRIP
                cleanSubPath.endsWith(".ttml", ignoreCase = true) || cleanSubPath.endsWith(".xml", ignoreCase = true) -> MimeTypes.APPLICATION_TTML
                else -> MimeTypes.TEXT_VTT
            }
            MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub.url))
                .setMimeType(mimeType)
                .setLanguage(sub.language)
                .setLabel(sub.label)
                .setSelectionFlags(if (sub.id == selectedId) C.SELECTION_FLAG_DEFAULT else 0)
                .build()
        }
    }

    private fun playStream(stream: StreamSource, startPosMs: Long) {
        val player = ensurePlayerInitialized()
        val referer = stream.referer.ifBlank { ErumiDataSourceFactory.defaultRefererFor(stream.url) }
        val dataSourceFactory = ErumiDownloadUtil.buildReadOnlyCacheDataSource(getApplication(), referer)

        val selectedId = _uiState.value.selectedSubtitleId
        val disableText = selectedId == "off"
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, disableText)
            .build()

        val mediaItemBuilder = MediaItem.Builder().setUri(Uri.parse(stream.url))
        val subtitleConfigs = buildSubtitleConfigs(stream.subtitles, selectedId)
        if (subtitleConfigs.isNotEmpty()) {
            mediaItemBuilder.setSubtitleConfigurations(subtitleConfigs)
        }

        val mediaSource = DefaultMediaSourceFactory(dataSourceFactory)
            .createMediaSource(mediaItemBuilder.build())

        if (startPosMs > 0) {
            player.setMediaSource(mediaSource, startPosMs)
        } else {
            player.setMediaSource(mediaSource)
        }
        player.prepare()
        player.playWhenReady = true
    }

    private fun startProgressTracker() {
        progressTrackerJob?.cancel()
        progressTrackerJob = viewModelScope.launch {
            while (isActive) {
                val player = exoPlayer
                if (player != null && player.isPlaying) {
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    val dur = player.duration.coerceAtLeast(0L)
                    val buf = player.bufferedPosition.coerceAtLeast(0L)
                    _playbackPositionMs.value = pos
                    _bufferedPositionMs.value = buf

                    val skipEndMs = (userSettings.skipIntroSeconds * 1000L).coerceIn(10_000L, 180_000L) + 5_000L
                    val showIntro = userSettings.skipIntro && !hasSkippedIntroForEpisode && (pos in 5_000..skipEndMs)

                    if (_uiState.value.showSkipIntro != showIntro || _uiState.value.durationMs != dur) {
                        _uiState.update { it.copy(showSkipIntro = showIntro, durationMs = dur) }
                    }

                    if (pos > 5_000 && dur > 0 && kotlin.math.abs(pos - lastSavedPositionMs) >= 5_000L) {
                        lastSavedPositionMs = pos
                        libraryRepo.saveWatchProgress(
                            animeId = resolvedAnimeId,
                            animeTitle = animeTitle,
                            poster = animePoster,
                            episodeNumber = _uiState.value.currentEpisodeNumber,
                            positionMs = pos,
                            durationMs = dur
                        )
                    }
                }
                delay(200)
            }
        }
    }

    private fun persistProgressNow() {
        val player = exoPlayer ?: return
        val pos = player.currentPosition.coerceAtLeast(0L)
        val dur = player.duration.coerceAtLeast(0L)
        val ep = _uiState.value.currentEpisodeNumber
        if (pos > 5_000 && dur > 0) {
            lastSavedPositionMs = pos
            saveScope.launch {
                libraryRepo.saveWatchProgress(
                    animeId = resolvedAnimeId,
                    animeTitle = animeTitle,
                    poster = animePoster,
                    episodeNumber = ep,
                    positionMs = pos,
                    durationMs = dur
                )
            }
        }
    }

    fun togglePlayPause() {
        val player = exoPlayer ?: return
        if (player.isPlaying) {
            player.pause()
        } else {
            player.play()
        }
    }

    fun pause() {
        exoPlayer?.pause()
    }

    fun seekTo(positionMs: Long) {
        val player = exoPlayer ?: return
        val dur = player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        val target = positionMs.coerceIn(0L, dur)
        _playbackPositionMs.value = target
        player.seekTo(target)
    }

    fun seekForward() {
        val player = exoPlayer ?: return
        seekTo(player.currentPosition + 10_000L)
    }

    fun seekBackward() {
        val player = exoPlayer ?: return
        seekTo(player.currentPosition - 10_000L)
    }

    fun setPlaybackSpeed(speed: Float) {
        exoPlayer?.setPlaybackSpeed(speed)
        _uiState.update { it.copy(playbackSpeed = speed) }
    }

    fun toggleAudio() {
        val nextAudio = if (_uiState.value.selectedAudio == "sub") "dub" else "sub"
        val playerPos = exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: 0L
        val currentPos = if (playerPos > 0L) playerPos else _playbackPositionMs.value
        _uiState.update { it.copy(selectedAudio = nextAudio) }
        loadEpisodesAndStream(_uiState.value.currentEpisodeNumber, preservePositionMs = currentPos)
    }

    fun selectSubtitle(sub: SubtitleTrack) {
        val player = exoPlayer ?: return

        if (sub.language == "off" || (sub.groupIndex == -1 && sub.label.equals("Off", ignoreCase = true))) {
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
            _uiState.update {
                it.copy(
                    selectedSubtitleLang = "off",
                    selectedSubtitleId = "off",
                    availableSubtitles = it.availableSubtitles.map { track -> track.copy(isSelected = false) }
                )
            }
        } else {
            val builder = player.trackSelectionParameters.buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            val groups = player.currentTracks.groups
            var matchedGroupAndTrack: Pair<Int, Int>? = null
            if (sub.groupIndex in groups.indices) {
                val candidateGroup = groups[sub.groupIndex]
                if (candidateGroup.type == C.TRACK_TYPE_TEXT &&
                    sub.trackIndex in 0 until candidateGroup.mediaTrackGroup.length
                ) {
                    matchedGroupAndTrack = sub.groupIndex to sub.trackIndex
                }
            }
            if (matchedGroupAndTrack == null) {
                for ((gIdx, group) in groups.withIndex()) {
                    if (group.type != C.TRACK_TYPE_TEXT) continue
                    val trackGroup = group.mediaTrackGroup
                    for (tIdx in 0 until trackGroup.length) {
                        val fmt = trackGroup.getFormat(tIdx)
                        val fmtLabel = fmt.label.orEmpty()
                        val fmtLang = fmt.language.orEmpty()
                        if ((fmtLabel.isNotBlank() && fmtLabel.equals(sub.label, ignoreCase = true)) &&
                            (fmtLang.isBlank() || fmtLang.equals(sub.language, ignoreCase = true))
                        ) {
                            matchedGroupAndTrack = gIdx to tIdx
                            break
                        }
                    }
                    if (matchedGroupAndTrack != null) break
                }
            }

            if (matchedGroupAndTrack != null) {
                val (gIdx, tIdx) = matchedGroupAndTrack
                val group = groups[gIdx]
                builder.setOverrideForType(
                    TrackSelectionOverride(group.mediaTrackGroup, listOf(tIdx))
                )
                player.trackSelectionParameters = builder.build()
                _uiState.update {
                    it.copy(
                        selectedSubtitleLang = sub.language,
                        selectedSubtitleId = sub.id,
                        availableSubtitles = it.availableSubtitles.map { track ->
                            track.copy(isSelected = track.id == sub.id)
                        }
                    )
                }
            } else {
                val currentStream = _uiState.value.currentStream
                if (currentStream != null && sub.url.isNotBlank()) {
                    val currentPosition = player.currentPosition
                    _uiState.update {
                        it.copy(
                            selectedSubtitleLang = sub.language,
                            selectedSubtitleId = sub.id,
                            availableSubtitles = it.availableSubtitles.map { track ->
                                track.copy(isSelected = track.id == sub.id)
                            }
                        )
                    }
                    playStream(currentStream, currentPosition)
                } else {
                    if (sub.language.isNotBlank() && sub.language != "und") {
                        builder.setPreferredTextLanguage(sub.language)
                    }
                    player.trackSelectionParameters = builder.build()
                    _uiState.update {
                        it.copy(
                            selectedSubtitleLang = sub.language,
                            selectedSubtitleId = sub.id,
                            availableSubtitles = it.availableSubtitles.map { track ->
                                track.copy(isSelected = track.id == sub.id)
                            }
                        )
                    }
                }
            }
        }
    }

    fun selectSubtitle(language: String) {
        val match = _uiState.value.availableSubtitles.firstOrNull { it.language.equals(language, ignoreCase = true) }
        if (match != null) {
            selectSubtitle(match)
        } else {
            selectSubtitle(SubtitleTrack(label = if (language == "off") "Off" else language, url = "", language = language))
        }
    }

    fun skipIntro() {
        val player = exoPlayer ?: return
        hasSkippedIntroForEpisode = true
        _uiState.update { it.copy(showSkipIntro = false) }
        val skipDurationMs = (userSettings.skipIntroSeconds * 1000L).coerceIn(10_000L, 180_000L)
        seekTo(player.currentPosition + skipDurationMs)
    }

    fun playEpisode(episodeNumber: Int) {
        if (episodeNumber == _uiState.value.currentEpisodeNumber) return
        persistProgressNow()
        ensurePlayerInitialized()
        loadEpisodesAndStream(episodeNumber.coerceAtLeast(1))
    }

    fun playNextEpisode() {
        val cur = _uiState.value
        val sorted = cur.episodes.sortedBy { it.episodeNumber }
        val idx = sorted.indexOfFirst { it.episodeNumber == cur.currentEpisodeNumber }
        val nextEp = when {
            idx >= 0 -> sorted.getOrNull(idx + 1)?.episodeNumber
            cur.currentEpisodeNumber < cur.totalEpisodes -> cur.currentEpisodeNumber + 1
            else -> null
        } ?: return
        persistProgressNow()
        ensurePlayerInitialized()
        loadEpisodesAndStream(nextEp)
    }

    fun playPrevEpisode() {
        val cur = _uiState.value
        val sorted = cur.episodes.sortedBy { it.episodeNumber }
        val idx = sorted.indexOfFirst { it.episodeNumber == cur.currentEpisodeNumber }
        val prevEp = when {
            idx > 0 -> sorted[idx - 1].episodeNumber
            idx < 0 && cur.currentEpisodeNumber > 1 -> cur.currentEpisodeNumber - 1
            else -> null
        } ?: return
        persistProgressNow()
        ensurePlayerInitialized()
        loadEpisodesAndStream(prevEp)
    }

    private fun handleAutoNext() {
        if (!userSettings.autoNextEpisode) return
        val cur = _uiState.value
        val sorted = cur.episodes.sortedBy { it.episodeNumber }
        val idx = sorted.indexOfFirst { it.episodeNumber == cur.currentEpisodeNumber }
        val hasNext = if (idx >= 0) idx < sorted.lastIndex else cur.currentEpisodeNumber < cur.totalEpisodes
        if (hasNext) {
            _uiState.update { it.copy(showAutoPlayCountdown = true) }
        }
    }

    fun cancelAutoPlay() {
        _uiState.update { it.copy(showAutoPlayCountdown = false) }
    }

    fun retryPlayback() {
        val cur = _uiState.value
        val playerPos = exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: 0L
        val savedPos = if (playerPos > 0L) playerPos else _playbackPositionMs.value
        animeRepo.invalidateStreamCache(animeTitle, cur.currentEpisodeNumber, cur.selectedAudio)
        ensurePlayerInitialized()
        loadEpisodesAndStream(cur.currentEpisodeNumber, preservePositionMs = savedPos.takeIf { it > 0L })
    }

    fun releasePlayer() {
        persistProgressNow()
        streamLoadJob?.cancel()
        progressTrackerJob?.cancel()
        progressTrackerJob = null
        exoPlayer?.release()
        exoPlayer = null
    }

    override fun onCleared() {
        super.onCleared()
        releasePlayer()
    }

    fun downloadCurrentEpisode() {
        val status = _uiState.value.downloadStatus
        if (status == DownloadStatus.COMPLETED ||
            status == DownloadStatus.DOWNLOADING ||
            status == DownloadStatus.QUEUED ||
            status == DownloadStatus.PENDING
        ) {
            return
        }
        val stream = _uiState.value.currentStream ?: return
        val epNum = _uiState.value.currentEpisodeNumber
        viewModelScope.launch {
            libraryRepo.startDownload(
                animeId = resolvedAnimeId,
                animeTitle = animeTitle,
                poster = animePoster,
                episodeNumber = epNum,
                streamUrl = stream.url,
                referer = stream.referer,
                subtitles = stream.subtitles
            )
        }
    }
}
