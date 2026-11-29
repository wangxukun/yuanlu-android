package com.wxkzd.yuanlu.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * 订阅触墙弹窗曝光埋点回调（由 Navigation 根层注入，打开瞬间上报 PREMIUM_MODAL_OPEN）。
 */
val LocalPremiumModalTracker = compositionLocalOf<(source: String) -> Unit> { {} }

/**
 * 解析后的会员触墙弹窗文案数据模型（1:1 复刻微信小程序 components/premium-modal）。
 */
data class PremiumModalScenario(
    val title: String,
    val description: String,
    val benefits: List<String>,
    val priceAnchor: String,
    val cta: String
)

private data class RawPremiumScenario(
    val title: String,
    val titleFallback: String? = null,
    val description: String,
    val descriptionFallback: String? = null,
    val benefits: List<String>,
    val priceAnchor: String,
    val cta: String
)

/**
 * 会员触墙场景文案单源配置（逐字移植自微信小程序 components/premium-modal/index.js
 * 与 Web components/subscription/premium-modal-scenarios.ts）。
 */
object PremiumModalScenarios {
    const val WEEKLY_ANCHOR = "¥5/7天起"
    const val YEARLY_ANCHOR = "低至 ¥0.46/天"

    private val PLACEHOLDER_REGEX = Regex("\\{(\\w+)\\}")

    private val DEFAULT_RAW = RawPremiumScenario(
        title = "这里是会员专享内容",
        description = "为了支持网站长期高质量运转，此内容仅向赞助会员开放。如果您喜欢这里的内容，欢迎加入我们的会员社区，享受专属权益。",
        benefits = listOf("无限语音评测", "词典与生词不限量", "音频与文稿下载"),
        priceAnchor = "$WEEKLY_ANCHOR · $YEARLY_ANCHOR",
        cta = "去看看赞助方案"
    )

