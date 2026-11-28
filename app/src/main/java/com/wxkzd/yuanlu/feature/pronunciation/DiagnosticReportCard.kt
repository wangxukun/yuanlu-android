package com.wxkzd.yuanlu.feature.pronunciation

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wxkzd.yuanlu.domain.model.PhonemeStat
import com.wxkzd.yuanlu.domain.repository.DiagnosticTrendPoint

private const val FREE_VISIBLE_PHONEMES = 3
private const val DIAGNOSTIC_TOP_N = 10

private val DrcAmber = Color(0xFFF59E0B)
private val DrcAmberDarkText = Color(0xFFD97706)
private val DrcAmberLightText = Color(0xFFFBBF24)
private val DrcErrorLightText = Color(0xFFB8402F)
private val DrcErrorDarkText = Color(0xFFDB6B5C)
private val DrcErrorBar = Color(0xFFD2503F)
private val DrcGoodBar = Color(0xFF2E8F6F)
private val DrcTrendIndigo = Color(0xFF4F46E5)

internal data class PhonemeTip(val tip: String, val contrast: String)

private val FALLBACK_PHONEME_TIP = PhonemeTip(
    tip = "在跟读练习中放慢原声，对着音标口型重复 5 遍，再以正常语速连读 3 遍",
    contrast = "对比原声录音回放，逐词定位失分点"
)

/** IPA → 中文练习建议静态映射（逐字对齐小程序 utils/pron-core.js PHONEME_TIPS） */
private val PHONEME_TIPS: Map<String, PhonemeTip> = mapOf(
    "θ" to PhonemeTip("舌尖轻咬上下齿之间，气流从舌齿缝隙摩擦出——不是「斯」，舌要真伸出去", "think vs. sink · path vs. pass"),
    "ð" to PhonemeTip("与 /θ/ 同口型但声带振动，轻咬舌尖发浊音，常见于 the/this/that", "then vs. den · they vs. day"),
    "v" to PhonemeTip("上齿轻触下唇摩擦发声，不是「乌」——w 是双唇圆拢，v 要见到牙齿", "very vs. wary · vest vs. west"),
    "w" to PhonemeTip("双唇撮圆像吹蜡烛起点，不要碰到牙齿（碰到就成了 v）", "wine vs. vine · wet vs. vet"),
    "r" to PhonemeTip("舌尖卷起不触上颚，口型收圆；中文「日」的卷舌更靠前，英语 r 更松", "light vs. right · lace vs. race"),
    "l" to PhonemeTip("舌尖抵上齿龈；词尾 l（feel/call）舌尖要真抵住，不要吞掉", "feel vs. fee · call vs. caw"),
    "iː" to PhonemeTip("长音拉满、嘴角向两侧咧开（微笑状），比「衣」更靠前更紧", "seat vs. sit · eat vs. it"),
    "ɪ" to PhonemeTip("短促放松，舌位比 iː 低且靠中——不是缩短版的「衣」，是更松的音", "sit vs. seat · ship vs. sheep"),
    "æ" to PhonemeTip("口张大、下巴下压，介于「哎」和「安」之间；胆子放大把嘴张开", "bad vs. bed · cat vs. ket"),
    "e" to PhonemeTip("口半开、舌位中前，比 /æ/ 嘴小一半——不要滑成「哎」", "bed vs. bad · men vs. man"),
    "ə" to PhonemeTip("schwa 最常见的英语元音：完全放松、短而含糊（about 的 a）", "about · banana · sofa"),
    "ɑː" to PhonemeTip("口张大、舌后部压低，长音（father 的 a）——不是「阿」的扁音", "car vs. 卡 · heart vs. hut"),
    "ʌ" to PhonemeTip("短促、口半开、完全放松（cup/bus 的 u），比「阿」嘴小且短", "cup vs. carp · cut vs. cart"),
    "ŋ" to PhonemeTip("舌后部抵软腭，走鼻子出气（sing/long 结尾）——不要读成 n（舌尖抵齿龈）", "sin vs. sing · thin vs. thing"),
    "ʃ" to PhonemeTip("双唇前突圆拢、气流摩擦（「嘘」的口型），比「西」更圆更靠后", "she vs. see · ship vs. sip"),
    "tʃ" to PhonemeTip("t+ʃ 连发（「吃」更硬朗），气流一冲而出", "chair vs. share · cheat vs. sheet"),
    "dʒ" to PhonemeTip("tʃ 的浊音版（jeep 的 j），声带振动", "jazz vs. chart · joke vs. choke"),
    "z" to PhonemeTip("与 s 同口型但声带振动——中文无浊辅音，喉咙要真 buzz 起来", "zoo vs. sue · buzz vs. bus"),
    "eɪ" to PhonemeTip("从 e 滑向 ɪ，动程要完整（late/take），不要读成单元音「诶」", "late vs. let · fate vs. fed"),
    "aɪ" to PhonemeTip("从 a 滑向 ɪ，前半开口大（like/time），不要读成「爱」的扁音", "like vs. 莱克 · time vs. 泰姆"),
    "aʊ" to PhonemeTip("从 a 滑向 ʊ（now/out），收尾嘴唇收圆", "now vs. 闹 · about vs. 额抱特"),
    "oʊ" to PhonemeTip("从 o 滑向 ʊ，收尾圆唇（go/know），动程比「欧」更后", "go vs. 够 · so vs. 搜")
)

