package com.wxkzd.yuanlu.feature.profile

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wxkzd.yuanlu.domain.model.LearningReportDay
import com.wxkzd.yuanlu.ui.components.ErrorBox
import com.wxkzd.yuanlu.ui.components.LoadingBox

private val ReportAccentIndigo = Color(0xFF4F46E5)
private val ReportAmberBg = Color(0xFFFFFBEB)
private val ReportAmberBorder = Color(0xFFFCD34D)
private val ReportAmberInk = Color(0xFFB45309)

/**
 * 「学习报表」页面（复刻小程序 pages/profile/learning-report）：
 * - 全员可见：近 7 天 2×2 简报卡片 + 近 7 天逐日面积折线图；
 * - PRO 会员：月/季/年趋势切换面积图 + 全年 GitHub 风格学习热力图 + 规则智能建议（最多 3 条）；
 * - 免费用户：底部琥珀色升级锁定卡片引导开通 PRO。
 */
@Composable
fun LearningReportRoute(
    onBack: () -> Unit,
    onOpenSubscription: () -> Unit = {},
    viewModel: LearningReportViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshSubscriptionOnResume()
    }

    LearningReportScreen(
        state = state,
        onBack = onBack,
        onRetry = viewModel::retry,
        onSelectRange = viewModel::selectRange,
        onUnlockClick = onOpenSubscription,
        onDismissProPrompt = viewModel::dismissProPrompt
    )
}

