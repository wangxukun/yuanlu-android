package com.wxkzd.yuanlu.feature.intensive

import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wxkzd.yuanlu.domain.model.Subtitle
import com.wxkzd.yuanlu.feature.player.Accent100
import com.wxkzd.yuanlu.feature.player.Accent300
import com.wxkzd.yuanlu.feature.player.Accent50
import com.wxkzd.yuanlu.feature.player.Accent600
import com.wxkzd.yuanlu.feature.player.Accent700
import com.wxkzd.yuanlu.feature.player.Accent900
import com.wxkzd.yuanlu.feature.player.Ink100
import com.wxkzd.yuanlu.feature.player.Ink200
import com.wxkzd.yuanlu.feature.player.Ink300
import com.wxkzd.yuanlu.feature.player.Ink400
import com.wxkzd.yuanlu.feature.player.Ink50
import com.wxkzd.yuanlu.feature.player.Ink500
import com.wxkzd.yuanlu.feature.player.Ink600
import com.wxkzd.yuanlu.feature.player.Ink700
import com.wxkzd.yuanlu.feature.player.Ink800
import com.wxkzd.yuanlu.feature.player.Ink900
import com.wxkzd.yuanlu.feature.player.Ink950
import com.wxkzd.yuanlu.feature.player.Primary100
import com.wxkzd.yuanlu.feature.player.Primary400
import com.wxkzd.yuanlu.feature.player.Primary50
import com.wxkzd.yuanlu.feature.player.Primary500
import com.wxkzd.yuanlu.feature.player.Primary600
import com.wxkzd.yuanlu.feature.player.Primary700
import com.wxkzd.yuanlu.feature.player.Primary900
import com.wxkzd.yuanlu.feature.player.isDarkAppearance
import com.wxkzd.yuanlu.feature.sentence.SentenceTagDrawer
import com.wxkzd.yuanlu.feature.vocabulary.VocabularySheet
import com.wxkzd.yuanlu.ui.components.EmptyBox
import com.wxkzd.yuanlu.ui.components.ErrorBox
import com.wxkzd.yuanlu.ui.components.LoadingBox
import com.wxkzd.yuanlu.ui.components.PremiumModalDialog
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/** 迷你播放条内容高（2dp 进度线 + 60dp 行），随导航栏 inset 动态避让 */
private val MiniBarHeight = 63.dp

/**
 * 精听页路由入口：Nav3 entry 在此接参并触发加载（同剧集幂等）。
 * @param playbackPositionMs 由全屏播放器精听按钮携带的当前播放进度
 */
@Composable
fun IntensiveListeningRoute(
    episodeid: String,
    playbackPositionMs: Long,
    scrollRequestToken: Int = 0,
    onBack: () -> Unit,
    onLogin: () -> Unit = {},
    onOpenSubscription: () -> Unit = {},
    viewModel: IntensiveListeningViewModel = hiltViewModel()
) {
    LaunchedEffect(episodeid) {
        viewModel.load(episodeid, playbackPositionMs)
    }
    IntensiveListeningScreen(
        scrollRequestToken = scrollRequestToken,
        onBack = onBack,
        onLogin = onLogin,
        onOpenSubscription = onOpenSubscription,
        viewModel = viewModel
    )
}

/**
 * 精听页——复刻 Web 端「精读/听写」InteractiveTranscript 全量交互：
 * - 顶栏「📖 精读 / ✍️ 听写」模式 Tab（听写：0.8 倍速 + 当前句自动循环 + 逐词拼写校验）；
 * - 句级：当前句卡片高亮、已读句前景色加深、未读句淡化；
 * - 词级（对齐 Web useWordHighlight）：当前句内已读词 accent 前景色、正在读词背景光斑；
 * - 点词查词：底部弹层（音标/发音/释义/词源）+ 收藏保存生词；
 * - 每句右下角单句循环；右下角浮动按钮：译文开关 + 单集循环/多集顺序；
 * - 底部播放控制由全局迷你播放条接管；深浅色随外观设置切换。
 */
