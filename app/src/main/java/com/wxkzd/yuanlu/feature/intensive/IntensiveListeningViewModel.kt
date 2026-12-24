package com.wxkzd.yuanlu.feature.intensive

import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wxkzd.yuanlu.core.auth.TokenStore
import com.wxkzd.yuanlu.core.datastore.SettingsStore
import com.wxkzd.yuanlu.core.media.EpisodeDownloadManager
import com.wxkzd.yuanlu.core.media.LocalProgressStore
import com.wxkzd.yuanlu.core.media.LoopMode
import com.wxkzd.yuanlu.core.media.PlaybackResumePolicy
import com.wxkzd.yuanlu.core.media.PlayerController
import java.io.File
import com.wxkzd.yuanlu.core.media.PlayerState
import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.domain.model.Episode
import com.wxkzd.yuanlu.domain.model.SavedSentence
import com.wxkzd.yuanlu.domain.model.Subtitle
import com.wxkzd.yuanlu.domain.repository.ContentRepository
import com.wxkzd.yuanlu.feature.sentence.SentenceCenter
import com.wxkzd.yuanlu.feature.vocabulary.WordLookupController
import com.wxkzd.yuanlu.feature.vocabulary.WordSheetState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** 精听模式：精读（跟读）/ 听写（DictationItem），对齐 Web transcriptMode */
enum class TranscriptMode { READ, DICTATE }

/** 底部悬浮收藏反馈卡片状态（复刻小程序 sonner richColors success / plain removed） */
sealed interface BookmarkToastState {
    data class Saved(val quote: String, val sentence: SavedSentence?) : BookmarkToastState
    data object Removed : BookmarkToastState
}

/** 精听页 UI 状态：剧集 + 字幕（+音频直链）+ 顶部工具栏三开关（持久化） */
data class IntensiveUiState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val episode: Episode? = null,
    /** null 表示音频不可用（游客仅 3 分钟字幕预览，起播被跳过） */
    val audioUrl: String? = null,
    val subtitles: List<Subtitle> = emptyList(),
    /** 是否开启单词级扫光（顶部「逐词」开关，仅精读模式显示，默认开且持久化） */
    val wordSweep: Boolean = true,
    /** 是否开启自动跟随滚动（顶部「跟随」开关，默认开且持久化） */
    val autoScroll: Boolean = true,
    /** 重开「跟随」时递增，触发无条件立即滚回当前活动句 */
    val forceScrollToken: Int = 0,
    /** 是否显示中文译文（顶部「译文」开关，默认关且持久化） */
    val showTranslation: Boolean = false,
    /**
     * 单句循环锁定的字幕下标（对齐 Web loopingIndex）：null 关闭；
     * 锁定句播完（越过 end）自动跳回 start 循环。
     */
    val loopingIndex: Int? = null,
    /**
     * 听写模式当前句下标（显式状态，而非播放位置推导）：
     * 拼写正确后 +1 流转 / 点句跳转跟随；进入听写时按播放位置初始化。
     * 显式化后循环不受字幕间 gap 影响（位置落在 gap 时旧逻辑会丢失循环目标）。
     */
    val dictationIndex: Int? = null,
    /** 本轮听写已完成（末句拼写正确后置位，触发结算弹层并停止循环） */
    val dictationFinished: Boolean = false,
    /** 精读 / 听写模式（听写：0.8 倍速 + 当前句自动循环 + 拼写校验） */
    val transcriptMode: TranscriptMode = TranscriptMode.READ,
    /** 本集已收藏字幕 ID 集合（由全局 SentenceCenter 驱动，与语音评测/句子本实时同步） */
    val savedSubtitleIds: Set<Int> = emptySet(),
    /** 在途书签切换的字幕 ID */
    val pendingBookmarkIds: Set<Int> = emptySet(),
    /** 收藏/取消收藏底部悬浮反馈卡片（对齐小程序 il-toast，4s/2s 自动消失） */
    val bookmarkToast: BookmarkToastState? = null,
    /** 正在编辑标签/笔记的句子（非空弹出 SentenceTagDrawer） */
    val editingSentence: SavedSentence? = null,
    val isSavingSentenceMeta: Boolean = false,
    /** 当前是否为游客态（用于 180 秒试听边界拦截与登录后自动恢复全量字幕/音频） */
    val isGuest: Boolean = false,
    /** 游客触发 180 秒试听上限（弹出登录引导弹窗） */
    val guestLimitReached: Boolean = false,
    /** 会员触墙弹窗场景键（null 关闭；vocabulary_total / vocabulary_daily / dictionary_quota / sentence_quota） */
    val premiumModalSource: String? = null
)

