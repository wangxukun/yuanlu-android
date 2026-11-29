package com.wxkzd.yuanlu.domain.repository

import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.domain.model.LeaderboardMetric
import com.wxkzd.yuanlu.domain.model.LeaderboardPeriod
import com.wxkzd.yuanlu.domain.model.SpeechEvalResult
import com.wxkzd.yuanlu.domain.model.SpeechLeaderboard
import com.wxkzd.yuanlu.domain.model.SpeechNotebook
import com.wxkzd.yuanlu.domain.model.SpeechPracticeData
import com.wxkzd.yuanlu.domain.model.WeakSentenceRecord

/** GET api/speech/quota 响应摘要（封顶展示由 UI/VM 控制；提交拦截只看 exhausted，绝不用 limit - used 推算） */
data class SpeechQuotaInfo(
    val used: Int = 0,
    val limit: Int = 5,
    val remaining: Int? = null,
    val exhausted: Boolean = false,
    val isPremium: Boolean = false
) {
    /** 对外展示的已用次数：按 limit 封顶，不泄露 +1 服务端缓冲 */
    val displayUsed: Int get() = used.coerceIn(0, limit.coerceAtLeast(1))
}

/** GET api/speech/diagnostic 月度进步趋势点（PRO 专属） */
data class DiagnosticTrendPoint(
    val month: String,
    val avgScore: Int,
    val count: Int = 0
)

/** 语音评测（对齐 Web /api/speech 路由族） */
interface SpeechRepository {

    /** GET api/speech/practice-data?id=：单集字幕 + 签名音频直链 + 历史记录 + 试用模式标记 */
    suspend fun getPracticeData(episodeId: String): Result<SpeechPracticeData>

    /**
     * POST api/speech/evaluate：提交 16kHz mono WAV（裸字节，端内转 base64）。
     * 返回结果不含 userAudioPath（本地录音文件路径由 ViewModel 补齐）。
     */
    suspend fun evaluate(
        episodeId: String,
        subtitleId: Int,
        targetText: String,
        wavBytes: ByteArray
    ): Result<SpeechEvalResult>

    /** 带场景参数的评测提交（review 用于句子影子跟读与弱项闯关；默认回退 evaluate） */
    suspend fun evaluateWithScenario(
        episodeId: String,
        subtitleId: Int?,
        targetText: String,
        wavBytes: ByteArray,
        scenario: String? = null
    ): Result<SpeechEvalResult> = evaluate(episodeId, subtitleId ?: 0, targetText, wavBytes)

    /** GET api/speech/quota?scenario=review：返回是否耗尽（默认不锁） */
    suspend fun isSpeechQuotaExhausted(scenario: String = "review"): Result<Boolean> =
        Result.Success(false)

    /** GET api/speech/quota?scenario=review：返回今日已用/上限/耗尽态（句子本配额卡用） */
    suspend fun getSpeechQuota(scenario: String = "review"): Result<SpeechQuotaInfo> =
        Result.Success(SpeechQuotaInfo())

    /** GET api/speech/diagnostic：PRO 近 6 个月进步曲线（非会员 403） */
    suspend fun getDiagnosticTrend(): Result<List<DiagnosticTrendPoint>> =
        Result.Success(emptyList())

    /**
     * GET api/speech/detail?id=：历史评测的深度明细（OSS 上的有道 ISE JSON，
     * 含逐词得分/时间戳与音素）。重进页面恢复逐词纠错面板用（Web 同款惰性拉取）。
     */
    suspend fun getSpeechDetail(recognitionId: Long): Result<SpeechEvalResult>

    /** GET api/speech/notebook：弱项本主页聚合（画像/音素统计/试用切片弱项列表），需登录 */
    suspend fun getNotebook(): Result<SpeechNotebook>

    /**
     * GET api/speech/errors：弱项句子全量（含签名音频直链与字幕补齐，闯关复习用）。
     * PRO 会员功能，非会员返回 Result.Error(403)。
     */
    suspend fun getWeakErrors(): Result<List<WeakSentenceRecord>>

    /** GET api/speech/leaderboard：发音达人榜（period × metric 四象限），需登录 */
    suspend fun getLeaderboard(
        period: LeaderboardPeriod,
        metric: LeaderboardMetric
    ): Result<SpeechLeaderboard>
}
