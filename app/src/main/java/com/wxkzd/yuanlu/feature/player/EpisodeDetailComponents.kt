package com.wxkzd.yuanlu.feature.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wxkzd.yuanlu.domain.model.DeepDiveContent
import com.wxkzd.yuanlu.domain.model.Episode
import com.wxkzd.yuanlu.domain.model.TranscriptPreview
import com.wxkzd.yuanlu.ui.components.CoverImage
import com.wxkzd.yuanlu.ui.components.LocalPremiumModalTracker
import com.wxkzd.yuanlu.ui.components.PremiumInterceptContent
import com.wxkzd.yuanlu.ui.components.PremiumModalScenarios
import kotlin.math.ceil
import kotlin.math.max

/** 剥离译文里的说话人标记 `[SPEAKER_n]:`（对齐小程序 transcript-preview stripSpeaker） */
internal fun stripSpeakerTag(text: String?): String =
    text.orEmpty().replace(Regex("\\[SPEAKER_\\d+]:\\s*"), "")

/** 估算 A5 文稿页数（对齐 Web/小程序公式：max(1, 1 + ceil(max(0, total - 8) / 12))） */
internal fun calcTranscriptPageCount(totalSubtitles: Int): Int {
    val extra = max(0, totalSubtitles - 8)
    return max(1, 1 + ceil(extra / 12.0).toInt())
}

private data class DeepDiveChipSpec(
    val key: String,
    val label: String,
    val icon: ImageVector
)

private val DEEP_DIVE_CHIPS = listOf(
    DeepDiveChipSpec("vocabulary", "难点词汇预扫", Icons.AutoMirrored.Filled.MenuBook),
    DeepDiveChipSpec("sentences", "长难句拆解", Icons.AutoMirrored.Filled.FormatListBulleted),
    DeepDiveChipSpec("shadowing", "跟读句推荐", Icons.Filled.Headphones),
    DeepDiveChipSpec("quiz", "理解测验", Icons.Filled.AutoAwesome)
)

/**
 * AI 精讲本集模块（复刻小程序 components/ai-deep-dive）：
 * - 非会员展示 PRO 徽标与锁图标，点击给出会员提示；
 * - 会员点击先 probe=1 探测缓存：未命中提示「首次生成约需 30-60 秒」，命中安静加载；
 * - 展开后四标签切换分类过滤，理解测验支持单次作答与即时解析反馈。
 */
