package com.wxkzd.yuanlu.feature.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.domain.model.ChannelData
import com.wxkzd.yuanlu.domain.repository.ContentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ChannelUiState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val channel: ChannelData? = null
)

@HiltViewModel
class ChannelViewModel @Inject constructor(
    private val contentRepository: ContentRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChannelUiState())
    val uiState: StateFlow<ChannelUiState> = _uiState.asStateFlow()

    private var currentName: String? = null
    private var loadJob: Job? = null

    fun load(name: String, force: Boolean = false) {
        val state = _uiState.value
        val alreadyLoadedOrLoading = currentName == name &&
            (state.channel != null || (state.isLoading && loadJob?.isActive == true))
        if (!force && alreadyLoadedOrLoading) return

        currentName = name
        loadJob?.cancel()
        _uiState.value = ChannelUiState(isLoading = true)
        loadJob = viewModelScope.launch {
            when (val result = contentRepository.getChannel(name)) {
                is Result.Success -> _uiState.update { it.copy(isLoading = false, error = null, channel = result.data) }
                is Result.Error -> _uiState.update { it.copy(isLoading = false, error = result.message) }
                Result.NetworkError -> _uiState.update {
                    it.copy(isLoading = false, error = "网络连接失败")
                }
            }
        }
    }

    /** 同名频道首次请求失败后重试：绕过判重强制重新发起请求 */
    fun retry() {
        currentName?.let { load(it, force = true) }
    }
}