/**
 * 精听页 ViewModel（对齐 Web 端「精读/听写」InteractiveTranscript 全量能力）：
 * 进度同步高亮 + 词级扫光 + 句/集级循环 + 译文开关 + 点词查词保存生词 + 听写校验。
 *
 * 播放能力直接复用全局单例 [PlayerController]（Media3 + StateFlow），
 * 因此从全屏播放器携带 episodeId + playbackPosition 进入时：
 * - 已在播该剧集 → 延续当前进度，仅补精听模式标记；
 * - 未在播 → 以携带进度（为 0 时按服务端断点）以精听模式起播。
 */
@HiltViewModel
class IntensiveListeningViewModel @Inject constructor(
    private val playerController: PlayerController,
    private val contentRepository: ContentRepository,
    private val tokenStore: TokenStore,
    private val settingsStore: SettingsStore,
    private val localProgressStore: LocalProgressStore,
    private val downloadManager: EpisodeDownloadManager,
    private val sentenceCenter: SentenceCenter
) : ViewModel() {

    val playerState: StateFlow<PlayerState> = playerController.playerState

    private val _uiState = MutableStateFlow(IntensiveUiState())
    val uiState: StateFlow<IntensiveUiState> = _uiState.asStateFlow()

    /** 一次性提示（Toast），消费后置空 */
    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()

    /** 当前播放位置对应的字幕下标（仅当播放器正在播本页剧集时匹配，避免切集瞬间错位高亮） */
    val activeSubtitleIndex: StateFlow<Int> = combine(
        playerController.playerState.map { it.currentEpisode?.episodeid to it.currentPosition },
        _uiState.map { it.episode?.episodeid to it.subtitles }
    ) { (activeId, positionMs), (loadedId, subs) ->
        if (loadedId == null || activeId != loadedId) return@combine -1
        val positionSec = positionMs / 1000.0
        subs.indexOfFirst { positionSec >= it.start && positionSec <= it.end }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), -1)

    /** 手动跳播时间戳：循环回跳需避开刚点句后的 500ms（对齐 Web lastJumpTimeRef 口径） */
    private var lastJumpAtMs = 0L

    /** 进入听写模式前的用户倍速（切回精读时恢复，而非硬编码 1x） */
    private var rateBeforeDictate = 1f

    /** 收藏悬浮卡片自动消失定时器 */
    private var bookmarkToastJob: Job? = null

    /** 点词查词共享控制器（与语音评测页同一套查词/保存口径） */
    private val wordLookup = WordLookupController(
        contentRepository = contentRepository,
        tokenStore = tokenStore,
        scope = viewModelScope,
        onToast = { _toast.value = it },
        onPremiumWall = ::openPremiumModal
    )

    /** 查词弹层状态；null 关闭 */
    val wordSheet: StateFlow<WordSheetState?> get() = wordLookup.wordSheet

    init {
        // 同步顶部工具行三开关持久化偏好（逐词/跟随/译文）
        viewModelScope.launch {
            settingsStore.intensiveToolbarPrefsFlow.collect { prefs ->
                _uiState.update {
                    it.copy(
                        wordSweep = prefs.wordSweep,
                        autoScroll = prefs.autoScroll,
                        showTranslation = prefs.showTranslation
                    )
                }
            }
        }

        // 监听登录态：游客登录成功后自动恢复完整字幕与完整音频（对齐小程序登录后无缝恢复）
        viewModelScope.launch {
            tokenStore.tokenFlow.collect { token ->
                val guest = token.isNullOrBlank()
                val wasGuest = _uiState.value.isGuest
                _uiState.update {
                    it.copy(
                        isGuest = guest,
                        guestLimitReached = if (!guest) false else it.guestLimitReached
                    )
                }
                val epId = loadedEpisodeId
                if (wasGuest && !guest && epId != null) {
                    reloadAfterLogin(epId)
                }
            }
        }

        // 游客 180 秒试听边界（对齐小程序 _engageGuestLimit）：
        // 到达 180s 自动暂停并回退到末句句首（仍可反复试听前 180s，底部常驻「登录后解锁全部字幕」按钮）
        viewModelScope.launch {
            playerController.playerState
                .map { Pair(it.currentEpisode?.episodeid, it.currentPosition) }
                .distinctUntilChanged()
                .collect { (activeId, posMs) ->
                    val epId = loadedEpisodeId ?: return@collect
                    val ui = _uiState.value
                    if (ui.isGuest && activeId == epId && posMs >= GUEST_PREVIEW_LIMIT_MS) {
                        val rewindMs = computeGuestRewindMs(ui.subtitles)
                        lastJumpAtMs = SystemClock.elapsedRealtime()
                        playerController.pause()
                        playerController.seekTo(rewindMs)
                    }
                }
        }

        // 订阅全局句子收藏中心：与语音评测页、句子本共享同一状态源
        viewModelScope.launch {
            sentenceCenter.savedSubtitleIdsByEpisode.collect { map ->
                val epId = loadedEpisodeId ?: return@collect
                _uiState.update { it.copy(savedSubtitleIds = map[epId] ?: emptySet()) }
            }
        }
        viewModelScope.launch {
            sentenceCenter.pendingKeys.collect { keys ->
                val epId = loadedEpisodeId ?: return@collect
                val ids = keys.filter { it.episodeid == epId }.map { it.subtitleId }.toSet()
                _uiState.update { it.copy(pendingBookmarkIds = ids) }
            }
        }
        viewModelScope.launch {
            sentenceCenter.messages.collect { msg ->
                // 收藏/取消收藏成功已由精听页专属悬浮 Toast 展示，避免重复弹出系统 Toast
                if (loadedEpisodeId != null && msg != "已收藏该句子" && msg != "已取消收藏") {
                    _toast.value = msg
                }
            }
        }

        // 队列切集联动（全屏播放器上一集/下一集/播放列表/锁屏控制/自动连播）：
        // 当前在播剧集变化时同步重载本页剧集与字幕，保证封面、字幕与上报一起切换。
        viewModelScope.launch {
            playerController.playerState
                .map { it.currentEpisode?.episodeid }
                .distinctUntilChanged()
                .collect { activeId ->
                    val currentLoaded = loadedEpisodeId
                    if (currentLoaded != null && !activeId.isNullOrBlank() && activeId != currentLoaded) {
                        load(activeId, playerController.playerState.value.currentPosition)
                    }
                }
        }

        // 循环边界：单句循环锁定句；听写模式跟随显式 dictationIndex（对齐 Web loopTarget 逻辑）。
        // 到达 endTime 未通过校验 → seek 回 startTime 无限循环；viewModelScope 随页面销毁自动取消收集。
        viewModelScope.launch {
            combine(
                playerController.playerState,
                _uiState
            ) { p, ui ->
                val target = ui.loopingIndex
                    ?: ui.dictationIndex.takeIf {
                        ui.transcriptMode == TranscriptMode.DICTATE && !ui.dictationFinished
                    }
                Triple(p.isPlaying, p.currentPosition, target?.let { ui.subtitles.getOrNull(it) })
            }.distinctUntilChanged().collect { (isPlaying, positionMs, loopSub) ->
                // end <= start 的脏字幕会触发每次 tick 都回跳的 seek 风暴（听感"快进"），跳过
                if (isPlaying && loopSub != null && loopSub.end > loopSub.start &&
                    positionMs >= loopSub.end * 1000 &&
                    SystemClock.elapsedRealtime() - lastJumpAtMs > 500
                ) {
                    playerController.seekTo((loopSub.start * 1000).toLong())
                    // 自动回跳也计入节流窗口，避免 seek 与 200ms 进度 tick 互相追逐
                    lastJumpAtMs = SystemClock.elapsedRealtime()
                }
            }
        }
    }

    /**
     * Nav3 entry 无参数注入，由路由层 LaunchedEffect 调用；同剧集重复进入幂等，
     * 但 ensurePlayback 每次都会执行（保证精听标记与起播兜底）。
     */
    fun load(episodeid: String, playbackPositionMs: Long) {
        if (loadedEpisodeId == episodeid) {
            ensurePlayback(playbackPositionMs)
            return
        }
        loadedEpisodeId = episodeid
        val prev = _uiState.value
        _uiState.update {
            IntensiveUiState(
                isLoading = true,
                wordSweep = prev.wordSweep,
                autoScroll = prev.autoScroll,
                showTranslation = prev.showTranslation,
                isGuest = prev.isGuest
            )
        }
        viewModelScope.launch {
            val isGuestNow = tokenStore.getToken().isNullOrBlank()
            val episode = when (val episodeResult = contentRepository.getEpisode(episodeid)) {
                is Result.Success -> episodeResult.data
                is Result.Error -> {
                    _uiState.update { it.copy(isLoading = false, error = episodeResult.message, isGuest = isGuestNow) }
                    return@launch
                }
                Result.NetworkError -> {
                    _uiState.update { it.copy(isLoading = false, error = "网络连接失败", isGuest = isGuestNow) }
                    return@launch
                }
            }

            // 字幕接口失败不阻断页面（列表区展示「暂无字幕」）；未登录公开剧集兜底使用 detail 签名音频直链
            var subtitlesAudioUrl: String? = null
            var subtitles: List<Subtitle> = emptyList()
            when (val subtitlesResult = contentRepository.getSubtitles(episodeid)) {
                is Result.Success -> {
                    subtitles = subtitlesResult.data.subtitles
                    subtitlesAudioUrl = subtitlesResult.data.audioUrl
                }
                else -> Unit
            }
            val visibleSubtitles = filterGuestPreviewSubtitles(subtitles, isGuestNow)
            val resolvedAudioUrl = subtitlesAudioUrl?.takeIf { it.isNotBlank() }
                ?: episode.audioUrl?.takeIf { !episode.isExclusive && it.isNotBlank() }
            _uiState.update { s ->
                val next = s.copy(
                    isLoading = false,
                    episode = episode,
                    audioUrl = resolvedAudioUrl,
                    subtitles = visibleSubtitles,
                    isGuest = isGuestNow,
                    savedSubtitleIds = sentenceCenter.savedSubtitleIdsByEpisode.value[episodeid] ?: emptySet()
                )
                // 边界：用户先切到听写 Tab、字幕异步到达时补初始化当前句，避免无循环目标
                if (next.transcriptMode == TranscriptMode.DICTATE && next.dictationIndex == null) {
                    next.copy(dictationIndex = nearestIndexFor(visibleSubtitles, playerState.value.currentPosition))
                } else {
                    next
                }
            }
            if (!isGuestNow) {
                launch { sentenceCenter.loadEpisodeKeys(episodeid) }
            }
            ensurePlayback(playbackPositionMs)
        }
    }

    // ---------- 句子收藏与标签/笔记（接入共享 SentenceCenter） ----------

    fun toggleSentenceBookmark(subtitle: Subtitle) {
        val epId = loadedEpisodeId ?: return
        viewModelScope.launch {
            if (tokenStore.getToken().isNullOrBlank()) {
                _toast.value = "请先登录后收藏句子"
                return@launch
            }
            val wasSaved = sentenceCenter.isSaved(epId, subtitle.id)
            val res = sentenceCenter.toggleSave(
                episodeid = epId,
                subtitleId = subtitle.id,
                startTime = subtitle.start,
                endTime = subtitle.end,
                enText = subtitle.textEn,
                zhText = subtitle.textCn
            )
            if (res is Result.Success && res.data && !wasSaved) {
                val saved = sentenceCenter.lastSavedSentence.value
                    ?.takeIf { it.episodeid == epId && it.subtitleId == subtitle.id }
                showBookmarkToast(
                    BookmarkToastState.Saved(
                        quote = subtitle.textEn.take(32),
                        sentence = saved
                    ),
                    durationMs = 4_000L
                )
            } else if (res is Result.Success && !res.data) {
                showBookmarkToast(BookmarkToastState.Removed, durationMs = 2_000L)
            } else if (res is Result.Error) {
                val wallSource = com.wxkzd.yuanlu.ui.components.PremiumModalScenarios.sourceFromQuotaError(
                    httpCode = res.code,
                    errorCode = res.errorCode,
                    message = res.message,
                    defaultOn403 = "sentence_quota"
                )
                if (wallSource != null) {
                    openPremiumModal(wallSource)
                }
            }
        }
    }

    private fun showBookmarkToast(toastState: BookmarkToastState, durationMs: Long) {
        bookmarkToastJob?.cancel()
        _uiState.update { it.copy(bookmarkToast = toastState) }
        bookmarkToastJob = viewModelScope.launch {
            delay(durationMs)
            _uiState.update { it.copy(bookmarkToast = null) }
        }
    }

    fun openQuickTagEditor() {
        val saved = (_uiState.value.bookmarkToast as? BookmarkToastState.Saved)?.sentence ?: return
        bookmarkToastJob?.cancel()
        _uiState.update { it.copy(editingSentence = saved, bookmarkToast = null) }
    }

    fun dismissBookmarkToast() {
        bookmarkToastJob?.cancel()
        _uiState.update { it.copy(bookmarkToast = null) }
    }

    fun saveSentenceMeta(tags: List<String>, note: String?) {
        val target = _uiState.value.editingSentence ?: return
        if (_uiState.value.isSavingSentenceMeta) return
        _uiState.update { it.copy(isSavingSentenceMeta = true) }
        viewModelScope.launch {
            when (sentenceCenter.updateMeta(target.id, tags, note)) {
                is Result.Success -> _uiState.update { it.copy(editingSentence = null, isSavingSentenceMeta = false) }
                else -> _uiState.update { it.copy(isSavingSentenceMeta = false) }
            }
        }
    }

    fun dismissSentenceEditor() {
        _uiState.update { it.copy(editingSentence = null, isSavingSentenceMeta = false) }
    }

    private var loadedEpisodeId: String? = null

    fun retry() {
        loadedEpisodeId?.let { load(it, playerState.value.currentPosition) }
    }

    fun consumeToast() {
        _toast.value = null
    }

    fun dismissGuestLimitDialog() {
        _uiState.update { it.copy(guestLimitReached = false) }
    }

    fun openPremiumModal(source: String) {
        _uiState.update { it.copy(premiumModalSource = source) }
    }

    fun dismissPremiumModal() {
        _uiState.update { it.copy(premiumModalSource = null) }
    }

    private fun reloadAfterLogin(episodeid: String) {
        val resumePos = playerState.value.currentPosition
        loadedEpisodeId = null
        load(episodeid, resumePos)
    }

    // ---------- 顶部工具行三开关（持久化至 SettingsStore，对齐小程序 PREF_KEYS） ----------

    /** 单词级扫光开关（仅精读模式显示） */
    fun toggleWordSweep() {
        val next = !_uiState.value.wordSweep
        _uiState.update { it.copy(wordSweep = next) }
        viewModelScope.launch { settingsStore.setIntensiveWordSweep(next) }
    }

    /** 跟随自动滚动开关：重开时递增 forceScrollToken 触发无条件滚回当前活动句 */
    fun toggleAutoScroll() {
        val next = !_uiState.value.autoScroll
        _uiState.update {
            it.copy(
                autoScroll = next,
                forceScrollToken = if (next) it.forceScrollToken + 1 else it.forceScrollToken
            )
        }
        viewModelScope.launch { settingsStore.setIntensiveAutoScroll(next) }
    }

    /** 显示/隐藏中文译文 */
    fun toggleTranslation() {
        val next = !_uiState.value.showTranslation
        _uiState.update { it.copy(showTranslation = next) }
        viewModelScope.launch { settingsStore.setIntensiveShowTranslation(next) }
    }

    // ---------- 精读 / 听写模式 ----------

    /**
     * 切换精读/听写（对齐 Web）：听写降为 0.8 倍速、精读恢复进入听写前的倍速；
     * 听写模式下当前句强制循环（见 init 收集器）。
     */
    fun setTranscriptMode(mode: TranscriptMode) {
        val previous = _uiState.value.transcriptMode
        if (previous == mode) return
        if (mode == TranscriptMode.DICTATE) {
            rateBeforeDictate = playerState.value.playbackRate
            playerController.setPlaybackRate(0.8f)
            _uiState.update {
                it.copy(
                    transcriptMode = mode,
                    dictationIndex = nearestDictationIndex(),
                    dictationFinished = false
                )
            }
        } else if (previous == TranscriptMode.DICTATE) {
            // 恢复进入听写前的倍速（用户原本可能是 1.25x/1.5x）
            playerController.setPlaybackRate(rateBeforeDictate)
            _uiState.update {
                it.copy(transcriptMode = mode, dictationIndex = null, dictationFinished = false)
            }
        }
    }

    /**
     * 听写完成整句（对齐 Web handleDictationSuccess + 越界保护）：
     * 正确后切换到下一句 [start, end] 区间并保证起播；末句则停止循环、
     * 暂停播放并进入听写完成结算态。
     */
    fun onDictationSuccess(index: Int) {
        val ui = _uiState.value
        if (ui.transcriptMode != TranscriptMode.DICTATE) return
        if (index !in ui.subtitles.indices) return
        lastJumpAtMs = SystemClock.elapsedRealtime()
        val next = ui.subtitles.getOrNull(index + 1)
        if (next != null) {
            _uiState.update { it.copy(dictationIndex = index + 1, dictationFinished = false) }
            playerController.seekTo((next.start * 1000).toLong())
            playerController.resume() // 用户可能手动暂停过，成功流转必须起播下一句
        } else {
            // 末句：dictationFinished 置位即解除循环目标（见 init 收集器），再显式暂停兜底
            _uiState.update { it.copy(dictationFinished = true) }
            playerController.pause()
        }
    }

    /** 结算弹层「再来一轮」：回到第一句重新开始听写 */
    fun restartDictation() {
        val first = _uiState.value.subtitles.firstOrNull() ?: return
        lastJumpAtMs = SystemClock.elapsedRealtime()
        _uiState.update { it.copy(dictationIndex = 0, dictationFinished = false) }
        playerController.seekTo((first.start * 1000).toLong())
        playerController.resume()
    }

    /** 进入听写时的起始句：优先播放位置所在句，其次下一句，兜底末句 */
    private fun nearestDictationIndex(): Int? =
        nearestIndexFor(_uiState.value.subtitles, playerState.value.currentPosition)

    private fun nearestIndexFor(subs: List<Subtitle>, positionMs: Long): Int? {
        if (subs.isEmpty()) return null
        val posSec = positionMs / 1000.0
        val active = subs.indexOfFirst { posSec >= it.start && posSec <= it.end }
        if (active >= 0) return active
        val next = subs.indexOfFirst { it.start > posSec }
        return if (next >= 0) next else subs.lastIndex
    }

    // ---------- 循环控制 ----------

    /**
     * 单句循环：点击字幕行底栏循环按钮，锁定/解锁该句；开启时同步跳播该句（对齐小程序 onToggleLoop）。
     */
    fun toggleSentenceLoop(index: Int) {
        val wasSame = _uiState.value.loopingIndex == index
        _uiState.update {
            it.copy(loopingIndex = if (wasSame) null else index)
        }
        if (!wasSame) {
            _uiState.value.subtitles.getOrNull(index)?.let { seekToSubtitle(it) }
        }
    }

    /**
     * 单集循环 ↔ 多集顺序播放（右下角浮动按钮）：
     * REPEAT_ONE 循环本集 / REPEAT_OFF 顺序播放（无队列时播完即停）。
     */
    fun toggleEpisodeLoopMode() {
        val next = if (playerState.value.loopMode == LoopMode.NONE) LoopMode.ONE else LoopMode.NONE
        playerController.setLoopMode(next)
    }

    // ---------- 点词查词（共享控制器，对齐 Web handleWordClick / handleSaveVocabulary） ----------

    /** 点词：跟读中先暂停播放，再交给共享查词控制器打开弹层 */
    fun onWordClick(rawWord: String, contextEn: String, contextCn: String, timestampSec: Double) {
        if (playerState.value.isPlaying) playerController.pause()
        wordLookup.onWordClick(rawWord, contextEn, contextCn, timestampSec)
    }

    fun closeWordSheet() {
        wordLookup.closeWordSheet()
    }

    /** 保存当前查词单词进生词本 */
    fun saveCurrentWord() {
        val episodeid = loadedEpisodeId ?: return
        wordLookup.saveCurrentWord(episodeid)
    }

    // ---------- 播放控制直通全局 PlayerController（与迷你条/全屏播放器实时同步） ----------

    fun seekToSubtitle(subtitle: Subtitle) {
        if (_uiState.value.isGuest && subtitle.start >= GUEST_PREVIEW_LIMIT_SEC) {
            playerController.pause()
            _uiState.update { it.copy(guestLimitReached = true) }
            return
        }
        lastJumpAtMs = SystemClock.elapsedRealtime()
        // 听写模式手动切句：显式同步 dictationIndex，循环目标随句切换（输入槽位随 subtitle.id 重建清空）
        _uiState.update { ui ->
            if (ui.transcriptMode == TranscriptMode.DICTATE) {
                val idx = ui.subtitles.indexOfFirst { it.id == subtitle.id }
                if (idx >= 0) ui.copy(dictationIndex = idx, dictationFinished = false) else ui
            } else {
                ui
            }
        }
        playerController.seekTo((subtitle.start * 1000).toLong())
        playerController.resume()
    }

    private fun ensurePlayback(playbackPositionMs: Long) {
        val state = _uiState.value
        val episode = state.episode ?: return
        // 离线缓存优先命中（免签名、断网可播）；游客公开集允许用 detail audioUrl 试听前 180 秒
        val localUri = downloadManager.getCachedFilePath(episode.episodeid)
            ?.let { Uri.fromFile(File(it)).toString() }
        val guestPublicAudio = if (state.isGuest && !episode.isExclusive) episode.audioUrl else null
        val resolvedAudioUrl = localUri ?: state.audioUrl ?: guestPublicAudio
        if (resolvedAudioUrl.isNullOrBlank()) return // 无权限专享集：不起播，仅字幕预览
        if (playerState.value.currentEpisode?.episodeid == episode.episodeid) {
            playerController.setIntensiveMode(true)
        } else {
            viewModelScope.launch {
                val rawStartMs = if (playbackPositionMs > 0L) {
                    playbackPositionMs
                } else {
                    val accountKey = PlaybackResumePolicy.accountKeyFromToken(tokenStore.getToken())
                    val local = localProgressStore.read(accountKey, episode.episodeid)
                    PlaybackResumePolicy.resolveResumePositionMs(episode, local)
                }
                val startMs = if (state.isGuest) rawStartMs.coerceAtMost(GUEST_PREVIEW_LIMIT_MS - 1000L).coerceAtLeast(0L) else rawStartMs
                playerController.play(
                    episode = episode.copy(audioUrl = resolvedAudioUrl),
                    startPositionMs = startMs,
                    intensive = true
                )
            }
        }
    }

    companion object {
        const val GUEST_PREVIEW_LIMIT_SEC = 180.0
        const val GUEST_PREVIEW_LIMIT_MS = 180_000L

        /** 游客前端兜底裁剪前 180 秒字幕（与后端 /api/episode/subtitles 同口径） */
        internal fun filterGuestPreviewSubtitles(subtitles: List<Subtitle>, isGuest: Boolean): List<Subtitle> =
            if (isGuest) subtitles.filter { it.start < GUEST_PREVIEW_LIMIT_SEC } else subtitles

        /** 游客满 180s 落锁时的回退毫秒数：回退至末句句首，便于继续反复试听前 180s（对齐小程序 _engageGuestLimit） */
        internal fun computeGuestRewindMs(subtitles: List<Subtitle>): Long {
            val lastStartSec = subtitles.lastOrNull()?.start
            return if (lastStartSec != null && lastStartSec >= 0.0 && lastStartSec < GUEST_PREVIEW_LIMIT_SEC) {
                (lastStartSec * 1000.0).toLong()
            } else {
                (GUEST_PREVIEW_LIMIT_MS - 1000L).coerceAtLeast(0L)
            }
        }
    }
}
