package com.wxkzd.yuanlu.feature.sentence

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wxkzd.yuanlu.core.auth.Permissions
import com.wxkzd.yuanlu.core.auth.TokenSource
import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.domain.model.SavedSentence
import com.wxkzd.yuanlu.domain.model.VocabularyItem
import com.wxkzd.yuanlu.domain.repository.AuthRepository
import com.wxkzd.yuanlu.domain.repository.ContentRepository
import com.wxkzd.yuanlu.domain.repository.SpeechRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class SentenceViewMode { CARDS, COMPACT }

data class SentenceNotebookUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val isMember: Boolean = false,
    /** 今日复习评测日池已用次数（按 limit 封顶不泄露 buffer；null 表示加载中显示 "…"） */
    val evalQuotaUsed: Int? = null,
    val evalQuotaLimit: Int = 5,
    val allSentences: List<SavedSentence> = emptyList(),
    val linkedWords: List<SentenceCore.LinkedVocab> = emptyList(),
    val stats: SentenceCore.SentenceStats = SentenceCore.SentenceStats(),
    val tagCloud: List<SentenceCore.TagCount> = emptyList(),
    val episodeOptions: List<SentenceCore.EpisodeFilterOption> = emptyList(),
    val searchQuery: String = "",
    val filterEpisodeId: String = "ALL",
    val filterTag: String = "ALL",
    val viewMode: SentenceViewMode = SentenceViewMode.CARDS,
    val filteredSentences: List<SavedSentence> = emptyList(),
    val expandedSentenceId: Int? = null,
    val editingSentence: SavedSentence? = null,
    val isSavingMeta: Boolean = false,
    val deletingSentence: SavedSentence? = null,
    val isDeleting: Boolean = false
) {
    val hasActiveFilter: Boolean
        get() = searchQuery.isNotBlank() || filterEpisodeId != "ALL" || filterTag != "ALL"

    val quotaText: String
        get() = SentenceCore.quotaSummaryText(stats.sentenceCount, isMember)

    /** 今日复习评测状态文本（逐字对齐小程序 sentence-core.quotaTexts） */
    val evalQuotaStatusText: String
        get() {
            val used = evalQuotaUsed ?: return "…"
            val limit = evalQuotaLimit.coerceAtLeast(1)
            return if (used >= limit) {
                "$limit/$limit · 已用完 (升级无限)"
            } else {
                "$used/$limit · 剩${limit - used}次"
            }
        }
}