    private val SCENARIOS: Map<String, RawPremiumScenario> = mapOf(
        // ---- 复习模块：生词 / 词典配额墙 ----
        "vocabulary_total" to RawPremiumScenario(
            title = "生词本已经攒满了",
            description = "50 个生词位已经用完。删除旧词可以腾出空间——或升级 PRO，收藏不再设限。",
            benefits = listOf("生词无限收藏", "词典无限查询", "发音弱项追踪"),
            priceAnchor = "$WEEKLY_ANCHOR · $YEARLY_ANCHOR",
            cta = "解锁无限收藏"
        ),
        "vocabulary_daily" to RawPremiumScenario(
            title = "今日免费收藏次数已用完",
            description = "免费用户每天可收藏 5 个生词，明天额度自动刷新。升级 PRO 立即解除每日上限。",
            benefits = listOf("收藏不限量、不限天", "词典无限查询"),
            priceAnchor = WEEKLY_ANCHOR,
            cta = "解锁无限收藏"
        ),
        "dictionary_quota" to RawPremiumScenario(
            title = "今日免费词典查询已用完",
            description = "免费用户每天可查 30 次。查词是精读的刚需——PRO 会员词典查询不限量。",
            benefits = listOf("词典无限查询", "生词无限收藏", "无限语音评测"),
            priceAnchor = WEEKLY_ANCHOR,
            cta = "解锁无限查询"
        ),

        // ---- 复习模块：句子本 / 刷句 / 跟读评测 ----
        "sentence_quota" to RawPremiumScenario(
            title = "这句先帮你记下了",
            description = "你已攒下 30 句值得反复听的表达。PRO：无限收藏 · 标签导出 · 暂存句子全部入库。",
            benefits = listOf("句子无限收藏", "标签整理与组卷", "暂存书签自动入库"),
            priceAnchor = "PRO $WEEKLY_ANCHOR",
            cta = "无限收藏 · $WEEKLY_ANCHOR"
        ),
        "review_eval_quota" to RawPremiumScenario(
            title = "今日免费跟读评测已用完",
            description = "你今天平均 {avgScore} 分，连续学习 {streak} 天。无限评测，把每个弱音磨到满分——PRO ¥0.46/天起。",
            descriptionFallback = "今天的免费跟读评测圆满用完，明日额度自动就位。无限评测，把每个弱音磨到满分——PRO ¥0.46/天起。",
            benefits = listOf("跟读评测不限次", "AI 逐句评分", "历史成绩对比"),
            priceAnchor = "PRO $YEARLY_ANCHOR",
            cta = "无限练到满意"
        ),
        "sentence_review_advanced" to RawPremiumScenario(
            title = "高级复习模式是 PRO 专属",
            description = "基础刷句永久免费。标签组卷、SRS 智能调度与连续翻卡成就，帮你把句库真正盘活。",
            benefits = listOf("标签组卷刷句", "SRS 智能调度", "CSV / Anki 导出"),
            priceAnchor = "PRO $YEARLY_ANCHOR",
            cta = "解锁高级复习"
        ),
        "sentence_export" to RawPremiumScenario(
            title = "句子本导出是 PRO 专属",
            description = "把攒下的好句子带去任何地方——CSV 表格备份，或一键导入 Anki 开始间隔重复。",
            benefits = listOf("CSV 全字段导出", "Anki 卡组一键导入", "标签整理与组卷"),
            priceAnchor = "PRO $WEEKLY_ANCHOR",
            cta = "解锁导出"
        ),

        // ---- 复习模块：发音弱项本 / 学习报表 ----
        "pronunciation_locked" to RawPremiumScenario(
            title = "你已发现 {totalErrors} 个发音弱点",
            titleFallback = "你的发音弱点已经就位",
            description = "每天免费攻克 3 个。{worstPhoneme} 是当前最需攻克的音。PRO：全量弱项 + 无限闯关 + 音素专项。",
            descriptionFallback = "每天免费攻克 3 个发音弱点。PRO：全量弱项 + 无限闯关 + 音素专项。",
            benefits = listOf("全量弱项列表", "无限闯关练习", "音素专项报告"),
            priceAnchor = "解锁全量弱项 · $YEARLY_ANCHOR",
            cta = "解锁全量弱项"
        ),
        "diagnostic_report" to RawPremiumScenario(
            title = "你的发音数据已经就位",
            description = "免费层可见五维雷达与薄弱音素概览。PRO：薄弱音素 Top10 逐个击破方案 + 逐月进步曲线，把弱音一个一个磨掉。",
            benefits = listOf("薄弱音素 Top10 + 专项建议", "逐月进步趋势月报", "针对弱音的闯关练习"),
            priceAnchor = "PRO $YEARLY_ANCHOR",
            cta = "解锁完整诊断"
        ),
        "stats_report" to RawPremiumScenario(
            title = "学习报表是 PRO 会员专属",
            description = "免费层可见近 7 天学习简报。PRO：月/季/年趋势报表 + 全年学习热力图 + 智能学习建议，看清每一步积累。",
            benefits = listOf("月/季/年趋势报表", "全年学习热力图", "智能学习建议"),
            priceAnchor = "PRO $YEARLY_ANCHOR",
            cta = "解锁学习报表"
        ),

        // ---- 剧集页 ----
        "episode_deep_dive" to RawPremiumScenario(
            title = "AI 精讲这集播客",
            description = "难点词汇预扫、长难句逐层拆解、跟读句推荐、理解测验——AI 把每一集变成一节精听课。PRO 专属。",
            benefits = listOf("难点词汇预扫 + 长难句拆解", "本集跟读句推荐", "理解测验即时检验"),
            priceAnchor = "PRO $YEARLY_ANCHOR",
            cta = "解锁 AI 精讲"
        ),
        "episode_audio_download" to RawPremiumScenario(
            title = "音频与文稿下载是会员专属",
            description = "把整集播客装进口袋，离线精听不受网络限制。",
            benefits = listOf("音频无限下载", "文稿 PDF 下载", "离线精听"),
            priceAnchor = "$WEEKLY_ANCHOR · $YEARLY_ANCHOR",
            cta = "解锁下载"
        ),

        // ---- 学习路径 ----
        "path_quota" to RawPremiumScenario(
            title = "第一条学习路径已经就位",
            description = "免费用户可创建 1 条学习路径——编辑、排序、添加剧集全部免费。PRO：无限路径，把每个学习目标都单独排一条。",
            benefits = listOf("无限学习路径", "AI 智能生成路径", "按目标分线推进"),
            priceAnchor = "PRO $YEARLY_ANCHOR",
            cta = "解锁无限路径"
        ),
        "path_ai_generate" to RawPremiumScenario(
            title = "让 AI 帮你排一条学习路径",
            description = "告诉 AI 你的学习目标，它从剧集库中挑出最相关的一串，按先易后难排好顺序。PRO 专属：无限次智能生成。",
            benefits = listOf("AI 按主题挑选剧集", "先易后难自动排序", "无限学习路径"),
            priceAnchor = "PRO $WEEKLY_ANCHOR",
            cta = "解锁 AI 生成"
        ),
        "exclusive_play" to RawPremiumScenario(
            title = "这是会员专享剧集",
            description = "专享剧集向 PRO 会员开放。已有会员？登录后即可直接播放。",
            benefits = listOf("专享剧集畅听", "音频文稿下载", "无限跟读评测"),
            priceAnchor = "$WEEKLY_ANCHOR · $YEARLY_ANCHOR",
            cta = "解锁专享剧集"
        )
    )

