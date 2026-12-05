package com.metrolist.shared.playback.automix

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AutoMixState(
    val enabled: Boolean = false,
    val currentBpm: Float = 0f,
    val currentKey: String? = null,
    val nextBpm: Float = 0f,
    val nextKey: String? = null,
    val tier: DjMixTier? = null,
    val style: TransitionStyle? = null,
    val isMixing: Boolean = false,
)

/** Shared observable Auto-Mix readout between Android audio engine and common UI. */
object AutoMixStateHolder {
    private val mutableState = MutableStateFlow(AutoMixState())
    val state: StateFlow<AutoMixState> = mutableState.asStateFlow()

    fun update(state: AutoMixState) {
        mutableState.value = state
    }

    fun setEnabled(enabled: Boolean) {
        mutableState.value = mutableState.value.copy(enabled = enabled, isMixing = if (enabled) mutableState.value.isMixing else false)
    }
}