@Composable
internal fun AiDeepDiveSection(
    isLoggedIn: Boolean,
    isMember: Boolean,
    content: DeepDiveContent?,
    isOpen: Boolean,
    isLoading: Boolean,
    isGenerating: Boolean,
    error: String?,
    activeFilter: String,
    quizAnswers: Map<Int, Int>,
    onHeaderClick: () -> Unit,
    onChipClick: (String) -> Unit,
    onPickQuizOption: (Int, Int) -> Unit,
    onRetry: () -> Unit
) {
    val isDark = isDarkAppearance()
    val primary = if (isDark) Primary400 else Primary600
    val titleColor = if (isDark) Ink50 else Ink900
    val bodyColor = if (isDark) Ink300 else Ink600
    val subColor = if (isDark) Ink400 else Ink500
    val cardBg = if (isDark) Ink900 else Color.White
    val borderColor = if (isDark) Ink800 else Ink200
    val purpleTint = Color(0xFF7C3AED)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(1.dp, borderColor, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        // 标题行
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onHeaderClick),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .background(purpleTint.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = purpleTint,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "AI 精讲本集",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = titleColor,
                modifier = Modifier.weight(1f)
            )
            if (!isMember) {
                Text(
                    text = "PRO",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = Accent700,
                    modifier = Modifier
                        .background(Accent100, RoundedCornerShape(50))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Icon(
                imageVector = when {
                    !isLoggedIn || !isMember -> Icons.Filled.Lock
                    isOpen -> Icons.Filled.ExpandLess
                    else -> Icons.Filled.ExpandMore
                },
                contentDescription = if (isOpen) "收起 AI 精讲" else "展开 AI 精讲",
                tint = subColor,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 2x2 分类标签（未加载时点击触发加载，展开后作过滤器）
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DEEP_DIVE_CHIPS.chunked(2).forEach { rowChips ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowChips.forEach { chip ->
                        val selected = isOpen && activeFilter == chip.key
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (selected) primary.copy(alpha = 0.14f)
                                    else (if (isDark) Ink800 else Ink50)
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (selected) primary else Color.Transparent,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable { onChipClick(chip.key) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = chip.icon,
                                contentDescription = null,
                                tint = if (selected) primary else subColor,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = chip.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) primary else bodyColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // 加载/首次生成提示
        if (isLoading) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(primary.copy(alpha = 0.08f))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = primary
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (isGenerating) "首次生成约需 30-60 秒，正在提炼本集精华..."
                    else "正在加载精讲内容...",
                    style = MaterialTheme.typography.bodySmall,
                    color = bodyColor
                )
            }
        }

        // 错误态
        if (!isLoading && error != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onRetry) {
                    Text("重试", color = primary, fontWeight = FontWeight.Bold)
                }
            }
        }

        // 展开正文
        if (isOpen && content != null) {
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = borderColor)
            Spacer(modifier = Modifier.height(12.dp))

            val showVocab = activeFilter == "all" || activeFilter == "vocabulary"
            val showSentences = activeFilter == "all" || activeFilter == "sentences"
            val showShadowing = activeFilter == "all" || activeFilter == "shadowing"
            val showQuiz = activeFilter == "all" || activeFilter == "quiz"

            var renderedAny = false

            if (showVocab && content.vocabulary.isNotEmpty()) {
                renderedAny = true
                DeepDiveBlockTitle("难点词汇预扫", primary)
                content.vocabulary.forEach { item ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isDark) Ink800.copy(alpha = 0.6f) else Ink50)
                            .padding(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = item.word,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = titleColor
                            )
                            item.phonetic?.takeIf { it.isNotBlank() }?.let { ph ->
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(text = ph, style = MaterialTheme.typography.labelSmall, color = subColor)
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(text = item.meaning, style = MaterialTheme.typography.bodySmall, color = bodyColor)
                        item.reason?.takeIf { it.isNotBlank() }?.let { reason ->
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(text = reason, style = MaterialTheme.typography.labelSmall, color = subColor)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            if (showSentences && content.sentences.isNotEmpty()) {
                renderedAny = true
                DeepDiveBlockTitle("长难句拆解", primary)
                content.sentences.forEach { item ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isDark) Ink800.copy(alpha = 0.6f) else Ink50)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = item.text,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = titleColor
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(text = item.analysis, style = MaterialTheme.typography.bodySmall, color = bodyColor)
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            if (showShadowing && content.shadowing.isNotEmpty()) {
                renderedAny = true
                DeepDiveBlockTitle("跟读句推荐", primary)
                content.shadowing.forEach { item ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isDark) Ink800.copy(alpha = 0.6f) else Ink50)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = item.text,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = titleColor
                        )
                        item.reason?.takeIf { it.isNotBlank() }?.let { reason ->
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(text = reason, style = MaterialTheme.typography.labelSmall, color = subColor)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            if (showQuiz && content.quiz.isNotEmpty()) {
                renderedAny = true
                DeepDiveBlockTitle("理解测验", primary)
                val letters = listOf("A", "B", "C", "D", "E")
                content.quiz.forEachIndexed { qi, q ->
                    val picked = quizAnswers[qi]
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isDark) Ink800.copy(alpha = 0.6f) else Ink50)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = "${qi + 1}. ${q.question}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = titleColor
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        q.options.forEachIndexed { oi, option ->
                            val isCorrect = oi == q.answer
                            val isPicked = picked == oi
                            val optBg = when {
                                picked == null -> cardBg
                                isCorrect -> Primary600.copy(alpha = 0.16f)
                                isPicked -> MaterialTheme.colorScheme.error.copy(alpha = 0.15f)
                                else -> cardBg
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(optBg)
                                    .border(1.dp, borderColor, RoundedCornerShape(8.dp))
                                    .clickable(enabled = picked == null) { onPickQuizOption(qi, oi) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${letters.getOrElse(oi) { "${oi + 1}" }}. $option",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = titleColor,
                                    modifier = Modifier.weight(1f)
                                )
                                if (picked != null && isCorrect) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = "正确答案",
                                        tint = primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                        if (picked != null && !q.explanation.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "解析：${q.explanation}",
                                style = MaterialTheme.typography.labelSmall,
                                color = subColor
                            )
                        }
                    }
                }
            }

            if (!renderedAny) {
                Text(
                    text = "当前分类暂无精讲条目",
                    style = MaterialTheme.typography.bodySmall,
                    color = subColor,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun DeepDiveBlockTitle(title: String, color: Color) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = color,
        modifier = Modifier.padding(bottom = 4.dp)
    )
}

/**
 * 免费用户文稿版式预览弹层（复刻小程序 components/transcript-preview）：
 * 展示 A5 双语文稿纸张样式（前 5 句 + 页数估算 + 底部渐隐）与会员 PDF 导出提示。
 */
/**
 * 免费用户文稿版式预览弹窗（1:1 复刻微信小程序 components/transcript-preview）：
 * 顶部绿底星芒「文稿预览」徽标 + 右上角关闭按钮 → 恒白 A5 PDF 纸张复刻（页眉/标题+封面/双语句/页脚 + 底部渐隐）
 * → 下半「文稿下载是会员专属」同源会员拦截卡（紫星芒 + 文稿 PDF 下载 + 价格锚点 + 橙色「解锁下载」+ 暂不开通）。
 */
@Composable
internal fun TranscriptPreviewSheet(
    episode: Episode,
    preview: TranscriptPreview?,
    isLoading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    onSubscribe: () -> Unit = {},
    onViewOnlineSubtitles: () -> Unit = {},
    onClose: () -> Unit
) {
    val tracker = LocalPremiumModalTracker.current
    LaunchedEffect(Unit) {
        tracker("episode_audio_download")
    }
    val interceptScenario = remember { PremiumModalScenarios.transcriptDownloadIntercept() }

    Surface(
        color = Color.White,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, Ink200),
        shadowElevation = 12.dp,
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 360.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 640.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 18.dp)
            ) {
                // 顶部：绿底星芒「文稿预览」胶囊 + 右上角关闭按钮
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        color = Color(0xFFEDF7F2),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = Primary600,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "文稿预览",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Primary600
                            )
                        }
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onClose)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "关闭",
                            tint = Ink400,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 中部：恒白 A5 PDF 纸张复刻卡
                when {
                    isLoading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.dp, Ink200, RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = Primary600)
                        }
                    }
                    error != null -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.dp, Ink200, RoundedCornerShape(14.dp))
                                .padding(vertical = 28.dp, horizontal = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = error,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            TextButton(onClick = onRetry) { Text("重试", color = Primary600) }
                        }
                    }
                    else -> {
                        val podcastTitle = preview?.podcastTitle?.ifBlank { null } ?: episode.podcastTitle ?: "远路播客"
                        val episodeTitle = preview?.episodeTitle?.ifBlank { null } ?: episode.title
                        val coverUrl = preview?.coverUrl?.ifBlank { null } ?: episode.coverUrl
                        val pageCount = calcTranscriptPageCount(preview?.totalSubtitles ?: 0)
                        val lines = preview?.subtitles.orEmpty().take(5)

                        Surface(
                            color = Color.White,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, Ink200),
                            shadowElevation = 3.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(232.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp)
                                ) {
                                    // PDF 页眉
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "远路播客 | $podcastTitle",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = Color(0xFF003366),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "AI翻译 仅供参考",
                                            fontSize = 9.sp,
                                            color = Color(0xFF666666)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(5.dp))
                                    HorizontalDivider(color = Color(0xFFCFC7B4), thickness = 0.5.dp)
                                    Spacer(modifier = Modifier.height(8.dp))

                                    // 标题块 + 右侧 16:9 封面缩略图
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(end = 10.dp)
                                        ) {
                                            Text(
                                                text = podcastTitle,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF212121),
                                                lineHeight = 16.sp,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = episodeTitle,
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color(0xFF003366),
                                                lineHeight = 14.sp,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (!coverUrl.isNullOrBlank()) {
                                            CoverImage(
                                                url = coverUrl,
                                                contentDescription = episodeTitle,
                                                fallbackUrl = episode.coverFallbackUrl,
                                                cornerRadius = 4.dp,
                                                modifier = Modifier
                                                    .width(64.dp)
                                                    .height(36.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))
                                    HorizontalDivider(color = Color(0xFF4A4436), thickness = 1.dp)
                                    Spacer(modifier = Modifier.height(8.dp))

                                    // 双语句块
                                    if (lines.isEmpty()) {
                                        Text(
                                            text = "暂无预览数据",
                                            fontSize = 11.sp,
                                            color = Color(0xFF999999)
                                        )
                                    } else {
                                        lines.forEach { line ->
                                            Text(
                                                text = line.textEn,
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Serif,
                                                lineHeight = 16.5.sp,
                                                color = Color.Black
                                            )
                                            val cn = stripSpeakerTag(line.textCn)
                                            if (cn.isNotBlank()) {
                                                Text(
                                                    text = cn,
                                                    fontSize = 9.5.sp,
                                                    lineHeight = 14.5.sp,
                                                    color = Color.Black.copy(alpha = 0.72f),
                                                    modifier = Modifier.padding(top = 2.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(8.dp))
                                        }
                                    }
                                }

                                // 页脚（位于渐隐层下方，还原纸张真实感）
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "远路播客 · wxkzd.com",
                                        fontSize = 8.sp,
                                        color = Color(0xFF666666)
                                    )
                                    Text(
                                        text = "共 ${pageCount} 页 · 第 1 页",
                                        fontSize = 8.sp,
                                        color = Color(0xFF666666)
                                    )
                                }

                                // 底部白色渐隐遮罩
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .height(80.dp)
                                        .background(
                                            Brush.verticalGradient(
                                                0f to Color.Transparent,
                                                0.55f to Color.White.copy(alpha = 0.85f),
                                                1f to Color.White
                                            )
                                        )
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // 下半：复刻小程序同源会员拦截卡
                PremiumInterceptContent(
                    scenario = interceptScenario,
                    onDismiss = onClose,
                    onSubscribe = onSubscribe,
                    forceLightCard = true
                )
            }
        }
    }
}