    val SCENARIO_KEYS: Set<String> get() = SCENARIOS.keys

    /** 按 source 解析场景；未知走默认兜底，占位符缺值自动回退 *Fallback */
    fun resolve(source: String?, vars: Map<String, Any?> = emptyMap()): PremiumModalScenario {
        val raw = source?.let { SCENARIOS[it] } ?: DEFAULT_RAW
        val filledTitle = fillTemplate(raw.title, vars) ?: raw.titleFallback ?: raw.title
        val filledDesc = fillTemplate(raw.description, vars) ?: raw.descriptionFallback ?: raw.description
        return PremiumModalScenario(
            title = filledTitle,
            description = filledDesc,
            benefits = raw.benefits,
            priceAnchor = raw.priceAnchor,
            cta = raw.cta
        )
    }

    /**
     * 文稿预览弹层底部的裁剪版拦截卡（单源跟随 episode_audio_download 的价格锚点与 CTA，
     * 标题改为「文稿下载是会员专属」、去描述、权益仅留「文稿 PDF 下载」）。
     */
    fun transcriptDownloadIntercept(): PremiumModalScenario {
        val base = resolve("episode_audio_download")
        return base.copy(
            title = "文稿下载是会员专属",
            description = "",
            benefits = base.benefits.filter { it == "文稿 PDF 下载" }.ifEmpty { listOf("文稿 PDF 下载") }
        )
    }

    /**
     * 将后端 403 配额超限业务码映射为会员触墙弹窗场景键（对齐小程序 intensive-listening / speech-eval）：
     * - VOCABULARY_QUOTA_EXCEEDED → vocabulary_total
     * - VOCABULARY_DAILY_QUOTA_EXCEEDED → vocabulary_daily
     * - DICTIONARY_QUOTA_EXCEEDED → dictionary_quota
     * - SENTENCE_QUOTA_EXCEEDED → sentence_quota
     * 若未携带业务码但为 403，可回退到调用方指定的 [defaultOn403]（并结合 [message] 兜底区分每日/总量）。
     */
    fun sourceFromQuotaError(
        httpCode: Int,
        errorCode: String?,
        message: String? = null,
        defaultOn403: String? = null
    ): String? = when (errorCode?.trim()?.uppercase()) {
        "VOCABULARY_QUOTA_EXCEEDED" -> "vocabulary_total"
        "VOCABULARY_DAILY_QUOTA_EXCEEDED" -> "vocabulary_daily"
        "DICTIONARY_QUOTA_EXCEEDED" -> "dictionary_quota"
        "SENTENCE_QUOTA_EXCEEDED" -> "sentence_quota"
        else -> {
            if (httpCode != 403) {
                null
            } else if (defaultOn403 == "vocabulary_total" &&
                (message?.contains("今日") == true || message?.contains("每日") == true)
            ) {
                "vocabulary_daily"
            } else {
                defaultOn403
            }
        }
    }

    internal fun fillTemplate(template: String, vars: Map<String, Any?>): String? {
        if (!template.contains('{')) return template
        if (vars.isEmpty()) return null
        var complete = true
        val filled = PLACEHOLDER_REGEX.replace(template) { match ->
            val key = match.groupValues[1]
            val value = vars[key]
            if (value == null || value.toString().isBlank()) {
                complete = false
                ""
            } else {
                value.toString()
            }
        }
        return if (complete) filled else null
    }
}

private val PurpleStart = Color(0xFF7F56D9)
private val PurpleEnd = Color(0xFF9E77ED)
private val CtaAmberStart = Color(0xFFF59E0B)
private val CtaAmberEnd = Color(0xFFD97706)
private val BenefitCheckGreen = Color(0xFF1F7A5C)
private val BenefitBoxLight = Color(0xFFFAF9F6)
private val BenefitDividerLight = Color(0xFFEFECE5)
private val TitleInkLight = Color(0xFF1F2937)
private val DescInkLight = Color(0xFF6B7280)
private val BenefitInkLight = Color(0xFF374151)
private val MutedInkLight = Color(0xFF9CA3AF)

