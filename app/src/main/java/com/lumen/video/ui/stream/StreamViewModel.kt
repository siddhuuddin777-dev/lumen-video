package com.lumen.video.ui.stream

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lumen.video.data.db.StreamProgressEntity
import com.lumen.video.data.db.StreamSourceEntity
import com.lumen.video.data.db.WatchedEpisodeEntity
import com.lumen.video.data.prefs.AppPreferences
import com.lumen.video.data.prefs.UserSettings
import com.lumen.video.data.repository.PlaybackRepository
import com.lumen.video.data.repository.StreamRepository
import com.lumen.video.downloads.DownloadScheduler
import com.lumen.video.engine.ExternalSubtitle
import com.lumen.video.engine.PlaybackRequest
import com.lumen.video.engine.PlaybackSide
import com.lumen.video.sources.SourceType
import com.lumen.video.sources.StreamCategory
import com.lumen.video.sources.StreamEpisode
import com.lumen.video.sources.StreamMediaItem
import com.lumen.video.sources.StreamOption
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class PickerIntent { PLAY, DOWNLOAD }

data class StreamUiState(
    val activeCategory: StreamCategory = StreamCategory.HOME,
    val searchQuery: String = "",
    val isLoading: Boolean = false,
    val catalog: List<StreamMediaItem> = emptyList(),
    val searchResults: List<StreamMediaItem> = emptyList(),
    val selectedItem: StreamMediaItem? = null,
    val selectedSeasonNumber: Int = 1,
    val isLoadingDetails: Boolean = false,
    val isResolvingStreams: Boolean = false,
    val pickerIntent: PickerIntent? = null,
    val pickerEpisode: StreamEpisode? = null,
    val resolvedStreams: List<StreamOption> = emptyList(),
    val watchedKeys: Set<String> = emptySet(),
    val isOnMobileDataFiltered: Boolean = false,
    val statusToast: String? = null,
    val usingOpenSamples: Boolean = false
)

