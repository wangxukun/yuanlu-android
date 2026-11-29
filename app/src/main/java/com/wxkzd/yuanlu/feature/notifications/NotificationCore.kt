package com.wxkzd.yuanlu.feature.notifications

import com.wxkzd.yuanlu.domain.model.NotificationItem
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToLong

/** 6 档通知类型筛选 Tab（顺序与文案锁定对齐小程序 utils/notification-core.js） */
enum class NotificationFilterTab(val typeKey: String, val label: String) {
    ALL("ALL", "全部"),
    COMMENT("COMMENT", "评论"),
    REPLY("REPLY", "回复"),
    LIKE("LIKE", "点赞"),
    SYSTEM("SYSTEM", "系统"),
    EPISODE_UPDATE("EPISODE_UPDATE", "更新")
}

sealed interface NotificationTarget {
    data object None : NotificationTarget
    data class Episode(val episodeId: String) : NotificationTarget
    data object LearningReport : NotificationTarget
}

/**
 * 通知模块纯业务逻辑（1:1 对齐小程序 utils/notification-core.js）：
 * 筛选、7 类型中文标签、targetUrl 路由解析、date-fns zh-CN 相对时间格式化。
 */
object NotificationCore {

    const val PAGE_SIZE = 20

    private val EPISODE_URL_REGEX = Regex("/episode/([A-Za-z0-9_-]+)")

    fun typeLabel(type: String): String = when (type) {
        "COMMENT" -> "评论"
        "LIKE" -> "点赞"
        "ACHIEVEMENT" -> "成就"
        "SYSTEM" -> "系统"
        "REPLY" -> "回复"
        "EPISODE_UPDATE" -> "更新"
        "STUDY" -> "学习"
        else -> "通知"
    }

    fun filterByTab(
        all: List<NotificationItem>,
        tab: NotificationFilterTab
    ): List<NotificationItem> =
        if (tab == NotificationFilterTab.ALL) all else all.filter { it.type == tab.typeKey }

    /** 解析通知 targetUrl：仅支持 /episode/{id}、/library/learning-report 与旧 /charts */
    fun resolveTarget(targetUrl: String?): NotificationTarget {
        val raw = targetUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return NotificationTarget.None
        val episodeMatch = EPISODE_URL_REGEX.find(raw)
        if (episodeMatch != null) {
            return NotificationTarget.Episode(episodeMatch.groupValues[1])
        }
        val cleanPath = raw.substringBefore('?').trimEnd('/')
        if (cleanPath == "/library/learning-report" || cleanPath == "/charts") {
            return NotificationTarget.LearningReport
        }
        return NotificationTarget.None
    }

    /** 未读角标文案（0 返回 null，>99 返回 "99+"） */
    fun formatUnreadBadge(count: Int): String? = when {
        count <= 0 -> null
        count > 99 -> "99+"
        else -> count.toString()
    }

    /**
     * 复刻 date-fns zh-CN `formatDistanceToNow({ addSuffix: true })` 口径。
     */
    fun formatDistanceZh(isoUtc: String?, nowMs: Long = System.currentTimeMillis()): String {
        val ts = isoUtc?.let(::parseIsoUtcMillis) ?: return ""
        val diffSec = (nowMs - ts) / 1000L
        if (diffSec < 0L) return ""
        val mins = (diffSec / 60.0).roundToLong()
        return when {
            mins == 0L -> "不到 1 分钟前"
            mins in 1L..44L -> "$mins 分钟前"
            mins in 45L..89L -> "大约 1 小时前"
            mins in 90L..1439L -> "大约 ${(mins / 60.0).roundToLong()} 小时前"
            mins in 1440L..2519L -> "1 天前"
            mins in 2520L..43199L -> "${(mins / 1440.0).roundToLong()} 天前"
            mins in 43200L..86399L -> "大约 ${(mins / 43200.0).roundToLong()} 个月前"
            else -> {
                val months = (mins / 43200.0).roundToLong()
                if (months < 12L) {
                    "$months 个月前"
                } else {
                    val years = months / 12L
                    val rem = months % 12L
                    when {
                        rem < 3L -> "大约 $years 年前"
                        rem < 9L -> "超过 $years 年前"
                        else -> "将近 ${years + 1} 年前"
                    }
                }
            }
        }
    }

    internal fun parseIsoUtcMillis(iso: String): Long? {
        val patterns = listOf("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", "yyyy-MM-dd'T'HH:mm:ss'Z'")
        for (pattern in patterns) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }.parse(iso)?.time
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }
}
