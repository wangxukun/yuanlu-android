package com.wxkzd.yuanlu.feature.sentence

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wxkzd.yuanlu.core.auth.TokenStore
import com.wxkzd.yuanlu.core.media.EpisodeDownloadManager
import com.wxkzd.yuanlu.core.media.PlayerController
import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.core.recorder.WavRecorder
import com.wxkzd.yuanlu.domain.model.EvalPhase
import com.wxkzd.yuanlu.domain.model.PracticeSettings
import com.wxkzd.yuanlu.domain.model.SavedSentence
import com.wxkzd.yuanlu.domain.model.SpeechEvalResult
import com.wxkzd.yuanlu.domain.model.Subtitle
import com.wxkzd.yuanlu.domain.repository.ContentRepository
import com.wxkzd.yuanlu.domain.repository.SpeechRepository
import com.wxkzd.yuanlu.feature.vocabulary.WordLookupController
import com.wxkzd.yuanlu.feature.vocabulary.WordSheetState
import com.wxkzd.yuanlu.feature.voice.PlaybackKind
import com.wxkzd.yuanlu.feature.voice.SpeechEvalUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

data class SentenceShadowingUiState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val sentences: List<SavedSentence> = emptyList(),
    val index: Int = 0,
    val isSentenceLoading: Boolean = false,
    val isBookmarked: Boolean = true,
    val isLooping: Boolean = false,
    val quotaLocked: Boolean = false,
    /** 会员触墙弹窗场景键（review_eval_quota / sentence_quota / vocabulary_total / vocabulary_daily / dictionary_quota） */
    val premiumModalSource: String? = null,
    /** 复用 SpeechEvalUiState 驱动 SpeechEvalCard（录音/结果/逐词诊断/扫光全复用） */
    val evalState: SpeechEvalUiState = SpeechEvalUiState(
        isLoading = false,
        settings = PracticeSettings(showTranslation = false)
    )
) {
    val currentSentence: SavedSentence? get() = sentences.getOrNull(index)
    val total: Int get() = sentences.size
    val progress: Float get() = if (total == 0) 0f else (index + 1).toFloat() / total.toFloat()
    val isLast: Boolean get() = total > 0 && index >= total - 1
}

/**
 * 句子本「影子跟读」ViewModel（严格复刻微信小程序 pages/review/shadowing/index.js）：
 * - 数据源为本人收藏句列表（/api/sentences/list），按 sentenceId 优先 / subtitleId 兜底定位；
 * - 切句按 episodeid 懒拉并缓存剧集字幕与签名音频（含离线命中兜底），注入词级时间戳；
 * - 评测走 scenario = "review" + 日池预检（/api/speech/quota?scenario=review）；
 * - 支持顶部 5 圆钮：AI 朗读 / 原声播放 / 慢速播放 / 收藏书签（联动 SentenceCenter）/ 单句循环。
 */
