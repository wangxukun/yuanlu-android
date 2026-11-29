package com.wxkzd.yuanlu.data.remote

import com.wxkzd.yuanlu.core.network.ApiResponse
import com.wxkzd.yuanlu.data.remote.dto.AchievementItemDto
import com.wxkzd.yuanlu.data.remote.dto.AuthActionResponse
import com.wxkzd.yuanlu.data.remote.dto.BindEmailCodeRequest
import com.wxkzd.yuanlu.data.remote.dto.BindEmailConfirmRequest
import com.wxkzd.yuanlu.data.remote.dto.BindPhoneRequest
import com.wxkzd.yuanlu.data.remote.dto.ContactRequestDto
import com.wxkzd.yuanlu.data.remote.dto.EmailCodeSendRequest
import com.wxkzd.yuanlu.data.remote.dto.EmailCodeVerifyRequest
import com.wxkzd.yuanlu.data.remote.dto.LearningReportResponseDto
import com.wxkzd.yuanlu.data.remote.dto.LoginRequest
import com.wxkzd.yuanlu.data.remote.dto.LoginResponseData
import com.wxkzd.yuanlu.data.remote.dto.NotificationDeleteRequestDto
import com.wxkzd.yuanlu.data.remote.dto.NotificationListResponseDto
import com.wxkzd.yuanlu.data.remote.dto.NotificationReadRequestDto
import com.wxkzd.yuanlu.data.remote.dto.ProfileStatsDto
import com.wxkzd.yuanlu.data.remote.dto.ProfileUpdateResponseDto
import com.wxkzd.yuanlu.data.remote.dto.RecoverSubscriptionRequestDto
import com.wxkzd.yuanlu.data.remote.dto.RecoverSubscriptionResponseDto
import com.wxkzd.yuanlu.data.remote.dto.SignUpRequest
import com.wxkzd.yuanlu.data.remote.dto.SmsSendRequest
import com.wxkzd.yuanlu.data.remote.dto.SmsSendResponse
import com.wxkzd.yuanlu.data.remote.dto.SubscriptionOrdersResponseDto
import com.wxkzd.yuanlu.data.remote.dto.TrackEventRequestDto
import com.wxkzd.yuanlu.data.remote.dto.TrackVisitRequestDto
import com.wxkzd.yuanlu.data.remote.dto.UpdateActivityRequestDto
import com.wxkzd.yuanlu.data.remote.dto.UpdateActivityResponseDto
import com.wxkzd.yuanlu.data.remote.dto.UserProfileDto
import com.wxkzd.yuanlu.data.remote.dto.WeeklyActivityResponseDto
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Query
import kotlinx.serialization.Serializable

@Serializable
data class SubscriptionStatusDto(
    val role: String,
    val expiryDate: String? = null,
    val expiryAt: String? = null
)

interface AuthApi {
    @GET("api/user/subscription/status")
    suspend fun subscriptionStatus(): SubscriptionStatusDto

    @POST("api/auth/mobile/token")
    suspend fun login(@Body request: LoginRequest): ApiResponse<LoginResponseData>

    /** 业务失败也返回 HTTP 200（requireCaptcha 标识滑块风控） */
    @POST("api/auth/sms/send")
    suspend fun sendSmsCode(@Body request: SmsSendRequest): SmsSendResponse

    // ---------- 邮箱注册（对齐 Web 注册对话框三步：发码 → 验码 → 创建账号） ----------

    /** 裸响应 { success, message }；发送失败随 5xx 由 errorMessage() 解析 */
    @POST("api/auth/send-verification-code")
    suspend fun sendEmailVerificationCode(@Body request: EmailCodeSendRequest): AuthActionResponse

    /** 裸响应 { success, message }；验证码错误/过期随 4xx 返回 */
    @POST("api/auth/verify-code")
    suspend fun verifyEmailCode(@Body request: EmailCodeVerifyRequest): AuthActionResponse

    /** 裸响应 { success, message }；邮箱已注册随 400 返回 */
    @POST("api/auth/sign-up")
    suspend fun signUp(@Body request: SignUpRequest): AuthActionResponse

    /** 会话态接口，Bearer 由 AuthInterceptor 注入；返回裸对象 */
    @GET("api/user/profile")
    suspend fun userProfile(): UserProfileDto

    // ---------- 个人中心（对齐 Web /auth/personal-center） ----------

