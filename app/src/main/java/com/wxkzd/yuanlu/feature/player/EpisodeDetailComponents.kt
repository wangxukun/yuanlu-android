package com.wxkzd.yuanlu.feature.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wxkzd.yuanlu.domain.model.DeepDiveContent
import com.wxkzd.yuanlu.domain.model.DeepDiveSentenceSource
import com.wxkzd.yuanlu.domain.model.DeepDiveVocabularyItem
import com.wxkzd.yuanlu.domain.model.Episode
import com.wxkzd.yuanlu.domain.model.TranscriptPreview
import com.wxkzd.yuanlu.feature.sentence.SentenceCenter
import com.wxkzd.yuanlu.feature.vocabulary.WordLookupController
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

/** 对齐 Web EpisodeDeepDiveStudy 单词拆分正则（支持撇号与连字符词） */
internal val DEEP_DIVE_WORD_REGEX = Regex("""[A-Za-z0-9]+(?:[’'\-][A-Za-z0-9]+)*""")

internal fun deepDiveSentenceKey(source: DeepDiveSentenceSource, text: String): String =
    if (source.subtitleId != null) "cue-${source.subtitleId}"
    else SentenceCenter.rangeKey(source.startTime, source.endTime, text)

/**
 * AI 精讲本集模块（1:1 复刻 Web 移动端 EpisodeDeepDive + EpisodeDeepDiveStudy）：
 * - 扁平化无外框布局：顶部大标题 + 折叠/锁图标，第二行紫绿渐变圆形星星 + 2×2 药丸分类过滤；
 * - 难点词汇预扫：英/美发音（有道+TTS兜底）+ 书签弹查词弹窗确认收藏；
 * - 长难句拆解 / 本集跟读句推荐：左侧原声朗读 + 可点词查词英文句 + 译文 + 拆解/提示 + 右侧句子收藏；
 * - 理解测验：单次作答即时反馈与解析；展开态底部「收起内容」收合栏。
 */
