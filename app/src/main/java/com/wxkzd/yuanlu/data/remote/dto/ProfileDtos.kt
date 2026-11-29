package com.wxkzd.yuanlu.data.remote.dto

import com.wxkzd.yuanlu.domain.model.AchievementItem
import com.wxkzd.yuanlu.domain.model.LearningReportData
import com.wxkzd.yuanlu.domain.model.LearningReportDay
import com.wxkzd.yuanlu.domain.model.ProfileStats
import com.wxkzd.yuanlu.domain.model.WeeklyActivityItem
import kotlinx.serialization.Serializable

// ---------- 个人中心（对齐 Web /auth/personal-center 的四个数据接口） ----------

/** GET api/user/stats/overview：裸对象（totalHours 后端 toFixed(1) 保留一位小数） */
@Serializable
data class ProfileStatsDto(
    val totalHours: Double = 0.0,
    val totalListeningSeconds: Long = 0L,
    val savedSentenceCount: Int = 0,
    val streakDays: Int = 0,
    val wordsLearned: Int = 0,
    val speechEvalCount: Int = 0,
    val speechHighScoreCount: Int = 0,
    val bestPronunciation: Int = 0
) {
    fun toDomain() = ProfileStats(
        totalHours = totalHours,
        totalListeningSeconds = totalListeningSeconds,
        savedSentenceCount = savedSentenceCount,
        streakDays = streakDays,
        wordsLearned = wordsLearned,
        speechEvalCount = speechEvalCount,
        speechHighScoreCount = speechHighScoreCount,
        bestPronunciation = bestPronunciation
    )
}

/** GET api/user/stats/learning-report：裸对象（免费近 7 天，PRO 近 365 天） */
@Serializable
data class LearningReportDayDto(
    val date: String = "",
    val minutes: Int = 0,
    val wordsLearned: Int = 0,
    val isActive: Boolean = false
) {
    fun toDomain() = LearningReportDay(
        date = date,
        minutes = minutes,
        wordsLearned = wordsLearned,
        isActive = isActive
    )
}

@Serializable
data class LearningReportResponseDto(
    val days: List<LearningReportDayDto> = emptyList(),
    val streakDays: Int = 0,
    val dailyGoalMins: Int = 20
) {
    fun toDomain() = LearningReportData(
        days = days.map { it.toDomain() },
        streakDays = streakDays,
        dailyGoalMins = dailyGoalMins
    )
}

/** GET api/user/stats/weekly-activity：信封 { weeklyActivity: [{ day, minutes }] } */
@Serializable
data class WeeklyActivityResponseDto(
    val weeklyActivity: List<WeeklyActivityItemDto> = emptyList()
)

@Serializable
data class WeeklyActivityItemDto(
    val day: String = "",
    val minutes: Int = 0
) {
    fun toDomain() = WeeklyActivityItem(day = day, minutes = minutes)
}

/** GET api/user/achievements：裸数组 */
@Serializable
data class AchievementItemDto(
    val key: String = "",
    val name: String = "",
    val description: String = "",
    val icon: String = "",
    val unlocked: Boolean = false,
    val unlockedAt: String? = null
) {
    fun toDomain() = AchievementItem(
        key = key,
        name = name,
        description = description,
        icon = icon,
        unlocked = unlocked,
        unlockedAt = unlockedAt
    )
}

/** PUT api/user/profile 的响应信封：data = 更新后的 user_profile 行（签名头像） */
@Serializable
data class ProfileUpdateResponseDto(
    val success: Boolean = false,
    val data: UserProfileDto? = null,
    val error: String? = null
)

// ---------- 每日学习时长心跳（对齐 Web GlobalAudio 批量上报） ----------

/** POST api/auth/update-activity 请求体：seconds = 增量收听秒数（服务端取整累加） */
@Serializable
data class UpdateActivityRequestDto(
    val seconds: Int
)

/** 裸 { ok: true } 响应 */
@Serializable
data class UpdateActivityResponseDto(
    val ok: Boolean = false
)