@Composable
fun IntensiveListeningScreen(
    scrollRequestToken: Int = 0,
    onBack: () -> Unit,
    onLogin: () -> Unit = {},
    onOpenSubscription: () -> Unit = {},
    viewModel: IntensiveListeningViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val playerState by viewModel.playerState.collectAsStateWithLifecycle()
    val activeIndex by viewModel.activeSubtitleIndex.collectAsStateWithLifecycle()
    val wordSheet by viewModel.wordSheet.collectAsStateWithLifecycle()
    val toast by viewModel.toast.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(toast) {
        toast?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.consumeToast()
        }
    }

    if (uiState.guestLimitReached) {
        AlertDialog(
            onDismissRequest = viewModel::dismissGuestLimitDialog,
            title = { Text("试听 3 分钟已结束", fontWeight = FontWeight.Bold) },
            text = { Text("登录后即可解锁完整音频、完整双语字幕与听写练习。") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.dismissGuestLimitDialog()
                    onLogin()
                }) {
                    Text("去登录", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissGuestLimitDialog) {
                    Text("稍后再说")
                }
            }
        )
    }

    val isDark = isDarkAppearance()
    val pageBg = if (isDark) Ink950 else Color.White
    val headerBorder = if (isDark) Ink800 else Color(0xFFEDE9DF)
    val isPlayingHere = uiState.episode != null &&
        playerState.currentEpisode?.episodeid == uiState.episode?.episodeid &&
        playerState.isPlaying

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(pageBg)
            .statusBarsPadding()
    ) {
        when {
            uiState.isLoading -> LoadingBox()
            uiState.error != null -> ErrorBox(message = uiState.error!!, onRetry = viewModel::retry)
            uiState.episode == null -> EmptyBox("未找到该剧集")
            else -> {
                // ---- 顶部固定区：第一行（精读·听写 Tab + 右上角关闭） + 第二行（正在精听 | 逐词/跟随/译文） ----
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(pageBg)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 左侧对称占位，保持模式 Tab 水平居中（保留 Android 现行设计）
                        Spacer(modifier = Modifier.size(48.dp))
                        ModeTabs(
                            mode = uiState.transcriptMode,
                            onSelect = viewModel::setTranscriptMode,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "关闭",
                                tint = if (isDark) Ink500 else Ink400,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // 工具行（1:1 复刻 yuanlu-weapp il-toolbar）：播放态 pill | 逐词 / 跟随 / 译文
                    IntensiveToolbarRow(
                        isPlayingHere = isPlayingHere,
                        isReadMode = uiState.transcriptMode == TranscriptMode.READ,
                        wordSweep = uiState.wordSweep,
                        autoScroll = uiState.autoScroll,
                        showTranslation = uiState.showTranslation,
                        onToggleWordSweep = viewModel::toggleWordSweep,
                        onToggleAutoScroll = viewModel::toggleAutoScroll,
                        onToggleTranslation = viewModel::toggleTranslation
                    )

                    HorizontalDivider(thickness = 1.dp, color = headerBorder)
                }

                // ---- 音频不可用（游客 3 分钟预览口径）提示 ----
                if (uiState.audioUrl.isNullOrBlank()) {
                    Text(
                        text = "登录后可收听完整内容，当前仅展示前 3 分钟字幕。",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isDark) Ink400 else Ink600,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .background(
                                (if (isDark) Primary900 else Primary600).copy(alpha = 0.1f),
                                RoundedCornerShape(12.dp)
                            )
                            .padding(12.dp)
                    )
                }

                // ---- 字幕流 + 底部悬浮收藏 Toast（移除右下角两枚悬浮按钮，与小程序保持一致） ----
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (uiState.subtitles.isEmpty()) {
                        EmptyBox("暂无字幕")
                    } else {
                        SubtitleList(
                            subtitles = uiState.subtitles,
                            activeIndex = activeIndex,
                            scrollRequestToken = scrollRequestToken,
                            forceScrollToken = uiState.forceScrollToken,
                            isPlaying = isPlayingHere,
                            positionSec = playerState.currentPosition / 1000.0,
                            wordSweep = uiState.wordSweep,
                            autoScroll = uiState.autoScroll,
                            showTranslation = uiState.showTranslation,
                            loopingIndex = uiState.loopingIndex,
                            dictationIndex = uiState.dictationIndex,
                            transcriptMode = uiState.transcriptMode,
                            seekEnabled = !uiState.audioUrl.isNullOrBlank(),
                            isGuest = uiState.isGuest,
                            savedSubtitleIds = uiState.savedSubtitleIds,
                            pendingBookmarkIds = uiState.pendingBookmarkIds,
                            onLogin = onLogin,
                            onSubtitleClick = viewModel::seekToSubtitle,
                            onToggleSentenceLoop = viewModel::toggleSentenceLoop,
                            onToggleSentenceBookmark = viewModel::toggleSentenceBookmark,
                            onWordClick = viewModel::onWordClick,
                            onDictationSuccess = viewModel::onDictationSuccess
                        )
                    }

                    // 收藏成功 / 移除悬浮卡片（对齐小程序 il-toast，悬浮于底部迷你播放条上方）
                    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    androidx.compose.animation.AnimatedVisibility(
                        visible = uiState.bookmarkToast != null,
                        enter = fadeIn(tween(180)),
                        exit = fadeOut(tween(180)),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(
                                start = 16.dp,
                                end = 16.dp,
                                bottom = navBarBottom + MiniBarHeight + 16.dp
                            )
                    ) {
                        uiState.bookmarkToast?.let { toastState ->
                            BookmarkToastCard(
                                state = toastState,
                                onAddTags = viewModel::openQuickTagEditor,
                                onDismiss = viewModel::dismissBookmarkToast
                            )
                        }
                    }
                }
            }
        }
    }

    // ---- 查词弹层（点词触发） ----
    wordSheet?.let { sheet ->
        VocabularySheet(
            sheet = sheet,
            episodeTitle = uiState.episode?.title,
            onSave = viewModel::saveCurrentWord,
            onClose = viewModel::closeWordSheet
        )
    }

    // ---- 句子标签与学习笔记抽屉（收藏后快捷补充，与句子本/评测共用） ----
    uiState.editingSentence?.let { sentence ->
        SentenceTagDrawer(
            sentence = sentence,
            isSaving = uiState.isSavingSentenceMeta,
            onSave = viewModel::saveSentenceMeta,
            onDismiss = viewModel::dismissSentenceEditor
        )
    }

    // ---- 听写完成结算弹层（末句拼写正确触发；循环已随 dictationFinished 解除） ----
    if (uiState.dictationFinished) {
        DictationFinishDialog(
            totalCount = uiState.subtitles.size,
            onRestart = viewModel::restartDictation,
            onExit = { viewModel.setTranscriptMode(TranscriptMode.READ) }
        )
    }

    // ---- 生词本/词典/句子本配额触墙弹窗（置于查词弹层之后，覆盖其上，对齐小程序） ----
    uiState.premiumModalSource?.let { source ->
        PremiumModalDialog(
            source = source,
            onDismiss = viewModel::dismissPremiumModal,
            onSubscribe = {
                viewModel.closeWordSheet()
                onOpenSubscription()
            }
        )
    }
}

