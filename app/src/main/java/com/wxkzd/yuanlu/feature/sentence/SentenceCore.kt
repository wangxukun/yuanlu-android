package com.wxkzd.yuanlu.feature.sentence

import com.wxkzd.yuanlu.domain.model.SavedSentence
import com.wxkzd.yuanlu.domain.model.VocabularyItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.max
import kotlin.math.min

/**
 * 句子本与间隔重复纯逻辑（逐行对齐小程序 utils/sentence-core.js 与 utils/srs.js，无 Android 依赖，便于单测）。
 */
object SentenceCore {

    const val FREE_SENTENCE_LIMIT = 30
    const val MAX_TAGS_PER_SENTENCE = 10
    const val MAX_TAG_LENGTH = 20
    const val MAX_NOTE_LENGTH = 2000

    /** 7 个快捷预设标签（与 Web/小程序 PRESET_SENTENCE_TAGS 完全一致） */
    val PRESET_SENTENCE_TAGS: List<String> = listOf(
        "地道表达",
        "长难句",
        "写作素材",
        "商务职场",
        "面试金句",
        "高频俚语",
        "发音重点"
    )

    // ---------- Leitner SRS 间隔重复算法（对齐 yuanlu/lib/srs.ts） ----------

    private val INTERVALS = intArrayOf(0, 1, 3, 7, 14, 30, 90)
    private const val DAY_MS = 24L * 3600L * 1000L

    object ReviewQuality {
        const val FORGOT = 0
        const val HARD = 1
        const val GOOD = 2
        const val EASY = 3
    }

    data class SrsNextReview(
        val proficiency: Int,
        val nextReviewAtIso: String,
        val daysAdded: Int
    )

    fun calculateNextReview(
        currentProficiency: Int,
        quality: Int,
        nowMs: Long = System.currentTimeMillis()
    ): SrsNextReview {
        val safeProf = max(0, currentProficiency)
        val (nextProf, daysAdded) = when (quality) {
            ReviewQuality.FORGOT -> 0 to 0
            ReviewQuality.HARD -> max(0, safeProf - 1) to 1
            else -> {
                val up = safeProf + 1
                val idx = min(up, INTERVALS.lastIndex)
                up to INTERVALS[idx]
            }
        }
        val targetMs = nowMs + daysAdded * DAY_MS
        return SrsNextReview(
            proficiency = nextProf,
            nextReviewAtIso = formatIsoUtc(targetMs),
            daysAdded = daysAdded
        )
    }

    fun getIntervalLabel(currentProficiency: Int, quality: Int): String {
        val days = calculateNextReview(currentProficiency, quality, nowMs = 0L).daysAdded
        return when {
            days <= 0 -> "今天"
            days == 1 -> "1天"
            else -> "${days}天"
        }
    }

    /** nextReviewAt 为空视为新句（立即到期），否则 <= nowMs 即到期 */
    fun isDue(nextReviewAtIso: String?, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (nextReviewAtIso.isNullOrBlank()) return true
        val parsed = parseIsoMillis(nextReviewAtIso) ?: return true
        return parsed <= nowMs
    }

    /** 到期复习卡组：过滤到期项 + nextReviewAt 升序（最早到期先复习） */
    fun buildDueDeck(
        sentences: List<SavedSentence>,
        nowMs: Long = System.currentTimeMillis()
    ): List<SavedSentence> = sentences
        .filter { isDue(it.nextReviewAt, nowMs) }
        .sortedBy { it.nextReviewAt.orEmpty() }

    // ---------- 联动词汇与生词高亮 ----------

    data class LinkedVocab(val word: String, val definition: String?)

    data class HighlightSegment(
        val text: String,
        val isHit: Boolean,
        val definition: String? = null
    )

    /** 生词本词汇 × 收藏句子的真实交集（\b 词边界、忽略大小写、小写去重） */
    fun filterLinkedVocabWords(
        vocabItems: List<VocabularyItem>,
        sentences: List<SavedSentence>
    ): List<LinkedVocab> {
        if (vocabItems.isEmpty() || sentences.isEmpty()) return emptyList()
        val seen = HashSet<String>()
        val result = mutableListOf<LinkedVocab>()
        for (item in vocabItems) {
            val word = item.word.trim()
            if (word.isEmpty()) continue
            val lower = word.lowercase(Locale.ROOT)
            if (!seen.add(lower)) continue
            val regex = Regex("\\b${Regex.escape(word)}\\b", RegexOption.IGNORE_CASE)
            if (sentences.any { regex.containsMatchIn(it.enText) }) {
                result += LinkedVocab(word = word, definition = item.definition)
            }
        }
        return result
    }

