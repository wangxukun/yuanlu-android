package com.wxkzd.yuanlu.feature.player

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wxkzd.yuanlu.core.auth.Permissions
import com.wxkzd.yuanlu.core.auth.TokenStore
import com.wxkzd.yuanlu.core.media.DownloadOutcome
import com.wxkzd.yuanlu.core.media.EpisodeDownloadManager
import com.wxkzd.yuanlu.core.media.EpisodeDownloadState
import com.wxkzd.yuanlu.core.media.LocalProgressStore
import com.wxkzd.yuanlu.core.media.PlaybackResumePolicy
import com.wxkzd.yuanlu.core.media.PlayerController
import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.domain.model.Comment
import com.wxkzd.yuanlu.domain.model.DeepDiveContent
import com.wxkzd.yuanlu.domain.model.DeepDiveSentenceSource
import com.wxkzd.yuanlu.domain.model.Episode
import com.wxkzd.yuanlu.domain.model.Subtitle
import com.wxkzd.yuanlu.domain.model.TranscriptPdfFile
import com.wxkzd.yuanlu.domain.model.TranscriptPreview
import com.wxkzd.yuanlu.domain.repository.AuthRepository
import com.wxkzd.yuanlu.domain.repository.ContentRepository
import com.wxkzd.yuanlu.feature.favorites.FavoriteCenter
import com.wxkzd.yuanlu.feature.sentence.SentenceCenter
import com.wxkzd.yuanlu.feature.vocabulary.WordLookupController
import com.wxkzd.yuanlu.feature.vocabulary.WordSheetState
import com.wxkzd.yuanlu.ui.components.isLoadableCoverUrl
import com.wxkzd.yuanlu.ui.components.resolveEpisodeCoverUrl
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject

enum class PdfExportMode { OPEN, SAVE }

data class PendingPdfExport(
    val file: TranscriptPdfFile,
    val mode: PdfExportMode
)

/**
 * 剧集详情页 UI 状态（对齐 Web 端 episode/[id] 与小程序 pages/episode/episode 全部能力）：
 * 头部播放/翻译、离线音频缓存、免费文稿预览/会员 PDF 导出、AI 精讲本集、
 * 互动评论（发布/回复/点赞/删除/举报）、相关剧集与分享落地。
 */
data class EpisodeDetailUiState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val episode: Episode? = null,
    /** 登录后签发的音频直链；null 表示需登录（字幕仅 3 分钟预览） */
    val audioUrl: String? = null,
    val isLoggedIn: Boolean = false,
    val currentUserId: String? = null,
    /** 权威订阅校正后的有效角色（缺省回退 JWT 静态角色） */
    val userRole: String? = null,
    // 离线音频缓存状态
    val downloadState: EpisodeDownloadState = EpisodeDownloadState.NotDownloaded,
    // 标题/简介翻译（有道，需登录）
    val translatedTitle: String? = null,
    val isTranslatingTitle: Boolean = false,
    val translatedDesc: String? = null,
    val isTranslatingDesc: Boolean = false,
    // AI 精讲本集（PRO 专属，探测缓存→按需生成→四分类过滤与测验 + 发音/原声朗读/词句收藏）
    val deepDiveContent: DeepDiveContent? = null,
    val isDeepDiveOpen: Boolean = false,
    val isDeepDiveLoading: Boolean = false,
    val isDeepDiveGenerating: Boolean = false,
    val deepDiveError: String? = null,
    val deepDiveFilter: String = "all",
    val deepDiveQuizAnswers: Map<Int, Int> = emptyMap(),
    val deepDiveSavedWords: Set<String> = emptySet(),
    val deepDiveSavedSubtitleIds: Set<Int> = emptySet(),
    val deepDiveSavedRanges: Set<String> = emptySet(),
    val deepDivePendingSentenceKeys: Set<String> = emptySet(),
    // 互动讨论
    val comments: List<Comment> = emptyList(),
    val isLoadingComments: Boolean = true,
    val isSubmittingComment: Boolean = false,
    // 相关剧集（同播客，最多 5 条）
    val relatedEpisodes: List<Episode> = emptyList(),
    // 文稿弹层（在线字幕 / 免费版式预览 / 会员 PDF 导出选项）
    val isTranscriptOpen: Boolean = false,
    val isTranscriptPreviewOpen: Boolean = false,
    val transcriptPreview: TranscriptPreview? = null,
    val isTranscriptPreviewLoading: Boolean = false,
    val transcriptPreviewError: String? = null,
    val isTranscriptMemberSheetOpen: Boolean = false,
    val isExportingPdf: Boolean = false,
    // 收藏态（全局 FavoriteCenter 驱动）
    val isFavorited: Boolean = false,
    val isFavoriteBusy: Boolean = false,
    /** 当前弹出的会员触墙场景键（null 关闭；如 episode_deep_dive / episode_audio_download / exclusive_play） */
    val premiumModalSource: String? = null
)

