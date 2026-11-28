package com.wxkzd.yuanlu.feature.sentence

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wxkzd.yuanlu.core.auth.Permissions
import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.domain.model.SavedSentence
import com.wxkzd.yuanlu.domain.repository.AuthRepository
import com.wxkzd.yuanlu.domain.repository.ContentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class SentenceDeckMode { SEQUENTIAL, TAG, SRS }

data class SentenceDeckSummary(
    val forgot: Int = 0,
    val hard: Int = 0,
    val good: Int = 0,
    val easy: Int = 0,
    val skipped: Int = 0,
    val totalCount: Int = 0,
    val isRetry: Boolean = false,
    val mode: SentenceDeckMode = SentenceDeckMode.SEQUENTIAL
)

data class SentenceDeckUiState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val isMember: Boolean = false,
    val mode: SentenceDeckMode = SentenceDeckMode.SEQUENTIAL,
    val selectedTag: String = "",
    val tagOptions: List<SentenceCore.TagCount> = emptyList(),
    val deck: List<SavedSentence> = emptyList(),
    val linkedWords: List<SentenceCore.LinkedVocab> = emptyList(),
    val currentIndex: Int = 0,
    val isFlipped: Boolean = false,
    val flipCount: Int = 0,
    val isSubmitting: Boolean = false,
    val sessionDone: Boolean = false,
    val summary: SentenceDeckSummary? = null,
    val isTotalEmpty: Boolean = false
) {
    val currentCard: SavedSentence? get() = deck.getOrNull(currentIndex)
    val isSrsDueEmpty: Boolean get() = !isTotalEmpty && mode == SentenceDeckMode.SRS && deck.isEmpty()
    val progress: Float
        get() = when {
            sessionDone -> 1f
            deck.isEmpty() -> 0f
            else -> (currentIndex + 1).toFloat() / deck.size.toFloat()
        }
}

/**
 * 刷句卡片流 ViewModel（对齐小程序 pages/review/deck）：
 * 支持顺序（免费）、按标签（PRO）、SRS 到期队列（PRO，会员默认进入）；
 * 支持翻面四档打卡（乐观+权威覆写+失败回滚）、跳过下一句、总结重练忘记子集与跨集原声回放。
 */
