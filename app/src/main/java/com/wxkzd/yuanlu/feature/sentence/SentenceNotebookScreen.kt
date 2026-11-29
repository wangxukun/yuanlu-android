package com.wxkzd.yuanlu.feature.sentence

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wxkzd.yuanlu.domain.model.SavedSentence
import com.wxkzd.yuanlu.feature.player.Accent500
import com.wxkzd.yuanlu.feature.player.Ink100
import com.wxkzd.yuanlu.feature.player.Ink200
import com.wxkzd.yuanlu.feature.player.Ink400
import com.wxkzd.yuanlu.feature.player.Ink50
import com.wxkzd.yuanlu.feature.player.Ink500
import com.wxkzd.yuanlu.feature.player.Ink600
import com.wxkzd.yuanlu.feature.player.Ink800
import com.wxkzd.yuanlu.feature.player.Ink900
import com.wxkzd.yuanlu.feature.player.Primary400
import com.wxkzd.yuanlu.feature.player.Primary500
import com.wxkzd.yuanlu.feature.player.Primary600
import com.wxkzd.yuanlu.feature.player.Primary900
import com.wxkzd.yuanlu.feature.player.isDarkAppearance
import com.wxkzd.yuanlu.feature.review.QuotaStatusCard
import com.wxkzd.yuanlu.ui.components.ErrorBox
import com.wxkzd.yuanlu.ui.components.LoadingBox

private val InfoBlue = Color(0xFF3D6A8D)
private val IndigoTagBgLight = Color(0xFFEEF2FF)
private val IndigoTagTextLight = Color(0xFF4F46E5)
private val IndigoTagBgDark = Color(0xFF312E81).copy(alpha = 0.45f)
private val IndigoTagTextDark = Color(0xFFA5B4FC)
private val HighlightBgLight = Color(0xFFFEF3C7)
private val HighlightBgDark = Color(0xFF78350F).copy(alpha = 0.55f)

