package com.wxkzd.yuanlu.feature.sentence

import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.domain.model.SavedSentence
import com.wxkzd.yuanlu.domain.model.SentenceReviewOutcome
import com.wxkzd.yuanlu.domain.repository.ContentRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 句子收藏与复习全局状态中心（与 FavoriteCenter 同款单例模式）：
 * - 精听页（IntensiveListening）与语音评测页（SpeechEval）共享同一收藏书签源；
 * - 句子本（SentenceNotebook）与刷句卡流（SentenceDeck）实时镜像所有新增/编辑/删除/打卡变更；
 * - 收藏切换、删除与四档打卡均执行乐观更新，并在网络/业务失败时完整回滚并广播提示。
 */
@Singleton
class SentenceCenter internal constructor(
    private val repository: ContentRepository,
    private val scope: CoroutineScope
) {
    @Inject
    constructor(repository: ContentRepository) : this(
        repository = repository,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    )

    companion object {
        /** 跨字幕区间引文的唯一键（subtitleId == null 时对齐 Web rangeKey 语义） */
        fun rangeKey(startTime: Double, endTime: Double, enText: String): String {
            val s = kotlin.math.round(startTime * 1000.0).toLong()
            val e = kotlin.math.round(endTime * 1000.0).toLong()
            return "$s|$e|${enText.trim()}"
        }
    }

    data class BookmarkKey(val episodeid: String, val subtitleId: Int)
    data class RangeBookmarkKey(val episodeid: String, val rangeKey: String)

    /** 剧集维度的已收藏字幕 ID 集合（episodeid -> Set<subtitleId>） */
    private val _savedSubtitleIdsByEpisode = MutableStateFlow<Map<String, Set<Int>>>(emptyMap())
    val savedSubtitleIdsByEpisode: StateFlow<Map<String, Set<Int>>> = _savedSubtitleIdsByEpisode.asStateFlow()

    /** 剧集维度的跨字幕区间收藏键集合（episodeid -> Set<rangeKey>，供 AI 精讲引文使用） */
    private val _savedRangesByEpisode = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
    val savedRangesByEpisode: StateFlow<Map<String, Set<String>>> = _savedRangesByEpisode.asStateFlow()

    /** 在途的书签切换键，防连点并发乱序 */
    private val _pendingKeys = MutableStateFlow<Set<BookmarkKey>>(emptySet())
    val pendingKeys: StateFlow<Set<BookmarkKey>> = _pendingKeys.asStateFlow()

    /** 在途的跨字幕区间书签切换键 */
    private val _pendingRangeKeys = MutableStateFlow<Set<RangeBookmarkKey>>(emptySet())
    val pendingRangeKeys: StateFlow<Set<RangeBookmarkKey>> = _pendingRangeKeys.asStateFlow()

    /** 全量收藏句子列表（按服务端 createAt desc，跨句子本与刷句卡流共享） */
    private val _sentences = MutableStateFlow<List<SavedSentence>>(emptyList())
    val sentences: StateFlow<List<SavedSentence>> = _sentences.asStateFlow()

    /** 用户全部历史标签（供快捷打标签抽屉参考） */
    private val _allTags = MutableStateFlow<List<String>>(emptyList())
    val allTags: StateFlow<List<String>> = _allTags.asStateFlow()

    /** 最近一次收藏成功的句子（供精听/评测页弹出“添加标签/笔记”快捷入口） */
    private val _lastSavedSentence = MutableStateFlow<SavedSentence?>(null)
    val lastSavedSentence: StateFlow<SavedSentence?> = _lastSavedSentence.asStateFlow()

    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    fun isSaved(episodeid: String, subtitleId: Int?): Boolean {
        if (subtitleId == null) return false
        return subtitleId in (_savedSubtitleIdsByEpisode.value[episodeid] ?: emptySet())
    }

    fun findSentence(episodeid: String, subtitleId: Int?): SavedSentence? {
        if (subtitleId == null) return null
        return _sentences.value.firstOrNull { it.episodeid == episodeid && it.subtitleId == subtitleId }
    }

    fun consumeLastSavedSentence() {
        _lastSavedSentence.value = null
    }

    /** 登出或切换账号时清空内存态，避免跨账号污染 */
    fun clear() {
        _savedSubtitleIdsByEpisode.value = emptyMap()
        _savedRangesByEpisode.value = emptyMap()
        _pendingKeys.value = emptySet()
        _pendingRangeKeys.value = emptySet()
        _sentences.value = emptyList()
        _allTags.value = emptyList()
        _lastSavedSentence.value = null
    }

    /** 加载单集的句子书签状态（精听页/语音评测页/剧集精讲进入时调用） */
    suspend fun loadEpisodeKeys(episodeid: String): Result<Unit> {
        if (episodeid.isBlank()) return Result.Success(Unit)
        return when (val res = repository.getSentenceKeys(episodeid)) {
            is Result.Success -> {
                _savedSubtitleIdsByEpisode.update { it + (episodeid to res.data.subtitleIds) }
                _savedRangesByEpisode.update {
                    it + (episodeid to res.data.ranges.map { r -> rangeKey(r.startTime, r.endTime, r.enText) }.toSet())
                }
                if (res.data.allTags.isNotEmpty()) {
                    _allTags.value = res.data.allTags
                }
                Result.Success(Unit)
            }
            is Result.Error -> res
            Result.NetworkError -> Result.NetworkError
        }
    }

    /** 拉取全量收藏句子并同步各剧集书签索引 */
    suspend fun refreshList(): Result<List<SavedSentence>> {
        return when (val res = repository.getSavedSentences()) {
            is Result.Success -> {
                _sentences.value = res.data
                rebuildEpisodeIndexFromList(res.data)
                _allTags.value = SentenceCore.allTags(res.data)
                res
            }
            is Result.Error -> res
            Result.NetworkError -> Result.NetworkError
        }
    }

    /**
     * 切换句子收藏（精听页、语音评测页与 AI 精讲共用入口）：
     * 立即乐观翻转书签态；失败（网络异常/403 容量上限/服务端错误）完整回滚并发送提示。
     */
    suspend fun toggleSave(
        episodeid: String,
        subtitleId: Int?,
        startTime: Double,
        endTime: Double,
        enText: String,
        zhText: String?,
        matchByRange: Boolean = false
    ): Result<Boolean> {
        if (episodeid.isBlank() || enText.isBlank()) {
            return Result.Error(400, "缺少句子信息")
        }
        val key = subtitleId?.let { BookmarkKey(episodeid, it) }
        val rKeyStr = if (subtitleId == null && matchByRange) rangeKey(startTime, endTime, enText) else null
        val rKey = rKeyStr?.let { RangeBookmarkKey(episodeid, it) }
        if (key != null && key in _pendingKeys.value) {
            return Result.Success(isSaved(episodeid, subtitleId))
        }
        if (rKey != null && rKey in _pendingRangeKeys.value) {
            val savedNow = rKeyStr in (_savedRangesByEpisode.value[episodeid] ?: emptySet())
            return Result.Success(savedNow)
        }

        val prevEpisodeSet = _savedSubtitleIdsByEpisode.value[episodeid] ?: emptySet()
        val prevRangeSet = _savedRangesByEpisode.value[episodeid] ?: emptySet()
        val wasSaved = when {
            subtitleId != null -> subtitleId in prevEpisodeSet
            rKeyStr != null -> rKeyStr in prevRangeSet
            else -> false
        }
        val prevSentences = _sentences.value

        // 乐观更新
        if (key != null) {
            _pendingKeys.update { it + key }
            val optimisticSet = if (wasSaved) prevEpisodeSet - subtitleId else prevEpisodeSet + subtitleId
            _savedSubtitleIdsByEpisode.update { it + (episodeid to optimisticSet) }
            if (wasSaved) {
                _sentences.update { list -> list.filterNot { it.episodeid == episodeid && it.subtitleId == subtitleId } }
            }
        } else if (rKey != null) {
            _pendingRangeKeys.update { it + rKey }
            val optimisticRanges = if (wasSaved) prevRangeSet - rKeyStr else prevRangeSet + rKeyStr
            _savedRangesByEpisode.update { it + (episodeid to optimisticRanges) }
            if (wasSaved) {
                _sentences.update { list ->
                    list.filterNot {
                        it.episodeid == episodeid &&
                            it.subtitleId == null &&
                            rangeKey(it.startTime, it.endTime, it.enText) == rKeyStr
                    }
                }
            }
        }

        return try {
            when (
                val res = repository.toggleSentenceSave(
                    episodeid = episodeid,
                    subtitleId = subtitleId,
                    startTime = startTime,
                    endTime = endTime,
                    enText = enText,
                    zhText = zhText,
                    matchByRange = matchByRange
                )
            ) {
                is Result.Success -> {
                    val saved = res.data.saved
                    val sentence = res.data.sentence
                    if (subtitleId != null) {
                        _savedSubtitleIdsByEpisode.update { map ->
                            val cur = map[episodeid] ?: emptySet()
                            val next = if (saved) cur + subtitleId else cur - subtitleId
                            map + (episodeid to next)
                        }
                    } else if (rKeyStr != null) {
                        _savedRangesByEpisode.update { map ->
                            val cur = map[episodeid] ?: emptySet()
                            val next = if (saved) cur + rKeyStr else cur - rKeyStr
                            map + (episodeid to next)
                        }
                    }
                    if (saved && sentence != null) {
                        _sentences.update { list ->
                            listOf(sentence) + list.filterNot { it.id == sentence.id }
                        }
                        _lastSavedSentence.value = sentence
                    } else if (!saved && subtitleId != null) {
                        _sentences.update { list ->
                            list.filterNot { it.episodeid == episodeid && it.subtitleId == subtitleId }
                        }
                    } else if (!saved && rKeyStr != null) {
                        _sentences.update { list ->
                            list.filterNot {
                                it.episodeid == episodeid &&
                                    it.subtitleId == null &&
                                    rangeKey(it.startTime, it.endTime, it.enText) == rKeyStr
                            }
                        }
                    }
                    _revision.update { it + 1 }
                    _messages.tryEmit(if (saved) "已收藏该句子" else "已取消收藏")
                    Result.Success(saved)
                }
                is Result.Error -> {
                    // 完整回滚；403 容量上限由宿主 ViewModel 统一弹 sentence_quota 触墙弹窗，不再重复弹 Toast
                    _savedSubtitleIdsByEpisode.update { it + (episodeid to prevEpisodeSet) }
                    _savedRangesByEpisode.update { it + (episodeid to prevRangeSet) }
                    _sentences.value = prevSentences
                    if (res.code != 403) {
                        _messages.tryEmit(res.message.ifBlank { "收藏操作失败" })
                    }
                    res
                }
                Result.NetworkError -> {
                    _savedSubtitleIdsByEpisode.update { it + (episodeid to prevEpisodeSet) }
                    _savedRangesByEpisode.update { it + (episodeid to prevRangeSet) }
                    _sentences.value = prevSentences
                    _messages.tryEmit("网络错误，收藏操作已撤销")
                    Result.NetworkError
                }
            }
        } finally {
            if (key != null) {
                _pendingKeys.update { it - key }
            }
            if (rKey != null) {
                _pendingRangeKeys.update { it - rKey }
            }
        }
    }

    /** 更新句子标签与笔记，并同步更新本地列表与标签集 */
    suspend fun updateMeta(id: Int, tags: List<String>, note: String?): Result<SavedSentence> {
        val cleanTags = tags
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(SentenceCore.MAX_TAGS_PER_SENTENCE)
            .ifEmpty { listOf("地道表达") }
        val cleanNote = note?.trim()?.take(SentenceCore.MAX_NOTE_LENGTH)?.takeIf { it.isNotEmpty() }

        return when (val res = repository.updateSentenceMeta(id, cleanTags, cleanNote)) {
            is Result.Success -> {
                val updated = res.data
                _sentences.update { list ->
                    val exists = list.any { it.id == updated.id }
                    if (exists) {
                        list.map { if (it.id == updated.id) it.copy(tags = updated.tags, note = updated.note) else it }
                    } else {
                        listOf(updated) + list
                    }
                }
                _allTags.value = SentenceCore.allTags(_sentences.value)
                _revision.update { it + 1 }
                _messages.tryEmit("句子标签与笔记已保存")
                res
            }
            is Result.Error -> {
                _messages.tryEmit(res.message.ifBlank { "保存失败" })
                res
            }
            Result.NetworkError -> {
                _messages.tryEmit("网络错误，保存失败")
                Result.NetworkError
            }
        }
    }

    /** 删除收藏句子（乐观移除 + 失败完整回滚） */
    suspend fun deleteSentence(id: Int): Result<Unit> {
        val target = _sentences.value.firstOrNull { it.id == id }
        val prevSentences = _sentences.value
        val prevMap = _savedSubtitleIdsByEpisode.value
        val prevRangeMap = _savedRangesByEpisode.value

        _sentences.update { list -> list.filterNot { it.id == id } }
        if (target?.subtitleId != null) {
            _savedSubtitleIdsByEpisode.update { map ->
                val cur = map[target.episodeid] ?: emptySet()
                map + (target.episodeid to (cur - target.subtitleId))
            }
        } else if (target != null) {
            val rk = rangeKey(target.startTime, target.endTime, target.enText)
            _savedRangesByEpisode.update { map ->
                val cur = map[target.episodeid] ?: emptySet()
                map + (target.episodeid to (cur - rk))
            }
        }

        return when (val res = repository.deleteSentence(id)) {
            is Result.Success -> {
                _allTags.value = SentenceCore.allTags(_sentences.value)
                _revision.update { it + 1 }
                _messages.tryEmit("已从句子本移除")
                Result.Success(Unit)
            }
            is Result.Error -> {
                _sentences.value = prevSentences
                _savedSubtitleIdsByEpisode.value = prevMap
                _savedRangesByEpisode.value = prevRangeMap
                _messages.tryEmit(res.message.ifBlank { "删除失败" })
                res
            }
            Result.NetworkError -> {
                _sentences.value = prevSentences
                _savedSubtitleIdsByEpisode.value = prevMap
                _savedRangesByEpisode.value = prevRangeMap
                _messages.tryEmit("网络错误，删除已撤销")
                Result.NetworkError
            }
        }
    }

    /** 提交刷句四档 SRS 打卡（乐观更新 + 服务端权威覆写 + 失败回滚） */
    suspend fun submitReview(id: Int, quality: Int): Result<SentenceReviewOutcome> {
        val prevSentences = _sentences.value
        val target = prevSentences.firstOrNull { it.id == id }
        val optimistic = target?.let { SentenceCore.calculateNextReview(it.proficiency, quality) }
        if (optimistic != null) {
            patchSchedule(id, optimistic.proficiency, optimistic.nextReviewAtIso)
        }

        return when (val res = repository.submitSentenceReview(id, quality)) {
            is Result.Success -> {
                patchSchedule(
                    id = id,
                    proficiency = res.data.proficiency,
                    nextReviewAt = res.data.nextReviewAt ?: optimistic?.nextReviewAtIso
                )
                _revision.update { it + 1 }
                res
            }
            is Result.Error -> {
                _sentences.value = prevSentences
                _messages.tryEmit(res.message.ifBlank { "打卡失败" })
                res
            }
            Result.NetworkError -> {
                _sentences.value = prevSentences
                _messages.tryEmit("网络错误，打卡已回滚")
                Result.NetworkError
            }
        }
    }

    fun launchEpisodeKeysSync(episodeid: String) {
        scope.launch { loadEpisodeKeys(episodeid) }
    }

    private fun patchSchedule(id: Int, proficiency: Int, nextReviewAt: String?) {
        _sentences.update { list ->
            list.map { s ->
                if (s.id == id) s.copy(proficiency = proficiency, nextReviewAt = nextReviewAt) else s
            }
        }
    }

    private fun rebuildEpisodeIndexFromList(list: List<SavedSentence>) {
        val grouped = HashMap<String, MutableSet<Int>>()
        val groupedRanges = HashMap<String, MutableSet<String>>()
        for (item in list) {
            val subId = item.subtitleId
            if (subId != null) {
                grouped.getOrPut(item.episodeid) { LinkedHashSet() }.add(subId)
            } else {
                groupedRanges.getOrPut(item.episodeid) { LinkedHashSet() }
                    .add(rangeKey(item.startTime, item.endTime, item.enText))
            }
        }
        _savedSubtitleIdsByEpisode.update { existing ->
            val merged = existing.toMutableMap()
            merged.keys.forEach { epId -> merged[epId] = grouped[epId] ?: emptySet() }
            grouped.forEach { (epId, ids) -> merged[epId] = ids }
            merged
        }
        _savedRangesByEpisode.update { existing ->
            val merged = existing.toMutableMap()
            merged.keys.forEach { epId -> merged[epId] = groupedRanges[epId] ?: emptySet() }
            groupedRanges.forEach { (epId, keys) -> merged[epId] = keys }
            merged
        }
    }
}