@HiltViewModel
class SentenceNotebookViewModel @Inject constructor(
    private val sentenceCenter: SentenceCenter,
    private val contentRepository: ContentRepository,
    private val authRepository: AuthRepository,
    tokenSource: TokenSource,
    private val clipPlayer: SentenceClipPlayer?,
    private val speechRepository: SpeechRepository?
) : ViewModel() {

    /** 兼容 JVM 单测构造（不依赖 Android MediaPlayer） */
    internal constructor(
        sentenceCenter: SentenceCenter,
        contentRepository: ContentRepository,
        authRepository: AuthRepository,
        tokenSource: TokenSource
    ) : this(sentenceCenter, contentRepository, authRepository, tokenSource, null, null)

    private val _uiState = MutableStateFlow(SentenceNotebookUiState())
    val uiState: StateFlow<SentenceNotebookUiState> = _uiState.asStateFlow()

    val playingKey: StateFlow<String?> = clipPlayer?.playingKey ?: MutableStateFlow(null)
    val loadingAudioKey: StateFlow<String?> = clipPlayer?.loadingKey ?: MutableStateFlow(null)
    val loopingKeys: StateFlow<Set<String>> = clipPlayer?.loopingKeys ?: MutableStateFlow(emptySet())

    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()

    private var vocabSnapshot: List<VocabularyItem> = emptyList()
    private var loadedSessionToken: String? = null

    init {
        viewModelScope.launch {
            sentenceCenter.sentences.collect { list ->
                recompute(list)
            }
        }
        viewModelScope.launch {
            sentenceCenter.messages.collect { msg ->
                _toast.value = msg
            }
        }
        viewModelScope.launch {
            tokenSource.tokenFlow.collect { token ->
                val clean = token?.takeIf { it.isNotBlank() }
                if (clean == null) {
                    loadedSessionToken = null
                    vocabSnapshot = emptyList()
                    clipPlayer?.stop()
                    clipPlayer?.clearUrlCache()
                    _uiState.value = SentenceNotebookUiState(isLoading = false)
                } else if (clean != loadedSessionToken) {
                    loadedSessionToken = clean
                    load(initial = true)
                }
            }
        }
    }

    fun load(initial: Boolean = false) {
        if (loadedSessionToken == null) return
        _uiState.update {
            if (initial && it.allSentences.isEmpty()) it.copy(isLoading = true, error = null)
            else it.copy(isRefreshing = true, error = null)
        }
        viewModelScope.launch {
            val listDeferred = async { sentenceCenter.refreshList() }
            val vocabDeferred = async { contentRepository.getAllVocabulary() }
            val subDeferred = async { authRepository.getSubscriptionStatus() }
            val quotaDeferred = speechRepository?.let { repo -> async { repo.getSpeechQuota("review") } }

            val vocabRes = vocabDeferred.await()
            if (vocabRes is Result.Success) {
                vocabSnapshot = vocabRes.data
            }

            val subRes = subDeferred.await()
            if (subRes is Result.Success) {
                _uiState.update { it.copy(isMember = Permissions.isMember(subRes.data.role)) }
            }

            val quotaRes = quotaDeferred?.await()
            if (quotaRes is Result.Success) {
                val limit = quotaRes.data.limit.coerceAtLeast(1)
                val cappedUsed = quotaRes.data.used.coerceIn(0, limit)
                _uiState.update { it.copy(evalQuotaUsed = cappedUsed, evalQuotaLimit = limit) }
            }

            when (val listRes = listDeferred.await()) {
                is Result.Success -> {
                    recompute(listRes.data, isLoading = false, isRefreshing = false, error = null)
                }
                is Result.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            error = if (it.allSentences.isEmpty()) listRes.message else null
                        )
                    }
                    if (_uiState.value.allSentences.isNotEmpty()) _toast.value = listRes.message
                }
                Result.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            error = if (it.allSentences.isEmpty()) "网络连接失败" else null
                        )
                    }
                    if (_uiState.value.allSentences.isNotEmpty()) _toast.value = "网络错误，已保留本地数据"
                }
            }
        }
    }

    fun refresh() = load(initial = false)

    fun setSearchQuery(query: String) {
        _uiState.update { state ->
            state.copy(
                searchQuery = query,
                filteredSentences = SentenceCore.filterSentences(
                    sentences = state.allSentences,
                    query = query,
                    episodeId = state.filterEpisodeId,
                    tag = state.filterTag
                )
            )
        }
    }

    fun setFilterEpisode(episodeid: String) {
        _uiState.update { state ->
            state.copy(
                filterEpisodeId = episodeid,
                filteredSentences = SentenceCore.filterSentences(
                    sentences = state.allSentences,
                    query = state.searchQuery,
                    episodeId = episodeid,
                    tag = state.filterTag
                )
            )
        }
    }

    fun setFilterTag(tag: String) {
        _uiState.update { state ->
            state.copy(
                filterTag = tag,
                filteredSentences = SentenceCore.filterSentences(
                    sentences = state.allSentences,
                    query = state.searchQuery,
                    episodeId = state.filterEpisodeId,
                    tag = tag
                )
            )
        }
    }

    fun clearFilters() {
        _uiState.update { state ->
            state.copy(
                searchQuery = "",
                filterEpisodeId = "ALL",
                filterTag = "ALL",
                filteredSentences = state.allSentences
            )
        }
    }

    fun setViewMode(mode: SentenceViewMode) {
        _uiState.update { it.copy(viewMode = mode) }
    }

    fun toggleExpanded(id: Int) {
        _uiState.update { state ->
            state.copy(expandedSentenceId = if (state.expandedSentenceId == id) null else id)
        }
    }

    fun openEditor(sentence: SavedSentence) {
        _uiState.update { it.copy(editingSentence = sentence) }
    }

    fun closeEditor() {
        _uiState.update { it.copy(editingSentence = null, isSavingMeta = false) }
    }

    fun saveMeta(tags: List<String>, note: String?) {
        val target = _uiState.value.editingSentence ?: return
        if (_uiState.value.isSavingMeta) return
        _uiState.update { it.copy(isSavingMeta = true) }
        viewModelScope.launch {
            when (sentenceCenter.updateMeta(target.id, tags, note)) {
                is Result.Success -> _uiState.update { it.copy(editingSentence = null, isSavingMeta = false) }
                else -> _uiState.update { it.copy(isSavingMeta = false) }
            }
        }
    }

    fun requestDelete(sentence: SavedSentence) {
        _uiState.update { it.copy(deletingSentence = sentence) }
    }

    fun dismissDelete() {
        _uiState.update { it.copy(deletingSentence = null, isDeleting = false) }
    }

    fun confirmDelete() {
        val target = _uiState.value.deletingSentence ?: return
        if (_uiState.value.isDeleting) return
        _uiState.update { it.copy(isDeleting = true) }
        viewModelScope.launch {
            sentenceCenter.deleteSentence(target.id)
            _uiState.update { state ->
                state.copy(
                    deletingSentence = null,
                    isDeleting = false,
                    expandedSentenceId = if (state.expandedSentenceId == target.id) null else state.expandedSentenceId
                )
            }
        }
    }

    fun togglePlayClip(sentence: SavedSentence) {
        clipPlayer?.togglePlay(
            key = "notebook:${sentence.id}",
            sentence = sentence,
            onError = { _toast.value = it }
        )
    }

    fun toggleLoopClip(sentence: SavedSentence) {
        clipPlayer?.toggleLoop("notebook:${sentence.id}")
    }

    fun stopClip() {
        clipPlayer?.stop()
    }

    fun consumeToast() {
        _toast.value = null
    }

    override fun onCleared() {
        clipPlayer?.stop()
        super.onCleared()
    }

    private fun recompute(
        list: List<SavedSentence>,
        isLoading: Boolean = _uiState.value.isLoading,
        isRefreshing: Boolean = _uiState.value.isRefreshing,
        error: String? = _uiState.value.error
    ) {
        val linked = SentenceCore.filterLinkedVocabWords(vocabSnapshot, list)
        val stats = SentenceCore.deriveStats(list, linked)
        val cloud = SentenceCore.tagCloud(list)
        val episodes = SentenceCore.episodeOptions(list)
        _uiState.update { state ->
            val validEpisode = if (state.filterEpisodeId == "ALL" || episodes.any { it.episodeid == state.filterEpisodeId }) {
                state.filterEpisodeId
            } else {
                "ALL"
            }
            val validTag = if (state.filterTag == "ALL" || cloud.any { it.name == state.filterTag }) {
                state.filterTag
            } else {
                "ALL"
            }
            state.copy(
                isLoading = isLoading,
                isRefreshing = isRefreshing,
                error = error,
                allSentences = list,
                linkedWords = linked,
                stats = stats,
                tagCloud = cloud,
                episodeOptions = episodes,
                filterEpisodeId = validEpisode,
                filterTag = validTag,
                filteredSentences = SentenceCore.filterSentences(
                    sentences = list,
                    query = state.searchQuery,
                    episodeId = validEpisode,
                    tag = validTag
                )
            )
        }
    }
}
