package com.wxkzd.yuanlu.feature.profile

import com.wxkzd.yuanlu.domain.model.LearningReportDay
import kotlin.math.ceil
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/** 学习报表趋势周期分段（默认 90 天「季」，对齐小程序 pages/profile/learning-report） */
enum class TrendRange(val label: String, val days: Int) {
    MONTH("月", 30),
    QUARTER("季", 90),
    YEAR("年", 365)
}

/** 近 7 天简报 2×2 卡片统计 */
data class BriefReportStats(
    val totalMins: Int = 0,
    val hours: Int = 0,
    val minsPart: Int = 0,
    val activeDays: Int = 0,
    val streakDays: Int = 0,
    val wordsLearned: Int = 0
)

/** 热力图单格（空占位格 date=null, level=-1） */
data class HeatmapCell(
    val date: String?,
    val minutes: Int,
    /** 0..4 强度档位；-1 表示周一对齐用的空占位格 */
    val level: Int
)

/** 热力图单列（1 周 = 7 行，周一..周日） */
data class HeatmapWeek(
    val monthLabel: String?,
    val cells: List<HeatmapCell>
)

data class HeatmapData(
    val weeks: List<HeatmapWeek> = emptyList(),
    val maxMinutes: Int = 1
)

/**
 * 学习报表纯计算逻辑（1:1 复刻小程序 utils/profile-core.js）：
 * 零 Android 依赖，供 ViewModel、Compose 渲染与 JVM 单测复用。
 */
object LearningReportCore {

    /** 从 days 最后 7 天计算简报 2×2 指标 */
    fun computeBriefStats(days: List<LearningReportDay>, streakDays: Int): BriefReportStats {
        val recent = days.takeLast(7)
        val totalMins = recent.sumOf { max(0, it.minutes) }
        val activeDays = recent.count { it.isActive }
        val words = recent.sumOf { max(0, it.wordsLearned) }
        return BriefReportStats(
            totalMins = totalMins,
            hours = totalMins / 60,
            minsPart = totalMins % 60,
            activeDays = activeDays,
            streakDays = max(0, streakDays),
            wordsLearned = words
        )
    }

    /** 趋势图按周期本地切片（30 / 90 / 365） */
    fun sliceTrendDays(days: List<LearningReportDay>, rangeDays: Int): List<LearningReportDay> =
        if (rangeDays <= 0) emptyList() else days.takeLast(rangeDays)

    /** 构建全年学习热力图：周一(0)..周日(6) 对齐，5 档相对强度（0..4）+ 月份列头 */
    fun buildHeatmapGrid(days: List<LearningReportDay>): HeatmapData {
        if (days.isEmpty()) return HeatmapData()
        val maxMins = max(1, days.maxOf { max(0, it.minutes) })

        val firstRow = mondayBasedDayOfWeek(days.first().date)
        val flatCells = ArrayList<HeatmapCell>(firstRow + days.size + 7)
        repeat(firstRow) {
            flatCells.add(HeatmapCell(date = null, minutes = 0, level = -1))
        }
        days.forEach { d ->
            val mins = max(0, d.minutes)
            flatCells.add(HeatmapCell(date = d.date, minutes = mins, level = heatmapLevel(mins, maxMins)))
        }
        val remainder = flatCells.size % 7
        if (remainder != 0) {
            repeat(7 - remainder) {
                flatCells.add(HeatmapCell(date = null, minutes = 0, level = -1))
            }
        }

        val weeks = ArrayList<HeatmapWeek>(flatCells.size / 7)
        var prevMonth: Int? = null
        var idx = 0
        while (idx < flatCells.size) {
            val col = flatCells.subList(idx, idx + 7)
            val firstReal = col.firstOrNull { it.date != null }
            val month = firstReal?.date?.let(::extractMonth)
            val monthLabel = if (month != null && month != prevMonth) {
                prevMonth = month
                "${month}月"
            } else {
                null
            }
            weeks.add(HeatmapWeek(monthLabel = monthLabel, cells = col))
            idx += 7
        }
        return HeatmapData(weeks = weeks, maxMinutes = maxMins)
    }