internal fun getPhonemeTip(phoneme: String): PhonemeTip {
    val key = phoneme.replace("/", "").trim()
    return PHONEME_TIPS[key] ?: FALLBACK_PHONEME_TIP
}

/**
 * AI 发音诊断报告卡片（1:1 复刻微信小程序 diagnostic-report-card）：
 * - 头部：左侧绿底监护心电图标 +「AI 发音诊断报告」+ 右上角琥珀 PRO 图标标签；
 * - 空态：「诊断数据积累中」+ 引导副文案；
 * - 有数据态：免费展示 Top3 实分+专项建议，其余锁定遮罩+解锁引导卡；PRO 展示 Top10 + 近 6 个月进步曲线。
 */
@Composable
internal fun DiagnosticReportCard(
    phonemeStats: List<PhonemeStat>,
    isPremium: Boolean,
    showTrend: Boolean = false,
    trendLoading: Boolean = false,
    trend: List<DiagnosticTrendPoint> = emptyList(),
    onToggleTrend: () -> Unit = {}
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val primary = MaterialTheme.colorScheme.primary
    val context = LocalContext.current

    val topStats = phonemeStats.sortedBy { it.avgScore }.take(DIAGNOSTIC_TOP_N)
    val lockedCount = (topStats.size - FREE_VISIBLE_PHONEMES).coerceAtLeast(0)

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 头部：绿底心电图标 + AI 发音诊断报告 + 右上角 PRO 图标标签
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .background(primary.copy(alpha = 0.10f), RoundedCornerShape(10.dp))
                ) {
                    Icon(
                        imageVector = Icons.Filled.MonitorHeart,
                        contentDescription = null,
                        tint = primary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "AI 发音诊断报告",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                // 右上角琥珀 PRO 图标标签
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = DrcAmber
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = if (isPremium) Icons.Filled.WorkspacePremium else Icons.Filled.Lock,
                            contentDescription = "PRO",
                            tint = Color.White,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "PRO",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }

            if (topStats.isEmpty()) {
                // 空态：诊断数据积累中
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (isDark) MaterialTheme.colorScheme.surfaceVariant
                            else MaterialTheme.colorScheme.background
                        )
                        .padding(horizontal = 16.dp, vertical = 34.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Filled.MonitorHeart,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "诊断数据积累中",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "完成更多语音评测后，这里会逐个指出你的薄弱音素",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                // 有数据态：Top10 音素行（免费前 3 可见，其余锁定）
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    topStats.forEachIndexed { idx, stat ->
                        val visible = isPremium || idx < FREE_VISIBLE_PHONEMES
                        DiagnosticPhonemeRow(
                            stat = stat,
                            visible = visible,
                            isDark = isDark
                        )
                    }

                    // 免费用户解锁引导卡
                    if (!isPremium && lockedCount > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (isDark) DrcAmber.copy(alpha = 0.08f)
                                    else Color(0xFFFFFBEB)
                                )
                                .border(
                                    width = 1.dp,
                                    color = DrcAmber.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable {
                                    Toast.makeText(
                                        context,
                                        "请前往「我的 → 升级会员」解锁完整 AI 发音诊断报告",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                                .padding(horizontal = 12.dp, vertical = 12.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(34.dp)
                                    .background(DrcAmber.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = DrcAmber,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "还有 $lockedCount 个薄弱音素的专项建议已锁定",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "PRO 解锁：Top10 逐个击破方案 + 逐月进步曲线",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = DrcAmber
                            ) {
                                Text(
                                    text = "解锁完整诊断",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    // PRO 专属：近 6 个月进步曲线
                    if (isPremium) {
                        Column(modifier = Modifier.padding(top = 4.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(onClick = onToggleTrend)
                                    .padding(vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = if (showTrend) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                                    contentDescription = null,
                                    tint = primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "近 6 个月进步曲线",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = primary
                                )
                            }
                            if (showTrend) {
                                Spacer(modifier = Modifier.height(8.dp))
                                when {
                                    trendLoading -> Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(160.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                                    }
                                    trend.isEmpty() -> Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(120.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "近 6 个月暂无带综合分的评测记录",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                        )
                                    }
                                    else -> DiagnosticTrendChart(
                                        points = trend,
                                        isDark = isDark,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(180.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticPhonemeRow(
    stat: PhonemeStat,
    visible: Boolean,
    isDark: Boolean
) {
    val rowBg = if (visible) {
        if (isDark) Color(0x59151310) else Color(0x73FAF8F3)
    } else {
        if (isDark) Color(0xFF26221C) else Color(0xFFFAF8F3)
    }
    val borderColor = if (visible) {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
    }
    val phonemeColor = when {
        !visible -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)
        stat.avgScore < 60 -> if (isDark) DrcErrorDarkText else DrcErrorLightText
        else -> if (isDark) DrcAmberLightText else DrcAmberDarkText
    }
    val barColor = when {
        stat.avgScore >= 80 -> DrcGoodBar
        stat.avgScore >= 60 -> DrcAmber
        else -> DrcErrorBar
    }
    val barFraction = if (visible) {
        (stat.avgScore / 100f).coerceIn(0.04f, 1f)
    } else {
        ((stat.avgScore * 0.4f) / 100f).coerceIn(0.08f, 0.45f)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(rowBg)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .padding(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = if (visible) "/${stat.phoneme}/" else "/••/",
                fontFamily = FontFamily.Monospace,
                fontSize = 17.sp,
                fontWeight = FontWeight.Black,
                color = phonemeColor,
                modifier = Modifier.width(56.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(barFraction)
                                .fillMaxHeight()
                                .alpha(if (visible) 1f else 0.35f)
                                .clip(RoundedCornerShape(50))
                                .background(barColor)
                        )
                    }
                    Text(
                        text = if (visible) "${stat.avgScore}分" else "••分",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        color = if (visible) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f),
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(36.dp)
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = if (visible) "评测 ${stat.count} 次 · 低分 ${stat.lowScoreCount} 次" else "评测 • 次 · 低分 • 次",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (visible) 0.6f else 0.28f)
                )
            }
            if (!visible) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "已锁定",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.size(15.dp)
                )
            }
        }

        if (visible) {
            val tip = getPhonemeTip(stat.phoneme)
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isDark) DrcAmber.copy(alpha = 0.08f) else Color(0xB3FFFBEB))
                    .border(
                        1.dp,
                        if (isDark) DrcAmber.copy(alpha = 0.22f) else Color(0x80FDE68A),
                        RoundedCornerShape(8.dp)
                    )
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Lightbulb,
                    contentDescription = null,
                    tint = DrcAmber,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(14.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tip.tip,
                        fontSize = 11.5.sp,
                        lineHeight = 17.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "对比练习：${tip.contrast}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                    )
                }
            }
        }
    }
}

@Composable
private fun DiagnosticTrendChart(
    points: List<DiagnosticTrendPoint>,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val gridColor = if (isDark) Color(0x33A8A29E) else Color(0x266B7280)
    Column(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f || points.isEmpty()) return@Canvas

            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
            for (v in 0..100 step 25) {
                val y = h - (v / 100f) * h
                drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx(), pathEffect = dash)
            }

            val coords = points.mapIndexed { idx, pt ->
                val x = if (points.size == 1) w / 2f else (w * idx) / (points.size - 1)
                val y = h - (pt.avgScore.coerceIn(0, 100) / 100f) * h
                Offset(x, y)
            }

            val path = Path().apply {
                moveTo(coords.first().x, coords.first().y)
                for (i in 1 until coords.size) {
                    val prev = coords[i - 1]
                    val cur = coords[i]
                    val mx = (prev.x + cur.x) / 2f
                    quadraticTo(mx, prev.y, mx, (prev.y + cur.y) / 2f)
                    quadraticTo(mx, cur.y, cur.x, cur.y)
                }
            }
            drawPath(
                path = path,
                color = DrcTrendIndigo,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
            )
            coords.forEach { pt ->
                drawCircle(color = DrcTrendIndigo, radius = 4.dp.toPx(), center = pt)
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            points.forEach { pt ->
                Text(
                    text = pt.month,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }
        }
    }
}