@HiltViewModel
class SentenceDeckViewModel @Inject constructor(
    private val sentenceCenter: SentenceCenter,
    private val contentRepository: ContentRepository,
    private val authRepository: AuthRepository,
    private val clipPlayer: SentenceClipPlayer?
) : ViewModel() {

    internal constructor(
        sentenceCenter: SentenceCenter,
        contentRepository: ContentRepository,
        authRepository: AuthRepository
    ) : this(sentenceCenter, contentRepository, authRepository, null)

    private val _uiState = MutableStateFlow(SentenceDeckUiState())
    val uiState: StateFlow<SentenceDeckUiState> = _uiState.asStateFlow()

    val playingKey: StateFlow<String?> = clipPlayer?.playingKey ?: MutableStateFlow(null)
    val loadingAudioKey: StateFlow<String?> = clipPlayer?.loadingKey ?: MutableStateFlow(null)

    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()

    private var allSentences: List<SavedSentence> = emptyList()
    private var ratings: MutableList<Pair<Int, Int>> = mutableListOf()
    private var retryIds: Set<Int>? = null
    private var autoModePending = true
    private var loaded = false

    fun load(focusSubtitleId: Int? = null, force: Boolean = false) {
        if (loaded && !force) return
        loaded = true
        if (focusSubtitleId != null) autoModePending = false
        _uiState.update { it.copy(isLoading = true, error = null) }

        viewModelScope.launch {
            val listDeferred = async { sentenceCenter.refreshList() }
            val vocabDeferred = async { contentRepository.getAllVocabulary() }
            val subDeferred = async { authRepository.getSubscriptionStatus() }

            val listRes = listDeferred.await()
            val vocabRes = vocabDeferred.await()
            val subRes = subDeferred.await()

            val isMember = subRes is Result.Success && Permissions.isMember(subRes.data.role)

            when (listRes) {
                is Result.Success -> {
                    allSentences = listRes.data
                    val linked = if (vocabRes is Result.Success) {
                        SentenceCore.filterLinkedVocabWords(vocabRes.data, allSentences)
                    } else {
                        emptyList()
                    }
                    val targetMode = if (autoModePending && isMember) {
                        autoModePending = false
                        SentenceDeckMode.SRS
                    } else {
                        _uiState.value.mode
                    }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = null,
                            isMember = isMember,
                            mode = targetMode,
                            linkedWords = linked,
                            isTotalEmpty = allSentences.isEmpty()
                        )
                    }
                    rebuildDeck(focusSubtitleId = focusSubtitleId)
                }
                is Result.Error -> _uiState.update { it.copy(isLoading = false, error = listRes.message) }
                Result.NetworkError -> _uiState.update { it.copy(isLoading = false, error = "网络连接失败") }
            }
        }
    }

    fun selectMode(mode: SentenceDeckMode) {
        autoModePending = false
        val state = _uiState.value
        if (state.mode == mode) return
        if (mode != SentenceDeckMode.SEQUENTIAL && !state.isMember) {
            _toast.value = "按标签与遗忘曲线模式为会员专属，升级会员解锁"
            return
        }
        ratings.clear()
        retryIds = null
        clipPlayer?.stop()
        _uiState.update {
            it.copy(
                mode = mode,
                selectedTag = if (mode == SentenceDeckMode.TAG) it.selectedTag else ""
            )
        }
        rebuildDeck()
    }

    fun selectTag(tag: String) {
        ratings.clear()
        retryIds = null
        clipPlayer?.stop()
        _uiState.update {
            it.copy(selectedTag = if (it.selectedTag == tag) "" else tag)
        }
        rebuildDeck()
    }

    fun toggleFlip() {
        _uiState.update { it.copy(isFlipped = !it.isFlipped) }
    }

    /** 下一句（跳过不评分；末张进入总结屏） */
    fun nextCard() {
        val state = _uiState.value
        if (state.deck.isEmpty()) return
        clipPlayer?.stop()
        bumpFlip()
        if (state.currentIndex >= state.deck.lastIndex) {
            finishSession()
        } else {
            _uiState.update { it.copy(currentIndex = it.currentIndex + 1, isFlipped = false) }
        }
    }

    /** 卡背四档打卡（quality: 0=忘记 1=模糊 2=认识 3=简单） */
    fun submitRating(quality: Int) {
        val state = _uiState.value
        val card = state.currentCard ?: return
        if (state.isSubmitting) return

        _uiState.update { it.copy(isSubmitting = true) }
        viewModelScope.launch {
            when (val res = sentenceCenter.submitReview(card.id, quality)) {
                is Result.Success -> {
                    // 同步本地全量与卡组排期
                    allSentences = allSentences.map { s ->
                        if (s.id == card.id) s.copy(proficiency = res.data.proficiency, nextReviewAt = res.data.nextReviewAt)
                        else s
                    }
                    ratings += (card.id to quality)
                    clipPlayer?.stop()
                    bumpFlip()
                    val latest = _uiState.value
                    if (latest.currentIndex >= latest.deck.lastIndex) {
                        _uiState.update { it.copy(isSubmitting = false, isFlipped = false) }
                        finishSession()
                    } else {
                        _uiState.update {
                            it.copy(
                                isSubmitting = false,
                                isFlipped = false,
                                currentIndex = it.currentIndex + 1
                            )
                        }
                    }
                }
                is Result.Error -> {
                    _uiState.update { it.copy(isSubmitting = false) }
                    _toast.value = res.message
                }
                Result.NetworkError -> {
                    _uiState.update { it.copy(isSubmitting = false) }
                    _toast.value = "网络错误，打卡已回滚"
                }
            }
        }
    }

    /** 总结屏「再来一轮」：仅重测本轮标为忘记（quality == 0）的句子 */
    fun retryForgotten() {
        val forgotIds = ratings.filter { it.second == SentenceCore.ReviewQuality.FORGOT }.map { it.first }.toSet()
        if (forgotIds.isEmpty()) {
            _toast.value = "本轮没有忘记的句子，无需再来一轮"
            return
        }
        retryIds = forgotIds
        ratings.clear()
        rebuildDeck()
    }

    /** 总结屏「继续刷」：顺序/标签模式回第 0 张重新刷一轮 */
    fun continueBrowsing() {
        retryIds = null
        ratings.clear()
        rebuildDeck()
    }

    fun toggleReplayCurrent() {
        val card = _uiState.value.currentCard ?: return
        clipPlayer?.togglePlay(
            key = "deck:${card.id}",
            sentence = card,
            onError = { _toast.value = it }
        )
    }

    fun stopClip() {
        clipPlayer?.stop()
    }

    fun onAchievementTap() {
        val state = _uiState.value
        _toast.value = if (state.isMember) {
            "本会话已连翻 ${state.flipCount} 张"
        } else {
            "连续翻卡成就为会员专属，升级会员解锁"
        }
    }

    fun consumeToast() {
        _toast.value = null
    }

    override fun onCleared() {
        clipPlayer?.stop()
        super.onCleared()
    }

    private fun bumpFlip() {
        val nextCount = _uiState.value.flipCount + 1
        _uiState.update { it.copy(flipCount = nextCount) }
        if (_uiState.value.isMember && nextCount % 10 == 0) {
            _toast.value = "连续翻卡 $nextCount 张，复习节奏稳住了！"
        }
    }

    private fun finishSession() {
        val state = _uiState.value
        val forgot = ratings.count { it.second == SentenceCore.ReviewQuality.FORGOT }
        val hard = ratings.count { it.second == SentenceCore.ReviewQuality.HARD }
        val good = ratings.count { it.second == SentenceCore.ReviewQuality.GOOD }
        val easy = ratings.count { it.second == SentenceCore.ReviewQuality.EASY }
        val skipped = (state.deck.size - ratings.size).coerceAtLeast(0)
        _uiState.update {
            it.copy(
                sessionDone = true,
                isFlipped = false,
                summary = SentenceDeckSummary(
                    forgot = forgot,
                    hard = hard,
                    good = good,
                    easy = easy,
                    skipped = skipped,
                    totalCount = state.deck.size,
                    isRetry = retryIds != null,
                    mode = state.mode
                )
            )
        }
    }

    private fun rebuildDeck(focusSubtitleId: Int? = null) {
        val state = _uiState.value
        val source = retryIds?.let { ids -> allSentences.filter { it.id in ids } } ?: allSentences
        val deck = when (state.mode) {
            SentenceDeckMode.SEQUENTIAL -> source
            SentenceDeckMode.TAG -> if (state.selectedTag.isBlank()) source else source.filter { state.selectedTag in it.tags }
            SentenceDeckMode.SRS -> SentenceCore.buildDueDeck(source)
        }
        val tagOptions = SentenceCore.tagCloud(allSentences).sortedByDescending { it.count }
        val startIndex = focusSubtitleId?.let { id ->
            deck.indexOfFirst { it.subtitleId == id }.takeIf { it >= 0 }
        } ?: 0
        _uiState.update {
            it.copy(
                deck = deck,
                tagOptions = tagOptions,
                currentIndex = startIndex.coerceIn(0, deck.lastIndex.coerceAtLeast(0)),
                isFlipped = false,
                sessionDone = false,
                summary = null
            )
        }
    }
}