@HiltViewModel
class PlayerViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val playerController: PlayerController,
    private val contentRepository: ContentRepository,
    private val authRepository: AuthRepository,
    private val tokenStore: TokenStore,
    private val favoriteCenter: FavoriteCenter,
    private val sentenceCenter: SentenceCenter,
    private val localProgressStore: LocalProgressStore,
    private val downloadManager: EpisodeDownloadManager
) : ViewModel() {

    val playerState = playerController.playerState

    private val _uiState = MutableStateFlow(EpisodeDetailUiState())
    val uiState: StateFlow<EpisodeDetailUiState> = _uiState.asStateFlow()

    private val _subtitles = MutableStateFlow<List<Subtitle>>(emptyList())
    val subtitles: StateFlow<List<Subtitle>> = _subtitles.asStateFlow()

    /** 一次性提示（Toast），消费后置空 */
    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()

    private val wordLookup = WordLookupController(
        contentRepository = contentRepository,
        tokenStore = tokenStore,
        scope = viewModelScope,
        onToast = { _toast.value = it },
        onPremiumWall = ::openPremiumModal
    )
    val wordSheet: StateFlow<WordSheetState?> = wordLookup.wordSheet

    private val deepDiveAudioPlayer = DeepDiveAudioPlayer(
        appContext = appContext,
        scope = viewModelScope,
        onBeforePlay = { playerController.pause() },
        onError = { _toast.value = it }
    )
    val deepDiveAudio: StateFlow<DeepDiveAudioState?> = deepDiveAudioPlayer.active

    /** 待执行的 PDF 打开/导出动作，UI 消费后置空 */
    private val _pendingPdfExport = MutableStateFlow<PendingPdfExport?>(null)
    val pendingPdfExport: StateFlow<PendingPdfExport?> = _pendingPdfExport.asStateFlow()

    val isLoggedIn: StateFlow<Boolean> = tokenStore.tokenFlow
        .map { !it.isNullOrEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val activeSubtitleIndex: StateFlow<Int> = combine(
        playerController.playerState.map { it.currentEpisode?.episodeid to it.currentPosition },
        _subtitles
    ) { (activeId, positionMs), subs ->
        if (activeId != loadedEpisodeId) return@combine -1
        val positionSec = positionMs / 1000.0
        subs.indexOfFirst { positionSec >= it.start && positionSec <= it.end }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = -1
    )

    private var loadedEpisodeId: String? = null
    private var favoriteKey: FavoriteCenter.Key? = null
    private var jwtRole: String? = null
    private var authoritativeRole: String? = null

    init {
        viewModelScope.launch {
            isLoggedIn.collect { logged ->
                val wasLogged = _uiState.value.isLoggedIn
                _uiState.update { it.copy(isLoggedIn = logged) }
                if (logged) {
                    refreshSubscriptionRole()
                    if (!wasLogged) {
                        loadedEpisodeId?.let { load(it, force = true) }
                    }
                } else {
                    authoritativeRole = null
                    _uiState.update { it.copy(userRole = null, currentUserId = null) }
                }
            }
        }
        viewModelScope.launch {
            tokenStore.roleFlow.collect { role ->
                jwtRole = role
                _uiState.update { it.copy(userRole = authoritativeRole ?: role) }
            }
        }
        viewModelScope.launch {
            tokenStore.useridFlow.collect { userid ->
                _uiState.update { it.copy(currentUserId = userid) }
            }
        }
        viewModelScope.launch {
            downloadManager.states.collect { map ->
                val epId = loadedEpisodeId ?: return@collect
                val dlState = map[epId] ?: EpisodeDownloadState.NotDownloaded
                _uiState.update { it.copy(downloadState = dlState) }
            }
        }
        viewModelScope.launch {
            favoriteCenter.states.collect { table ->
                val key = favoriteKey ?: return@collect
                table[key]?.let { favorited ->
                    _uiState.update { it.copy(isFavorited = favorited) }
                }
            }
        }
        viewModelScope.launch {
            favoriteCenter.pendingKeys.collect { pending ->
                val key = favoriteKey ?: return@collect
                _uiState.update { it.copy(isFavoriteBusy = key in pending) }
            }
        }
        viewModelScope.launch {
            favoriteCenter.messages.collect { _toast.value = it }
        }
        viewModelScope.launch {
            wordLookup.savedWords.collect { words ->
                if (words != null) {
                    _uiState.update { it.copy(deepDiveSavedWords = words) }
                }
            }
        }
        viewModelScope.launch {
            combine(
                sentenceCenter.savedSubtitleIdsByEpisode,
                sentenceCenter.savedRangesByEpisode,
                sentenceCenter.pendingKeys,
                sentenceCenter.pendingRangeKeys
            ) { idsMap, rangesMap, pendingIds, pendingRanges ->
                val epId = loadedEpisodeId ?: return@combine null
                val ids = idsMap[epId] ?: emptySet()
                val ranges = rangesMap[epId] ?: emptySet()
                val pending = buildSet {
                    pendingIds.filter { it.episodeid == epId }.forEach { add("cue-${it.subtitleId}") }
                    pendingRanges.filter { it.episodeid == epId }.forEach { add(it.rangeKey) }
                }
                Triple(ids, ranges, pending)
            }.collect { triple ->
                if (triple != null) {
                    _uiState.update {
                        it.copy(
                            deepDiveSavedSubtitleIds = triple.first,
                            deepDiveSavedRanges = triple.second,
                            deepDivePendingSentenceKeys = triple.third
                        )
                    }
                }
            }
        }
        viewModelScope.launch {
            var wasPlaying = false
            playerController.playerState.map { it.isPlaying }.distinctUntilChanged().collect { playing ->
                if (playing && !wasPlaying) {
                    deepDiveAudioPlayer.stop()
                }
                wasPlaying = playing
            }
        }
    }

    fun refreshSubscriptionOnResume() {
        if (_uiState.value.isLoggedIn) {
            refreshSubscriptionRole()
        }
    }

    fun openPremiumModal(source: String) {
        _uiState.update { it.copy(premiumModalSource = source) }
    }

    fun dismissPremiumModal() {
        _uiState.update { it.copy(premiumModalSource = null) }
    }

    private fun refreshSubscriptionRole() {
        viewModelScope.launch {
            when (val res = authRepository.getSubscriptionStatus()) {
                is Result.Success -> {
                    authoritativeRole = res.data.role
                    _uiState.update { it.copy(userRole = res.data.role) }
                    downloadManager.onEntitlementEvaluated(Permissions.isMember(res.data.role))
                }
                is Result.Error -> {
                    if (res.code == 401 || res.code == 403 || res.code == 404) {
                        authoritativeRole = null
                        if (res.code == 401 || res.code == 403) {
                            downloadManager.onEntitlementEvaluated(false)
                        }
                    }
                }
                Result.NetworkError -> Unit
            }
        }
    }

    /**
     * Nav3 entry 不做 SavedStateHandle 参数注入，由路由层在 LaunchedEffect 中调用；
     * 同一剧集重复调用幂等。进入页面不自动播放（对齐 Web），点"开始精听"才起播。
     */
    fun load(episodeid: String, force: Boolean = false) {
        if (!force && loadedEpisodeId == episodeid && _uiState.value.episode != null) return
        deepDiveAudioPlayer.stop()
        loadedEpisodeId = episodeid
        val initialDownloadState = downloadManager.stateOf(episodeid)
        val initialSavedIds = sentenceCenter.savedSubtitleIdsByEpisode.value[episodeid] ?: emptySet()
        val initialSavedRanges = sentenceCenter.savedRangesByEpisode.value[episodeid] ?: emptySet()
        _uiState.update {
            EpisodeDetailUiState(
                isLoading = true,
                isLoggedIn = it.isLoggedIn,
                currentUserId = it.currentUserId,
                userRole = authoritativeRole ?: jwtRole ?: it.userRole,
                downloadState = initialDownloadState,
                deepDiveSavedWords = wordLookup.savedWords.value ?: it.deepDiveSavedWords,
                deepDiveSavedSubtitleIds = initialSavedIds,
                deepDiveSavedRanges = initialSavedRanges
            )
        }
        _subtitles.value = emptyList()

        if (_uiState.value.isLoggedIn) {
            refreshSubscriptionRole()
            wordLookup.preloadSavedWords()
            sentenceCenter.launchEpisodeKeysSync(episodeid)
        }

        viewModelScope.launch {
            val episode = when (val episodeResult = contentRepository.getEpisode(episodeid)) {
                is Result.Success -> episodeResult.data
                is Result.Error -> {
                    _uiState.update { it.copy(isLoading = false, error = episodeResult.message) }
                    return@launch
                }
                Result.NetworkError -> {
                    _uiState.update { it.copy(isLoading = false, error = "网络连接失败") }
                    return@launch
                }
            }

            var subtitlesAudioUrl: String? = null
            when (val subtitlesResult = contentRepository.getSubtitles(episodeid)) {
                is Result.Success -> {
                    _subtitles.value = subtitlesResult.data.subtitles
                    subtitlesAudioUrl = subtitlesResult.data.audioUrl
                }
                is Result.Error -> _toast.value = subtitlesResult.message
                Result.NetworkError -> _toast.value = "字幕加载失败，请检查网络"
            }
            // 未登录游客访问非专享剧集时，/api/episode/subtitles 不签发 audioUrl，
            // 但 /api/episode/detail 已返回 3h 签名直链（对齐小程序前 3 分钟试听口径）
            val resolvedAudioUrl = subtitlesAudioUrl?.takeIf { it.isNotBlank() }
                ?: episode.audioUrl?.takeIf { !episode.isExclusive && it.isNotBlank() }

            val key = FavoriteCenter.Key(FavoriteCenter.Target.EPISODE, episodeid)
            favoriteKey = key
            val initialFavorite = favoriteCenter.knownState(key) ?: episode.isFavorited
            favoriteCenter.seedIfAbsent(key, initialFavorite)
            _uiState.update {
                it.copy(
                    isLoading = false,
                    episode = episode,
                    audioUrl = resolvedAudioUrl,
                    isFavorited = initialFavorite,
                    downloadState = downloadManager.stateOf(episodeid)
                )
            }

            episode.podcastid?.let { podcastid ->
                launch {
                    when (val detail = contentRepository.getPodcastDetail(podcastid)) {
                        is Result.Success -> {
                            val all = detail.data.episodes
                            val podcastCover = detail.data.podcast.coverUrl
                                ?.takeIf { isLoadableCoverUrl(it) }
                            val signedCover = resolveEpisodeCoverUrl(
                                episodeCoverUrl = all.firstOrNull { it.episodeid == episodeid }?.coverUrl,
                                podcastCoverUrl = detail.data.podcast.coverUrl
                            )
                            val podcastTitle = detail.data.podcast.title
                            val related = all
                                .filter { it.episodeid != episodeid }
                                .take(5)
                                .map {
                                    it.copy(
                                        coverFallbackUrl = podcastCover,
                                        podcastTitle = it.podcastTitle ?: podcastTitle
                                    )
                                }
                            _uiState.update { s ->
                                s.copy(
                                    episode = s.episode?.let { e ->
                                        e.copy(
                                            coverUrl = signedCover ?: e.coverUrl,
                                            coverFallbackUrl = podcastCover,
                                            podcastTitle = e.podcastTitle ?: podcastTitle
                                        )
                                    },
                                    relatedEpisodes = related
                                )
                            }
                            playerController.updateQueueTail(episodeid, related)
                        }
                        else -> Unit
                    }
                }
            }

            launch {
                when (val comments = contentRepository.getComments(episodeid)) {
                    is Result.Success -> _uiState.update { it.copy(comments = comments.data, isLoadingComments = false) }
                    is Result.Error -> _uiState.update { it.copy(isLoadingComments = false) }
                    Result.NetworkError -> _uiState.update { it.copy(isLoadingComments = false) }
                }
            }
        }
    }

    fun retry() {
        loadedEpisodeId?.let { load(it, force = true) }
    }

    /** 收藏/取消收藏：乐观翻转由 FavoriteCenter 统一处理并广播 */
    fun toggleFavorite() {
        loadedEpisodeId?.let { favoriteCenter.toggleEpisode(it) }
    }

    fun consumeToast() {
        _toast.value = null
    }

    fun consumePendingPdfExport() {
        _pendingPdfExport.value = null
    }

    // ---------- 离线音频缓存 ----------

    fun hasOfflineAudio(episodeid: String): Boolean =
        downloadManager.getCachedFilePath(episodeid) != null

    /** 下载离线音频（会员能力；并发去重/进度/重试/签名过期重签/磁盘不足由管理器处理） */
    fun downloadAudio() {
        val ep = _uiState.value.episode ?: return
        viewModelScope.launch {
            when (val outcome = downloadManager.download(ep.episodeid, ep.title)) {
                is DownloadOutcome.Success -> _toast.value = "离线音频已缓存"
                is DownloadOutcome.Failure -> _toast.value = outcome.message
            }
        }
    }

    /** 移除本集离线音频缓存 */
    fun removeDownloadedAudio() {
        val epId = _uiState.value.episode?.episodeid ?: return
        if (downloadManager.remove(epId)) {
            _toast.value = "已移除离线缓存"
        }
    }

    // ---------- 播放与队列（离线缓存优先命中） ----------

    fun togglePlayback(intensive: Boolean = false) {
        val state = _uiState.value
        val episode = state.episode ?: return
        val localUri = downloadManager.getCachedFilePath(episode.episodeid)
            ?.let { Uri.fromFile(File(it)).toString() }
        val resolvedAudioUrl = localUri
            ?: state.audioUrl?.takeIf { it.isNotBlank() }
            ?: episode.audioUrl?.takeIf { !episode.isExclusive && it.isNotBlank() }
        if (resolvedAudioUrl.isNullOrBlank()) {
            _toast.value = "音频暂不可用，请稍后重试"
            return
        }
        if (playerState.value.currentEpisode?.episodeid == episode.episodeid) {
            if (intensive) playerController.setIntensiveMode(true)
            playerController.togglePlayPause()
        } else {
            val current = episode.copy(audioUrl = resolvedAudioUrl)
            val queue = listOf(current) + state.relatedEpisodes.mapNotNull { rel ->
                if (rel.episodeid == current.episodeid) return@mapNotNull null
                val cachedRel = downloadManager.getCachedFilePath(rel.episodeid)
                    ?.let { Uri.fromFile(File(it)).toString() }
                val relUrl = cachedRel ?: rel.audioUrl?.takeIf { !rel.isExclusive && it.isNotBlank() }
                if (relUrl.isNullOrBlank()) null else rel.copy(audioUrl = relUrl)
            }
            viewModelScope.launch {
                val token = tokenStore.getToken()
                val accountKey = PlaybackResumePolicy.accountKeyFromToken(token)
                val local = localProgressStore.read(accountKey, current.episodeid)
                val rawStartMs = PlaybackResumePolicy.resolveResumePositionMs(current, local)
                val startMs = if (token.isNullOrBlank()) {
                    rawStartMs.coerceAtMost(PlayerController.GUEST_PREVIEW_LIMIT_MS - 1000L).coerceAtLeast(0L)
                } else {
                    rawStartMs
                }
                playerController.play(
                    episode = current,
                    startPositionMs = startMs,
                    intensive = intensive,
                    queue = queue
                )
            }
        }
    }

    /**
     * 开始精听：离线缓存优先命中，否则用在线音频直链起播（含未登录游客公开剧集前 3 分钟试听，
     * 取消旧版游客点击仅弹静态字幕弹层的逻辑，对齐微信小程序）。
     */
    fun startIntensiveListening() {
        togglePlayback(intensive = true)
    }

    /** 将相关剧集加入当前播放列表（无在播时直接起播） */
    fun addRelatedToQueue(related: Episode) {
        val cachedUri = downloadManager.getCachedFilePath(related.episodeid)
            ?.let { Uri.fromFile(File(it)).toString() }
        val audio = cachedUri ?: related.audioUrl
        if (audio.isNullOrBlank()) {
            _toast.value = "该剧集暂无法直接加入队列，请进入详情播放"
            return
        }
        val playable = related.copy(audioUrl = audio)
        val currentId = playerState.value.currentEpisode?.episodeid
        if (currentId == null) {
            playerController.play(playable, startPositionMs = PlaybackResumePolicy.resolveResumePositionMs(playable))
            _toast.value = "已开始播放"
        } else {
            playerController.updateQueueTail(currentId, listOf(playable))
            _toast.value = "已加入播放列表"
        }
    }

    // ---------- 文稿：免费版式预览 vs 会员导出/打开 PDF ----------

    fun openTranscriptEntry() {
        val state = _uiState.value
        if (!state.isLoggedIn) {
            _toast.value = "请先登录后查看文稿"
            return
        }
        if (Permissions.isMember(state.userRole)) {
            _uiState.update { it.copy(isTranscriptMemberSheetOpen = true) }
        } else {
            openTranscriptPreview()
        }
    }

    fun openTranscriptPreview() {
        val epId = loadedEpisodeId ?: return
        _uiState.update {
            it.copy(
                isTranscriptPreviewOpen = true,
                isTranscriptPreviewLoading = true,
                transcriptPreviewError = null
            )
        }
        viewModelScope.launch {
            when (val res = contentRepository.getTranscriptPreview(epId)) {
                is Result.Success -> _uiState.update {
                    it.copy(
                        isTranscriptPreviewLoading = false,
                        transcriptPreview = res.data,
                        transcriptPreviewError = null
                    )
                }
                is Result.Error -> _uiState.update {
                    it.copy(isTranscriptPreviewLoading = false, transcriptPreviewError = res.message)
                }
                Result.NetworkError -> _uiState.update {
                    it.copy(isTranscriptPreviewLoading = false, transcriptPreviewError = "网络连接失败")
                }
            }
        }
    }

    fun exportTranscriptPdf(mode: PdfExportMode, format: String = "A5") {
        val epId = loadedEpisodeId ?: return
        if (_uiState.value.isExportingPdf) return
        _uiState.update { it.copy(isExportingPdf = true) }
        viewModelScope.launch {
            when (val res = contentRepository.downloadTranscriptPdf(epId, format)) {
                is Result.Success -> {
                    _uiState.update {
                        it.copy(isExportingPdf = false, isTranscriptMemberSheetOpen = false)
                    }
                    _pendingPdfExport.value = PendingPdfExport(res.data, mode)
                }
                is Result.Error -> {
                    _uiState.update { it.copy(isExportingPdf = false) }
                    if (res.code == 403) {
                        // 会员过期缝隙：自动降级到文稿预览弹层
                        _uiState.update { it.copy(isTranscriptMemberSheetOpen = false) }
                        _toast.value = "文稿 PDF 导出仅对会员开放"
                        openTranscriptPreview()
                    } else {
                        _toast.value = res.message
                    }
                }
                Result.NetworkError -> {
                    _uiState.update { it.copy(isExportingPdf = false) }
                    _toast.value = "网络连接失败，PDF 导出失败"
                }
            }
        }
    }

    fun setTranscriptOpen(open: Boolean) {
        _uiState.update {
            it.copy(
                isTranscriptOpen = open,
                isTranscriptPreviewOpen = if (open) false else it.isTranscriptPreviewOpen,
                isTranscriptMemberSheetOpen = if (open) false else it.isTranscriptMemberSheetOpen
            )
        }
    }

    fun setTranscriptPreviewOpen(open: Boolean) {
        _uiState.update { it.copy(isTranscriptPreviewOpen = open) }
    }

    fun setTranscriptMemberSheetOpen(open: Boolean) {
        _uiState.update { it.copy(isTranscriptMemberSheetOpen = open) }
    }

    fun seekToSubtitle(subtitle: Subtitle) {
        playerController.seekTo((subtitle.start * 1000).toLong())
    }

    // ---------- AI 精讲本集（探测缓存 → 生成/展开 → 过滤与测验 + 发音/原声朗读/词句收藏） ----------

    fun onDeepDiveHeaderClick() {
        val state = _uiState.value
        if (!state.isLoggedIn) {
            _toast.value = "AI 精讲仅对会员开放，请先登录"
            return
        }
        if (!Permissions.isMember(state.userRole)) {
            _uiState.update { it.copy(premiumModalSource = "episode_deep_dive") }
            return
        }
        if (state.deepDiveContent != null) {
            val nextOpen = !state.isDeepDiveOpen
            if (!nextOpen) deepDiveAudioPlayer.stop()
            _uiState.update { it.copy(isDeepDiveOpen = nextOpen) }
            return
        }
        loadDeepDive()
    }

    fun onCollapseDeepDive() {
        deepDiveAudioPlayer.stop()
        _uiState.update { it.copy(isDeepDiveOpen = false) }
    }

    fun onDeepDiveChipClick(chipKey: String) {
        val state = _uiState.value
        if (state.deepDiveContent == null) {
            onDeepDiveHeaderClick()
            return
        }
        deepDiveAudioPlayer.stop()
        val nextFilter = if (state.deepDiveFilter == chipKey) "all" else chipKey
        _uiState.update { it.copy(deepDiveFilter = nextFilter, isDeepDiveOpen = true) }
    }

    fun loadDeepDive() {
        val epId = loadedEpisodeId ?: return
        if (_uiState.value.isDeepDiveLoading) return
        _uiState.update {
            it.copy(isDeepDiveLoading = true, isDeepDiveGenerating = false, deepDiveError = null)
        }
        viewModelScope.launch {
            var cached = false
            when (val probe = contentRepository.probeEpisodeDeepDive(epId)) {
                is Result.Success -> cached = probe.data
                is Result.Error -> {
                    if (probe.code == 403) {
                        _uiState.update {
                            it.copy(
                                isDeepDiveLoading = false,
                                isDeepDiveGenerating = false,
                                deepDiveError = null,
                                premiumModalSource = "episode_deep_dive"
                            )
                        }
                        return@launch
                    }
                    // 探测失败不阻断，交由主接口统一返回错误口径
                }
                Result.NetworkError -> Unit
            }

            _uiState.update { it.copy(isDeepDiveGenerating = !cached) }

            when (val res = contentRepository.getEpisodeDeepDive(epId)) {
                is Result.Success -> {
                    wordLookup.preloadSavedWords()
                    sentenceCenter.launchEpisodeKeysSync(epId)
                    _uiState.update {
                        it.copy(
                            deepDiveContent = res.data.content,
                            isDeepDiveOpen = true,
                            isDeepDiveLoading = false,
                            isDeepDiveGenerating = false,
                            deepDiveError = null,
                            deepDiveFilter = "all",
                            deepDiveQuizAnswers = emptyMap()
                        )
                    }
                }
                is Result.Error -> {
                    val msg = when (res.code) {
                        403 -> "AI 精讲仅对会员开放，升级会员即可解锁"
                        422 -> "本集暂无字幕，无法生成 AI 精讲"
                        404 -> "未找到对应剧集"
                        503 -> "AI 服务暂时不可用，请稍后重试"
                        else -> res.message
                    }
                    _uiState.update {
                        it.copy(
                            isDeepDiveLoading = false,
                            isDeepDiveGenerating = false,
                            deepDiveError = if (res.code == 403) null else msg,
                            premiumModalSource = if (res.code == 403) "episode_deep_dive" else it.premiumModalSource
                        )
                    }
                    if (res.code != 403) _toast.value = msg
                }
                Result.NetworkError -> {
                    val msg = "网络连接失败，AI 精讲加载失败"
                    _uiState.update {
                        it.copy(
                            isDeepDiveLoading = false,
                            isDeepDiveGenerating = false,
                            deepDiveError = msg
                        )
                    }
                    _toast.value = msg
                }
            }
        }
    }

    fun pickDeepDiveQuizOption(questionIndex: Int, optionIndex: Int) {
        _uiState.update { state ->
            if (questionIndex in state.deepDiveQuizAnswers) state
            else state.copy(deepDiveQuizAnswers = state.deepDiveQuizAnswers + (questionIndex to optionIndex))
        }
    }

    fun onPronounceDeepDiveWord(key: String, word: String, accent: String) {
        deepDiveAudioPlayer.pronounce(key = key, word = word, accent = accent)
    }

    fun onPlayDeepDiveSentence(key: String, source: DeepDiveSentenceSource) {
        val epId = loadedEpisodeId ?: return
        val cached = downloadManager.getCachedFilePath(epId)
        val normalizedLocal = cached?.let { raw ->
            if (raw.startsWith("file://")) Uri.parse(raw).path ?: raw else raw
        }
        val audioSource = normalizedLocal
            ?: _uiState.value.audioUrl?.takeIf { it.isNotBlank() }
            ?: _uiState.value.episode?.audioUrl?.takeIf { it.isNotBlank() }
        if (audioSource.isNullOrBlank()) {
            _toast.value = "音频暂不可用，请稍后重试"
            return
        }
        deepDiveAudioPlayer.playOriginalClip(
            key = key,
            audioSource = audioSource,
            startTimeSec = source.startTime,
            endTimeSec = source.endTime
        )
    }

    fun stopDeepDiveAudio() {
        deepDiveAudioPlayer.stop()
    }

    fun onDeepDiveWordLookup(
        rawWord: String,
        contextEn: String,
        contextCn: String,
        timestampSec: Double,
        requireDefinition: Boolean
    ) {
        deepDiveAudioPlayer.stop()
        wordLookup.onWordClick(
            rawWord = rawWord,
            contextEn = contextEn,
            contextCn = contextCn,
            timestampSec = timestampSec,
            requireDefinition = requireDefinition
        )
    }

    fun onSaveWordFromSheet() {
        val epId = loadedEpisodeId ?: return
        wordLookup.saveCurrentWord(epId)
    }

    fun onCloseWordSheet() {
        wordLookup.closeWordSheet()
    }

    fun onToggleDeepDiveSentenceBookmark(
        enText: String,
        translation: String?,
        source: DeepDiveSentenceSource
    ) {
        val epId = loadedEpisodeId ?: return
        if (!_uiState.value.isLoggedIn) {
            _toast.value = "请先登录后再收藏句子"
            return
        }
        viewModelScope.launch {
            when (
                val res = sentenceCenter.toggleSave(
                    episodeid = epId,
                    subtitleId = source.subtitleId,
                    startTime = source.startTime,
                    endTime = source.endTime,
                    enText = enText,
                    zhText = translation,
                    matchByRange = source.subtitleId == null
                )
            ) {
                is Result.Success -> {
                    _toast.value = if (res.data) "已加入句子本" else "已取消收藏"
                }
                is Result.Error -> {
                    if (res.code == 403) {
                        openPremiumModal("sentence_quota")
                    } else {
                        _toast.value = res.message.ifBlank { "句子收藏失败，请重试" }
                    }
                }
                Result.NetworkError -> {
                    _toast.value = "网络错误，请重试"
                }
            }
        }
    }

    override fun onCleared() {
        deepDiveAudioPlayer.release()
        super.onCleared()
    }

    // ---------- 翻译（标题/简介共用一套逻辑） ----------

    private enum class TranslateTarget { TITLE, DESCRIPTION }

    fun translateTitle() = translateText(TranslateTarget.TITLE)

    fun translateDescription() = translateText(TranslateTarget.DESCRIPTION)

    private fun translateText(target: TranslateTarget) {
        val state = _uiState.value
        val text = when (target) {
            TranslateTarget.TITLE -> state.episode?.title ?: return
            TranslateTarget.DESCRIPTION -> state.episode?.description?.takeIf { it.isNotBlank() } ?: return
        }
        val (busy, current) = when (target) {
            TranslateTarget.TITLE -> state.isTranslatingTitle to state.translatedTitle
            TranslateTarget.DESCRIPTION -> state.isTranslatingDesc to state.translatedDesc
        }
        if (busy) return
        if (!current.isNullOrEmpty()) {
            _uiState.update {
                when (target) {
                    TranslateTarget.TITLE -> it.copy(translatedTitle = null)
                    TranslateTarget.DESCRIPTION -> it.copy(translatedDesc = null)
                }
            }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                when (target) {
                    TranslateTarget.TITLE -> it.copy(isTranslatingTitle = true)
                    TranslateTarget.DESCRIPTION -> it.copy(isTranslatingDesc = true)
                }
            }
            when (val result = contentRepository.translate(text)) {
                is Result.Success -> _uiState.update {
                    when (target) {
                        TranslateTarget.TITLE -> it.copy(translatedTitle = result.data)
                        TranslateTarget.DESCRIPTION -> it.copy(translatedDesc = result.data)
                    }
                }
                is Result.Error -> {
                    val wallSource = com.wxkzd.yuanlu.ui.components.PremiumModalScenarios.sourceFromQuotaError(
                        httpCode = result.code,
                        errorCode = result.errorCode,
                        message = result.message,
                        defaultOn403 = "dictionary_quota"
                    )
                    if (wallSource != null) openPremiumModal(wallSource) else _toast.value = result.message
                }
                Result.NetworkError -> _toast.value = "网络错误，请重试"
            }
            _uiState.update {
                when (target) {
                    TranslateTarget.TITLE -> it.copy(isTranslatingTitle = false)
                    TranslateTarget.DESCRIPTION -> it.copy(isTranslatingDesc = false)
                }
            }
        }
    }

    // ---------- 评论（发布 / 回复 / 点赞 / 删除 / 举报） ----------

    fun submitComment(content: String, parentId: Int? = null) {
        val episodeid = loadedEpisodeId ?: return
        if (content.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingComment = true) }
            when (val result = contentRepository.createComment(episodeid, content.trim(), parentId)) {
                is Result.Success -> {
                    val newComment = result.data.copy(replies = emptyList())
                    _uiState.update { state ->
                        val comments = if (parentId == null) {
                            listOf(newComment) + state.comments
                        } else {
                            state.comments.map { root ->
                                if (root.commentid == parentId) {
                                    root.copy(replies = root.replies + newComment)
                                } else {
                                    root.copy(replies = root.replies.map { reply ->
                                        if (reply.commentid == parentId) reply.copy(replies = reply.replies + newComment) else reply
                                    })
                                }
                            }
                        }
                        state.copy(comments = comments, isSubmittingComment = false)
                    }
                }
                is Result.Error -> {
                    _uiState.update { it.copy(isSubmittingComment = false) }
                    _toast.value = result.message
                }
                Result.NetworkError -> {
                    _uiState.update { it.copy(isSubmittingComment = false) }
                    _toast.value = "网络错误，请重试"
                }
            }
        }
    }

    /** 点赞：乐观更新，失败回滚 */
    fun toggleCommentLike(commentid: Int) {
        val snapshot = _uiState.value.comments
        _uiState.update { it.copy(comments = it.comments.map { c -> c.mapLike(commentid, optimistic = true) }) }
        viewModelScope.launch {
            when (val result = contentRepository.toggleCommentLike(commentid)) {
                is Result.Success -> _uiState.update { s ->
                    s.copy(comments = s.comments.map { c ->
                        c.mapLike(commentid, liked = result.data)
                    })
                }
                is Result.Error -> {
                    _uiState.update { it.copy(comments = snapshot) }
                    _toast.value = result.message
                }
                Result.NetworkError -> {
                    _uiState.update { it.copy(comments = snapshot) }
                    _toast.value = "网络错误，请重试"
                }
            }
        }
    }

    /** 删除评论（作者或管理员）：成功后从评论树移除，失败提示错误 */
    fun deleteComment(commentid: Int) {
        viewModelScope.launch {
            when (val res = contentRepository.deleteComment(commentid)) {
                is Result.Success -> {
                    _uiState.update { state ->
                        state.copy(comments = removeCommentFromTree(state.comments, commentid))
                    }
                    _toast.value = "评论已删除"
                }
                is Result.Error -> _toast.value = res.message
                Result.NetworkError -> _toast.value = "网络错误，删除评论失败"
            }
        }
    }

    /** 举报评论（公开可用）：携带目标页 URL、作者与时间，区分成功/失败反馈 */
    fun reportComment(comment: Comment) {
        val epId = loadedEpisodeId ?: return
        viewModelScope.launch {
            val claims = tokenStore.getSessionClaims()
            val reporter = claims.nickname?.takeIf { it.isNotBlank() }
                ?: claims.email?.takeIf { it.isNotBlank() }
                ?: "未登录游客"
            val nowIso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.format(Date())
            val result = contentRepository.reportComment(
                commentid = comment.commentid,
                commentText = comment.text,
                reporterName = reporter,
                reportTime = nowIso,
                commentAt = comment.commentAt ?: "",
                targetUrl = "https://www.wxkzd.com/episode/$epId",
                authorName = comment.nickname ?: "远路学友"
            )
            when (result) {
                is Result.Success -> _toast.value = result.data
                is Result.Error -> _toast.value = result.message
                Result.NetworkError -> _toast.value = "网络错误，提交举报失败"
            }
        }
    }
}

/** 递归从评论树删除指定 commentid（级联移出其子回复） */
internal fun removeCommentFromTree(comments: List<Comment>, targetId: Int): List<Comment> =
    comments.mapNotNull { c ->
        if (c.commentid == targetId) null
        else if (c.replies.isEmpty()) c
        else c.copy(replies = removeCommentFromTree(c.replies, targetId))
    }

/** 递归更新树中目标评论的点赞态（乐观翻转或以服务端结果为准） */
private fun Comment.mapLike(commentid: Int, liked: Boolean? = null, optimistic: Boolean = false): Comment {
    if (commentid == this.commentid) {
        return if (optimistic) {
            val newLiked = !isLiked
            copy(isLiked = newLiked, likesCount = likesCount + if (newLiked) 1 else -1)
        } else {
            val target = liked ?: isLiked
            copy(isLiked = target, likesCount = likesCount + if (target && !isLiked) 1 else if (!target && isLiked) -1 else 0)
        }
    }
    if (replies.isEmpty()) return this
    return copy(replies = replies.map { it.mapLike(commentid, liked, optimistic) })
}