    /** 英文原句生词高亮分词（按词长降序匹配，避免短词截断长词） */
    fun buildHighlightSegments(
        text: String,
        linkedWords: List<LinkedVocab>
    ): List<HighlightSegment> {
        if (text.isEmpty()) return emptyList()
        val sorted = linkedWords
            .map { it.word.trim() to it.definition }
            .filter { it.first.isNotEmpty() }
            .sortedByDescending { it.first.length }
        if (sorted.isEmpty()) return listOf(HighlightSegment(text, isHit = false))

        val defMap = HashMap<String, String?>(sorted.size)
        for ((w, def) in sorted) {
            val k = w.lowercase(Locale.ROOT)
            if (!defMap.containsKey(k)) defMap[k] = def
        }

        val union = sorted.joinToString("|") { Regex.escape(it.first) }
        val regex = Regex("\\b(?:$union)\\b", RegexOption.IGNORE_CASE)
        val segments = mutableListOf<HighlightSegment>()
        var cursor = 0
        for (match in regex.findAll(text)) {
            if (match.range.first > cursor) {
                segments += HighlightSegment(text.substring(cursor, match.range.first), isHit = false)
            }
            val token = match.value
            segments += HighlightSegment(
                text = token,
                isHit = true,
                definition = defMap[token.lowercase(Locale.ROOT)]
            )
            cursor = match.range.last + 1
        }
        if (cursor < text.length) {
            segments += HighlightSegment(text.substring(cursor), isHit = false)
        }
        return segments
    }

    // ---------- 统计、标签云、剧集候选与四路筛选 ----------

    data class SentenceStats(
        val sentenceCount: Int = 0,
        val vocabCount: Int = 0,
        val tagCount: Int = 0,
        val dueCount: Int = 0
    )

    data class TagCount(val name: String, val count: Int)

    data class EpisodeFilterOption(val episodeid: String, val label: String)

    fun allTags(sentences: List<SavedSentence>): List<String> {
        val seen = LinkedHashSet<String>()
        for (s in sentences) {
            for (t in s.tags) {
                if (t.isNotBlank()) seen.add(t)
            }
        }
        return seen.toList()
    }

    fun tagCloud(sentences: List<SavedSentence>): List<TagCount> =
        allTags(sentences).map { tag ->
            TagCount(name = tag, count = sentences.count { tag in it.tags })
        }

    fun episodeOptions(sentences: List<SavedSentence>): List<EpisodeFilterOption> {
        val seen = LinkedHashMap<String, String>()
        for (s in sentences) {
            if (s.episodeid.isNotBlank() && !seen.containsKey(s.episodeid)) {
                seen[s.episodeid] = s.episodeTitle.ifBlank { s.episodeid }
            }
        }
        return seen.map { (id, label) -> EpisodeFilterOption(id, label) }
    }

    fun deriveStats(
        sentences: List<SavedSentence>,
        linkedWords: List<LinkedVocab>,
        nowMs: Long = System.currentTimeMillis()
    ): SentenceStats = SentenceStats(
        sentenceCount = sentences.size,
        vocabCount = linkedWords.size,
        tagCount = allTags(sentences).size,
        dueCount = sentences.count { isDue(it.nextReviewAt, nowMs) }
    )

    /** 筛选 + 四路搜索（enText / zhText / note / tags 小写包含） */
    fun filterSentences(
        sentences: List<SavedSentence>,
        query: String = "",
        episodeId: String? = null,
        tag: String? = null
    ): List<SavedSentence> {
        val q = query.trim().lowercase(Locale.ROOT)
        return sentences.filter { s ->
            if (!episodeId.isNullOrBlank() && episodeId != "ALL" && s.episodeid != episodeId) return@filter false
            if (!tag.isNullOrBlank() && tag != "ALL" && tag !in s.tags) return@filter false
            if (q.isNotEmpty()) {
                val hit = s.enText.lowercase(Locale.ROOT).contains(q) ||
                    s.zhText.orEmpty().lowercase(Locale.ROOT).contains(q) ||
                    s.note.orEmpty().lowercase(Locale.ROOT).contains(q) ||
                    s.tags.any { it.lowercase(Locale.ROOT).contains(q) }
                if (!hit) return@filter false
            }
            true
        }
    }

    fun quotaSummaryText(sentenceCount: Int, isMember: Boolean): String = when {
        isMember -> "PRO 无限收藏 · 已收 $sentenceCount 句"
        sentenceCount < FREE_SENTENCE_LIMIT ->
            "$sentenceCount/$FREE_SENTENCE_LIMIT · 还能收藏 ${FREE_SENTENCE_LIMIT - sentenceCount} 句"
        else -> "$sentenceCount/$FREE_SENTENCE_LIMIT · 已满（删除腾位或升级无限）"
    }

    private fun formatIsoUtc(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(millis))
    }

    internal fun parseIsoMillis(iso: String): Long? {
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX"
        )
        for (p in patterns) {
            runCatching {
                val sdf = SimpleDateFormat(p, Locale.US)
                sdf.timeZone = TimeZone.getTimeZone("UTC")
                sdf.parse(iso)?.time
            }.getOrNull()?.let { return it }
        }
        return null
    }
}