/**
 * 微信小程序同款会员触墙弹窗（居中圆角白卡 + 紫星芒徽标 + 权益清单 + 价格锚点 + 橙色渐变 CTA + 暂不开通）。
 */
@Composable
fun PremiumModalDialog(
    source: String,
    vars: Map<String, Any?> = emptyMap(),
    onDismiss: () -> Unit,
    onSubscribe: () -> Unit
) {
    val tracker = LocalPremiumModalTracker.current
    LaunchedEffect(source) {
        tracker(source.ifBlank { "unknown" })
    }

    val scenario = remember(source, vars) { PremiumModalScenarios.resolve(source, vars) }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = if (isDark) MaterialTheme.colorScheme.surface else Color.White,
            shape = RoundedCornerShape(24.dp),
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .widthIn(max = 360.dp)
        ) {
            PremiumInterceptContent(
                scenario = scenario,
                onDismiss = onDismiss,
                onSubscribe = onSubscribe,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 18.dp)
            )
        }
    }
}

/**
 * 会员触墙卡主体内容：供 [PremiumModalDialog] 与文稿预览弹层下半拦截卡共同复用，
 * 保证两处视觉样式与交互完全一致、零漂移。
 */
@Composable
fun PremiumInterceptContent(
    scenario: PremiumModalScenario,
    onDismiss: () -> Unit,
    onSubscribe: () -> Unit,
    modifier: Modifier = Modifier,
    forceLightCard: Boolean = false
) {
    val isDark = !forceLightCard && MaterialTheme.colorScheme.background.luminance() < 0.5f
    val titleColor = if (isDark) MaterialTheme.colorScheme.onSurface else TitleInkLight
    val descColor = if (isDark) MaterialTheme.colorScheme.onSurfaceVariant else DescInkLight
    val benefitBg = if (isDark) MaterialTheme.colorScheme.surfaceVariant else BenefitBoxLight
    val benefitDivider = if (isDark) MaterialTheme.colorScheme.outlineVariant else BenefitDividerLight
    val benefitTextColor = if (isDark) MaterialTheme.colorScheme.onSurface else BenefitInkLight
    val mutedColor = if (isDark) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f) else MutedInkLight

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxWidth()
    ) {
        // 顶部紫色星芒圆徽标
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(52.dp)
                .shadow(
                    elevation = 10.dp,
                    shape = CircleShape,
                    ambientColor = PurpleStart.copy(alpha = 0.45f),
                    spotColor = PurpleStart.copy(alpha = 0.45f)
                )
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(PurpleStart, PurpleEnd)))
        ) {
            Icon(
                imageVector = Icons.Filled.AutoAwesome,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(26.dp)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 标题
        Text(
            text = scenario.title,
            fontSize = 18.sp,
            fontWeight = FontWeight.ExtraBold,
            color = titleColor,
            textAlign = TextAlign.Center,
            lineHeight = 25.sp
        )

        // 说明文案（文稿预览裁剪版为空时不渲染）
        if (scenario.description.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = scenario.description,
                fontSize = 13.sp,
                color = descColor,
                textAlign = TextAlign.Center,
                lineHeight = 20.sp
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 权益列表卡
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(benefitBg)
                .padding(horizontal = 14.dp, vertical = 4.dp)
        ) {
            scenario.benefits.forEachIndexed { idx, item ->
                if (idx > 0) {
                    HorizontalDivider(color = benefitDivider, thickness = 1.dp)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Start,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = BenefitCheckGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = item,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = benefitTextColor
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 价格锚点
        Text(
            text = scenario.priceAnchor,
            fontSize = 11.5.sp,
            color = mutedColor,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(10.dp))

        // 橙色渐变主 CTA
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .shadow(
                    elevation = 6.dp,
                    shape = RoundedCornerShape(14.dp),
                    ambientColor = CtaAmberEnd.copy(alpha = 0.35f),
                    spotColor = CtaAmberEnd.copy(alpha = 0.35f)
                )
                .clip(RoundedCornerShape(14.dp))
                .background(Brush.horizontalGradient(listOf(CtaAmberStart, CtaAmberEnd)))
                .clickable {
                    onDismiss()
                    onSubscribe()
                }
        ) {
            Text(
                text = scenario.cta,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 底部次要关闭文字
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onDismiss)
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Text(
                text = "暂不开通",
                fontSize = 13.5.sp,
                color = mutedColor
            )
        }
    }
}