/** POST api/contact 联系我们/帮助与支持请求体（匿名可提交） */
@Serializable
data class ContactRequestDto(
    val email: String,
    val subject: String,
    val message: String
)

/** POST api/user/subscription/recover 爱发电订单自助找回请求体 */
@Serializable
data class RecoverSubscriptionRequestDto(
    val outTradeNo: String,
    val amount: Double? = null
)

/** POST api/user/subscription/recover 响应（200 与 4xx 同构） */
@Serializable
data class RecoverSubscriptionResponseDto(
    val success: Boolean = false,
    val code: String? = null,
    val message: String? = null,
    val error: String? = null,
    val daysAdded: Int? = null,
    val newExpiry: String? = null,
    val isRenewal: Boolean = false,
    val needAmount: Boolean = false
)

/** GET api/user/subscription/orders 爱发电订单项 */
@Serializable
data class SubscriptionOrderDto(
    val outTradeNo: String = "",
    val planKey: String = "",
    val planName: String = "",
    val buyQuantity: Int = 1,
    val amountYuan: String = "0.00",
    val daysGranted: Int = 0,
    val status: String = "",
    val statusLabel: String = "",
    val channel: String = "AFDIAN",
    val createAt: String = "",
    val claimedAt: String? = null
) {
    fun toDomain() = com.wxkzd.yuanlu.domain.model.SubscriptionOrder(
        outTradeNo = outTradeNo,
        planKey = planKey,
        planName = planName,
        buyQuantity = buyQuantity,
        amountYuan = amountYuan,
        daysGranted = daysGranted,
        status = status,
        statusLabel = statusLabel,
        channel = channel,
        createAt = createAt,
        claimedAt = claimedAt
    )
}

@Serializable
data class SubscriptionOrdersDataDto(
    val orders: List<SubscriptionOrderDto> = emptyList()
)

@Serializable
data class SubscriptionOrdersResponseDto(
    val success: Boolean = false,
    val data: SubscriptionOrdersDataDto? = null,
    val message: String? = null,
    val error: String? = null
)

// ---------- 消息通知（GET api/notification/list, POST api/notification/{read,delete}） ----------

@Serializable
data class NotificationItemDto(
    val notificationid: Int = 0,
    val notificationText: String? = null,
    val notificationAt: String? = null,
    val isRead: Boolean = false,
    val type: String = "SYSTEM",
    val targetUrl: String? = null,
    val referenceId: String? = null,
    val referenceType: String? = null
) {
    fun toDomain() = com.wxkzd.yuanlu.domain.model.NotificationItem(
        notificationId = notificationid,
        text = notificationText.orEmpty(),
        createdAt = notificationAt,
        isRead = isRead,
        type = type.ifBlank { "SYSTEM" },
        targetUrl = targetUrl,
        referenceId = referenceId,
        referenceType = referenceType
    )
}

@Serializable
data class NotificationListResponseDto(
    val unreadCount: Int = 0,
    val notifications: List<NotificationItemDto> = emptyList()
) {
    fun toDomain() = com.wxkzd.yuanlu.domain.model.NotificationListBundle(
        unreadCount = unreadCount,
        notifications = notifications.map { it.toDomain() }
    )
}

@Serializable
data class NotificationReadRequestDto(
    val notificationId: Int? = null,
    val all: Boolean? = null
)

@Serializable
data class NotificationDeleteRequestDto(
    val notificationIds: List<Int>? = null,
    val all: Boolean? = null
)

// ---------- 埋点与访问统计（B4-1 独立 android/ 前缀 vs 转化事件） ----------

@Serializable
data class TrackVisitRequestDto(
    val path: String,
    // 不设默认值，避免 kotlinx.serialization 在 encodeDefaults=false 时省略 platform 字段导致后端回退 wxapp/
    val platform: String
)

@Serializable
data class TrackEventRequestDto(
    val eventType: String,
    val source: String,
    val metadata: Map<String, String>? = null
)