@Composable
fun LearningReportScreen(
    state: LearningReportUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onSelectRange: (TrendRange) -> Unit,
    onUnlockClick: () -> Unit,
    onDismissProPrompt: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        // 顶部标题栏
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 16.dp, top = 4.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "学习报表",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = if (state.isPremium) {
                        "PRO · 全年趋势、热力图与智能建议"
                    } else {
                        "近 7 天学习简报 · 升级 PRO 解锁全年报表"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        when {
            state.isLoading -> LoadingBox()
            state.error != null -> ErrorBox(message = state.error, onRetry = onRetry)
            else -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. 近 7 天 2×2 简报卡片
                BriefStatsGrid(brief = state.brief)

                // 2. 近 7 天逐日学习面积图
                ReportSectionCard(title = "近 7 天逐日学习", trailing = "单位：分钟") {
                    LearningAreaChart(
                        days = state.recent7Days,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                    )
                }

                if (state.isPremium) {
                    // 3. PRO 趋势报表（月 / 季 / 年）
                    ReportSectionCard(
                        title = "趋势报表",
                        headerTrailing = {
                            TrendRangeSegmented(
                                selected = state.selectedRange,
                                onSelect = onSelectRange
                            )
                        }
                    ) {
                        LearningAreaChart(
                            days = state.trendDays,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                        )
                    }

                    // 4. PRO 全年学习热力图
                    ReportSectionCard(title = "全年学习热力图", trailing = "最近一年") {
                        AnnualHeatmap(heatmap = state.heatmap)
                    }

                    // 5. PRO 智能学习建议
                    SmartSuggestionsCard(suggestions = state.suggestions)
                } else {
                    // 免费用户 PRO 锁定引导卡
                    FreeReportLockCard(onUnlockClick = onUnlockClick)
                }

                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    if (state.showProPrompt) {
        AlertDialog(
            onDismissRequest = onDismissProPrompt,
            title = { Text("解锁 PRO 完整学习报表", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "升级 PRO 会员即可查看月 / 季 / 年学习趋势图、全年学习热力图与个性化学习建议。",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = onDismissProPrompt) {
                    Text("知道了")
                }
            }
        )
    }
}

@Composable
private fun BriefStatsGrid(brief: BriefReportStats) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            BriefMetricCard(
                label = "近 7 天时长",
                value = if (brief.hours > 0) "${brief.hours}小时${brief.minsPart}分" else "${brief.minsPart}分",
                accent = ReportAccentIndigo,
                modifier = Modifier.weight(1f)
            )
            BriefMetricCard(
                label = "目标达成",
                value = "${brief.activeDays} / 7 天",
                accent = Color(0xFF15803D),
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            BriefMetricCard(
                label = "连续打卡",
                value = "${brief.streakDays} 天",
                accent = Color(0xFFD97706),
                modifier = Modifier.weight(1f)
            )
            BriefMetricCard(
                label = "新收生词",
                value = "${brief.wordsLearned} 个",
                accent = Color(0xFF0284C7),
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun BriefMetricCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ReportSectionCard(
    title: String,
    trailing: String? = null,
    headerTrailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (headerTrailing != null) {
                    headerTrailing()
                } else if (trailing != null) {
                    Text(
                        text = trailing,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun TrendRangeSegmented(
    selected: TrendRange,
    onSelect: (TrendRange) -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        TrendRange.entries.forEach { range ->
            val isSelected = range == selected
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isSelected) MaterialTheme.colorScheme.surface else Color.Transparent)
                    .clickable { onSelect(range) }
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = range.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (isSelected) ReportAccentIndigo else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** 面积折线图（对齐小程序 Canvas 样式：#4f46e5 2dp 折线 + 15% 填充 + 5 档虚线网格） */
@Composable
private fun LearningAreaChart(
    days: List<LearningReportDay>,
    modifier: Modifier = Modifier
) {
    if (days.isEmpty()) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text(
                text = "暂无学习数据",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    val maxMins = days.maxOf { it.minutes }
    val yMax = LearningReportCore.computeNiceYMax(maxMins)
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    val stride = LearningReportCore.xAxisLabelStride(days.size)

    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            // Y 轴刻度（顶/中/底）
            Column(
                modifier = Modifier
                    .width(28.dp)
                    .fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text("${yMax}", style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${yMax / 2}", style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("0", style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(modifier = Modifier.width(6.dp))
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
            ) {
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) return@Canvas

                // 5 条水平虚线网格
                val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                for (i in 0..4) {
                    val y = h * (i / 4f)
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dash
                    )
                }

                val stepX = if (days.size <= 1) 0f else w / (days.size - 1)
                val points = days.mapIndexed { idx, d ->
                    val x = if (days.size == 1) w / 2f else idx * stepX
                    val y = h - (d.minutes.coerceAtLeast(0).toFloat() / yMax.toFloat()).coerceIn(0f, 1f) * h
                    Offset(x, y)
                }

                val linePath = Path().apply {
                    moveTo(points.first().x, points.first().y)
                    for (i in 1 until points.size) {
                        val prev = points[i - 1]
                        val curr = points[i]
                        val midX = (prev.x + curr.x) / 2f
                        cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                    }
                }

                val fillPath = Path().apply {
                    addPath(linePath)
                    lineTo(points.last().x, h)
                    lineTo(points.first().x, h)
                    close()
                }
                drawPath(path = fillPath, color = ReportAccentIndigo.copy(alpha = 0.15f))
                drawPath(
                    path = linePath,
                    color = ReportAccentIndigo,
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )

                if (days.size <= 14) {
                    points.forEach { pt ->
                        drawCircle(color = ReportAccentIndigo, radius = 3.dp.toPx(), center = pt)
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        // X 轴日期刻度
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 34.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val labelIndices = days.indices.filter { idx ->
                idx == 0 || idx == days.lastIndex || idx % stride == 0
            }.distinct()
            labelIndices.forEach { idx ->
                Text(
                    text = LearningReportCore.shortDateLabel(days[idx].date),
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun AnnualHeatmap(heatmap: HeatmapData) {
    if (heatmap.weeks.isEmpty()) {
        Text(
            text = "暂无全年学习记录",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    val cellSize = 11.dp
    val cellGap = 3.dp
    val weekdayLabels = listOf("一", "", "三", "", "五", "", "日")
    val levelColors = listOf(
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        Color(0xFFC7D2FE),
        Color(0xFF818CF8),
        Color(0xFF4F46E5),
        Color(0xFF312E81)
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.fillMaxWidth()) {
            // 左侧星期标签（空出顶部月份行高）
            Column(
                modifier = Modifier.padding(top = 16.dp, end = 6.dp),
                verticalArrangement = Arrangement.spacedBy(cellGap)
            ) {
                weekdayLabels.forEach { label ->
                    Box(modifier = Modifier.height(cellSize), contentAlignment = Alignment.Center) {
                        Text(
                            text = label,
                            fontSize = 9.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            // 可横向滚动的周列网格（默认滚到最右侧查看最近月份）
            val scrollState = rememberScrollState(initial = Int.MAX_VALUE)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(scrollState),
                horizontalArrangement = Arrangement.spacedBy(cellGap)
            ) {
                heatmap.weeks.forEach { week ->
                    Column(
                        verticalArrangement = Arrangement.spacedBy(cellGap),
                        horizontalAlignment = Alignment.Start
                    ) {
                        Box(modifier = Modifier.height(14.dp), contentAlignment = Alignment.CenterStart) {
                            if (week.monthLabel != null) {
                                Text(
                                    text = week.monthLabel,
                                    fontSize = 9.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                        week.cells.forEach { cell ->
                            Box(
                                modifier = Modifier
                                    .size(cellSize)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(
                                        if (cell.level < 0) Color.Transparent
                                        else levelColors[cell.level.coerceIn(0, 4)]
                                    )
                            )
                        }
                    }
                }
            }
        }
        // 图例：少 [0..4] 多
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("少", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.width(6.dp))
            levelColors.forEach { color ->
                Box(
                    modifier = Modifier
                        .padding(horizontal = 1.5.dp)
                        .size(10.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(color)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text("多", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SmartSuggestionsCard(suggestions: List<String>) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = ReportAccentIndigo,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "智能学习建议",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            suggestions.forEach { tip ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 6.dp)
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(ReportAccentIndigo)
                    )
                    Text(
                        text = tip,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 19.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun FreeReportLockCard(onUnlockClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(ReportAmberBg)
            .border(1.dp, ReportAmberBorder, RoundedCornerShape(20.dp))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(ReportAmberBorder.copy(alpha = 0.35f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                tint = ReportAmberInk,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "月 / 季 / 年趋势报表 · 全年热力图 · 智能学习建议",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = ReportAmberInk,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "你的每一步积累都值得被看清——PRO 解锁完整学习报表，回顾一年来的坚持",
            style = MaterialTheme.typography.bodySmall,
            color = ReportAmberInk.copy(alpha = 0.85f),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(14.dp))
        Button(
            onClick = onUnlockClick,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = ReportAmberInk,
                contentColor = Color.White
            )
        ) {
            Text("解锁学习报表", fontWeight = FontWeight.Bold)
        }
    }
}