    /** 5 档强度（0..4），相对全年最高单日时长 */
    fun heatmapLevel(minutes: Int, maxMinutes: Int): Int {
        if (minutes <= 0) return 0
        val ratio = minutes.toDouble() / max(1, maxMinutes).toDouble()
        return when {
            ratio <= 0.25 -> 1
            ratio <= 0.50 -> 2
            ratio <= 0.75 -> 3
            else -> 4
        }
    }

    /**
     * 规则驱动的智能学习建议（零 LLM，按优先级取前 3 条，对齐 utils/profile-core.js）。
     */
    fun generateSmartSuggestions(
        days: List<LearningReportDay>,
        streakDays: Int,
        dailyGoalMins: Int
    ): List<String> {
        val brief = computeBriefStats(days, streakDays)
        val avgMins = (brief.totalMins / 7.0).roundToInt()
        val goal = if (dailyGoalMins > 0) dailyGoalMins else 20
        val out = mutableListOf<String>()

        if (streakDays >= 3) {
            out.add("连续打卡 $streakDays 天，节奏已经成型——保持“每天一集短播客”的惯性比时长更重要。")
        }
        if (avgMins in 1 until goal) {
            out.add("近 7 天日均 $avgMins 分钟，低于目标 $goal 分钟——通勤时打开自动连播，碎片时间就能补齐。")
        }
        if (brief.activeDays >= 5) {
            out.add("近 7 天学习 ${brief.activeDays} 天，稳定性很好——可以把每日目标上调 10% 挑战一下自己。")
        } else if (brief.activeDays in 1..2) {
            out.add("学习日还比较分散，试着固定一个时段（如睡前 15 分钟）培养触发习惯。")
        }
        if (brief.wordsLearned == 0) {
            out.add("近 7 天没有新收生词——精听时遇到生词点一下查词收藏，复习闭环从这里开始。")
        }
        if (out.isEmpty()) {
            out.add("继续保持，数据积累后这里会给出更具体的学习建议。")
        }
        return out.take(3)
    }

    /** 面积图 Y 轴友好上限（按 4 等分网格取整：[1,2,3,4,5] * decade * 4） */
    fun computeNiceYMax(maxVal: Int): Int {
        val raw = max(4, maxVal)
        val stepRaw = raw / 4.0
        val mag = 10.0.pow(kotlin.math.floor(log10(stepRaw)))
        val norm = stepRaw / mag
        val niceStep = when {
            norm <= 1.0 -> 1.0
            norm <= 2.0 -> 2.0
            norm <= 3.0 -> 3.0
            norm <= 4.0 -> 4.0
            norm <= 5.0 -> 5.0
            else -> 10.0
        } * mag
        return max(4, (niceStep * 4.0).roundToInt())
    }

    /** 趋势图 X 轴刻度步长（最多显示约 6 个标签，首尾必显） */
    fun xAxisLabelStride(count: Int): Int = if (count <= 7) 1 else max(1, ceil(count / 6.0).toInt())

    /** "2026-11-29" -> "11-29" */
    fun shortDateLabel(isoDate: String): String =
        if (isoDate.length >= 10) isoDate.substring(5, 10) else isoDate

    /** 解析 yyyy-MM-dd 的月份（1..12） */
    internal fun extractMonth(isoDate: String): Int? {
        val parts = isoDate.split('-')
        return if (parts.size >= 2) parts[1].toIntOrNull() else null
    }

    /**
     * Tomohiko Sakamoto 算法：将 "yyyy-MM-dd" 转为周一=0..周日=6（零 API 版本依赖）。
     */
    internal fun mondayBasedDayOfWeek(isoDate: String): Int {
        val parts = isoDate.split('-')
        if (parts.size < 3) return 0
        var y = parts[0].toIntOrNull() ?: return 0
        val m = parts[1].toIntOrNull() ?: return 0
        val d = parts[2].toIntOrNull() ?: return 0
        if (m !in 1..12 || d !in 1..31) return 0
        val t = intArrayOf(0, 3, 2, 5, 0, 3, 5, 1, 4, 6, 2, 4)
        if (m < 3) y -= 1
        // 0=Sunday, 1=Monday, ..., 6=Saturday
        val sundayBased = (y + y / 4 - y / 100 + y / 400 + t[m - 1] + d) % 7
        return (sundayBased + 6) % 7
    }
}