/** 听写完成结算：本轮句数统计 + 再来一轮 / 返回精读 */
@Composable
private fun DictationFinishDialog(
    totalCount: Int,
    onRestart: () -> Unit,
    onExit: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onExit,
        title = { Text(text = "🎉 听写完成") },
        text = { Text(text = "已正确拼写全部 $totalCount 句，完成了一整轮听写！") },
        confirmButton = { TextButton(onClick = onRestart) { Text("再来一轮") } },
        dismissButton = { TextButton(onClick = onExit) { Text("返回精读") } }
    )
}

/** 精读 / 听写模式 Tab（复刻 Web：📖 精读 | ✍️ 听写 胶囊分段） */
@Composable
private fun ModeTabs(
    mode: TranscriptMode,
    onSelect: (TranscriptMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = isDarkAppearance()
    Row(
        modifier = modifier
            .padding(vertical = 8.dp)
            .width(200.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (isDark) Ink800 else Color(0xFFF2EFE8))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        ModeTab("📖 精读", mode == TranscriptMode.READ, isDark, Modifier.weight(1f)) { onSelect(TranscriptMode.READ) }
        ModeTab("✍️ 听写", mode == TranscriptMode.DICTATE, isDark, Modifier.weight(1f)) { onSelect(TranscriptMode.DICTATE) }
    }
}

@Composable
private fun ModeTab(
    label: String,
    selected: Boolean,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .let { if (selected) it.shadow(2.dp, RoundedCornerShape(6.dp)) else it }
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) (if (isDark) Ink900 else Color.White) else Color.Transparent)
            .clickable(onClickLabel = label) { onClick() }
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            color = when {
                selected -> if (isDark) Primary400 else Primary600
                else -> if (isDark) Ink400 else Ink500
            }
        )
    }
}

@Composable
private fun rememberPulseAlpha(enabled: Boolean): Float {
    if (!enabled) return 1f
    val transition = rememberInfiniteTransition(label = "intensive_pulse")
    val alpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.55f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )
    return alpha
}

/**
 * 顶部工具行（1:1 复刻 yuanlu-weapp il-toolbar）：
 * 左侧「正在精听 / 点击段落播放」状态胶囊；右侧「逐词（仅精读）/ 跟随 / 译文」开关。
 */
@Composable
private fun IntensiveToolbarRow(
    isPlayingHere: Boolean,
    isReadMode: Boolean,
    wordSweep: Boolean,
    autoScroll: Boolean,
    showTranslation: Boolean,
    onToggleWordSweep: () -> Unit,
    onToggleAutoScroll: () -> Unit,
    onToggleTranslation: () -> Unit
) {
    val isDark = isDarkAppearance()
    val livePulse = rememberPulseAlpha(enabled = isPlayingHere)
    val liveBg = when {
        isPlayingHere && isDark -> Primary400.copy(alpha = 0.16f)
        isPlayingHere -> Primary600.copy(alpha = 0.10f)
        isDark -> Ink800
        else -> Ink50
    }
    val liveContentColor = when {
        isPlayingHere && isDark -> Primary400
        isPlayingHere -> Primary600
        else -> Ink400
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 12.dp, top = 2.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // 左侧播放态胶囊
        Row(
            modifier = Modifier
                .alpha(livePulse)
                .clip(RoundedCornerShape(50))
                .background(liveBg)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (isPlayingHere) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = null,
                    tint = liveContentColor,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = if (isPlayingHere) "正在精听" else "点击段落播放",
                fontSize = 12.sp,
                fontWeight = if (isPlayingHere) FontWeight.Bold else FontWeight.Medium,
                color = liveContentColor
            )
        }

        // 右侧工具开关：逐词（仅精读模式显示） / 跟随 / 译文
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isReadMode) {
                ToolbarToggleChip(
                    icon = Icons.Filled.Highlight,
                    label = "逐词",
                    active = wordSweep,
                    onClick = onToggleWordSweep
                )
            }
            ToolbarToggleChip(
                icon = Icons.Filled.SwapVert,
                label = "跟随",
                active = autoScroll,
                onClick = onToggleAutoScroll
            )
            ToolbarToggleChip(
                icon = Icons.Filled.Translate,
                label = "译文",
                active = showTranslation,
                onClick = onToggleTranslation
            )
        }
    }
}

