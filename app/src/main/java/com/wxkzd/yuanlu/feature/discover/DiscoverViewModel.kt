package com.wxkzd.yuanlu.feature.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wxkzd.yuanlu.core.auth.TokenSource
import com.wxkzd.yuanlu.core.auth.toAuthSessionEvents
import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.domain.model.ChannelSummary
import com.wxkzd.yuanlu.domain.model.Podcast
import com.wxkzd.yuanlu.domain.model.Tag
import com.wxkzd.yuanlu.domain.repository.ContentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DiscoverUiState(
    val isLoading: Boolean = true,
    /** 下拉刷新中（静默重载，保留现有内容，仅顶部转圈） */
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val query: String = "",
    /** null = 未处于搜索态；空列表 = 搜索无结果 */
    val searchResults: List<Podcast>? = null,
    val isSearching: Boolean = false,
    val tags: List<Tag> = emptyList(),
    val selectedTag: Tag? = null,
    val podcasts: List<Podcast> = emptyList(),
    // ---- 区块数据（播客区块由列表派生，频道直读 /api/channels 服务端同源排序与封面） ----
    val trending: List<Podcast> = emptyList(),           // totalPlays 降序 TOP10
    val editorPicks: List<Podcast> = emptyList(),        // isEditorPick
    val newPodcasts: List<Podcast> = emptyList(),        // createAt 降序前 8
    val channels: List<ChannelSummary> = emptyList()     // GET /api/channels 同源顺序
)

@OptIn(FlowPreview::class)
@HiltViewModel
class DiscoverViewModel @Inject constructor(
    private val contentRepository: ContentRepository,
    tokenSource: TokenSource
) : ViewModel() {

    private val _uiState = MutableStateFlow(DiscoverUiState())
    val uiState: StateFlow<DiscoverUiState> = _uiState.asStateFlow()

    private val queryInput = MutableStateFlow("")
    private var searchJob: Job? = null

    /** 在途列表加载（会话切换时取消，防止旧响应回写新状态） */
    private var loadJob: Job? = null

    init {
        viewModelScope.launch {
            tokenSource.tokenFlow.toAuthSessionEvents().collect {
                loadJob?.cancel()
                searchJob?.cancel()
                queryInput.value = ""
                _uiState.value = DiscoverUiState()
                load()
            }
        }
        viewModelScope.launch {
            queryInput.debounce(400L).collect { query ->
                if (query.isBlank()) {
                    _uiState.update { it.copy(searchResults = null, isSearching = false) }
                } else {
                    searchPodcasts(query)
                }
            }
        }
    }

    /**
     * @param silent true = 下拉刷新（保留现有内容仅转圈）；false = 首次/重试（回到骨架屏）
     */
    fun load(silent: Boolean = false) {
        if (silent && _uiState.value.isRefreshing) return
        loadJob?.cancel()
        _uiState.update {
            if (silent) it.copy(isRefreshing = true, error = null)
            else it.copy(isLoading = true, error = null)
        }
        loadJob = viewModelScope.launch {
            val (podcastsResult, channelsResult) = coroutineScope {
                val podcastsDeferred = async { contentRepository.getPodcasts() }
                val channelsDeferred = async { contentRepository.getChannels() }
                podcastsDeferred.await() to channelsDeferred.await()
            }

            when (podcastsResult) {
                is Result.Success -> {
                    val podcasts = podcastsResult.data
                    // 分类标签由实际播客列表派生（按命中播客数降序），保证每个筛选标签至少命中 1 档播客
                    val derivedTags = deriveTagsFromPodcasts(podcasts)
                    // 频道列表直读 GET /api/channels（软失败仅隐藏模块，不阻断整页）
                    val channels = (channelsResult as? Result.Success)?.data ?: emptyList()
                    _uiState.update { state ->
                        val nextSelectedTag = state.selectedTag
                            ?.takeIf { sel -> derivedTags.any { it.id == sel.id } }
                        state.copy(
                            isLoading = false,
                            isRefreshing = false,
                            podcasts = podcasts,
                            tags = derivedTags,
                            selectedTag = nextSelectedTag,
                            trending = podcasts.sortedByDescending { p -> p.totalPlays }.take(TRENDING_LIMIT),
                            editorPicks = podcasts.filter { p -> p.isEditorPick },
                            newPodcasts = podcasts
                                .filter { p -> p.createAt != null }
                                .sortedByDescending { p -> p.createAt }
                                .take(NEW_LIMIT),
                            channels = channels
                        )
                    }
                }
                is Result.Error -> _uiState.update {
                    it.copy(isLoading = false, isRefreshing = false, error = podcastsResult.message)
                }
                Result.NetworkError -> _uiState.update {
                    it.copy(isLoading = false, isRefreshing = false, error = "网络连接失败")
                }
            }
        }
    }

    /** 下拉刷新入口 */
    fun refresh() = load(silent = true)

    fun onQueryChange(query: String) {
        _uiState.update { it.copy(query = query) }
        // 清空时立即回浏览态，不等防抖（避免残留旧结果 400ms）
        if (query.isBlank()) {
            searchJob?.cancel()
            _uiState.update { it.copy(searchResults = null, isSearching = false) }
        }
        queryInput.value = query
    }

    private fun searchPodcasts(query: String) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _uiState.update { it.copy(isSearching = true) }
            when (val result = contentRepository.searchPodcasts(query.trim())) {
                is Result.Success -> _uiState.update {
                    it.copy(isSearching = false, searchResults = result.data)
                }
                is Result.Error -> _uiState.update {
                    it.copy(isSearching = false, searchResults = emptyList())
                }
                Result.NetworkError -> _uiState.update {
                    it.copy(isSearching = false, searchResults = emptyList())
                }
            }
        }
    }

    fun selectTag(tag: Tag?) {
        _uiState.update { it.copy(selectedTag = tag) }
    }

    companion object {
        const val TRENDING_LIMIT = 10
        const val NEW_LIMIT = 8

        /** 从实际播客列表聚合标签（按命中播客数降序，保证每项均命中真实播客） */
        fun deriveTagsFromPodcasts(podcasts: List<Podcast>): List<Tag> {
            val counts = LinkedHashMap<Int, Pair<Tag, Int>>()
            for (podcast in podcasts) {
                val seenInPodcast = HashSet<Int>()
                for (tag in podcast.tags) {
                    if (tag.name.isBlank() || !seenInPodcast.add(tag.id)) continue
                    val prev = counts[tag.id]
                    counts[tag.id] = if (prev == null) tag to 1 else prev.first to (prev.second + 1)
                }
            }
            return counts.values
                .sortedWith(compareByDescending<Pair<Tag, Int>> { it.second }.thenBy { it.first.name })
                .map { it.first }
        }
    }
}
