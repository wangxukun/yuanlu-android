package com.wxkzd.yuanlu.feature.vocabulary

import com.wxkzd.yuanlu.core.auth.TokenStore
import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.domain.repository.ContentRepository
import com.wxkzd.yuanlu.ui.components.PremiumModalScenarios
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.net.URLEncoder

/**
 * 点词查词共享控制器（精听 / 语音评测 / AI 精讲三页共用，对齐 Web handleWordClick /
 * handleSaveVocabulary 全量口径）：
 * - 点词：清洗标点 → 打开弹层 → 查词典回填释义/音标/发音/词源；
 * - 登录用户预加载或懒加载已保存生词集合：驱动弹层与卡片收藏态；
 * - 保存生词：拼装 definition/speakUrl 调 /api/vocabulary/add，成功后回写本地缓存并自动关闭查词弹窗；
 * - 403 配额触墙（DICTIONARY_QUOTA_EXCEEDED / VOCABULARY_QUOTA_EXCEEDED /
 *   VOCABULARY_DAILY_QUOTA_EXCEEDED）统一通过 [onPremiumWall] 唤起微信小程序同款触墙弹窗。
 */
class WordLookupController(
    private val contentRepository: ContentRepository,
    private val tokenStore: TokenStore,
    private val scope: CoroutineScope,
    private val onToast: (String) -> Unit,
    private val onPremiumWall: ((source: String) -> Unit)? = null
) {

    private val _wordSheet = MutableStateFlow<WordSheetState?>(null)
    val wordSheet: StateFlow<WordSheetState?> = _wordSheet.asStateFlow()

    /** 已保存生词集合（归一化小写）；null = 尚未加载 */
    private val _savedWords = MutableStateFlow<Set<String>?>(null)
    val savedWords: StateFlow<Set<String>?> = _savedWords.asStateFlow()

    /** 主动预加载已保存生词集合（如展开 AI 精讲时，用于点亮难点词汇卡片书签态） */
    fun preloadSavedWords() {
        if (_savedWords.value != null) return
        scope.launch {
            if (tokenStore.getToken() == null) return@launch
            when (val result = contentRepository.getVocabularyWords()) {
                is Result.Success -> {
                    val normalized = result.data.map(::normalizeWordKey).toSet()
                    _savedWords.value = normalized
                    _wordSheet.update { sheet ->
                        if (sheet != null && !sheet.isSaved && normalized.contains(normalizeWordKey(sheet.word))) {
                            sheet.copy(isSaved = true)
                        } else {
                            sheet
                        }
                    }
                }
                else -> Unit
            }
        }
    }

    /** 点词查词：游客可查，保存需登录；requireDefinition=true 时需词典返回中文释义才允许保存 */
    fun onWordClick(
        rawWord: String,
        contextEn: String,
        contextCn: String,
        timestampSec: Double,
        requireDefinition: Boolean = false
    ) {
        val cleanWord = rawWord
            .replace(Regex("[.,!?;:\\\"()\\[\\]]"), "")
            .replace('’', '\'')
            .replace('‘', '\'')
            .trim()
        if (cleanWord.isEmpty()) return

        val key = normalizeWordKey(cleanWord)
        val alreadySaved = _savedWords.value?.contains(key) ?: false
        _wordSheet.value = WordSheetState(
            word = cleanWord,
            contextEn = contextEn,
            contextCn = contextCn,
            timestampSec = timestampSec.toInt(),
            isSaved = alreadySaved,
            requireDefinition = requireDefinition
        )
        scope.launch {
            when (val result = contentRepository.lookupWord(cleanWord)) {
                is Result.Success -> _wordSheet.update {
                    if (it?.word == cleanWord) it.copy(entry = result.data, isLoading = false) else it
                }
                is Result.Error -> {
                    val wallSource = PremiumModalScenarios.sourceFromQuotaError(
                        httpCode = result.code,
                        errorCode = result.errorCode,
                        message = result.message,
                        defaultOn403 = "dictionary_quota"
                    )
                    if (wallSource != null && onPremiumWall != null) {
                        _wordSheet.value = null
                        onPremiumWall.invoke(wallSource)
                    } else {
                        _wordSheet.update {
                            if (it?.word == cleanWord) it.copy(isLoading = false) else it
                        }
                        onToast(result.message)
                    }
                }
                Result.NetworkError -> {
                    _wordSheet.update {
                        if (it?.word == cleanWord) it.copy(isLoading = false) else it
                    }
                    onToast("网络错误，请重试")
                }
            }
        }
        preloadSavedWords()
    }

    fun closeWordSheet() {
        _wordSheet.value = null
    }

    /** 保存当前查词单词进生词本，收藏成功后全局自动关闭查词弹窗 */
    fun saveCurrentWord(episodeid: String) {
        val sheet = _wordSheet.value ?: return
        if (sheet.isLoading || sheet.isSaving || sheet.isSaved || !sheet.canSave) return
        val definition = sheet.entry?.definitions
            ?.joinToString("; ") { "[${it.pos}] ${it.meaningCn}" }
            .orEmpty()
        val key = normalizeWordKey(sheet.word)
        scope.launch {
            if (tokenStore.getToken() == null) {
                onToast("请先登录后再保存生词")
                return@launch
            }
            _wordSheet.update { it?.takeIf { s -> s.word == sheet.word }?.copy(isSaving = true) }
            val fallbackSpeak = runCatching {
                "https://dict.youdao.com/dictvoice?audio=${URLEncoder.encode(key, "UTF-8")}&type=2"
            }.getOrDefault("")
            val speakUrl = sheet.entry?.audioUs?.takeIf { it.isNotBlank() }
                ?: sheet.entry?.audioUk?.takeIf { it.isNotBlank() }
                ?: fallbackSpeak
            when (val result = contentRepository.addVocabulary(
                word = key,
                definition = definition,
                contextSentence = sheet.contextEn,
                translation = sheet.contextCn,
                episodeid = episodeid,
                timestampSec = sheet.timestampSec,
                speakUrl = speakUrl
            )) {
                is Result.Success -> {
                    _savedWords.value = (_savedWords.value ?: emptySet()) + key
                    _wordSheet.update { if (it?.word == sheet.word) null else it }
                    onToast("已加入生词本")
                }
                is Result.Error -> {
                    if (result.code == 400) {
                        _savedWords.value = (_savedWords.value ?: emptySet()) + key
                        _wordSheet.update { if (it?.word == sheet.word) null else it }
                        onToast("已在生词本中")
                        return@launch
                    }
                    _wordSheet.update { it?.takeIf { s -> s.word == sheet.word }?.copy(isSaving = false) }
                    val wallSource = PremiumModalScenarios.sourceFromQuotaError(
                        httpCode = result.code,
                        errorCode = result.errorCode,
                        message = result.message,
                        defaultOn403 = "vocabulary_total"
                    )
                    if (wallSource != null && onPremiumWall != null) {
                        onPremiumWall.invoke(wallSource)
                    } else {
                        onToast(result.message)
                    }
                }
                Result.NetworkError -> {
                    _wordSheet.update { it?.takeIf { s -> s.word == sheet.word }?.copy(isSaving = false) }
                    onToast("网络错误，请重试")
                }
            }
        }
    }

    companion object {
        fun normalizeWordKey(word: String): String =
            word.trim().lowercase().replace('’', '\'').replace('‘', '\'')
    }
}