    /**
     * PUT api/user/profile：multipart 表单（昵称/简介/水平/三项学习目标 + 可选头像文件），
     * 与 Web EditProfileModal 的 FormData 完全同构；avatar 为 null 时 Retrofit 自动省略该分片。
     * 响应信封 { success, data: 更新后的 user_profile 行 }。
     */
    @Multipart
    @PUT("api/user/profile")
    suspend fun updateProfile(
        @Part("nickname") nickname: RequestBody,
        @Part("bio") bio: RequestBody,
        @Part("learnLevel") learnLevel: RequestBody,
        @Part("dailyStudyGoalMins") dailyStudyGoalMins: RequestBody,
        @Part("weeklyListeningGoalHours") weeklyListeningGoalHours: RequestBody,
        @Part("weeklyWordsGoal") weeklyWordsGoal: RequestBody,
        @Part avatar: MultipartBody.Part?
    ): ProfileUpdateResponseDto

    /** 裸对象：旅程概览统计（累计时长/连续天数/词汇量/口语评测） */
    @GET("api/user/stats/overview")
    suspend fun statsOverview(): ProfileStatsDto

    /**
     * 裸 { ok: true }：上报增量收听秒数（播放中每 30s 一批，暂停/停止冲刷余量）。
     * 服务端累加 user_daily_activity.listeningSeconds 并驱动每日打卡判定，需登录。
     */
    @POST("api/auth/update-activity")
    suspend fun updateActivity(@Body body: UpdateActivityRequestDto): UpdateActivityResponseDto

    /** 信封 { weeklyActivity }：weekOffset 0=本周 1=上周 */
    @GET("api/user/stats/weekly-activity")
    suspend fun weeklyActivity(@Query("weekOffset") weekOffset: Int): WeeklyActivityResponseDto

    /** 裸对象：学习报表（服务端按会员态切片：免费近 7 天，PRO 近 365 天） */
    @GET("api/user/stats/learning-report")
    suspend fun learningReport(): LearningReportResponseDto

    /** 裸数组：成就列表（unlocked=点亮） */
    @GET("api/user/achievements")
    suspend fun achievements(): List<AchievementItemDto>

    // ---------- 账号与安全（对齐 Web AccountSecurityTab：绑定手机/邮箱 + 注销） ----------

    /** 裸响应 { success, message }；验证码错误/手机号被占用随 400 返回 error */
    @POST("api/auth/sms/bind")
    suspend fun bindPhone(@Body request: BindPhoneRequest): AuthActionResponse

    /** 裸响应 { success, message }；邮箱已被占用随 400 返回 error */
    @POST("api/auth/bind-email/send")
    suspend fun sendBindEmailCode(@Body request: BindEmailCodeRequest): AuthActionResponse

    /** 裸响应 { success, message }；绑定成功同时设置登录密码 */
    @POST("api/auth/bind-email/confirm")
    suspend fun bindEmail(@Body request: BindEmailConfirmRequest): AuthActionResponse

    /** 裸响应 { success, message }；级联删除账号全部数据（头像/录音等 OSS 文件尽力清理） */
    @DELETE("api/user/self-delete")
    suspend fun deleteAccount(): AuthActionResponse

    /** 联系我们 / 帮助与支持留言提交（匿名可提交） */
    @POST("api/contact")
    suspend fun submitContact(@Body request: ContactRequestDto): AuthActionResponse

    /** 爱发电订单自助找回（需登录；支持凭证金额二次提交） */
    @POST("api/user/subscription/recover")
    suspend fun recoverSubscription(@Body request: RecoverSubscriptionRequestDto): RecoverSubscriptionResponseDto

    /** 爱发电渠道会员订单记录（需登录，返回最近 100 条） */
    @GET("api/user/subscription/orders")
    suspend fun subscriptionOrders(): SubscriptionOrdersResponseDto

    // ---------- 消息通知（需登录；复刻小程序 pages/notifications） ----------

    @GET("api/notification/list")
    suspend fun notificationList(): NotificationListResponseDto

    @POST("api/notification/read")
    suspend fun markNotificationRead(@Body request: NotificationReadRequestDto): AuthActionResponse

    @POST("api/notification/delete")
    suspend fun deleteNotification(@Body request: NotificationDeleteRequestDto): AuthActionResponse

    // ---------- 访问统计（B4-1 android/ 前缀）与转化埋点（204 No Content） ----------

    @retrofit2.http.Headers("X-Client-Platform: android")
    @POST("api/track-visit")
    suspend fun trackVisit(@Body request: TrackVisitRequestDto): retrofit2.Response<Unit>

    @POST("api/track")
    suspend fun trackEvent(@Body request: TrackEventRequestDto): retrofit2.Response<Unit>
}
