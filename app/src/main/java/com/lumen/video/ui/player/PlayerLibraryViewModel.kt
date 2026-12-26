package com.lumen.video.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lumen.video.data.db.LocalPlaybackStateEntity
import com.lumen.video.data.prefs.AppPreferences
import com.lumen.video.data.prefs.UserSettings
import com.lumen.video.data.repository.LocalMediaItem
import com.lumen.video.data.repository.LocalMediaRepository
import com.lumen.video.data.repository.MediaFolder
import com.lumen.video.data.repository.PlaybackRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class LibraryTab(val label: String) {
    FOLDERS("Folders"),
    ALL_VIDEOS("All Videos"),
    AUDIO("Audio")
}

data class PlayerLibraryUiState(
    val isLoading: Boolean = true,
    val hasPermission: Boolean = false,
    val activeTab: LibraryTab = LibraryTab.FOLDERS,
    val selectedFolder: MediaFolder? = null,
    val searchQuery: String = "",
    val continueWatching: List<LocalMediaItem> = emptyList(),
    val folders: List<MediaFolder> = emptyList(),
    val allVideos: List<LocalMediaItem> = emptyList(),
    val audioItems: List<LocalMediaItem> = emptyList(),
    val offlineDownloadCount: Int = 0
)

@HiltViewModel
class PlayerLibraryViewModel @Inject constructor(
    private val localMediaRepository: LocalMediaRepository,
    private val playbackRepository: PlaybackRepository,
    private val appPreferences: AppPreferences
) : ViewModel() {

    private val rawVideos = MutableStateFlow<List<LocalMediaItem>>(emptyList())
    private val rawAudio = MutableStateFlow<List<LocalMediaItem>>(emptyList())
    private val hasPermission = MutableStateFlow(false)
    private val isLoading = MutableStateFlow(true)
    private val activeTab = MutableStateFlow(LibraryTab.FOLDERS)
    private val selectedFolderPath = MutableStateFlow<String?>(null)
    private val searchQuery = MutableStateFlow("")

    val settings: StateFlow<UserSettings> = appPreferences.settingsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        UserSettings()
    )

    private val filterInputs = combine(
        activeTab,
        selectedFolderPath,
        searchQuery,
        hasPermission,
        isLoading
    ) { tab, folderKey, query, permitted, loading ->
        FilterState(tab, folderKey, query, permitted, loading)
    }

    private data class FilterState(
        val tab: LibraryTab,
        val folderKey: String?,
        val query: String,
        val permitted: Boolean,
        val loading: Boolean
    )

    val uiState: StateFlow<PlayerLibraryUiState> = combine(
        rawVideos,
        rawAudio,
        playbackRepository.observeLocalStates(),
        filterInputs
    ) { videos, audio, savedStates, filters ->
        val tab = filters.tab
        val folderKey = filters.folderKey
        val query = filters.query
        val permitted = filters.permitted
        val loading = filters.loading

        val stateMap = savedStates.associateBy { it.contentKey }

        fun mergeState(item: LocalMediaItem): LocalMediaItem {
            val s = stateMap[item.contentKey] ?: return item
            return item.copy(
                lastPositionMs = if (s.completed) 0L else s.positionMs,
                lastPlayedEpochMs = s.lastPlayedEpochMs
            )
        }

        val mergedVideos = videos.map(::mergeState)
        val mergedAudio = audio.map(::mergeState)

        val filterFn: (LocalMediaItem) -> Boolean = { item ->
            query.isBlank() || item.title.contains(query, ignoreCase = true) ||
                item.folderName.contains(query, ignoreCase = true)
        }

        val filteredVideos = mergedVideos.filter(filterFn)
        val filteredAudio = mergedAudio.filter(filterFn)
        val folders = localMediaRepository.groupByFolder(filteredVideos)
        val selectedFolder = folderKey?.let { key -> folders.firstOrNull { it.name == key } }

        val continueWatching = (mergedVideos + mergedAudio)
            .filter { it.lastPlayedEpochMs > 0L && it.lastPositionMs > 3_000L }
            .sortedByDescending { it.lastPlayedEpochMs }
            .take(10)

        PlayerLibraryUiState(
            isLoading = loading,
            hasPermission = permitted,
            activeTab = tab,
            selectedFolder = selectedFolder,
            searchQuery = query,
            continueWatching = continueWatching,
            folders = folders,
            allVideos = filteredVideos,
            audioItems = filteredAudio,
            offlineDownloadCount = mergedVideos.count { it.isOfflineDownload } + mergedAudio.count { it.isOfflineDownload }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlayerLibraryUiState())

    fun onPermissionResult(granted: Boolean) {
        hasPermission.value = granted
        if (granted) {
            refreshLibrary()
        } else {
            isLoading.value = false
        }
    }

    fun refreshLibrary() {
        viewModelScope.launch {
            isLoading.value = true
            val videos = localMediaRepository.loadLocalVideos()
            val audio = localMediaRepository.loadLocalAudio()
            rawVideos.value = videos
            rawAudio.value = audio
            isLoading.value = false
        }
    }

    fun selectTab(tab: LibraryTab) {
        activeTab.value = tab
        if (tab != LibraryTab.FOLDERS) {
            selectedFolderPath.value = null
        }
    }

    fun openFolder(folder: MediaFolder) {
        selectedFolderPath.value = folder.name
    }

    fun closeFolder() {
        selectedFolderPath.value = null
    }

    fun updateSearch(query: String) {
        searchQuery.update { query }
    }
}
