package com.wxkzd.yuanlu.feature.subscription

import com.wxkzd.yuanlu.core.auth.Permissions
import com.wxkzd.yuanlu.domain.repository.SubscriptionStatus
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.math.floor

/**
 * 爱发电网页版四档会员套餐配置（与 yuanlu/lib/afdian-plans.ts & subscribe-client.tsx 严格同源）。
 */
data class AfdianPlan(
    val planKey: String,
    val planId: String,
    val name: String,
    val priceYuan: Int,
    val days: Int,
    val monthsParam: Int,
    val isPopular: Boolean = false,
    val isHotBadge: Boolean = false,
    val desc: String,
    val features: List<String>
) {
    val dailyPriceText: String
        get() = String.format(Locale.US, "≈¥%.2f/天", priceYuan.toDouble() / days.toDouble())

    val savingsPercentVsWeekly: Int
        get() {
            val weeklyPerDay = 5.0 / 7.0
            val thisPerDay = priceYuan.toDouble() / days.toDouble()
            return floor((1.0 - thisPerDay / weeklyPerDay) * 100.0).toInt().coerceAtLeast(0)
        }
}

data class PaymentBaseline(
    val userid: String,
    val role: String,
    val expiryAt: String?,
    val startedAtMs: Long
)

sealed interface ActivationDetection {
    data object NotYet : ActivationDetection
    data class FirstTimeActivated(val message: String) : ActivationDetection
    data class Renewed(val message: String) : ActivationDetection
}

object AfdianSubscriptionCore {

    const val POLL_INTERVAL_MS = 3_000L
    const val POLL_TIMEOUT_MS = 300_000L // 5 分钟
    const val PENDING_PAYMENT_TTL_MS = 72L * 60 * 60 * 1000L

    private val COMMON_FEATURES = listOf(
        "无限次语音评测",
        "完整句子跟读练习",
        "音频、文稿 PDF 下载",
        "生词无限收藏",
        "词典无限查询",
        "发音弱项本与诊断"
    )

    val PLANS: List<AfdianPlan> = listOf(
        AfdianPlan(
            planKey = "WEEKLY",
            planId = "2a5a71d0621611f1aea252540025c377",
            name = "周度会员",
            priceYuan = 5,
            days = 7,
            monthsParam = 1,
            desc = "7天高级会员权益，低门槛体验所有专业功能",
            features = listOf("7天会员特权") + COMMON_FEATURES
        ),
        AfdianPlan(
            planKey = "MONTHLY",
            planId = "83afbe20380e11f1917552540025c377",
            name = "月度会员",
            priceYuan = 18,
            days = 30,
            monthsParam = 1,
            isHotBadge = true,
            desc = "30天高级会员权益，适合中短期高强度需求",
            features = listOf("30天会员特权") + COMMON_FEATURES
        ),
        AfdianPlan(
            planKey = "QUARTERLY",
            planId = "882e1e46380f11f1a8b252540025c377",
            name = "季度会员",
            priceYuan = 48,
            days = 90,
            monthsParam = 3,
            desc = "90天高级会员权益，季付更划算，效率倍增",
            features = listOf("90天会员特权") + COMMON_FEATURES
        ),
        AfdianPlan(
            planKey = "YEARLY",
            planId = "f8a295b2380f11f1b24a52540025c377",
            name = "年度会员",
            priceYuan = 168,
            days = 365,
            monthsParam = 12,
            isPopular = true,
            desc = "365天终极会员权益，超值优待，一年无忧",
            features = listOf("365天至尊全权") + COMMON_FEATURES
        )
    )

    /** 构造爱发电网页版支付直达链接（与 Web subscribe-client.tsx 完全一致） */
    fun buildAfdianOrderUrl(plan: AfdianPlan, userid: String): String {
        val encodedPlanId = URLEncoder.encode(plan.planId, "UTF-8")
        val encodedRemark = URLEncoder.encode(userid.trim(), "UTF-8")
        return "https://ifdian.net/order/create?plan_id=$encodedPlanId&product_type=0&month=${plan.monthsParam}&remark=$encodedRemark"
    }

    /**
     * 对比支付前基线与最新订阅状态，判定首开激活或续费延长（对齐 Web subscription-activation.ts）：
     * 续费严格比对 ISO 8601 UTC `expiryAt` 时间戳，避免同日格式化中文日期误判。
     */
    fun detectActivation(
        baseline: PaymentBaseline,
        current: SubscriptionStatus
    ): ActivationDetection {
        val wasPremium = Permissions.isMember(baseline.role)
        val nowPremium = Permissions.isMember(current.role)
        if (!wasPremium && nowPremium) {
            return ActivationDetection.FirstTimeActivated(
                "【系统恭喜】您的付款已被爱发电成功捕获！会员资格已秒级自动充值并生效激活！"
            )
        }
        if (wasPremium && nowPremium && !baseline.expiryAt.isNullOrBlank() && !current.expiryAt.isNullOrBlank()) {
            val baseMs = parseIsoUtcMillis(baseline.expiryAt)
            val currMs = parseIsoUtcMillis(current.expiryAt)
            if (baseMs != null && currMs != null && currMs > baseMs) {
                val displayDate = current.expiryDate?.takeIf { it.isNotBlank() }
                    ?: current.expiryAt.take(10)
                return ActivationDetection.Renewed(
                    "【系统恭喜】您的付款已被爱发电成功捕获！会员资格已延长至$displayDate！"
                )
            }
        }
        return ActivationDetection.NotYet
    }

    internal fun parseIsoUtcMillis(iso: String): Long? {
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'"
        )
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

    /** 将 UTC ISO 时间串格式化为本地 yyyy-MM-dd HH:mm */
    fun formatOrderDateTime(isoUtc: String): String {
        val ms = parseIsoUtcMillis(isoUtc) ?: return isoUtc.take(16).replace('T', ' ')
        return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(java.util.Date(ms))
    }

    val AGREEMENT_PARAGRAPHS: List<Pair<String, String>> = listOf(
        "1. 服务说明" to "远路播客 PRO 高级会员为您解锁无限次语音评测、完整句子跟读练习、音频离线与文稿 PDF 导出、无限生词/句子收藏、专属播客剧集与全年学习报表等权益。",
        "2. 支付与到账" to "Android 端通过爱发电官方收银台完成支付。支付时系统已为您预填专属 UID 留言，付款成功后由爱发电 Webhook 秒级自动发货；切勿删改留言 UID。",
        "3. 续费与叠加" to "若您当前已在会员有效期内，再次订阅将从当前到期时间顺延叠加对应天数，不会覆盖或损耗剩余时长。",
        "4. 异常与自助找回" to "若因误改留言 UID 或网络延迟导致权益未自动到账，可在本页「自助找回付款」输入爱发电商户订单号一键核验补发，或通过「关注公众号 → 帮助与支持」联系我们人工处理。",
        "5. 虚拟权益说明" to "会员服务属于数字化虚拟学习权益，自权益激活起即刻生效；如有扣款异常或重复支付问题，请保留订单号联系客服核实处理。"
    )
}