/** 会员文稿操作弹层：打开 PDF / 另存 PDF / 在线查看字幕 */
@Composable
internal fun TranscriptMemberSheet(
    isExportingPdf: Boolean,
    onOpenPdf: () -> Unit,
    onSavePdf: () -> Unit,
    onViewOnlineSubtitles: () -> Unit,
    onClose: () -> Unit
) {
    val isDark = isDarkAppearance()
    val primary = if (isDark) Primary400 else Primary600
    val titleColor = if (isDark) Ink50 else Ink900
    val subColor = if (isDark) Ink400 else Ink500

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "双语文稿",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = titleColor,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "关闭",
                tint = subColor,
                modifier = Modifier
                    .size(24.dp)
                    .clickable(onClick = onClose)
            )
        }
        Text(
            text = "会员专享：可导出 A5 排版双语 PDF 打开阅读或保存到本地文档。",
            style = MaterialTheme.typography.bodySmall,
            color = subColor
        )
        Button(
            onClick = onOpenPdf,
            enabled = !isExportingPdf,
            colors = ButtonDefaults.buttonColors(containerColor = primary),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (isExportingPdf) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                Spacer(modifier = Modifier.width(8.dp))
                Text("正在生成 PDF...")
            } else {
                Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("生成并打开 A5 文稿 PDF", fontWeight = FontWeight.Bold)
            }
        }
        OutlinedButton(
            onClick = onSavePdf,
            enabled = !isExportingPdf,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("导出 PDF 到本地文件")
        }
        OutlinedButton(
            onClick = onViewOnlineSubtitles,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("在线查看双语字幕")
        }
    }
}
