package com.wxkzd.yuanlu.feature.intensive

import com.wxkzd.yuanlu.domain.model.SubtitleWord
import java.util.Locale
import kotlin.math.floor

/**
 * 词级扫光位置结果（1:1 复刻 yuanlu-weapp/utils/intensive-core.js 的 computeWordSweep）。
 */
data class WordSweepState(
    val index: Int,
    val highlighted: Boolean
)

enum class WordVisualState {
    PAST,
    CURRENT,
    UNREAD
}

/**
 * 精听模式纯逻辑助手（1:1 复刻 yuanlu-weapp/utils/intensive-core.js 与 intensive.wxs）：
 * - 说话人前缀清理（[SPEAKER_2]: ）；
 * - 补零时间戳格式化（"06:08"）；
 * - 词级扫光三态计算（含词间半程过渡与读毕全已读态）；
 * - 跟随智能视口完全可见性判定（扣除底部迷你播放条遮挡带 + 4dp 容差）。
 */
object IntensiveCore {
    private val SPEAKER_TAG_REGEX = Regex("""\[SPEAKER_\d+\]:\s*""")

    fun stripSpeaker(zh: String?): String =
        zh.orEmpty().replace(SPEAKER_TAG_REGEX, "").trim()

    fun formatStartTime(seconds: Double): String {
        val safe = seconds.coerceAtLeast(0.0)
        val totalSeconds = floor(safe).toInt()
        val m = totalSeconds / 60
        val s = totalSeconds % 60
        return String.format(Locale.US, "%02d:%02d", m, s)
    }

    fun computeWordSweep(
        words: List<SubtitleWord>,
        positionSec: Double,
        start: Double,
        end: Double
    ): WordSweepState {
        if (words.isEmpty()) return WordSweepState(-1, false)
        if (positionSec < start) return WordSweepState(-1, false)
        if (positionSec >= end) return WordSweepState(words.size, false)

        for (i in words.indices) {
            if (positionSec >= words[i].start && positionSec <= words[i].end) {
                return WordSweepState(i, true)
            }
        }

        var prev = -1
        var next = words.size
        for (i in words.indices) {
            if (words[i].end < positionSec) prev = i
            if (words[i].start > positionSec && next == words.size) next = i
        }
        if (prev == -1) return WordSweepState(-1, false)
        if (next == words.size) return WordSweepState(words.size, false)

        val gap = words[next].start - words[prev].end
        val progress = if (gap > 0.0) {
            ((positionSec - words[prev].end) / gap).coerceIn(0.0, 1.0)
        } else {
            1.0
        }
        return if (progress < 0.5) {
            WordSweepState(prev, true)
        } else {
            WordSweepState(next, true)
        }
    }

    fun wordVisualState(
        isActivePlaying: Boolean,
        wordSweepEnabled: Boolean,
        wordIndex: Int,
        sweep: WordSweepState
    ): WordVisualState {
        if (!isActivePlaying || !wordSweepEnabled) return WordVisualState.UNREAD
        if (wordIndex == sweep.index && sweep.highlighted) return WordVisualState.CURRENT
        if (wordIndex < sweep.index || (wordIndex == sweep.index && !sweep.highlighted)) {
            return WordVisualState.PAST
        }
        return WordVisualState.UNREAD
    }

    /**
     * 跟随智能滚动判定（对齐小程序 _decideFollow）：
     * 当活动句完整处于 [viewportTopPx, effectiveViewportBottomPx] 之内（允许 tolerancePx 容差）时，
     * 返回 true 表示无需滚动，避免短句连播频繁跳动；否则返回 false 触发滚动对齐锚点。
     */
    fun isItemFullyVisibleInViewport(
        itemTopPx: Float,
        itemBottomPx: Float,
        viewportTopPx: Float,
        effectiveViewportBottomPx: Float,
        tolerancePx: Float
    ): Boolean {
        if (effectiveViewportBottomPx <= viewportTopPx) return false
        return itemTopPx >= viewportTopPx - tolerancePx &&
            itemBottomPx <= effectiveViewportBottomPx + tolerancePx
    }
}