@HiltViewModel
class SentenceShadowingViewModel @Inject constructor(
    private val sentenceCenter: SentenceCenter,
    private val contentRepository: ContentRepository,
    private val speechRepository: SpeechRepository,
    private val downloadManager: EpisodeDownloadManager,
    private val playerController: PlayerController,
    private val tokenStore: TokenStore,
    @ApplicationContext private val appContext: Context
) : ViewModel() {

    private data class EpisodeSubtitleCache(
        val audioUrl: String?,
        val subtitles: List<Subtitle>
    )

    private val _uiState = MutableStateFlow(SentenceShadowingUiState())
    val uiState: StateFlow<SentenceShadowingUiState> = _uiState.asStateFlow()

    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()
    fun consumeToast() { _toast.value = null }

    private val _highlightPositionMs = MutableStateFlow<Long?>(null)
    val highlightPositionMs: StateFlow<Long?> = _highlightPositionMs.asStateFlow()

    private val wordLookup = WordLookupController(
        contentRepository = contentRepository,
        tokenStore = tokenStore,
        scope = viewModelScope,
        onToast = { _toast.value = it },
        onPremiumWall = ::openPremiumModal
    )
    val wordSheet: StateFlow<WordSheetState?> get() = wordLookup.wordSheet
    val savedWords: StateFlow<Set<String>?> get() = wordLookup.savedWords

    private val episodeSubCache = ConcurrentHashMap<String, EpisodeSubtitleCache>()
    private val resultCache = HashMap<Int, SpeechEvalResult>()

    private var recorder: WavRecorder? = null
    private var mediaPlayer: MediaPlayer? = null
    private var monitorJob: Job? = null
    private var loaded = false

    fun load(initialSentenceId: Int? = null, initialSubtitleId: Int? = null, force: Boolean = false) {
        if (loaded && !force) return
        loaded = true
        _uiState.update { it.copy(isLoading = true, error = null) }

        viewModelScope.launch {
            val sentences = when (val res = sentenceCenter.refreshList()) {
                is Result.Success -> res.data
                is Result.Error -> {
                    _uiState.update { it.copy(isLoading = false, error = res.message) }
                    return@launch
                }
                Result.NetworkError -> {
                    _uiState.update { it.copy(isLoading = false, error = "网络连接失败") }
                    return@launch
                }
            }
            if (sentences.isEmpty()) {
                _uiState.update { it.copy(isLoading = false, sentences = emptyList()) }
                return@launch
            }

            // 深链定位：sentenceId 优先 / subtitleId 兜底 / 未命中回落 0
            var targetIdx = -1
            if (initialSentenceId != null && initialSentenceId > 0) {
                targetIdx = sentences.indexOfFirst { it.id == initialSentenceId }
            }
            if (targetIdx < 0 && initialSubtitleId != null) {
                targetIdx = sentences.indexOfFirst { it.subtitleId == initialSubtitleId }
            }
            val startIndex = if (targetIdx >= 0) targetIdx else 0

            _uiState.update {
                it.copy(
                    isLoading = false,
                    error = null,
                    sentences = sentences,
                    index = startIndex
                )
            }
            applyCurrentSentence()
            launch { preflightQuota() }
        }
    }

    fun refreshQuotaOnResume() {
        viewModelScope.launch { preflightQuota() }
    }

    fun prevSentence() {
        val state = _uiState.value
        if (state.index <= 0 || state.evalState.phase == EvalPhase.EVALUATING) return
        stopPlayback()
        cancelRecordingIfAny()
        _uiState.update { it.copy(index = it.index - 1) }
        viewModelScope.launch { applyCurrentSentence() }
    }

    fun nextSentence(): Boolean {
        val state = _uiState.value
        if (state.evalState.phase == EvalPhase.EVALUATING) return false
        stopPlayback()
        cancelRecordingIfAny()
        if (state.isLast) return true
        _uiState.update { it.copy(index = it.index + 1) }
        viewModelScope.launch { applyCurrentSentence() }
        return false
    }

    fun toggleLoop() {
        _uiState.update { it.copy(isLooping = !it.isLooping) }
    }

    fun openPremiumModal(source: String) {
        _uiState.update { it.copy(premiumModalSource = source) }
    }

    fun dismissPremiumModal() {
        _uiState.update { it.copy(premiumModalSource = null) }
    }

    fun toggleBookmark() {
        val sentence = _uiState.value.currentSentence ?: return
        viewModelScope.launch {
            when (
                val res = sentenceCenter.toggleSave(
                    episodeid = sentence.episodeid,
                    subtitleId = sentence.subtitleId,
                    startTime = sentence.startTime,
                    endTime = sentence.endTime,
                    enText = sentence.enText,
                    zhText = sentence.zhText
                )
            ) {
                is Result.Success -> {
                    _uiState.update { it.copy(isBookmarked = res.data) }
                    _toast.value = if (res.data) "已收藏该句子" else "已取消收藏"
                }
                is Result.Error -> {
                    val wallSource = com.wxkzd.yuanlu.ui.components.PremiumModalScenarios.sourceFromQuotaError(
                        httpCode = res.code,
                        errorCode = res.errorCode,
                        message = res.message,
                        defaultOn403 = "sentence_quota"
                    )
                    if (wallSource != null) openPremiumModal(wallSource) else _toast.value = res.message
                }
                Result.NetworkError -> _toast.value = "网络错误，请重试"
            }
        }
    }

    // ---------- 音频播放（AI 朗读 / 原声 / 慢速 / 录音回放 / 词级对比） ----------

    fun toggleAiReading() {
        val state = _uiState.value.evalState
        val sub = state.current ?: return
        if (state.playing == PlaybackKind.AI) {
            stopPlayback()
            return
        }
        stopPlayback()
        pauseMainPlayerIfNeeded()
        updateEvalState { it.copy(playing = PlaybackKind.AI) }
        viewModelScope.launch {
            when (val res = contentRepository.fetchTtsAudioUrl(sub.textEn)) {
                is Result.Success -> playStream(res.data, PlaybackKind.AI, rate = 1f, startMs = 0, endMs = 0, loopEnabled = false)
                is Result.Error -> {
                    updateEvalState { it.copy(playing = PlaybackKind.NONE) }
                    val wallSource = com.wxkzd.yuanlu.ui.components.PremiumModalScenarios.sourceFromQuotaError(
                        httpCode = res.code,
                        errorCode = res.errorCode,
                        message = res.message,
                        defaultOn403 = "dictionary_quota"
                    )
                    if (wallSource != null) openPremiumModal(wallSource) else _toast.value = res.message
                }
                Result.NetworkError -> {
                    updateEvalState { it.copy(playing = PlaybackKind.NONE) }
                    _toast.value = "AI 朗读音频获取失败"
                }
            }
        }
    }

    fun playOriginal(rate: Float) {
        val kind = if (rate < 0.9f) PlaybackKind.SLOW else PlaybackKind.ORIGINAL
        val eval = _uiState.value.evalState
        val sub = eval.current ?: return
        if (eval.playing == kind) {
            stopPlayback()
            return
        }
        val sentence = _uiState.value.currentSentence
        val source = sentence?.let { downloadManager.getCachedFilePath(it.episodeid) }
            ?: eval.audioUrl?.takeIf { it.isNotBlank() }
        if (source.isNullOrBlank()) {
            _toast.value = "暂无原声音频"
            return
        }
        stopPlayback()
        pauseMainPlayerIfNeeded()
        val startMs = (sub.start * 1000).toInt().coerceAtLeast(0)
        val endMs = (sub.end * 1000).toInt().coerceAtLeast(startMs + 500)
        playStream(source, kind, rate = rate, startMs = startMs, endMs = endMs, loopEnabled = true)
    }

    fun playUserAudio() {
        val eval = _uiState.value.evalState
        if (eval.playing == PlaybackKind.USER) {
            stopPlayback()
            return
        }
        val path = eval.result?.userAudioPath ?: return
        stopPlayback()
        pauseMainPlayerIfNeeded()
        playStream(path, PlaybackKind.USER, rate = 1f, startMs = 0, endMs = 0, loopEnabled = false)
    }

    fun selectWord(index: Int?) {
        updateEvalState { it.copy(selectedWordIndex = if (it.selectedWordIndex == index) null else index) }
    }

    fun playDictVoice(word: String, isUk: Boolean) {
        val kind = if (isUk) PlaybackKind.WORD_UK else PlaybackKind.WORD_US
        if (_uiState.value.evalState.playing == kind) {
            stopPlayback()
            return
        }
        val type = if (isUk) 1 else 2
        val url = "https://dict.youdao.com/dictvoice?audio=${java.net.URLEncoder.encode(word, "UTF-8")}&type=$type"
        stopPlayback()
        pauseMainPlayerIfNeeded()
        playStream(url, kind, rate = 1f, startMs = 0, endMs = 0, loopEnabled = false)
    }

    fun playWordOriginal(word: String) {
        val eval = _uiState.value.evalState
        if (eval.playing == PlaybackKind.WORD_ORIGINAL) {
            stopPlayback()
            return
        }
        val sub = eval.current ?: return
        val source = _uiState.value.currentSentence?.let { downloadManager.getCachedFilePath(it.episodeid) }
            ?: eval.audioUrl
        if (source.isNullOrBlank()) return
        val clean = word.trim { !it.isLetter() && it != '\'' }.lowercase()
        val matched = sub.words.orEmpty().firstOrNull {
            it.word.trim { c -> !c.isLetter() && c != '\'' }.lowercase() == clean
        } ?: return
        stopPlayback()
        pauseMainPlayerIfNeeded()
        val sMs = (matched.start * 1000).toInt().coerceAtLeast(0)
        val eMs = (matched.end * 1000).toInt().coerceAtLeast(sMs + 250)
        playStream(source, PlaybackKind.WORD_ORIGINAL, rate = 1f, startMs = sMs, endMs = eMs, loopEnabled = false)
    }

    fun playWordMe(wordIndex: Int) {
        val eval = _uiState.value.evalState
        if (eval.playing == PlaybackKind.WORD_ME) {
            stopPlayback()
            return
        }
        val path = eval.result?.userAudioPath ?: return
        val w = eval.result.words.getOrNull(wordIndex) ?: return
        val wStart = w.start ?: return
        val wEnd = w.end ?: return
        stopPlayback()
        pauseMainPlayerIfNeeded()
        val sMs = (wStart * 1000).toInt().coerceAtLeast(0)
        val eMs = (wEnd * 1000).toInt().coerceAtLeast(sMs + 200)
        playStream(
            source = path,
            kind = PlaybackKind.WORD_ME,
            rate = 1f,
            startMs = sMs,
            endMs = eMs,
            loopEnabled = false
        )
    }

    // ---------- 录音与跟读评测（scenario = review） ----------

    fun startRecording() {
        val state = _uiState.value
        if (state.quotaLocked) {
            _toast.value = "今日免费评测次数已用完，升级会员解锁无限次评测"
            return
        }
        if (state.evalState.phase != EvalPhase.IDLE && state.evalState.phase != EvalPhase.RESULT) return
        stopPlayback()
        pauseMainPlayerIfNeeded()

        val rec = WavRecorder { amp ->
            updateEvalState { eval ->
                val next = (eval.amplitudes + amp).takeLast(32)
                eval.copy(amplitudes = next)
            }
        }
        if (!rec.start()) {
            _toast.value = "录音启动失败，请检查麦克风权限"
            return
        }
        recorder = rec
        updateEvalState {
            it.copy(
                phase = EvalPhase.RECORDING,
                result = null,
                selectedWordIndex = null,
                amplitudes = emptyList()
            )
        }
    }

    fun stopAndEvaluate() {
        val rec = recorder ?: return
        recorder = null
        val sentence = _uiState.value.currentSentence ?: return
        val sub = _uiState.value.evalState.current ?: return

        updateEvalState { it.copy(phase = EvalPhase.EVALUATING) }

        viewModelScope.launch {
            val wavBytes = withContext(Dispatchers.IO) { rec.stop() }
            if (wavBytes == null || wavBytes.size < 2000) {
                updateEvalState { it.copy(phase = EvalPhase.IDLE, amplitudes = emptyList()) }
                _toast.value = "录音时间太短，请再试一次"
                return@launch
            }

            val savedFile = withContext(Dispatchers.IO) {
                val file = File(appContext.cacheDir, "shadow_${sentence.id}_${System.currentTimeMillis()}.wav")
                file.writeBytes(wavBytes)
                file
            }

            when (
                val res = speechRepository.evaluateWithScenario(
                    episodeId = sentence.episodeid,
                    subtitleId = sub.id,
                    targetText = sub.textEn,
                    wavBytes = wavBytes,
                    scenario = "review"
                )
            ) {
                is Result.Success -> {
                    val enriched = res.data.copy(userAudioPath = savedFile.absolutePath)
                    resultCache[sentence.id] = enriched
                    updateEvalState {
                        it.copy(
                            phase = EvalPhase.RESULT,
                            result = enriched,
                            selectedWordIndex = null
                        )
                    }
                    launch { preflightQuota() }
                }
                is Result.Error -> {
                    if (res.code == 403) {
                        _uiState.update { it.copy(quotaLocked = true) }
                    }
                    updateEvalState { it.copy(phase = EvalPhase.IDLE) }
                    _toast.value = res.message
                }
                Result.NetworkError -> {
                    updateEvalState { it.copy(phase = EvalPhase.IDLE) }
                    _toast.value = "网络连接失败，评测未能提交"
                }
            }
        }
    }

    fun retryRecording() {
        stopPlayback()
        updateEvalState {
            it.copy(phase = EvalPhase.IDLE, result = null, selectedWordIndex = null, amplitudes = emptyList())
        }
    }

    // ---------- 点词查词 ----------

    fun onWordClick(word: String, timestampSec: Double) {
        val sub = _uiState.value.evalState.current ?: return
        wordLookup.onWordClick(
            rawWord = word,
            contextEn = sub.textEn,
            contextCn = sub.textCn.orEmpty(),
            timestampSec = timestampSec
        )
    }

    fun saveCurrentWord() {
        val epId = _uiState.value.currentSentence?.episodeid.orEmpty()
        wordLookup.saveCurrentWord(epId)
    }

    fun closeWordSheet() = wordLookup.closeWordSheet()

    fun stopPlayback() {
        monitorJob?.cancel()
        monitorJob = null
        _highlightPositionMs.value = null
        val current = mediaPlayer
        mediaPlayer = null
        if (current != null) {
            runCatching { if (current.isPlaying) current.stop() }
            runCatching { current.release() }
        }
        updateEvalState { it.copy(playing = PlaybackKind.NONE) }
    }

    override fun onCleared() {
        stopPlayback()
        cancelRecordingIfAny()
        super.onCleared()
    }

    private suspend fun applyCurrentSentence() {
        val sentence = _uiState.value.currentSentence ?: return
        _uiState.update {
            it.copy(
                isSentenceLoading = true,
                isBookmarked = sentenceCenter.isSaved(sentence.episodeid, sentence.subtitleId) ||
                    sentenceCenter.sentences.value.any { s -> s.id == sentence.id }
            )
        }

        val cachedSub = loadEpisodeSubtitles(sentence.episodeid)
        val subs = cachedSub?.subtitles.orEmpty()
        val matched = sentence.subtitleId?.let { sid -> subs.firstOrNull { it.id == sid } }
        val (resolvedStartMs, resolvedEndMs) = SentenceClipPlayer.resolveSentenceWindow(sentence, subs)
        val subtitle = Subtitle(
            id = matched?.id ?: (sentence.subtitleId ?: sentence.id),
            textEn = matched?.textEn?.takeIf { it.isNotBlank() } ?: sentence.enText,
            textCn = matched?.textCn?.takeIf { it.isNotBlank() } ?: sentence.zhText,
            start = matched?.start ?: (resolvedStartMs / 1000.0),
            end = matched?.end?.takeIf { it > (matched.start) } ?: (resolvedEndMs / 1000.0),
            speaker = matched?.speaker,
            words = matched?.words
        )
        val cachedResult = resultCache[sentence.id]

        _uiState.update { state ->
            state.copy(
                isSentenceLoading = false,
                evalState = SpeechEvalUiState(
                    isLoading = false,
                    audioUrl = cachedSub?.audioUrl,
                    subtitles = listOf(subtitle),
                    index = 0,
                    phase = if (cachedResult != null) EvalPhase.RESULT else EvalPhase.IDLE,
                    result = cachedResult,
                    settings = PracticeSettings(showTranslation = false),
                    episodeTitle = sentence.episodeTitle
                )
            )
        }
    }

    private suspend fun loadEpisodeSubtitles(episodeid: String): EpisodeSubtitleCache? {
        if (episodeid.isBlank()) return null
        episodeSubCache[episodeid]?.let { return it }
        return when (val res = contentRepository.getSubtitles(episodeid)) {
            is Result.Success -> {
                var audioUrl = res.data.audioUrl?.takeIf { it.isNotBlank() }
                if (audioUrl == null) {
                    val epRes = contentRepository.getEpisode(episodeid)
                    if (epRes is Result.Success) {
                        audioUrl = epRes.data.audioUrl?.takeIf { it.isNotBlank() }
                    }
                }
                val entry = EpisodeSubtitleCache(audioUrl = audioUrl, subtitles = res.data.subtitles)
                episodeSubCache[episodeid] = entry
                entry
            }
            else -> null
        }
    }

    private suspend fun preflightQuota() {
        when (val res = speechRepository.isSpeechQuotaExhausted("review")) {
            is Result.Success -> _uiState.update { it.copy(quotaLocked = res.data) }
            else -> Unit
        }
    }

    private fun playStream(
        source: String,
        kind: PlaybackKind,
        rate: Float,
        startMs: Int,
        endMs: Int,
        loopEnabled: Boolean
    ) {
        updateEvalState { it.copy(playing = kind) }
        monitorJob = viewModelScope.launch {
            try {
                val player = withContext(Dispatchers.IO) {
                    MediaPlayer().apply {
                        setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build()
                        )
                        setDataSource(source)
                        prepare()
                    }
                }
                if (!isActive) {
                    runCatching { player.release() }
                    return@launch
                }
                mediaPlayer = player
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && rate != 1f) {
                    runCatching { player.playbackParams = PlaybackParams().setSpeed(rate) }
                }
                var seekCompleted = startMs <= 0
                player.setOnSeekCompleteListener { mp ->
                    seekCompleted = true
                    if (mediaPlayer === mp && !runCatching { mp.isPlaying }.getOrDefault(false)) {
                        runCatching { mp.start() }
                    }
                }
                if (startMs > 0) {
                    runCatching { player.seekTo(startMs) }
                }
                player.setOnCompletionListener {
                    if (mediaPlayer === player) {
                        if (loopEnabled && _uiState.value.isLooping) {
                            runCatching {
                                seekCompleted = startMs <= 0
                                player.seekTo(startMs)
                                player.start()
                            }.onFailure { stopPlayback() }
                        } else {
                            stopPlayback()
                        }
                    }
                }
                player.start()

                val trackHighlight = kind == PlaybackKind.ORIGINAL || kind == PlaybackKind.SLOW
                if (endMs > startMs || trackHighlight) {
                    val startedAt = android.os.SystemClock.elapsedRealtime()
                    var lastActiveAt = startedAt
                    var loopGuardUntil = startedAt + 350L
                    while (isActive && mediaPlayer === player) {
                        delay(50)
                        val now = android.os.SystemClock.elapsedRealtime()
                        val playing = runCatching { player.isPlaying }.getOrDefault(false)
                        if (playing || (!seekCompleted && now - startedAt < 3500L)) {
                            lastActiveAt = now
                        } else if (now - lastActiveAt > 6000L) {
                            break
                        }
                        if (!playing) continue
                        val pos = runCatching { player.currentPosition }.getOrDefault(startMs)
                        if (trackHighlight) {
                            _highlightPositionMs.value = pos.toLong()
                        }
                        val seekReady = seekCompleted || now - startedAt >= 1200L
                        if (endMs > startMs && seekReady && now >= loopGuardUntil && pos >= endMs) {
                            if (loopEnabled && _uiState.value.isLooping) {
                                loopGuardUntil = now + 600L
                                lastActiveAt = now
                                seekCompleted = startMs <= 0
                                runCatching {
                                    player.seekTo(startMs)
                                    if (!player.isPlaying) player.start()
                                }
                            } else {
                                break
                            }
                        }
                    }
                    if (mediaPlayer === player) stopPlayback()
                }
            } catch (_: Exception) {
                stopPlayback()
                _toast.value = "音频播放失败，请稍后重试"
            }
        }
    }

    private fun pauseMainPlayerIfNeeded() {
        if (playerController.playerState.value.isPlaying) {
            playerController.togglePlayPause()
        }
    }

    private fun cancelRecordingIfAny() {
        recorder?.let { rec ->
            recorder = null
            runCatching { rec.stop() }
        }
    }

    private fun updateEvalState(transform: (SpeechEvalUiState) -> SpeechEvalUiState) {
        _uiState.update { it.copy(evalState = transform(it.evalState)) }
    }
}
