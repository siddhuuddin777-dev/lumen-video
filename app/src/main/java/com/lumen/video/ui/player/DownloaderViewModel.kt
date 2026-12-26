package com.lumen.video.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lumen.video.data.db.DownloadEntity
import com.lumen.video.downloads.DownloadScheduler
import com.lumen.video.downloads.ExtractedMediaInfo
import com.lumen.video.downloads.MediaFormatOption
import com.lumen.video.downloads.YtDlpExtractor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DownloaderUiState(
    val urlInput: String = "",
    val isFetching: Boolean = false,
    val extracted: ExtractedMediaInfo? = null,
    val selectedTab: Int = 0, // 0 = Video, 1 = Audio
    val errorMessage: String? = null,
    val statusMessage: String? = null
)

@HiltViewModel
class DownloaderViewModel @Inject constructor(
    private val extractor: YtDlpExtractor,
    private val scheduler: DownloadScheduler
) : ViewModel() {

    private val _uiState = MutableStateFlow(DownloaderUiState())
    val uiState: StateFlow<DownloaderUiState> = _uiState.asStateFlow()

    val downloads: StateFlow<List<DownloadEntity>> = scheduler.observeDownloads()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setUrlInput(url: String) {
        _uiState.update { it.copy(urlInput = url, errorMessage = null) }
    }

    fun selectTab(tab: Int) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun fetchFormats(overrideUrl: String? = null) {
        val target = (overrideUrl ?: _uiState.value.urlInput).trim()
        if (target.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Paste a video or audio URL first") }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    urlInput = target,
                    isFetching = true,
                    errorMessage = null,
                    statusMessage = null,
                    extracted = null
                )
            }
            runCatching {
                extractor.fetchFormats(target)
            }.onSuccess { info ->
                _uiState.update {
                    it.copy(
                        isFetching = false,
                        extracted = info,
                        selectedTab = if (info.videoFormats.isEmpty() && info.audioFormats.isNotEmpty()) 1 else 0
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isFetching = false,
                        errorMessage = err.localizedMessage ?: "Failed to inspect formats"
                    )
                }
            }
        }
    }

    fun enqueueFormat(format: MediaFormatOption) {
        val info = _uiState.value.extracted ?: return
        viewModelScope.launch {
            scheduler.enqueue(info, format)
            val dest = if (format.isAudioOnly) "Audio (Offline)" else "Offline Downloads"
            _uiState.update {
                it.copy(statusMessage = "Queued → $dest")
            }
        }
    }

    fun pause(taskId: String) {
        viewModelScope.launch { scheduler.pause(taskId) }
    }

    fun resume(taskId: String) {
        viewModelScope.launch { scheduler.resume(taskId) }
    }

    fun delete(taskId: String) {
        viewModelScope.launch { scheduler.cancelAndDelete(taskId) }
    }
}