@Composable
private fun ToolbarToggleChip(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val isDark = isDarkAppearance()
    val bg = when {
        active && isDark -> Primary900.copy(alpha = 0.45f)
        active -> Primary50
        else -> Color.Transparent
    }
    val tint = when {
        active && isDark -> Primary400
        active -> Primary600
        else -> Ink400
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .clickable(onClickLabel = label, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            color = tint
        )
    }
}

/**
 * 底部悬浮收藏反馈卡片（1:1 复刻小程序 il-toast / sonner richColors success）：
 * 浅绿底 + 绿边 + 对钩图标 + 标题/截断引文 + 黑色「添加标签/笔记」按钮。
 */
@Composable
private fun BookmarkToastCard(
    state: BookmarkToastState,
    onAddTags: () -> Unit,
    onDismiss: () -> Unit
) {
    val isDark = isDarkAppearance()
    when (state) {
        is BookmarkToastState.Saved -> {
            val bg = if (isDark) Color(0xFF001E0F) else Color(0xFFECFDF3)
            val border = if (isDark) Color(0xFF003D1C) else Color(0xFFBFFCD9)
            val titleColor = if (isDark) Color(0xFF59F2A6) else Color(0xFF008A2E)
            val quoteColor = if (isDark) Ink300 else Ink600
            val btnBg = if (isDark) Ink50 else Ink900
            val btnText = if (isDark) Ink950 else Color.White

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(8.dp, RoundedCornerShape(14.dp))
                    .clip(RoundedCornerShape(14.dp))
                    .background(bg)
                    .border(1.dp, border, RoundedCornerShape(14.dp))
                    .clickable(onClick = onDismiss)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = titleColor,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "已收藏至「句子本」",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = titleColor
                    )
                    if (state.quote.isNotBlank()) {
                        Text(
                            text = "\"${state.quote}...\"",
                            fontSize = 12.sp,
                            color = quoteColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (state.sentence != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(btnBg)
                            .clickable(onClick = onAddTags)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "添加标签/笔记",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = btnText
                        )
                    }
                }
            }
        }

        BookmarkToastState.Removed -> {
            val bg = if (isDark) Ink800 else Color.White
            val border = if (isDark) Ink700 else Ink200
            Row(
                modifier = Modifier
                    .shadow(6.dp, RoundedCornerShape(12.dp))
                    .clip(RoundedCornerShape(12.dp))
                    .background(bg)
                    .border(1.dp, border, RoundedCornerShape(12.dp))
                    .clickable(onClick = onDismiss)
                    .padding(horizontal = 16.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "已从「句子本」移除",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (isDark) Ink200 else Ink700
                )
            }
        }
    }
}

/**
 * 双语字幕列表。跟随智能滚动 1:1 复刻 yuanlu-weapp (commit bbf2818)：
 * - 首次进入、单例复入或手动重开「跟随」时，无条件定位到当前活动句；
 * - 跟随开启下的自然切句：活动句完全处于有效视口（扣除底部迷你播放条高度 + 4dp 容差）内时不滚动，
 *   越出上下缘时平滑对齐锚点；
 * - 跟随关闭时页面静止，不打断用户自由浏览。
 */