@HiltViewModel
class StreamViewModel @Inject constructor(
    private val streamRepository: StreamRepository,
    private val playbackRepository: PlaybackRepository,
    private val downloadScheduler: DownloadScheduler,
    private val appPreferences: AppPreferences
) : ViewModel() {

    private val _uiState = MutableStateFlow(StreamUiState())
    val uiState: StateFlow<StreamUiState> = _uiState.asStateFlow()

    val settings: StateFlow<UserSettings> = appPreferences.settingsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        UserSettings()
    )

    val sources: StateFlow<List<StreamSourceEntity>> = streamRepository.observeSources()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val continueWatching: StateFlow<List<StreamProgressEntity>> =
        playbackRepository.observeStreamContinueWatching()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var hasLoadedOnce = false
    private var watchedEpisodesJob: kotlinx.coroutines.Job? = null

    fun onEnterStreamMode() {
        if (!hasLoadedOnce) {
            hasLoadedOnce = true
            loadCategory(StreamCategory.HOME)
        }
    }

    fun selectCategory(category: StreamCategory) {
        _uiState.update { it.copy(activeCategory = category) }
        if (category != StreamCategory.SEARCH) {
            loadCategory(category)
        }
    }

    fun loadCategory(category: StreamCategory) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, statusToast = null) }
            val items = runCatching { streamRepository.fetchCategory(category) }
                .getOrDefault(emptyList())
            _uiState.update {
                it.copy(
                    isLoading = false,
                    catalog = items,
                    usingOpenSamples = false
                )
            }
        }
    }

    fun loadOpenMovieSamples() {
        _uiState.update {
            it.copy(
                catalog = streamRepository.openMovieSamples(),
                usingOpenSamples = true,
                statusToast = "Loaded public-domain Blender Open Movies"
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun performSearch() {
        val query = _uiState.value.searchQuery.trim()
        if (query.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val results = runCatching { streamRepository.search(query) }.getOrDefault(emptyList())
            _uiState.update { it.copy(isLoading = false, searchResults = results) }
        }
    }

    fun openDetails(item: StreamMediaItem) {
        watchedEpisodesJob?.cancel()
        watchedEpisodesJob = viewModelScope.launch {
            streamRepository.observeWatchedEpisodes(item.id).collect { list ->
                _uiState.update { s ->
                    if (s.selectedItem?.id == item.id) {
                        s.copy(watchedKeys = list.map { it.episodeKey }.toSet())
                    } else s
                }
            }
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    selectedItem = item,
                    selectedSeasonNumber = item.seasons.firstOrNull()?.seasonNumber ?: 1,
                    isLoadingDetails = true
                )
            }
            val detailed = runCatching { streamRepository.fetchDetails(item) }.getOrDefault(item)
            _uiState.update {
                it.copy(
                    selectedItem = detailed,
                    selectedSeasonNumber = detailed.seasons.firstOrNull()?.seasonNumber ?: 1,
                    isLoadingDetails = false
                )
            }
        }
    }

    fun closeDetails() {
        watchedEpisodesJob?.cancel()
        watchedEpisodesJob = null
        _uiState.update { it.copy(selectedItem = null, pickerIntent = null, resolvedStreams = emptyList()) }
    }

    fun selectSeason(seasonNumber: Int) {
        val item = _uiState.value.selectedItem ?: return
        _uiState.update { it.copy(selectedSeasonNumber = seasonNumber) }
        val season = item.seasons.firstOrNull { it.seasonNumber == seasonNumber }
        if (season != null && season.episodes.isEmpty() && item.tmdbId != null) {
            viewModelScope.launch {
                _uiState.update { it.copy(isLoadingDetails = true) }
                val eps = runCatching {
                    streamRepository.fetchTmdbEpisodes(item.tmdbId, seasonNumber)
                }.getOrDefault(emptyList())
                val updatedSeasons = item.seasons.map { s ->
                    if (s.seasonNumber == seasonNumber) s.copy(episodes = eps) else s
                }
                _uiState.update {
                    it.copy(
                        selectedItem = item.copy(seasons = updatedSeasons),
                        isLoadingDetails = false
                    )
                }
            }
        }
    }

    fun toggleWatched(season: Int, episode: Int) {
        val item = _uiState.value.selectedItem ?: return
        val key = "${item.id}:s$season:e$episode"
        val currentlyWatched = key in _uiState.value.watchedKeys
        viewModelScope.launch {
            streamRepository.toggleEpisodeWatched(item.id, season, episode, !currentlyWatched)
        }
    }

    fun openStreamPicker(intent: PickerIntent, episode: StreamEpisode? = null) {
        val item = _uiState.value.selectedItem ?: return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    pickerIntent = intent,
                    pickerEpisode = episode,
                    isResolvingStreams = true,
                    resolvedStreams = emptyList(),
                    isOnMobileDataFiltered = streamRepository.isOnMobileData() && settings.value.filter4kOnMobileData
                )
            }
            val streams = runCatching {
                streamRepository.resolveStreams(
                    item = item,
                    season = episode?.seasonNumber,
                    episode = episode?.episodeNumber
                )
            }.getOrDefault(emptyList())
            _uiState.update {
                it.copy(
                    isResolvingStreams = false,
                    resolvedStreams = streams
                )
            }
        }
    }

    fun dismissPicker() {
        _uiState.update { it.copy(pickerIntent = null, pickerEpisode = null, resolvedStreams = emptyList()) }
    }

    fun buildPlaybackRequest(option: StreamOption): PlaybackRequest? {
        val item = _uiState.value.selectedItem ?: return null
        val ep = _uiState.value.pickerEpisode
        val mediaKey = if (ep != null) {
            "${item.id}:s${ep.seasonNumber}:e${ep.episodeNumber}"
        } else item.id

        val displayTitle = if (ep != null) {
            "${item.title} · S${ep.seasonNumber}E${ep.episodeNumber}"
        } else item.title

        return PlaybackRequest(
            contentKey = mediaKey,
            uri = option.url,
            title = displayTitle,
            subtitleText = ep?.title,
            headers = option.headers,
            externalSubtitles = option.subtitles.map {
                ExternalSubtitle(uri = it.url, label = it.label, language = it.language)
            },
            side = PlaybackSide.STREAM,
            artworkUrl = item.posterUrl,
            backdropUrl = item.backdropUrl,
            parentId = item.id,
            mediaType = item.type.name,
            seasonNumber = ep?.seasonNumber,
            episodeNumber = ep?.episodeNumber,
            episodeTitle = ep?.title,
            preferredAudioLanguage = if (settings.value.hindiDubbedPriority) "hi" else null
        )
    }

    fun downloadStream(option: StreamOption) {
        val item = _uiState.value.selectedItem ?: return
        val ep = _uiState.value.pickerEpisode
        val title = if (ep != null) "${item.title} S${ep.seasonNumber}E${ep.episodeNumber}" else item.title
        viewModelScope.launch {
            downloadScheduler.enqueueFromStream(title, option, item.posterUrl)
            _uiState.update {
                it.copy(
                    pickerIntent = null,
                    statusToast = "Downloading → Offline Downloads"
                )
            }
        }
    }

    fun resumeProgress(progress: StreamProgressEntity): PlaybackRequest? {
        val url = progress.lastStreamUrl ?: return null
        return PlaybackRequest(
            contentKey = progress.mediaKey,
            uri = url,
            title = if (progress.seasonNumber != null && progress.episodeNumber != null) {
                "${progress.title} · S${progress.seasonNumber}E${progress.episodeNumber}"
            } else progress.title,
            subtitleText = progress.episodeTitle,
            startPositionMs = progress.positionMs,
            side = PlaybackSide.STREAM,
            artworkUrl = progress.posterUrl,
            backdropUrl = progress.backdropUrl,
            parentId = progress.parentId,
            mediaType = progress.mediaType,
            seasonNumber = progress.seasonNumber,
            episodeNumber = progress.episodeNumber,
            episodeTitle = progress.episodeTitle
        )
    }

    fun addSource(name: String, type: SourceType, url: String, username: String, password: String) {
        viewModelScope.launch {
            streamRepository.addSource(name, type, url, username, password)
            loadCategory(_uiState.value.activeCategory)
        }
    }

    fun toggleSource(id: String, enabled: Boolean) {
        viewModelScope.launch { streamRepository.toggleSource(id, enabled) }
    }

    fun deleteSource(id: String) {
        viewModelScope.launch { streamRepository.deleteSource(id) }
    }

    fun clearToast() {
        _uiState.update { it.copy(statusToast = null) }
    }
}