/**
 * 句子本视图（严格复刻微信小程序 components/review/sentence-notebook）：
 * - 无冗余左上角标题区，顶部直接承接 3 格统计卡（关键句/联动词汇/分类标签，带图标徽章）；
 * - 复习计划已就绪绿底横幅（全宽居中「开始复习」白色按钮，与生词本同款）；
 * - 独立控制面板卡（单行搜索框 + 播客来源下拉 + 「卡片详情 / 简洁清单」分段切换 + 标签分类横向胶囊）；
 * - 卡片详情模式（衬线粗体英文、播客胶囊 + indigo 标签、底栏折叠 + 播放/循环/影子跟读/编辑/删除 5 图标）；
 * - 简洁清单模式（单卡分隔线、序号 + 英文 + 译文 + 出处 + 底部居右 播放/循环/影子跟读 3 图标）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SentenceNotebookScreen(
    viewModel: SentenceNotebookViewModel,
    onStartDeck: () -> Unit,
    onOpenEpisode: (String) -> Unit,
    onOpenShadowing: (sentenceId: Int, subtitleId: Int?) -> Unit,
    onGoDiscover: () -> Unit,
    onOpenSubscription: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val playingKey by viewModel.playingKey.collectAsStateWithLifecycle()
    val loadingAudioKey by viewModel.loadingAudioKey.collectAsStateWithLifecycle()
    val loopingKeys by viewModel.loopingKeys.collectAsStateWithLifecycle()
    val toast by viewModel.toast.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var premiumModalSource by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(toast) {
        toast?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.consumeToast()
        }
    }
    DisposableEffect(Unit) {
        onDispose { viewModel.stopClip() }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = viewModel::refresh,
            modifier = Modifier.fillMaxSize()
        ) {
            when {
                state.isLoading -> LoadingBox()
                state.error != null -> ErrorBox(message = state.error!!, onRetry = { viewModel.load(initial = true) })
                else -> SentenceNotebookContent(
                    state = state,
                    playingKey = playingKey,
                    loadingAudioKey = loadingAudioKey,
                    loopingKeys = loopingKeys,
                    onSearchChange = viewModel::setSearchQuery,
                    onFilterEpisode = viewModel::setFilterEpisode,
                    onFilterTag = viewModel::setFilterTag,
                    onClearFilters = viewModel::clearFilters,
                    onViewModeChange = viewModel::setViewMode,
                    onToggleExpand = viewModel::toggleExpanded,
                    onTogglePlay = viewModel::togglePlayClip,
                    onToggleLoop = viewModel::toggleLoopClip,
                    onOpenEditor = viewModel::openEditor,
                    onRequestDelete = viewModel::requestDelete,
                    onStartDeck = onStartDeck,
                    onOpenEpisode = onOpenEpisode,
                    onOpenShadowing = { sentence ->
                        if (sentence.subtitleId == null) {
                            Toast.makeText(context, "该句缺少字幕定位信息，无法跟读", Toast.LENGTH_SHORT).show()
                        } else {
                            onOpenShadowing(sentence.id, sentence.subtitleId)
                        }
                    },
                    onGoDiscover = onGoDiscover,
                    onQuotaPrimaryClick = { premiumModalSource = "sentence_quota" },
                    onQuotaDailyClick = { premiumModalSource = "review_eval_quota" }
                )
            }
        }

        state.editingSentence?.let { sentence ->
            SentenceTagDrawer(
                sentence = sentence,
                isSaving = state.isSavingMeta,
                onSave = viewModel::saveMeta,
                onDismiss = viewModel::closeEditor
            )
        }

        state.deletingSentence?.let {
            AlertDialog(
                onDismissRequest = viewModel::dismissDelete,
                title = { Text("从句子本移除", fontWeight = FontWeight.Bold) },
                text = { Text("确定要移除这个句子吗？移除后需要重新收藏。") },
                confirmButton = {
                    TextButton(onClick = viewModel::confirmDelete, enabled = !state.isDeleting) {
                        Text("确认移除", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = viewModel::dismissDelete) { Text("取消") }
                }
            )
        }

        // 句子本配额触墙弹窗（点击容量/今日评测额度条触发）
        premiumModalSource?.let { source ->
            com.wxkzd.yuanlu.ui.components.PremiumModalDialog(
                source = source,
                onDismiss = { premiumModalSource = null },
                onSubscribe = onOpenSubscription
            )
        }
    }
}

@Composable
internal fun SentenceNotebookContent(
    state: SentenceNotebookUiState,
    playingKey: String?,
    loadingAudioKey: String?,
    loopingKeys: Set<String> = emptySet(),
    onSearchChange: (String) -> Unit,
    onFilterEpisode: (String) -> Unit,
    onFilterTag: (String) -> Unit,
    onClearFilters: () -> Unit,
    onViewModeChange: (SentenceViewMode) -> Unit,
    onToggleExpand: (Int) -> Unit,
    onTogglePlay: (SavedSentence) -> Unit,
    onToggleLoop: (SavedSentence) -> Unit = {},
    onOpenEditor: (SavedSentence) -> Unit,
    onRequestDelete: (SavedSentence) -> Unit,
    onStartDeck: () -> Unit,
    onOpenEpisode: (String) -> Unit,
    onOpenShadowing: (SavedSentence) -> Unit,
    onGoDiscover: () -> Unit,
    onQuotaPrimaryClick: (() -> Unit)? = null,
    onQuotaDailyClick: (() -> Unit)? = null
) {
    val isDark = isDarkAppearance()
    val cardBg = if (isDark) Ink900 else Color.White

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (state.allSentences.isEmpty()) {
            item {
                SentenceTotalEmptyCard(cardBg = cardBg, onGoDiscover = onGoDiscover)
            }
            return@LazyColumn
        }

        // 1. 统计三格：关键句 / 联动词汇 / 分类标签（对齐小程序图标 + 标题 + 数值布局）
        item {
            SentenceStatsRow(stats = state.stats, isDark = isDark, cardBg = cardBg)
        }

        // 2. 复习计划已就绪横幅 / 全部完成卡（与生词本、小程序完全一致）
        item {
            SentenceReviewBanner(
                dueCount = state.stats.dueCount,
                isDark = isDark,
                cardBg = cardBg,
                onStartDeck = onStartDeck
            )
        }

        // 3. 免费用户配额双栏卡：句子本容量 / 今日复习评测（会员/管理员隐藏，对齐小程序 quota-card）
        if (!state.isMember) {
            item {
                QuotaStatusCard(
                    primaryLabel = "句子本容量",
                    primaryStatusText = state.quotaText,
                    primaryUsed = state.stats.sentenceCount,
                    primaryLimit = SentenceCore.FREE_SENTENCE_LIMIT,
                    dailyLabel = "今日复习评测",
                    dailyStatusText = state.evalQuotaStatusText,
                    dailyUsed = state.evalQuotaUsed ?: 0,
                    dailyLimit = state.evalQuotaLimit,
                    onPrimaryClick = onQuotaPrimaryClick,
                    onDailyClick = onQuotaDailyClick
                )
            }
        }

        // 4. 搜索与筛选控制面板（单张白底卡：搜索栏 + 播客来源下拉 + 卡片详情/简洁清单分段 + 标签分类）
        item {
            SentenceControlPanel(
                state = state,
                isDark = isDark,
                cardBg = cardBg,
                onSearchChange = onSearchChange,
                onFilterEpisode = onFilterEpisode,
                onFilterTag = onFilterTag,
                onClearFilters = onClearFilters,
                onViewModeChange = onViewModeChange
            )
        }

        // 5. 列表区：筛选空态 / 简洁清单 / 卡片详情
        if (state.filteredSentences.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = cardBg,
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("未找到匹配的句子", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = "调整搜索词或筛选条件试试",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else if (state.viewMode == SentenceViewMode.COMPACT) {
            // 简洁清单模式：单白底容器 + 细分隔线，每行含序号、英文、译文、播客来源、底栏 播放/循环/麦克风
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = cardBg,
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        state.filteredSentences.forEachIndexed { idx, sentence ->
                            val clipKey = "notebook:${sentence.id}"
                            SentenceCompactItem(
                                index = idx + 1,
                                sentence = sentence,
                                linkedWords = state.linkedWords,
                                isDark = isDark,
                                isPlaying = playingKey == clipKey,
                                isAudioLoading = loadingAudioKey == clipKey,
                                isLooping = clipKey in loopingKeys,
                                onTogglePlay = { onTogglePlay(sentence) },
                                onToggleLoop = { onToggleLoop(sentence) },
                                onOpenEpisode = { onOpenEpisode(sentence.episodeid) },
                                onOpenShadowing = { onOpenShadowing(sentence) }
                            )
                            if (idx != state.filteredSentences.lastIndex) {
                                HorizontalDivider(
                                    color = if (isDark) Ink800 else Ink100,
                                    thickness = 0.7.dp,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // 卡片详情模式
            items(state.filteredSentences, key = { it.id }) { sentence ->
                val clipKey = "notebook:${sentence.id}"
                SentenceDetailCard(
                    sentence = sentence,
                    linkedWords = state.linkedWords,
                    isDark = isDark,
                    cardBg = cardBg,
                    expanded = state.expandedSentenceId == sentence.id,
                    isPlaying = playingKey == clipKey,
                    isAudioLoading = loadingAudioKey == clipKey,
                    isLooping = clipKey in loopingKeys,
                    onToggleExpand = { onToggleExpand(sentence.id) },
                    onTogglePlay = { onTogglePlay(sentence) },
                    onToggleLoop = { onToggleLoop(sentence) },
                    onOpenEpisode = { onOpenEpisode(sentence.episodeid) },
                    onOpenShadowing = { onOpenShadowing(sentence) },
                    onEdit = { onOpenEditor(sentence) },
                    onDelete = { onRequestDelete(sentence) }
                )
            }
        }
    }
}

// ---------------- 1. 统计三格卡 ----------------

@Composable
private fun SentenceStatsRow(
    stats: SentenceCore.SentenceStats,
    isDark: Boolean,
    cardBg: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SentenceStatCard(
            label = "关键句",
            count = stats.sentenceCount,
            icon = {
                Icon(
                    imageVector = Icons.Filled.FormatQuote,
                    contentDescription = null,
                    tint = if (isDark) Primary400 else Primary600,
                    modifier = Modifier.size(16.dp)
                )
            },
            iconBg = Color.Transparent,
            cardBg = cardBg,
            modifier = Modifier.weight(1f)
        )
        SentenceStatCard(
            label = "联动词汇",
            count = stats.vocabCount,
            icon = {
                Icon(
                    imageVector = Icons.Filled.Warning,
                    contentDescription = null,
                    tint = Accent500,
                    modifier = Modifier.size(16.dp)
                )
            },
            iconBg = Accent500.copy(alpha = 0.12f),
            cardBg = cardBg,
            modifier = Modifier.weight(1f)
        )
        SentenceStatCard(
            label = "分类标签",
            count = stats.tagCount,
            icon = {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Label,
                    contentDescription = null,
                    tint = InfoBlue,
                    modifier = Modifier.size(16.dp)
                )
            },
            iconBg = InfoBlue.copy(alpha = 0.12f),
            cardBg = cardBg,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun SentenceStatCard(
    label: String,
    count: Int,
    icon: @Composable () -> Unit,
    iconBg: Color,
    cardBg: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = cardBg,
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(iconBg)
                    .padding(6.dp),
                contentAlignment = Alignment.Center
            ) {
                icon()
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
            )
            Text(
                text = "$count",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

// ---------------- 2. 复习计划已就绪横幅 ----------------

@Composable
private fun SentenceReviewBanner(
    dueCount: Int,
    isDark: Boolean,
    cardBg: Color,
    onStartDeck: () -> Unit
) {
    if (dueCount > 0) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = if (isDark) Primary900.copy(alpha = 0.45f) else Primary600
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Psychology,
                        contentDescription = null,
                        tint = if (isDark) Primary400 else Color(0xFF7DC5A8),
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "复习计划已就绪",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = buildAnnotatedString {
                        append("根据遗忘曲线，你有 ")
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = Color.White)) {
                            append("$dueCount 个句子")
                        }
                        append(" 需要复习。")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.88f)
                )
                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClickLabel = "开始复习") { onStartDeck() }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayCircle,
                            contentDescription = null,
                            tint = if (isDark) Primary400 else Primary600,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "开始复习",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isDark) Primary400 else Primary600
                        )
                    }
                }
            }
        }
    } else {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onStartDeck),
            shape = RoundedCornerShape(12.dp),
            color = cardBg,
            shadowElevation = 1.dp
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = Primary500,
                    modifier = Modifier.size(30.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "全部完成了！",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "你做得很好，今日句子复习已清空。快去播客里收藏新句子吧。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

// ---------------- 3. 搜索与筛选控制面板 ----------------

@Composable
private fun SentenceControlPanel(
    state: SentenceNotebookUiState,
    isDark: Boolean,
    cardBg: Color,
    onSearchChange: (String) -> Unit,
    onFilterEpisode: (String) -> Unit,
    onFilterTag: (String) -> Unit,
    onClearFilters: () -> Unit,
    onViewModeChange: (SentenceViewMode) -> Unit
) {
    val fieldBg = if (isDark) Ink800 else Ink50
    val primary = if (isDark) Primary400 else Primary600
    var episodeMenuExpanded by remember { mutableStateOf(false) }

    val selectedEpisodeLabel = if (state.filterEpisodeId == "ALL") {
        "全部播客来源 (${state.episodeOptions.size})"
    } else {
        state.episodeOptions.firstOrNull { it.episodeid == state.filterEpisodeId }?.label
            ?: "全部播客来源 (${state.episodeOptions.size})"
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = cardBg,
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 搜索框：软底单行输入，提示文案不换行
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(fieldBg)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = Ink400,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (state.searchQuery.isEmpty()) {
                        Text(
                            text = "搜索英文原句、中文翻译、笔记或标签...",
                            fontSize = 12.5.sp,
                            color = Ink400,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = state.searchQuery,
                        onValueChange = onSearchChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 13.sp
                        ),
                        cursorBrush = SolidColor(primary),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (state.searchQuery.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "清空搜索",
                        tint = Ink400,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { onSearchChange("") }
                    )
                }
            }

            // 第二行：全部播客来源下拉 + 卡片详情 / 简洁清单 分段开关
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(fieldBg)
                            .clickable { episodeMenuExpanded = true }
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = selectedEpisodeLabel,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = null,
                            tint = Ink400,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = episodeMenuExpanded,
                        onDismissRequest = { episodeMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("全部播客来源 (${state.episodeOptions.size})") },
                            onClick = {
                                episodeMenuExpanded = false
                                onFilterEpisode("ALL")
                            }
                        )
                        state.episodeOptions.forEach { opt ->
                            DropdownMenuItem(
                                text = { Text(opt.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                onClick = {
                                    episodeMenuExpanded = false
                                    onFilterEpisode(opt.episodeid)
                                }
                            )
                        }
                    }
                }

                // 分段视图切换（严格复刻小程序「卡片详情 | 简洁清单」）
                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(fieldBg)
                        .padding(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    ViewSegmentButton(
                        label = "卡片详情",
                        icon = Icons.Filled.GridView,
                        selected = state.viewMode == SentenceViewMode.CARDS,
                        isDark = isDark,
                        onClick = { onViewModeChange(SentenceViewMode.CARDS) }
                    )
                    ViewSegmentButton(
                        label = "简洁清单",
                        icon = Icons.AutoMirrored.Filled.FormatListBulleted,
                        selected = state.viewMode == SentenceViewMode.COMPACT,
                        isDark = isDark,
                        onClick = { onViewModeChange(SentenceViewMode.COMPACT) }
                    )
                }
            }

            // 第三行：标签分类横向胶囊
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.FilterList,
                    contentDescription = null,
                    tint = Ink400,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "标签分类：",
                    fontSize = 12.sp,
                    color = Ink500
                )
                TagFilterPill(
                    label = "全部 (${state.stats.sentenceCount})",
                    selected = state.filterTag == "ALL",
                    isDark = isDark,
                    onClick = { onFilterTag("ALL") }
                )
                state.tagCloud.forEach { tc ->
                    TagFilterPill(
                        label = "${tc.name} (${tc.count})",
                        selected = state.filterTag == tc.name,
                        isDark = isDark,
                        onClick = { onFilterTag(tc.name) }
                    )
                }
                if (state.hasActiveFilter) {
                    Text(
                        text = "清除筛选",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onClearFilters)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ViewSegmentButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    isDark: Boolean,
    onClick: () -> Unit
) {
    val activeBg = if (isDark) Ink900 else Color.White
    val textColor = when {
        selected -> MaterialTheme.colorScheme.onSurface
        else -> Ink500
    }
    Surface(
        shape = RoundedCornerShape(7.dp),
        color = if (selected) activeBg else Color.Transparent,
        shadowElevation = if (selected) 1.dp else 0.dp,
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = textColor, modifier = Modifier.size(13.dp))
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = label,
                fontSize = 11.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = textColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun TagFilterPill(
    label: String,
    selected: Boolean,
    isDark: Boolean,
    onClick: () -> Unit
) {
    val bg = when {
        selected -> if (isDark) Primary500 else Primary600
        isDark -> Ink800
        else -> Ink50
    }
    val fg = when {
        selected -> Color.White
        isDark -> Ink200
        else -> Ink600
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = fg,
            maxLines = 1
        )
    }
}

// ---------------- 4. 卡片详情模式 ----------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SentenceDetailCard(
    sentence: SavedSentence,
    linkedWords: List<SentenceCore.LinkedVocab>,
    isDark: Boolean,
    cardBg: Color,
    expanded: Boolean,
    isPlaying: Boolean,
    isAudioLoading: Boolean,
    isLooping: Boolean,
    onToggleExpand: () -> Unit,
    onTogglePlay: () -> Unit,
    onToggleLoop: () -> Unit,
    onOpenEpisode: () -> Unit,
    onOpenShadowing: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val primary = if (isDark) Primary400 else Primary600
    val annotated = rememberHighlightedSentence(sentence.enText, linkedWords, isDark)
    val iconTint = if (isDark) Ink400 else Ink600

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = cardBg,
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // 衬线粗体英文原句（含联动生词高亮）
            Text(
                text = annotated,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                lineHeight = 26.sp,
                color = MaterialTheme.colorScheme.onSurface
            )

            // 出处胶囊 + indigo 标签
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (sentence.episodeTitle.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (isDark) Ink800 else Ink50)
                            .clickable(onClick = onOpenEpisode)
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Podcasts,
                            contentDescription = null,
                            tint = Ink500,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = sentence.episodeTitle,
                            fontSize = 11.5.sp,
                            color = Ink500,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                sentence.tags.forEach { tag ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isDark) IndigoTagBgDark else IndigoTagBgLight)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "#$tag",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (isDark) IndigoTagTextDark else IndigoTagTextLight
                        )
                    }
                }
            }

            HorizontalDivider(color = if (isDark) Ink800 else Ink100, thickness = 0.7.dp)

            // 底栏：左「查看中文翻译 & 笔记」折叠 + 右 5 裸图标（播放/循环/跟读/编辑/删除）
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onToggleExpand)
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (expanded) "收起译文与笔记" else "查看中文翻译 & 笔记",
                        fontSize = 12.5.sp,
                        color = Ink500
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                        contentDescription = null,
                        tint = Ink500,
                        modifier = Modifier.size(16.dp)
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                MicroPlayerActionIcons(
                    isPlaying = isPlaying,
                    isAudioLoading = isAudioLoading,
                    isLooping = isLooping,
                    hasSubtitle = sentence.subtitleId != null,
                    primary = primary,
                    iconTint = iconTint,
                    onTogglePlay = onTogglePlay,
                    onToggleLoop = onToggleLoop,
                    onOpenShadowing = onOpenShadowing
                )
                IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Filled.Edit, contentDescription = "编辑标签与笔记", tint = iconTint, modifier = Modifier.size(17.dp))
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Filled.Delete, contentDescription = "删除句子", tint = iconTint, modifier = Modifier.size(17.dp))
                }
            }

            // 折叠展开区：参考译文 + 个人笔记 & 语法搭配
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isDark) Ink800.copy(alpha = 0.65f) else Ink50)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.MenuBook,
                                contentDescription = null,
                                tint = primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("参考译文", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = primary)
                        }
                        Text(
                            text = sentence.zhText?.takeIf { it.isNotBlank() } ?: "暂无翻译",
                            fontSize = 13.5.sp,
                            lineHeight = 20.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Description,
                                contentDescription = null,
                                tint = if (isDark) IndigoTagTextDark else IndigoTagTextLight,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "个人笔记 & 语法搭配",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isDark) IndigoTagTextDark else IndigoTagTextLight
                            )
                        }
                        val noteText = sentence.note?.takeIf { it.isNotBlank() }
                        if (noteText != null) {
                            Surface(
                                color = cardBg,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = noteText,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        } else {
                            Text(
                                text = "+ 添加你的第一条学习笔记",
                                fontSize = 12.5.sp,
                                color = primary,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(onClick = onEdit)
                                    .padding(vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------------- 5. 简洁清单模式 ----------------

@Composable
private fun SentenceCompactItem(
    index: Int,
    sentence: SavedSentence,
    linkedWords: List<SentenceCore.LinkedVocab>,
    isDark: Boolean,
    isPlaying: Boolean,
    isAudioLoading: Boolean,
    isLooping: Boolean,
    onTogglePlay: () -> Unit,
    onToggleLoop: () -> Unit,
    onOpenEpisode: () -> Unit,
    onOpenShadowing: () -> Unit
) {
    val primary = if (isDark) Primary400 else Primary600
    val iconTint = if (isDark) Ink400 else Ink600
    val annotated = rememberHighlightedSentence(sentence.enText, linkedWords, isDark)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Text(
                text = "$index.",
                fontSize = 13.sp,
                color = Ink400,
                modifier = Modifier
                    .width(24.dp)
                    .padding(top = 2.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = annotated,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    lineHeight = 24.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                sentence.zhText?.takeIf { it.isNotBlank() }?.let { zh ->
                    Text(
                        text = zh,
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                        color = if (isDark) Ink400 else Ink600
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (sentence.episodeTitle.isNotBlank()) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .clickable(onClick = onOpenEpisode),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Podcasts,
                                contentDescription = null,
                                tint = Ink400,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = sentence.episodeTitle,
                                fontSize = 12.sp,
                                color = Ink400,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    sentence.note?.takeIf { it.isNotBlank() }?.let { note ->
                        Text(
                            text = note,
                            fontSize = 12.sp,
                            color = Ink500,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }
            }
        }

        // 底部操作行：仅 播放 / 单句循环 / 影子跟读 三裸图标，整行居右
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MicroPlayerActionIcons(
                isPlaying = isPlaying,
                isAudioLoading = isAudioLoading,
                isLooping = isLooping,
                hasSubtitle = sentence.subtitleId != null,
                primary = primary,
                iconTint = iconTint,
                onTogglePlay = onTogglePlay,
                onToggleLoop = onToggleLoop,
                onOpenShadowing = onOpenShadowing
            )
        }
    }
}

@Composable
private fun MicroPlayerActionIcons(
    isPlaying: Boolean,
    isAudioLoading: Boolean,
    isLooping: Boolean,
    hasSubtitle: Boolean,
    primary: Color,
    iconTint: Color,
    onTogglePlay: () -> Unit,
    onToggleLoop: () -> Unit,
    onOpenShadowing: () -> Unit
) {
    IconButton(onClick = onTogglePlay, modifier = Modifier.size(32.dp)) {
        if (isAudioLoading) {
            CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = primary)
        } else {
            Icon(
                imageVector = if (isPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                contentDescription = if (isPlaying) "停止原声" else "播放原声",
                tint = if (isPlaying) primary else iconTint,
                modifier = Modifier.size(20.dp)
            )
        }
    }
    IconButton(onClick = onToggleLoop, modifier = Modifier.size(32.dp)) {
        Icon(
            imageVector = if (isLooping) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
            contentDescription = if (isLooping) "关闭单句循环" else "单句循环",
            tint = if (isLooping) primary else iconTint,
            modifier = Modifier.size(18.dp)
        )
    }
    IconButton(onClick = onOpenShadowing, modifier = Modifier.size(32.dp)) {
        Icon(
            imageVector = Icons.Filled.Mic,
            contentDescription = "影子跟读",
            tint = if (hasSubtitle) iconTint else iconTint.copy(alpha = 0.35f),
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun rememberHighlightedSentence(
    enText: String,
    linkedWords: List<SentenceCore.LinkedVocab>,
    isDark: Boolean
) = remember(enText, linkedWords, isDark) {
    val segments = SentenceCore.buildHighlightSegments(enText, linkedWords)
    val bg = if (isDark) HighlightBgDark else HighlightBgLight
    buildAnnotatedString {
        segments.forEach { seg ->
            if (seg.isHit) {
                withStyle(SpanStyle(background = bg)) {
                    append(seg.text)
                }
            } else {
                append(seg.text)
            }
        }
    }
}

@Composable
private fun SentenceTotalEmptyCard(
    cardBg: Color,
    onGoDiscover: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cardBg,
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.FormatQuote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            }
            Text("句子本暂无匹配内容", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                text = "在收听播客时打开「沉浸式逐字稿」，点击字幕行右侧的“书签”按钮，即可一键收藏精选原句！",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(onClick = onGoDiscover, shape = RoundedCornerShape(12.dp)) {
                Text("去浏览播客")
            }
        }
    }
}