@OptIn(ExperimentalLayoutApi::class)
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
    savedWords: Set<String>,
    savedSubtitleIds: Set<Int>,
    savedRanges: Set<String>,
    pendingSentenceKeys: Set<String>,
    activeAudio: DeepDiveAudioState?,
    onHeaderClick: () -> Unit,
    onCollapse: () -> Unit,
    onChipClick: (String) -> Unit,
    onPickQuizOption: (Int, Int) -> Unit,
    onRetry: () -> Unit,
    onPronounceWord: (key: String, word: String, accent: String) -> Unit,
    onLookupWord: (word: String, contextEn: String, contextCn: String, timestampSec: Double, requireDefinition: Boolean) -> Unit,
    onPlaySentence: (key: String, source: DeepDiveSentenceSource) -> Unit,
    onToggleSentenceBookmark: (text: String, translation: String?, source: DeepDiveSentenceSource) -> Unit
) {
    val isDark = isDarkAppearance()
    val primary = if (isDark) Primary400 else Primary700
    val chipPrimary = if (isDark) Primary300 else Primary600
    val titleColor = if (isDark) Ink50 else Ink900
    val bodyColor = if (isDark) Ink300 else Ink700
    val subColor = if (isDark) Ink400 else Ink500
    val surfaceBg = if (isDark) Ink900.copy(alpha = 0.72f) else Color(0xFFFAF9F5)
    val chipIdleBg = if (isDark) Ink900.copy(alpha = 0.6f) else Color.Transparent
    val chipSelectedBg = if (isDark) Primary900.copy(alpha = 0.25f) else Primary50
    val chipSelectedBorder = if (isDark) Primary700 else Primary400.copy(alpha = 0.65f)
    val dividerColor = if (isDark) Ink800 else Ink200
    val cardBorder = if (isDark) Ink800 else Ink100

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        // ---- 第一行：标题 + PRO 徽标 + 锁/加载/展开箭头 + 底部分割线 ----
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = !isLoading, onClick = onHeaderClick)
                .padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "AI 精讲本集",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = titleColor,
                modifier = Modifier.weight(1f)
            )
            if (isLoggedIn && !isMember) {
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
            when {
                isLoading -> CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = subColor
                )
                !isLoggedIn || !isMember -> Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "会员专属",
                    tint = Color(0xFFF59E0B),
                    modifier = Modifier.size(18.dp)
                )
                else -> Icon(
                    imageVector = if (isOpen && content != null) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (isOpen && content != null) "收起 AI 精讲" else "展开 AI 精讲",
                    tint = subColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        HorizontalDivider(color = dividerColor)
        Spacer(modifier = Modifier.height(14.dp))

        // ---- 首次生成进度提示（缓存命中安静加载时不闪现） ----
        if (isLoading && isGenerating) {
            Text(
                text = "AI 正在精读字幕并生成精讲内容，首次生成约需 30-60 秒...",
                style = MaterialTheme.typography.bodySmall,
                color = subColor,
                modifier = Modifier.padding(bottom = 12.dp)
            )
        }

        // ---- 第二行：紫绿渐变圆形星星图标 + 右侧 2×2 药丸分类过滤网格 ----
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF7C3AED), Primary500)
                        )
                    )
                    .clickable(enabled = !isLoading, onClick = onHeaderClick),
                contentAlignment = Alignment.Center
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DEEP_DIVE_CHIPS.chunked(2).forEach { rowChips ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowChips.forEach { chip ->
                            val interactive = isOpen && content != null
                            val selected = interactive && activeFilter == chip.key
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selected) chipSelectedBg else chipIdleBg)
                                    .border(
                                        width = 1.dp,
                                        color = if (selected) chipSelectedBorder else Color.Transparent,
                                        shape = RoundedCornerShape(50)
                                    )
                                    .clickable(enabled = !isLoading) { onChipClick(chip.key) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = chip.icon,
                                    contentDescription = null,
                                    tint = if (selected) chipPrimary else subColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = chip.label,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                    color = if (selected) chipPrimary else subColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // ---- 错误态 ----
        if (!isLoading && error != null) {
            Spacer(modifier = Modifier.height(12.dp))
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

        // ---- 展开正文（扁平化无外框容器） ----
        if (isOpen && content != null) {
            Spacer(modifier = Modifier.height(18.dp))

            val showVocab = activeFilter == "all" || activeFilter == "vocabulary"
            val showSentences = activeFilter == "all" || activeFilter == "sentences"
            val showShadowing = activeFilter == "all" || activeFilter == "shadowing"
            val showQuiz = activeFilter == "all" || activeFilter == "quiz"

            var renderedAny = false

            // 1. 难点词汇预扫
            if (showVocab && content.vocabulary.isNotEmpty()) {
                renderedAny = true
                DeepDiveBlockTitle("难点词汇预扫", subColor)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    content.vocabulary.forEach { item ->
                        DeepDiveVocabCard(
                            item = item,
                            isSaved = WordLookupController.normalizeWordKey(item.word) in savedWords,
                            activeAudio = activeAudio,
                            isDark = isDark,
                            surfaceBg = surfaceBg,
                            cardBorder = cardBorder,
                            primary = primary,
                            bodyColor = bodyColor,
                            subColor = subColor,
                            onPronounce = onPronounceWord,
                            onBookmarkClick = {
                                onLookupWord(item.word, "", "", 0.0, true)
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }

            // 2. 长难句拆解
            if (showSentences && content.sentences.isNotEmpty()) {
                renderedAny = true
                DeepDiveBlockTitle("长难句拆解", subColor)
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    content.sentences.forEach { item ->
                        val src = item.source
                        val key = src?.let { deepDiveSentenceKey(it, item.text) }
                        val saved = when {
                            src == null -> false
                            src.subtitleId != null -> src.subtitleId in savedSubtitleIds
                            else -> SentenceCenter.rangeKey(src.startTime, src.endTime, item.text) in savedRanges
                        }
                        DeepDiveSentenceCard(
                            text = item.text,
                            translation = item.translation,
                            noteLabel = "结构拆解",
                            note = item.analysis,
                            source = src,
                            isBreakdown = true,
                            isSaved = saved,
                            isSaving = key != null && key in pendingSentenceKeys,
                            activeAudio = activeAudio,
                            isDark = isDark,
                            surfaceBg = surfaceBg,
                            dividerColor = dividerColor,
                            primary = primary,
                            titleColor = titleColor,
                            bodyColor = bodyColor,
                            subColor = subColor,
                            onPlay = { if (src != null && key != null) onPlaySentence(key, src) },
                            onToggleBookmark = { if (src != null) onToggleSentenceBookmark(item.text, item.translation, src) },
                            onWordTap = { word ->
                                onLookupWord(
                                    word,
                                    item.text,
                                    item.translation.orEmpty(),
                                    src?.startTime ?: 0.0,
                                    false
                                )
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }

            // 3. 本集跟读句推荐
            if (showShadowing && content.shadowing.isNotEmpty()) {
                renderedAny = true
                DeepDiveBlockTitle("本集跟读句推荐", subColor)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    content.shadowing.forEach { item ->
                        val src = item.source
                        val key = src?.let { deepDiveSentenceKey(it, item.text) }
                        val saved = when {
                            src == null -> false
                            src.subtitleId != null -> src.subtitleId in savedSubtitleIds
                            else -> SentenceCenter.rangeKey(src.startTime, src.endTime, item.text) in savedRanges
                        }
                        DeepDiveSentenceCard(
                            text = item.text,
                            translation = item.translation,
                            noteLabel = "跟读提示",
                            note = item.reason,
                            source = src,
                            isBreakdown = false,
                            isSaved = saved,
                            isSaving = key != null && key in pendingSentenceKeys,
                            activeAudio = activeAudio,
                            isDark = isDark,
                            surfaceBg = surfaceBg,
                            dividerColor = dividerColor,
                            primary = primary,
                            titleColor = titleColor,
                            bodyColor = bodyColor,
                            subColor = subColor,
                            onPlay = { if (src != null && key != null) onPlaySentence(key, src) },
                            onToggleBookmark = { if (src != null) onToggleSentenceBookmark(item.text, item.translation, src) },
                            onWordTap = { word ->
                                onLookupWord(
                                    word,
                                    item.text,
                                    item.translation.orEmpty(),
                                    src?.startTime ?: 0.0,
                                    false
                                )
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }

            // 4. 理解测验
            if (showQuiz && content.quiz.isNotEmpty()) {
                renderedAny = true
                DeepDiveBlockTitle("理解测验", subColor)
                val letters = listOf("A", "B", "C", "D", "E")
                val optCardBg = if (isDark) Ink900 else Color.White
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    content.quiz.forEachIndexed { qi, q ->
                        val picked = quizAnswers[qi]
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(surfaceBg)
                                .border(1.dp, cardBorder, RoundedCornerShape(12.dp))
                                .padding(14.dp)
                        ) {
                            Text(
                                text = "${qi + 1}. ${q.question}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = titleColor
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            q.options.forEachIndexed { oi, option ->
                                val isCorrect = oi == q.answer
                                val isPicked = picked == oi
                                val optBg = when {
                                    picked == null -> optCardBg
                                    isCorrect -> Primary600.copy(alpha = 0.14f)
                                    isPicked -> MaterialTheme.colorScheme.error.copy(alpha = 0.12f)
                                    else -> optCardBg
                                }
                                val optBorder = when {
                                    picked != null && isCorrect -> Primary500.copy(alpha = 0.5f)
                                    picked != null && isPicked -> MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                                    else -> dividerColor
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 3.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(optBg)
                                        .border(1.dp, optBorder, RoundedCornerShape(8.dp))
                                        .clickable(enabled = picked == null) { onPickQuizOption(qi, oi) }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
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
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = q.explanation,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = subColor,
                                    lineHeight = 18.sp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(optCardBg.copy(alpha = 0.8f))
                                        .padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            if (!renderedAny) {
                Text(
                    text = "本集该模块暂无内容",
                    style = MaterialTheme.typography.bodySmall,
                    color = subColor,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }

            // ---- 底部「收起内容」控制栏（对齐 Web EpisodeDeepDive） ----
            HorizontalDivider(color = dividerColor)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.End
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onCollapse)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "收起内容",
                        style = MaterialTheme.typography.bodySmall,
                        color = subColor
                    )
                    Icon(
                        imageVector = Icons.Filled.ExpandLess,
                        contentDescription = "收起内容",
                        tint = subColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

/** 难点词汇预扫单卡（1:1 复刻 Web：词+音标 / 英・美发音 / 书签弹查词收藏 / 释义 / 难点说明） */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeepDiveVocabCard(
    item: DeepDiveVocabularyItem,
    isSaved: Boolean,
    activeAudio: DeepDiveAudioState?,
    isDark: Boolean,
    surfaceBg: Color,
    cardBorder: Color,
    primary: Color,
    bodyColor: Color,
    subColor: Color,
    onPronounce: (key: String, word: String, accent: String) -> Unit,
    onBookmarkClick: () -> Unit
) {
    val wordKey = WordLookupController.normalizeWordKey(item.word)
    val activeChipBg = if (isDark) Primary900.copy(alpha = 0.5f) else Primary100

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(surfaceBg)
            .border(1.dp, cardBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FlowRow(
                modifier = Modifier
                    .weight(1f)
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = item.word,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = primary,
                    lineHeight = 22.sp
                )
                item.phonetic?.takeIf { it.isNotBlank() }?.let { ph ->
                    Text(
                        text = ph,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        color = subColor,
                        lineHeight = 22.sp
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                listOf("UK" to "英", "US" to "美").forEach { (accent, label) ->
                    val playKey = "word-$wordKey-$accent"
                    val playing = activeAudio?.key == playKey
                    val loading = playing && activeAudio?.loading == true
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (playing) activeChipBg else Color.Transparent)
                            .clickable { onPronounce(playKey, item.word, accent) }
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        when {
                            loading -> CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 1.8.dp,
                                color = primary
                            )
                            playing -> Icon(
                                imageVector = Icons.Filled.Pause,
                                contentDescription = "停止${label}音",
                                tint = primary,
                                modifier = Modifier.size(15.dp)
                            )
                            else -> Icon(
                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = "播放${label}音",
                                tint = primary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Text(
                            text = label,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = primary
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onBookmarkClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isSaved) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                        contentDescription = if (isSaved) "查看生词（已收藏）" else "查词并收藏",
                        tint = primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = item.meaning,
            fontSize = 14.sp,
            color = bodyColor,
            lineHeight = 22.sp
        )
        item.reason?.takeIf { it.isNotBlank() }?.let { reason ->
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = reason,
                fontSize = 12.sp,
                color = subColor,
                lineHeight = 19.sp
            )
        }
    }
}

/** 长难句拆解 / 本集跟读句推荐单卡（1:1 复刻 Web：左耳机原声 / 中可点词英文+译文+拆解或提示 / 右书签收藏） */
@Composable
private fun DeepDiveSentenceCard(
    text: String,
    translation: String?,
    noteLabel: String,
    note: String?,
    source: DeepDiveSentenceSource?,
    isBreakdown: Boolean,
    isSaved: Boolean,
    isSaving: Boolean,
    activeAudio: DeepDiveAudioState?,
    isDark: Boolean,
    surfaceBg: Color,
    dividerColor: Color,
    primary: Color,
    titleColor: Color,
    bodyColor: Color,
    subColor: Color,
    onPlay: () -> Unit,
    onToggleBookmark: () -> Unit,
    onWordTap: (String) -> Unit
) {
    val key = source?.let { deepDiveSentenceKey(it, text) }
    val playing = key != null && activeAudio?.key == key
    val loadingAudio = playing && activeAudio?.loading == true
    val leftBarColor = if (isDark) Primary600 else Primary400

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(surfaceBg)
            .drawBehind {
                if (isBreakdown) {
                    drawRect(
                        color = leftBarColor,
                        topLeft = Offset.Zero,
                        size = Size(width = 4.dp.toPx(), height = size.height)
                    )
                }
            }
            .padding(
                start = if (isBreakdown) 8.dp else 6.dp,
                end = 6.dp,
                top = 12.dp,
                bottom = 12.dp
            ),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // 左侧：原声朗读按钮
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .alpha(if (source != null) 1f else 0.35f)
                .clickable(enabled = source != null, onClick = onPlay),
            contentAlignment = Alignment.Center
        ) {
            when {
                loadingAudio -> CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = primary
                )
                playing -> Icon(
                    imageVector = Icons.Filled.Pause,
                    contentDescription = "停止播放原声",
                    tint = primary,
                    modifier = Modifier.size(18.dp)
                )
                else -> Icon(
                    imageVector = Icons.Filled.Headphones,
                    contentDescription = if (source != null) "播放本句原声" else "暂无可定位的原声",
                    tint = primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // 中部：可点词英文句 + 译文 + 分割线 + 拆解/跟读提示
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(top = 5.dp)
        ) {
            DeepDiveClickableEnglishText(
                text = text,
                fontWeight = if (isBreakdown) FontWeight.SemiBold else FontWeight.Medium,
                color = titleColor,
                onWordTap = onWordTap
            )

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = primary, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)) {
                        append("译文  ")
                    }
                    withStyle(SpanStyle(color = bodyColor, fontSize = 14.sp)) {
                        append(translation?.takeIf { it.isNotBlank() } ?: "暂无中文译文")
                    }
                },
                lineHeight = 22.sp
            )

            if (!note.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = dividerColor.copy(alpha = 0.7f))
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = buildAnnotatedString {
                        withStyle(
                            SpanStyle(
                                color = subColor,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = if (isBreakdown) 13.sp else 12.sp
                            )
                        ) {
                            append("$noteLabel  ")
                        }
                        withStyle(
                            SpanStyle(
                                color = subColor,
                                fontSize = if (isBreakdown) 13.sp else 12.sp
                            )
                        ) {
                            append(note)
                        }
                    },
                    lineHeight = if (isBreakdown) 21.sp else 19.sp
                )
            }
        }

        // 右侧：收藏本句按钮
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .alpha(if (source != null) 1f else 0.35f)
                .clickable(enabled = source != null && !isSaving, onClick = onToggleBookmark),
            contentAlignment = Alignment.Center
        ) {
            if (isSaving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = primary
                )
            } else {
                Icon(
                    imageVector = if (isSaved) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                    contentDescription = when {
                        source == null -> "暂无可收藏的原声区间"
                        isSaved -> "取消收藏本句"
                        else -> "收藏本句"
                    },
                    tint = primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * 精准点词查词英文句（使用 TextLayoutResult 包围盒命中检测，避免行尾空白误触最后一个词）。
 */
@Composable
private fun DeepDiveClickableEnglishText(
    text: String,
    fontWeight: FontWeight,
    color: Color,
    onWordTap: (String) -> Unit
) {
    val wordRanges = remember(text) {
        DEEP_DIVE_WORD_REGEX.findAll(text).map { it.range to it.value }.toList()
    }
    var layoutResult by remember(text) { mutableStateOf<TextLayoutResult?>(null) }

    Text(
        text = text,
        fontSize = 15.sp,
        fontWeight = fontWeight,
        color = color,
        lineHeight = 24.sp,
        onTextLayout = { layoutResult = it },
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(text, wordRanges) {
                detectTapGestures { tapOffset ->
                    val layout = layoutResult ?: return@detectTapGestures
                    val line = layout.getLineForVerticalPosition(tapOffset.y)
                    if (tapOffset.y < layout.getLineTop(line) || tapOffset.y > layout.getLineBottom(line)) {
                        return@detectTapGestures
                    }
                    if (tapOffset.x < layout.getLineLeft(line) || tapOffset.x > layout.getLineRight(line)) {
                        return@detectTapGestures
                    }
                    val charOffset = layout.getOffsetForPosition(tapOffset)
                    val matched = wordRanges.firstOrNull { (range, _) ->
                        charOffset in range.first..range.last
                    }
                    if (matched != null) {
                        val firstBox = layout.getBoundingBox(matched.first.first)
                        val lastBox = layout.getBoundingBox(matched.first.last)
                        val wordLeft = minOf(firstBox.left, lastBox.left)
                        val wordRight = maxOf(firstBox.right, lastBox.right)
                        val wordTop = minOf(firstBox.top, lastBox.top)
                        val wordBottom = maxOf(firstBox.bottom, lastBox.bottom)
                        if (tapOffset.x in wordLeft..wordRight && tapOffset.y in wordTop..wordBottom) {
                            onWordTap(matched.second)
                        }
                    }
                }
            }
    )
}

@Composable
private fun DeepDiveBlockTitle(title: String, color: Color) {
    Text(
        text = title,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        color = color,
        letterSpacing = 0.5.sp,
        modifier = Modifier.padding(bottom = 10.dp)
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