@Composable
private fun SubtitleList(
    subtitles: List<Subtitle>,
    activeIndex: Int,
    scrollRequestToken: Int = 0,
    forceScrollToken: Int = 0,
    isPlaying: Boolean,
    positionSec: Double,
    wordSweep: Boolean,
    autoScroll: Boolean,
    showTranslation: Boolean,
    loopingIndex: Int?,
    /** 听写模式显式当前句（成功流转 / 点句跳转更新），null 表示非听写 */
    dictationIndex: Int?,
    transcriptMode: TranscriptMode,
    seekEnabled: Boolean,
    isGuest: Boolean = false,
    savedSubtitleIds: Set<Int>,
    pendingBookmarkIds: Set<Int>,
    onLogin: () -> Unit = {},
    onSubtitleClick: (Subtitle) -> Unit,
    onToggleSentenceLoop: (Int) -> Unit,
    onToggleSentenceBookmark: (Subtitle) -> Unit,
    onWordClick: (word: String, contextEn: String, contextCn: String, timestampSec: Double) -> Unit,
    onDictationSuccess: (Int) -> Unit
) {
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val miniOverlayPx = with(density) { (navBarBottom + MiniBarHeight).toPx() }
    val followTolPx = with(density) { 4.dp.toPx() }
    val preferredAnchorPx = with(density) { 80.dp.toPx() }
    var hasDoneInitialScroll by remember { mutableStateOf(false) }

    // 听写模式跟随显式 dictationIndex（位置推导在字幕 gap 间会闪跳）
    val followIndex = if (transcriptMode == TranscriptMode.DICTATE) dictationIndex ?: activeIndex else activeIndex

    // 1. 首次进入 / 单例复入：字幕就绪且首帧布局完成后立即无条件定位当前播放句
    LaunchedEffect(subtitles.size, scrollRequestToken) {
        if (subtitles.isEmpty()) return@LaunchedEffect
        val viewport = snapshotFlow { listState.layoutInfo.viewportSize.height }
            .first { it > 0 }
            .toFloat()
        val initialIdx = followIndex.takeIf { it in subtitles.indices }
            ?: if (positionSec > 0.0) {
                subtitles.indexOfLast { it.start <= positionSec }.coerceAtLeast(0)
            } else {
                -1
            }
        if (initialIdx in subtitles.indices) {
            val anchor = minOf(preferredAnchorPx, viewport * 0.25f).toInt()
            listState.scrollToItem(initialIdx, scrollOffset = -anchor)
            hasDoneInitialScroll = true
        }
    }

    // 2. 用户手动重新打开「跟随」：无条件立即滚回当前活动句（对齐小程序 onToggleAutoScroll）
    LaunchedEffect(forceScrollToken) {
        if (forceScrollToken <= 0 || !autoScroll || subtitles.isEmpty()) return@LaunchedEffect
        val viewport = snapshotFlow { listState.layoutInfo.viewportSize.height }
            .first { it > 0 }
            .toFloat()
        val targetIdx = followIndex.takeIf { it in subtitles.indices }
            ?: if (positionSec > 0.0) {
                subtitles.indexOfLast { it.start <= positionSec }.coerceAtLeast(0)
            } else {
                -1
            }
        if (targetIdx in subtitles.indices) {
            val anchor = minOf(preferredAnchorPx, viewport * 0.25f).toInt()
            listState.animateScrollToItem(targetIdx, scrollOffset = -anchor)
            hasDoneInitialScroll = true
        }
    }

    // 3. 播放自然切句：仅当开启「跟随」时按智能视口判定（完全可见不滚，出视口对齐锚点）
    LaunchedEffect(followIndex, autoScroll) {
        if (!autoScroll || followIndex !in subtitles.indices) return@LaunchedEffect
        val viewport = snapshotFlow { listState.layoutInfo.viewportSize.height }
            .first { it > 0 }
            .toFloat()
        val anchor = minOf(preferredAnchorPx, viewport * 0.25f).toInt()
        if (!hasDoneInitialScroll) {
            listState.scrollToItem(followIndex, scrollOffset = -anchor)
            hasDoneInitialScroll = true
            return@LaunchedEffect
        }
        val visible = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == followIndex }
        val effectiveBottom = (viewport - miniOverlayPx).coerceAtLeast(0f)
        if (visible == null) {
            listState.animateScrollToItem(followIndex, scrollOffset = -anchor)
        } else {
            val top = visible.offset.toFloat()
            val bottom = top + visible.size
            val fullyVisible = IntensiveCore.isItemFullyVisibleInViewport(
                itemTopPx = top,
                itemBottomPx = bottom,
                viewportTopPx = 0f,
                effectiveViewportBottomPx = effectiveBottom,
                tolerancePx = followTolPx
            )
            if (!fullyVisible) {
                listState.animateScrollToItem(followIndex, scrollOffset = -anchor)
            }
        }
    }

    val isDictate = transcriptMode == TranscriptMode.DICTATE
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = if (isDictate) 12.dp else 0.dp,
            end = if (isDictate) 16.dp else 0.dp,
            top = if (isDictate) 8.dp else 0.dp,
            bottom = navBarBottom + MiniBarHeight + 32.dp
        ),
        verticalArrangement = Arrangement.spacedBy(if (isDictate) 2.dp else 0.dp)
    ) {
        itemsIndexed(subtitles, key = { _, sub -> sub.id }) { index, subtitle ->
            when {
                // 听写模式：保留现有 Android 听写卡片样式不变
                isDictate && index == dictationIndex -> DictationRow(
                    index = index,
                    subtitle = subtitle,
                    isPlaying = isPlaying,
                    showTranslation = showTranslation,
                    onJump = { onSubtitleClick(subtitle) },
                    onSuccess = onDictationSuccess
                )
                isDictate -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(0.5f)
                        .clickable(enabled = seekEnabled) { onSubtitleClick(subtitle) }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = subtitle.textEn,
                        style = MaterialTheme.typography.bodyLarge,
                        fontSize = 17.sp,
                        lineHeight = 30.sp,
                        color = if (isDarkAppearance()) Ink500 else Ink400
                    )
                }
                // 精读模式：1:1 复刻 yuanlu-weapp 扁平通栏卡片
                else -> SubtitleRow(
                    subtitle = subtitle,
                    isActive = index == activeIndex,
                    isPlaying = isPlaying,
                    positionSec = positionSec,
                    wordSweep = wordSweep,
                    showTranslation = showTranslation,
                    isLooping = loopingIndex == index,
                    isBookmarked = subtitle.id in savedSubtitleIds,
                    isBookmarkBusy = subtitle.id in pendingBookmarkIds,
                    seekEnabled = seekEnabled,
                    onClick = { onSubtitleClick(subtitle) },
                    onToggleLoop = { onToggleSentenceLoop(index) },
                    onToggleBookmark = { onToggleSentenceBookmark(subtitle) },
                    onWordClick = { word, startSec ->
                        onWordClick(word, subtitle.textEn, IntensiveCore.stripSpeaker(subtitle.textCn), startSec)
                    }
                )
            }
        }

        // ---- 游客试听墙：字幕流尾部常驻「登录后解锁全部字幕」绿色胶囊按钮（1:1 复刻小程序） ----
        if (isGuest && subtitles.isNotEmpty()) {
            item(key = "guest_unlock_footer") {
                GuestUnlockFooterButton(onClick = onLogin)
            }
        }
    }
}

