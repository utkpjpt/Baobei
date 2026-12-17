package com.metrolist.shared.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface AutoMixModelState {
    data object Missing : AutoMixModelState

    data class Downloading(
        val fraction: Float,
    ) : AutoMixModelState

    data object Ready : AutoMixModelState

    data class Failed(
        val message: String,
    ) : AutoMixModelState
}

object AutoMixModelDownloadBridge {
    private val _state = MutableStateFlow<AutoMixModelState>(AutoMixModelState.Missing)
    val state: StateFlow<AutoMixModelState> = _state.asStateFlow()

    @Volatile
    var onDownloadRequested: (() -> Unit)? = null

    fun updateState(newState: AutoMixModelState) {
        _state.value = newState
    }

    fun requestDownload() {
        onDownloadRequested?.invoke()
    }
}
