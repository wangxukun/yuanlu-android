package com.wxkzd.yuanlu.domain.repository

import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.domain.model.AchievementItem
import com.wxkzd.yuanlu.domain.model.ProfileStats
import com.wxkzd.yuanlu.domain.model.UserProfile
import com.wxkzd.yuanlu.domain.model.WeeklyActivityItem

/** 短信验证码发送结果：requireCaptcha=true 表示触发阿里云滑块风控 */
data class SmsSendStatus(
    val requireCaptcha: Boolean = false
)

data class SubscriptionStatus(
    val role: String,
    val expiryDate: String?,
    val expiryAt: String?
)

interface AuthRepository {
    suspend fun loginWithPassword(email: String, password: String): Result<Unit>
    suspend fun loginWithSms(phone: String, code: String): Result<Unit>
    suspend fun logout()

    /** 发送登录短信验证码（60s 限频由后端控制） */
    suspend fun sendSmsCode(phone: String): Result<SmsSendStatus>

    /** 发送邮箱注册验证码（对齐 Web /api/auth/send-verification-code，5 分钟有效） */
    suspend fun sendEmailVerificationCode(email: String): Result<Unit>

    /**
     * 邮箱注册（对齐 Web 注册对话框）：先 verify-code 校验邮箱验证码，
     * 通过后 sign-up 创建账号；邮箱已注册/验证码错误由后端文案透出。
     */
    suspend fun signUp(email: String, code: String, password: String): Result<Unit>

    /** 当前登录用户资料 */
    suspend fun getProfile(): Result<UserProfile>
    suspend fun getSubscriptionStatus(): Result<SubscriptionStatus>

    // ---------- 个人中心 ----------

    /**
     * 更新个人资料与学习目标（multipart，对齐 Web PUT api/user/profile）。
     * avatarJpeg 非空时作为头像文件上传；返回更新后的资料行。
     */
    suspend fun updateProfile(
        nickname: String,
        bio: String,
        learnLevel: String,
        dailyStudyGoalMins: Int,
        weeklyListeningGoalHours: Int,
        weeklyWordsGoal: Int,
        avatarJpeg: ByteArray?
    ): Result<UserProfile>

    /** 旅程概览统计 */
    suspend fun getStatsOverview(): Result<ProfileStats>

    /** 每日活动图表：weekOffset 0=本周 1=上周 */
    suspend fun getWeeklyActivity(weekOffset: Int): Result<List<WeeklyActivityItem>>

    /** 学习报表（免费近 7 天，PRO 近 365 天） */
    suspend fun getLearningReport(): Result<com.wxkzd.yuanlu.domain.model.LearningReportData> =
        Result.Success(com.wxkzd.yuanlu.domain.model.LearningReportData())

    /**
     * 上报增量收听秒数（POST api/auth/update-activity，需登录）。
     * 服务端累加 user_daily_activity.listeningSeconds 并驱动每日打卡判定；
     * 由 ListeningTimeReporter 在播放中按 30s 批量调用（对齐 Web GlobalAudio 心跳）。
     */
    suspend fun reportListeningSeconds(seconds: Int): Result<Unit>

    /** 成就列表 */
    suspend fun getAchievements(): Result<List<AchievementItem>>

    // ---------- 账号与安全（个人中心 Security tab） ----------

    /** 发送绑定手机验证码（scene=BIND，60s 限频由后端控制） */
    suspend fun sendBindPhoneCode(phone: String): Result<SmsSendStatus>

    /** 绑定手机号：scene=BIND 验证码校验与手机号碰撞检查在后端完成 */
    suspend fun bindPhone(phone: String, code: String): Result<Unit>

    /** 发送绑定邮箱验证码（对齐 Web /api/auth/bind-email/send，5 分钟有效） */
    suspend fun sendBindEmailCode(email: String): Result<Unit>

    /** 绑定邮箱并同时设置登录密码（对齐 Web /api/auth/bind-email/confirm） */
    suspend fun bindEmail(email: String, code: String, password: String): Result<Unit>

    /** 注销账号：服务端级联删除全部数据；成功后调用方需清理本地会话（logout） */
    suspend fun deleteAccount(): Result<Unit>

    /** 帮助与支持 / 联系我们留言提交（POST api/contact，匿名可提交） */
    suspend fun submitContact(email: String, subject: String, message: String): Result<Unit> =
        Result.Success(Unit)

    /** 爱发电订单自助找回（POST api/user/subscription/recover） */
    suspend fun recoverSubscription(
        outTradeNo: String,
        amount: Double? = null
    ): Result<com.wxkzd.yuanlu.domain.model.SubscriptionRecoverResult> =
        Result.Error(501, "未实现")

    /** 爱发电渠道会员订单记录（GET api/user/subscription/orders） */
    suspend fun getSubscriptionOrders(): Result<List<com.wxkzd.yuanlu.domain.model.SubscriptionOrder>> =
        Result.Success(emptyList())

    // ---------- 消息通知 ----------

    suspend fun getNotifications(): Result<com.wxkzd.yuanlu.domain.model.NotificationListBundle> =
        Result.Success(com.wxkzd.yuanlu.domain.model.NotificationListBundle())

    suspend fun markNotificationRead(notificationId: Int): Result<Unit> = Result.Success(Unit)

    suspend fun markAllNotificationsRead(): Result<Unit> = Result.Success(Unit)

    suspend fun deleteNotification(notificationId: Int): Result<Unit> = Result.Success(Unit)

    // ---------- 访问统计与转化埋点（fire-and-forget，204） ----------

    suspend fun trackVisit(path: String): Result<Unit> = Result.Success(Unit)

    suspend fun trackConversion(
        eventType: String,
        source: String = "unknown",
        metadata: Map<String, String>? = null
    ): Result<Unit> = Result.Success(Unit)
}
