package com.wxkzd.yuanlu.feature.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.domain.model.Podcast
import com.wxkzd.yuanlu.domain.repository.ContentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SearchUiState(
    val query: String = "",
    /** 最近一次提交搜索的关键词；null 表示尚未搜索（展示初始引导空态） */
    val searched: String? = null,
    val results: List<Podcast> = emptyList(),
    val isSearching: Boolean = false,
    val error: String? = null
)

/**
 * 独立搜索页 ViewModel（复刻小程序 pages/search/search 与 Web /search?q=）：
 * 支持携初始关键词 q 进入即搜、400ms 防抖输入、键盘立即提交、清空回空态及失败重试。
 */
@OptIn(FlowPreview::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val contentRepository: ContentRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private val queryInput = MutableStateFlow("")
    private var searchJob: Job? = null
    private var initialized = false

    init {
        viewModelScope.launch {
            queryInput.drop(1).debounce(DEBOUNCE_MS).collect { raw ->
                val trimmed = raw.trim()
                if (trimmed.isEmpty()) {
                    _uiState.update {
                        it.copy(searched = null, results = emptyList(), isSearching = false, error = null)
                    }
                } else if (trimmed != _uiState.value.searched || _uiState.value.error != null) {
                    executeSearch(trimmed)
                }
            }
        }
    }

    /** 路由首次进入带入初始关键词 q（返回本页不重复重置用户已编辑的搜索态） */
    fun initQuery(initialQuery: String) {
        if (initialized) return
        initialized = true
        val trimmed = initialQuery.trim()
        if (trimmed.isNotEmpty()) {
            _uiState.update { it.copy(query = trimmed) }
            executeSearch(trimmed)
        }
    }

    fun onQueryChange(query: String) {
        _uiState.update { it.copy(query = query) }
        if (query.isBlank()) {
            searchJob?.cancel()
            _uiState.update {
                it.copy(searched = null, results = emptyList(), isSearching = false, error = null)
            }
        }
        queryInput.value = query
    }

    /** 键盘「搜索」立即提交，不等防抖 */
    fun submitSearch(queryOverride: String? = null) {
        val q = (queryOverride ?: _uiState.value.query).trim()
        if (q.isEmpty()) {
            clear()
            return
        }
        _uiState.update { it.copy(query = q) }
        executeSearch(q)
    }

    fun clear() {
        searchJob?.cancel()
        queryInput.value = ""
        _uiState.value = SearchUiState()
    }

    fun retry() {
        val q = (_uiState.value.searched ?: _uiState.value.query).trim()
        if (q.isNotEmpty()) executeSearch(q)
    }

    private fun executeSearch(query: String) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _uiState.update { it.copy(isSearching = true, error = null) }
            when (val result = contentRepository.searchPodcasts(query, SEARCH_LIMIT)) {
                is Result.Success -> _uiState.update {
                    it.copy(
                        searched = query,
                        results = result.data,
                        isSearching = false,
                        error = null
                    )
                }
                is Result.Error -> _uiState.update {
                    it.copy(
                        searched = query,
                        results = emptyList(),
                        isSearching = false,
                        error = result.message
                    )
                }
                Result.NetworkError -> _uiState.update {
                    it.copy(
                        searched = query,
                        results = emptyList(),
                        isSearching = false,
                        error = "网络连接失败"
                    )
                }
            }
        }
    }

    companion object {
        const val SEARCH_LIMIT = 40
        private const val DEBOUNCE_MS = 400L
    }
}