@Composable
internal fun GuestUnlockFooterButton(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 28.dp, bottom = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Button(
            onClick = onClick,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(
                containerColor = Primary600,
                contentColor = Color.White
            ),
            contentPadding = PaddingValues(horizontal = 36.dp, vertical = 14.dp)
        ) {
            Text(
                text = "登录后解锁全部字幕",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/** 词级点击信息：单词与其在 annotated string 中的字符区间 */
private data class WordSpan(val word: String, val start: Int, val end: Int, val timeStart: Double)

/**
 * 单条字幕（精读模式，1:1 复刻 yuanlu-weapp SubtitleItem）：
 * - 扁平通栏无缝排版（底部分割线 + 活动句 Primary50 底色 + 左侧 4dp 绿色竖条）；
 * - 英文采用衬线体（FontFamily.Serif），非活动句统一深灰（Ink700），活动句 Primary600；
 * - 逐词开启且在播时渲染词级三态扫光（已读 Accent700 / 当前词 Accent100 光斑 + 主题绿 / 未读主题绿）；
 * - 点击单词触发查词，点击行首/行尾/词间空白跳播该句；
 * - 底部常驻微型控制条：左时间戳胶囊（▶ 06:08 / 🔊 06:09） | 右收藏 / 循环按钮。
 */
@Composable
private fun SubtitleRow(
    subtitle: Subtitle,
    isActive: Boolean,
    isPlaying: Boolean,
    positionSec: Double,
    wordSweep: Boolean,
    showTranslation: Boolean,
    isLooping: Boolean,
    isBookmarked: Boolean,
    isBookmarkBusy: Boolean,
    seekEnabled: Boolean,
    onClick: () -> Unit,
    onToggleLoop: () -> Unit,
    onToggleBookmark: () -> Unit,
    onWordClick: (word: String, startSec: Double) -> Unit
) {
    val isDark = isDarkAppearance()
    val cardBg = when {
        isActive && isDark -> Primary900.copy(alpha = 0.22f)
        isActive -> Primary50
        else -> Color.Transparent
    }
    val leftBarColor = if (isActive) Primary500 else Color.Transparent
    val bottomDividerColor = if (isDark) Ink800.copy(alpha = 0.7f) else Color(0xFFEDE9DF)
    val enColor = when {
        isActive -> if (isDark) Primary400 else Primary600
        else -> if (isDark) Ink200 else Ink700
    }
    val cnColor = if (isActive) {
        if (isDark) Ink300 else Ink600
    } else {
        if (isDark) Ink500 else Ink400
    }
    val wordHighlightBg = if (isDark) Accent900.copy(alpha = 0.45f) else Accent100
    val readWordColor = if (isDark) Accent300 else Accent700

    val words = subtitle.words.orEmpty()
    val isActivePlaying = isActive && isPlaying
    val sweepState = remember(isActivePlaying, wordSweep, words, positionSec, subtitle.start, subtitle.end) {
        if (isActivePlaying && wordSweep && words.isNotEmpty()) {
            IntensiveCore.computeWordSweep(words, positionSec, subtitle.start, subtitle.end)
        } else {
            WordSweepState(-1, false)
        }
    }
    var textLayout by remember { mutableStateOf<TextLayoutResult?>(null) }

    val spans: List<WordSpan>
    val annotated: AnnotatedString = if (words.isNotEmpty()) {
        val wordSpans = mutableListOf<WordSpan>()
        val built = buildAnnotatedString {
            words.forEachIndexed { i, w ->
                val start = this.length
                val visual = IntensiveCore.wordVisualState(
                    isActivePlaying = isActivePlaying,
                    wordSweepEnabled = wordSweep,
                    wordIndex = i,
                    sweep = sweepState
                )
                withStyle(
                    SpanStyle(
                        color = when (visual) {
                            WordVisualState.PAST -> readWordColor
                            WordVisualState.CURRENT -> enColor
                            WordVisualState.UNREAD -> Color.Unspecified
                        },
                        background = if (visual == WordVisualState.CURRENT) wordHighlightBg else Color.Transparent
                    )
                ) { append(w.word) }
                wordSpans.add(WordSpan(w.word, start, this.length - 1, w.start))
                if (i != words.lastIndex) append(" ")
            }
        }
        spans = wordSpans
        built
    } else {
        val tokens = srtWordTokens(subtitle.textEn)
        val built = buildAnnotatedString {
            tokens.forEachIndexed { i, token ->
                append(token.word)
                if (i != tokens.lastIndex) append(" ")
            }
        }
        spans = tokens.map { WordSpan(it.word, it.start, it.end, subtitle.start) }
        built
    }

    val cleanCn = remember(subtitle.textCn) { IntensiveCore.stripSpeaker(subtitle.textCn) }
    val tsLabel = remember(subtitle.start) { IntensiveCore.formatStartTime(subtitle.start) }
    val loopPulse = rememberPulseAlpha(enabled = isLooping)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(cardBg)
            .drawBehind {
                // 左侧 4dp 活动指示竖条
                if (leftBarColor != Color.Transparent) {
                    drawRect(
                        color = leftBarColor,
                        topLeft = Offset.Zero,
                        size = Size(4.dp.toPx(), size.height)
                    )
                }
                // 底部 1dp 细分割线
                val dividerH = 1.dp.toPx()
                drawLine(
                    color = bottomDividerColor,
                    start = Offset(0f, size.height - dividerH / 2f),
                    end = Offset(size.width, size.height - dividerH / 2f),
                    strokeWidth = dividerH
                )
            }
            .clickable(enabled = seekEnabled, onClickLabel = "跳播到此句") { onClick() }
            .padding(start = 18.dp, end = 16.dp, top = 20.dp, bottom = 16.dp)
    ) {
        Text(
            text = annotated,
            onTextLayout = { textLayout = it },
            style = MaterialTheme.typography.bodyLarge.copy(
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Normal,
                fontSize = 18.sp,
                lineHeight = 33.sp,
                letterSpacing = 0.4.sp,
                color = enColor
            ),
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(subtitle.id, spans, seekEnabled) {
                    detectTapGestures { pos ->
                        val layout = textLayout
                        if (layout == null || annotated.isEmpty()) {
                            if (seekEnabled) onClick()
                            return@detectTapGestures
                        }
                        val line = layout.getLineForVerticalPosition(pos.y)
                        val lineLeft = layout.getLineLeft(line)
                        val lineRight = layout.getLineRight(line)
                        // 点击在行首/行尾空白处：播放当前句对应音频，不触发查词
                        if (pos.x < lineLeft || pos.x > lineRight) {
                            if (seekEnabled) onClick()
                            return@detectTapGestures
                        }
                        val offset = layout.getOffsetForPosition(pos)
                        val charIndex = offset.coerceIn(0, annotated.lastIndex)
                        val charBox = layout.getBoundingBox(charIndex)
                        val hitWord = if (pos.x >= charBox.left && pos.x <= charBox.right) {
                            spans.firstOrNull { charIndex in it.start..it.end }
                        } else {
                            null
                        }
                        if (hitWord != null) {
                            onWordClick(hitWord.word, hitWord.timeStart)
                        } else if (seekEnabled) {
                            onClick()
                        }
                    }
                }
        )

        // 中文译文（已清除 [SPEAKER_x]: 前缀）
        if (cleanCn.isNotBlank()) {
            AnimatedVisibility(
                visible = showTranslation,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Text(
                    text = cleanCn,
                    fontSize = 14.sp,
                    lineHeight = 24.sp,
                    fontWeight = if (isActive) FontWeight.Medium else FontWeight.Normal,
                    color = cnColor,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }

        // 底部常驻微型控制条：时间戳胶囊（左） | 收藏 / 循环（右）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // 时间戳胶囊
            val timeBg = when {
                isActivePlaying && isDark -> Primary900.copy(alpha = 0.55f)
                isActivePlaying -> Primary100
                isDark -> Ink800
                else -> Ink50
            }
            val timeColor = when {
                isActivePlaying && isDark -> Primary400
                isActivePlaying -> Primary700
                else -> if (isDark) Ink400 else Ink500
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(timeBg)
                    .clickable(enabled = seekEnabled, onClickLabel = "跳播到此句") { onClick() }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = if (isActivePlaying) Icons.AutoMirrored.Filled.VolumeUp else Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = timeColor,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = tsLabel,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = timeColor
                )
            }

            // 右侧操作：收藏 / 循环
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val saveBg = when {
                    isBookmarked && isDark -> Accent900.copy(alpha = 0.4f)
                    isBookmarked -> Accent50
                    else -> Color.Transparent
                }
                val saveColor = when {
                    isBookmarked && isDark -> Accent300
                    isBookmarked -> Accent600
                    else -> Ink400
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(saveBg)
                        .clickable(
                            enabled = !isBookmarkBusy,
                            onClickLabel = if (isBookmarked) "取消收藏句子" else "收藏句子"
                        ) { onToggleBookmark() }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (isBookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                        contentDescription = null,
                        tint = saveColor,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (isBookmarked) "已收藏" else "收藏",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = saveColor
                    )
                }

                val loopBg = when {
                    isLooping && isDark -> Primary900.copy(alpha = 0.55f)
                    isLooping -> Primary100
                    else -> Color.Transparent
                }
                val loopColor = when {
                    isLooping && isDark -> Primary400
                    isLooping -> Primary700
                    else -> Ink400
                }
                Row(
                    modifier = Modifier
                        .alpha(loopPulse)
                        .clip(RoundedCornerShape(50))
                        .background(loopBg)
                        .clickable(onClickLabel = if (isLooping) "取消单句循环" else "单句循环") {
                            onToggleLoop()
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (isLooping) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                        contentDescription = null,
                        tint = loopColor,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (isLooping) "循环中" else "循环",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = loopColor
                    )
                }
            }
        }
    }
}

// ---------- 听写模式（复刻 Web DictationItem） ----------

/**
 * 听写行（复刻 Web DictationItem）：当前句渲染逐词槽位——
 * 已对 primary 粗体 / 输满且错红色删除线（错 3 次显示提示）/ 待填虚线下划槽；
 * 透明输入框覆盖全行捕获键入，整句正确给完成反馈（✓ + 底色高亮）后自动流转下一句，
 * 下一句以 subtitle.id 重建槽位（输入天然清空），回车（Done）错误计数。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DictationRow(
    index: Int,
    subtitle: Subtitle,
    isPlaying: Boolean,
    showTranslation: Boolean,
    onJump: () -> Unit,
    onSuccess: (Int) -> Unit
) {
    val isDark = isDarkAppearance()
    val targets = remember(subtitle.id) { dictationTargets(subtitle.textEn) }
    var input by remember(subtitle.id) { mutableStateOf("") }
    var errorCount by remember(subtitle.id) { mutableStateOf(0) }
    var completed by remember(subtitle.id) { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    val inputWords = remember(input, subtitle.id) { chunkDictationInput(input, targets) }
    val isCorrect = isDictationCorrect(targets, inputWords)

    // 整句正确 → 完成反馈可见约 0.4s（期间本句继续循环）→ 自动流转下一句（每句只触发一次）
    LaunchedEffect(isCorrect, subtitle.id) {
        if (isCorrect && !completed) {
            completed = true
            delay(400)
            onSuccess(index)
        }
    }
    // 成为当前句时自动聚焦（弹出键盘）
    LaunchedEffect(subtitle.id) {
        try {
            focusRequester.requestFocus()
        } catch (e: Exception) {
            // 焦点请求落空忽略
        }
    }

    val matchedColor = if (isDark) Primary400 else Primary600
    val hintColor = Color(0xFF4A7FA5) // 远青青蓝 info
    // 完成反馈：底色向 primary 加深 + 播放键换 ✓
    val rowBackground by animateColorAsState(
        targetValue = when {
            completed -> matchedColor.copy(alpha = if (isDark) 0.32f else 0.24f)
            else -> if (isDark) Primary900.copy(alpha = 0.2f) else Primary50
        },
        animationSpec = tween(durationMillis = 250),
        label = "dictationRowBackground"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(rowBackground)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top
        ) {
            // 左侧播放键：点击重播本句
            Icon(
                imageVector = if (completed) Icons.Filled.CheckCircle else Icons.Filled.PlayCircle,
                contentDescription = if (completed) "拼写正确" else "重播本句",
                tint = matchedColor,
                modifier = Modifier
                    .padding(top = 4.dp)
                    .size(26.dp)
                    .clip(CircleShape)
                    .clickable(enabled = !completed) { onJump() }
            )
            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Box {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        targets.forEachIndexed { i, target ->
                            val cw = cleanDictation(target)
                            val inputWord = inputWords.getOrNull(i)
                            val showHint = errorCount >= 3
                            when {
                                // 标点词自动通过 / 已对
                                cw.isEmpty() || (inputWord != null && inputWord.length == cw.length && inputWord.lowercase() == cw) -> {
                                    Text(
                                        text = target,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 17.sp,
                                        color = matchedColor
                                    )
                                }
                                // 输满且错误：红色删除线 + 提示
                                inputWord != null && inputWord.length == cw.length -> {
                                    Column {
                                        Text(
                                            text = inputWord,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 17.sp,
                                            color = Color(0xFFD2503F),
                                            textDecoration = TextDecoration.LineThrough
                                        )
                                        if (showHint) {
                                            Text(
                                                text = target,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = hintColor
                                            )
                                        }
                                    }
                                }
                                // 待填：虚线下划槽 + 已输部分（错 3 次直接显示提示）
                                else -> DictationSlot(
                                    partialInput = inputWord.orEmpty(),
                                    hint = if (showHint) target else null,
                                    hintColor = hintColor,
                                    slotColor = if (isDark) Ink600 else Ink300
                                )
                            }
                        }
                    }
                    // 透明输入框覆盖全行捕获键入（对齐 Web 隐藏 input）
                    BasicTextField(
                        value = input,
                        onValueChange = { input = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.Transparent, fontSize = 1.sp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                if (!isCorrect && !completed) errorCount += 1
                            }
                        ),
                        modifier = Modifier
                            .matchParentSize()
                            .alpha(0f)
                            .focusRequester(focusRequester)
                    )
                }

                // 译文（翻译浮动按钮控制）
                subtitle.textCn?.takeIf { it.isNotBlank() }?.let { cn ->
                    AnimatedVisibility(
                        visible = showTranslation,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Text(
                            text = cn,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isDark) Ink300 else Ink600,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

/** 听写待填槽：虚线下划线 + 已输入字符（错 3 次后显示目标词提示） */
@Composable
private fun DictationSlot(
    partialInput: String,
    hint: String?,
    hintColor: Color,
    slotColor: Color
) {
    Box(
        modifier = Modifier
            .height(26.dp)
            .drawBehind {
                val y = size.height - 1.dp.toPx()
                drawLine(
                    color = slotColor,
                    start = androidx.compose.ui.geometry.Offset(0f, y),
                    end = androidx.compose.ui.geometry.Offset(size.width, y),
                    strokeWidth = 2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                )
            }
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = hint ?: partialInput,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (hint != null) FontWeight.Normal else FontWeight.Bold,
            fontSize = 17.sp,
            color = if (hint != null) hintColor.copy(alpha = 0.7f) else Color.Unspecified
        )
    }
}
