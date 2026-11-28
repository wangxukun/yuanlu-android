package com.wxkzd.yuanlu.feature.sentence

import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wxkzd.yuanlu.domain.model.SavedSentence
import com.wxkzd.yuanlu.feature.player.Ink100
import com.wxkzd.yuanlu.feature.player.Ink200
import com.wxkzd.yuanlu.feature.player.Ink400
import com.wxkzd.yuanlu.feature.player.Ink500
import com.wxkzd.yuanlu.feature.player.Ink700
import com.wxkzd.yuanlu.feature.player.Ink800
import com.wxkzd.yuanlu.feature.player.Ink900
import com.wxkzd.yuanlu.feature.player.Primary400
import com.wxkzd.yuanlu.feature.player.Primary50
import com.wxkzd.yuanlu.feature.player.Primary500
import com.wxkzd.yuanlu.feature.player.Primary600
import com.wxkzd.yuanlu.feature.player.Primary900
import com.wxkzd.yuanlu.feature.player.isDarkAppearance
import com.wxkzd.yuanlu.ui.components.ErrorBox
import com.wxkzd.yuanlu.ui.components.LoadingBox
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private val DeckCueEmerald = Color(0xFF10B981)
private val DeckProAmber = Color(0xFFF59E0B)
private val DeckFireOrange = Color(0xFFF97316)
private val DeckHighlightBgLight = Color(0xFFFDF4E7)
private val DeckHighlightBgDark = Color(0xFF3E301B)
private val DeckHighlightBorder = Color(0xFFE59D2E)
private val DeckRateRed = Color(0xFFD2503F)
private val DeckRateAmber = Color(0xFFD98A17)
private val DeckRateBlue = Color(0xFF4A7FA5)

@Composable
fun SentenceDeckRoute(
    focusSubtitleId: Int? = null,
    onBack: () -> Unit,
    onOpenShadowing: (sentenceId: Int, subtitleId: Int?) -> Unit,
    viewModel: SentenceDeckViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val playingKey by viewModel.playingKey.collectAsStateWithLifecycle()
    val loadingAudioKey by viewModel.loadingAudioKey.collectAsStateWithLifecycle()
    val toast by viewModel.toast.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(focusSubtitleId) {
        viewModel.load(focusSubtitleId = focusSubtitleId)
    }
    LaunchedEffect(toast) {
        toast?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.consumeToast()
        }
    }
    DisposableEffect(Unit) {
        onDispose { viewModel.stopClip() }
    }

    SentenceDeckScreen(
        state = state,
        playingKey = playingKey,
        loadingAudioKey = loadingAudioKey,
        onBack = onBack,
        onRetryLoad = { viewModel.load(focusSubtitleId = focusSubtitleId, force = true) },
        onSelectMode = viewModel::selectMode,
        onSelectTag = viewModel::selectTag,
        onAchievementTap = viewModel::onAchievementTap,
        onToggleFlip = viewModel::toggleFlip,
        onReplay = viewModel::toggleReplayCurrent,
        onNext = viewModel::nextCard,
        onSubmitRating = viewModel::submitRating,
        onRetryForgotten = viewModel::retryForgotten,
        onContinueBrowsing = viewModel::continueBrowsing,
        onOpenShadowing = onOpenShadowing
    )
}

/**
 * 刷句复习卡片流页面（严格复刻微信小程序 pages/review/deck）：
 * - 顶栏：左 `<` 返回 | 居中「刷句复习」+ `N / total` | 右 `?` 手势操作指南；
 * - 模式条：左三段切换「顺序刷 / 标签组卷 PRO / SRS 调度 PRO」+ 右火焰成就胶囊；
 * - 圆角绿色进度条 + 堆叠主卡片（左滑下一句 / 右滑重听原音 / 轻触翻面 / 衬线生词高亮 / 卡背四档打卡）；
 * - 底部浮动白色圆角操作坞：重听原音 | 看译文/看英文 | 跟读 | 实心绿圆下一句。
 */
@Composable
internal fun SentenceDeckScreen(
    state: SentenceDeckUiState,
    playingKey: String?,
    loadingAudioKey: String?,
    onBack: () -> Unit,
    onRetryLoad: () -> Unit,
    onSelectMode: (SentenceDeckMode) -> Unit,
    onSelectTag: (String) -> Unit,
    onAchievementTap: () -> Unit = {},
    onToggleFlip: () -> Unit,
    onReplay: () -> Unit,
    onNext: () -> Unit,
    onSubmitRating: (Int) -> Unit,
    onRetryForgotten: () -> Unit,
    onContinueBrowsing: () -> Unit,
    onOpenShadowing: (sentenceId: Int, subtitleId: Int?) -> Unit
) {
    val isDark = isDarkAppearance()
    val primary = if (isDark) Primary400 else Primary600
    val softTrackBg = if (isDark) Ink800 else Color(0xFFF3F1EA)
    var showHelp by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        when {
            state.isLoading -> LoadingBox()
            state.error != null -> ErrorBox(message = state.error, onRetry = onRetryLoad)
            state.isTotalEmpty -> DeckEmptyLibraryView(onBack = onBack)
            else -> {
                // 1. 顶栏：左 < | 中 刷句复习 + N / total | 右 ?
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "返回",
                            tint = primary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "刷句复习",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                            color = Ink400
                        )
                        Text(
                            text = if (state.deck.isNotEmpty() && !state.sessionDone) {
                                "${state.currentIndex + 1} / ${state.deck.size}"
                            } else {
                                "0 / 0"
                            },
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(onClick = { showHelp = true }, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.Filled.HelpOutline,
                            contentDescription = "手势操作指南",
                            tint = primary,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                }

                // 2. 模式选择器 + 火焰成就胶囊
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = softTrackBg,
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DeckModePill(
                                icon = Icons.Filled.FormatListNumbered,
                                label = "顺序刷",
                                selected = state.mode == SentenceDeckMode.SEQUENTIAL,
                                showPro = false,
                                locked = false,
                                primary = primary,
                                onClick = { onSelectMode(SentenceDeckMode.SEQUENTIAL) },
                                modifier = Modifier.weight(0.88f)
                            )
                            DeckModePill(
                                icon = Icons.Filled.Layers,
                                label = "标签组卷",
                                selected = state.mode == SentenceDeckMode.TAG,
                                showPro = state.isMember,
                                locked = !state.isMember,
                                primary = primary,
                                onClick = { onSelectMode(SentenceDeckMode.TAG) },
                                modifier = Modifier.weight(1.06f)
                            )
                            DeckModePill(
                                icon = Icons.Filled.AutoAwesome,
                                label = "SRS 调度",
                                selected = state.mode == SentenceDeckMode.SRS,
                                showPro = state.isMember,
                                locked = !state.isMember,
                                primary = primary,
                                onClick = { onSelectMode(SentenceDeckMode.SRS) },
                                modifier = Modifier.weight(1.06f)
                            )
                        }
                    }

                    // 成就胶囊
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (state.isMember) DeckFireOrange.copy(alpha = 0.12f) else softTrackBg,
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(onClick = onAchievementTap)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (state.isMember) Icons.Filled.LocalFireDepartment else Icons.Filled.Lock,
                                contentDescription = "翻卡成就",
                                tint = if (state.isMember) DeckFireOrange else Ink400,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (state.isMember) "${state.flipCount}" else "成就",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (state.isMember) DeckFireOrange else Ink400,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                // 3. 标签组卷模式下的标签 Pills
                if (state.mode == SentenceDeckMode.TAG) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(top = 6.dp, bottom = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (state.tagOptions.isEmpty()) {
                            Text(
                                text = "句库还没有标签——先在句子本为句子添加标签，再来组卷刷句",
                                fontSize = 11.5.sp,
                                color = Ink400,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        } else {
                            state.tagOptions.forEach { tc ->
                                val selected = state.selectedTag == tc.name
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (selected) Primary600 else softTrackBg,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable { onSelectTag(tc.name) }
                                ) {
                                    Text(
                                        text = "${tc.name} (${tc.count})",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 4. 圆角绿色进度条
                LinearProgressIndicator(
                    progress = { state.progress },
                    color = Primary600,
                    trackColor = if (isDark) Ink700 else Ink200.copy(alpha = 0.55f),
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 12.dp)
                        .height(6.dp)
                        .clip(RoundedCornerShape(50))
                )

                // 5. 卡片主舞台 / 总结屏 / 今日已完成态
                val currentCard = state.currentCard
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        state.sessionDone && state.summary != null -> DeckSummaryView(
                            summary = state.summary,
                            onRetryForgotten = onRetryForgotten,
                            onContinueBrowsing = onContinueBrowsing,
                            onBack = onBack
                        )
                        state.isSrsDueEmpty -> SrsDueEmptyView(
                            onSwitchSequential = { onSelectMode(SentenceDeckMode.SEQUENTIAL) },
                            onBack = onBack
                        )
                        currentCard != null -> {
                            DeckCardStage(
                                card = currentCard,
                                linkedWords = state.linkedWords,
                                isFlipped = state.isFlipped,
                                isSubmitting = state.isSubmitting,
                                onToggleFlip = onToggleFlip,
                                onReplay = onReplay,
                                onNext = onNext,
                                onSubmitRating = onSubmitRating
                            )
                        }
                        else -> DeckEmptyLibraryView(onBack = onBack)
                    }
                }

                // 6. 底部浮动白色圆角单手操作坞
                if (!state.sessionDone && !state.isSrsDueEmpty && currentCard != null) {
                    val clipKey = "deck:${currentCard.id}"
                    DeckBottomDock(
                        isPlaying = playingKey == clipKey,
                        isAudioLoading = loadingAudioKey == clipKey,
                        isFlipped = state.isFlipped,
                        hasSubtitle = currentCard.subtitleId != null,
                        onReplay = onReplay,
                        onToggleFlip = onToggleFlip,
                        onShadow = { onOpenShadowing(currentCard.id, currentCard.subtitleId) },
                        onNext = onNext
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }
    }

    if (showHelp) {
        DeckHelpDialog(onDismiss = { showHelp = false })
    }
}

@Composable
private fun DeckModePill(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    showPro: Boolean,
    locked: Boolean,
    primary: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
        shadowElevation = if (selected) 2.dp else 0.dp,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) primary else Ink400,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) primary else Ink400,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip
            )
            if (locked) {
                Spacer(modifier = Modifier.width(2.dp))
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "会员专属",
                    tint = Ink400.copy(alpha = 0.7f),
                    modifier = Modifier.size(10.dp)
                )
            } else if (showPro) {
                Spacer(modifier = Modifier.width(2.dp))
                Text(
                    text = "PRO",
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Black,
                    color = DeckProAmber,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeckCardStage(
    card: SavedSentence,
    linkedWords: List<SentenceCore.LinkedVocab>,
    isFlipped: Boolean,
    isSubmitting: Boolean,
    onToggleFlip: () -> Unit,
    onReplay: () -> Unit,
    onNext: () -> Unit,
    onSubmitRating: (Int) -> Unit
) {
    val isDark = isDarkAppearance()
    val primary = if (isDark) Primary400 else Primary600
    val stackBg = if (isDark) Ink800 else Color(0xFFECE9E0)
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val dragX = remember(card.id) { Animatable(0f) }

    val swipeThresholdPx = with(density) { 90.dp.toPx() }
    val cueNearPx = with(density) { 36.dp.toPx() }
    val cueFullPx = with(density) { 140.dp.toPx() }
    val rotateRangePx = with(density) { 200.dp.toPx() }

    val dx = dragX.value
    val rotationDeg = ((dx / rotateRangePx) * 15f).coerceIn(-15f, 15f)
    val cueLeftAlpha = ((-dx - cueNearPx) / (cueFullPx - cueNearPx)).coerceIn(0f, 1f)
    val cueRightAlpha = ((dx - cueNearPx) / (cueFullPx - cueNearPx)).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        // 背景堆叠卡 2（最底）
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = stackBg.copy(alpha = 0.45f),
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .height(350.dp)
                .offset(y = 14.dp)
        ) {}
        // 背景堆叠卡 1
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = stackBg.copy(alpha = 0.72f),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .height(360.dp)
                .offset(y = 7.dp)
        ) {}

        // 主卡片（拖拽跟手 + 左右角标 + 轻触翻面）
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, if (isDark) Ink700 else Ink100),
            shadowElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 385.dp)
                .offset { IntOffset(dx.roundToInt(), 0) }
                .graphicsLayer { rotationZ = rotationDeg }
                .pointerInput(card.id) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            scope.launch { dragX.snapTo(dragX.value + dragAmount) }
                        },
                        onDragEnd = {
                            val current = dragX.value
                            scope.launch {
                                dragX.animateTo(
                                    0f,
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                )
                            }
                            when {
                                current < -swipeThresholdPx -> onNext()
                                current > swipeThresholdPx -> onReplay()
                            }
                        },
                        onDragCancel = {
                            scope.launch { dragX.animateTo(0f) }
                        }
                    )
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onToggleFlip
                )
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                // 右滑手势角标：重听原音
                if (cueRightAlpha > 0.01f) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = DeckCueEmerald,
                        border = BorderStroke(2.dp, Color.White),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 18.dp, top = 18.dp)
                            .rotate(-12f)
                            .alpha(cueRightAlpha)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "重听原音",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Black,
                                color = Color.White
                            )
                        }
                    }
                }

                // 左滑手势角标：下一句
                if (cueLeftAlpha > 0.01f) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Primary600,
                        border = BorderStroke(2.dp, Color.White),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(end = 18.dp, top = 18.dp)
                            .rotate(12f)
                            .alpha(cueLeftAlpha)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = "下一句",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Black,
                                color = Color.White
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 385.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 22.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    if (!isFlipped) {
                        // 正面：原句精听与复习徽章 + 居中衬线高亮英文 + 轻触翻面提示
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 18.dp, bottom = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (isDark) Primary900.copy(alpha = 0.5f) else Primary50
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        tint = primary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "原句精听与复习",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = primary
                                    )
                                }
                            }

                            DeckHighlightedSentence(
                                enText = card.enText,
                                linkedWords = linkedWords,
                                isDark = isDark
                            )

                            Text(
                                text = "轻触卡片空白处翻转查看译文与笔记",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = Ink400,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        // 背面：中文翻译参考 + 译文 + 笔记 + 标签 + 四档 SRS 打卡
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.MenuBook,
                                        contentDescription = null,
                                        tint = primary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "中文翻译参考",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = primary
                                    )
                                }
                                Text(
                                    text = "已翻转",
                                    fontSize = 11.sp,
                                    color = Ink400
                                )
                            }

                            HorizontalDivider(color = if (isDark) Ink700 else Ink100)

                            Text(
                                text = card.zhText?.takeIf { it.isNotBlank() } ?: "暂无翻译",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                                lineHeight = 26.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            card.note?.takeIf { it.isNotBlank() }?.let { note ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isDark) Ink800 else Color(0xFFF6F5F0),
                                    border = BorderStroke(1.dp, if (isDark) Ink700 else Ink100),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "学习笔记：",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = primary
                                        )
                                        Text(
                                            text = note,
                                            fontSize = 12.5.sp,
                                            lineHeight = 20.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            if (card.tags.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    card.tags.forEach { tag ->
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = if (isDark) Ink800 else Color(0xFFF3F2EC)
                                        ) {
                                            Text(
                                                text = "#$tag",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(
                                modifier = Modifier.padding(top = 4.dp),
                                color = if (isDark) Ink700 else Ink100
                            )

                            // 卡背四档 SRS 打卡
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .alpha(if (isSubmitting) 0.45f else 1f),
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                DeckRateButton(
                                    icon = Icons.Filled.Replay,
                                    iconTint = DeckRateRed,
                                    label = "忘记",
                                    interval = SentenceCore.getIntervalLabel(card.proficiency, SentenceCore.ReviewQuality.FORGOT),
                                    enabled = !isSubmitting,
                                    onClick = { onSubmitRating(SentenceCore.ReviewQuality.FORGOT) },
                                    modifier = Modifier.weight(1f)
                                )
                                DeckRateButton(
                                    icon = Icons.Filled.Schedule,
                                    iconTint = DeckRateAmber,
                                    label = "模糊",
                                    interval = SentenceCore.getIntervalLabel(card.proficiency, SentenceCore.ReviewQuality.HARD),
                                    enabled = !isSubmitting,
                                    onClick = { onSubmitRating(SentenceCore.ReviewQuality.HARD) },
                                    modifier = Modifier.weight(1f)
                                )
                                DeckRateButton(
                                    icon = Icons.Filled.CheckCircle,
                                    iconTint = Primary500,
                                    label = "认识",
                                    interval = SentenceCore.getIntervalLabel(card.proficiency, SentenceCore.ReviewQuality.GOOD),
                                    enabled = !isSubmitting,
                                    onClick = { onSubmitRating(SentenceCore.ReviewQuality.GOOD) },
                                    modifier = Modifier.weight(1f)
                                )
                                DeckRateButton(
                                    icon = Icons.Filled.MilitaryTech,
                                    iconTint = DeckRateBlue,
                                    label = "简单",
                                    interval = SentenceCore.getIntervalLabel(card.proficiency, SentenceCore.ReviewQuality.EASY),
                                    enabled = !isSubmitting,
                                    onClick = { onSubmitRating(SentenceCore.ReviewQuality.EASY) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // 卡底 meta：剧集名 + mono 时间戳（210s - 218s）
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(color = if (isDark) Ink700 else Ink100)
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = card.episodeTitle.ifBlank { "播客单集原声" },
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = Ink400,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (isDark) Ink800 else Color(0xFFF3F2EC)
                            ) {
                                Text(
                                    text = "${card.startTime.toInt()}s - ${card.endTime.toInt()}s",
                                    fontSize = 10.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = Ink400,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 刷句卡正面居中衬线粗体英文 + 联动生词暖黄高亮块与琥珀底边线（对齐小程序 .dk-hl）。
 */
@Composable
private fun DeckHighlightedSentence(
    enText: String,
    linkedWords: List<SentenceCore.LinkedVocab>,
    isDark: Boolean
) {
    val segments = remember(enText, linkedWords) {
        SentenceCore.buildHighlightSegments(enText, linkedWords)
    }
    val hlBg = if (isDark) DeckHighlightBgDark else DeckHighlightBgLight
    val hlFg = if (isDark) Color(0xFFFEF3C7) else Ink900

    val (annotated, hitRanges) = remember(segments, hlFg) {
        val ranges = mutableListOf<IntRange>()
        val text = buildAnnotatedString {
            segments.forEach { seg ->
                val start = length
                if (seg.isHit) {
                    withStyle(SpanStyle(color = hlFg, fontWeight = FontWeight.Bold)) {
                        append(seg.text)
                    }
                    if (length > start) ranges += start until length
                } else {
                    append(seg.text)
                }
            }
        }
        text to ranges
    }
    var textLayout by remember(enText, linkedWords) { mutableStateOf<TextLayoutResult?>(null) }

    Text(
        text = annotated,
        onTextLayout = { textLayout = it },
        fontFamily = FontFamily.Serif,
        fontSize = 22.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .drawBehind {
                val layout = textLayout ?: return@drawBehind
                val padX = 4.dp.toPx()
                val padY = 1.dp.toPx()
                val radius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                val borderH = 2.dp.toPx()
                hitRanges.forEach { range ->
                    if (range.first >= layout.layoutInput.text.length) return@forEach
                    val safeEnd = range.last.coerceAtMost(layout.layoutInput.text.length - 1)
                    val firstLine = layout.getLineForOffset(range.first)
                    val lastLine = layout.getLineForOffset(safeEnd)
                    for (line in firstLine..lastLine) {
                        val lineStartOffset = if (line == firstLine) range.first else layout.getLineStart(line)
                        val lineEndOffset = if (line == lastLine) safeEnd else (layout.getLineEnd(line, visibleEnd = true) - 1).coerceAtLeast(lineStartOffset)
                        val startBox = layout.getBoundingBox(lineStartOffset)
                        val endBox = layout.getBoundingBox(lineEndOffset)
                        val left = (startBox.left - padX).coerceAtLeast(0f)
                        val right = (endBox.right + padX).coerceAtMost(size.width)
                        val top = (startBox.top - padY).coerceAtLeast(0f)
                        val bottom = (endBox.bottom + padY).coerceAtMost(size.height)
                        if (right > left && bottom > top) {
                            drawRoundRect(
                                color = hlBg,
                                topLeft = Offset(left, top),
                                size = Size(right - left, bottom - top),
                                cornerRadius = radius
                            )
                            drawRect(
                                color = DeckHighlightBorder,
                                topLeft = Offset(left + 1.dp.toPx(), bottom - borderH),
                                size = Size((right - left - 2.dp.toPx()).coerceAtLeast(0f), borderH)
                            )
                        }
                    }
                }
            }
    )
}

@Composable
private fun DeckRateButton(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    interval: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = isDarkAppearance()
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isDark) Ink800 else Color(0xFFF3F1EA),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .let { if (enabled) it.clickable(onClick = onClick) else it }
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = interval,
                fontSize = 10.5.sp,
                color = Ink400
            )
        }
    }
}

@Composable
private fun DeckBottomDock(
    isPlaying: Boolean,
    isAudioLoading: Boolean,
    isFlipped: Boolean,
    hasSubtitle: Boolean,
    onReplay: () -> Unit,
    onToggleFlip: () -> Unit,
    onShadow: () -> Unit,
    onNext: () -> Unit
) {
    val isDark = isDarkAppearance()
    val primary = if (isDark) Primary400 else Primary600

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (isDark) Ink700 else Ink100),
        shadowElevation = 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            // 1. 重听原音圆钮
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(if (isPlaying) DeckCueEmerald else Color.Transparent)
                    .clickable(onClick = onReplay),
                contentAlignment = Alignment.Center
            ) {
                if (isAudioLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = primary
                    )
                } else {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = "重听原音",
                        tint = if (isPlaying) Color.White else Ink500,
                        modifier = Modifier.size(23.dp)
                    )
                }
            }

            // 2. 看译文 / 看英文
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (isFlipped) (if (isDark) Primary900.copy(alpha = 0.55f) else Primary50) else Color.Transparent,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isFlipped) primary.copy(alpha = 0.35f) else (if (isDark) Ink700 else Ink100)
                ),
                modifier = Modifier
                    .height(48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onToggleFlip)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Repeat,
                        contentDescription = null,
                        tint = if (isFlipped) primary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (isFlipped) "看英文" else "看译文",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isFlipped) primary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }
            }

            // 3. 跟读入口（有 subtitleId 才显示）
            if (hasSubtitle) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, primary.copy(alpha = 0.3f)),
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onShadow)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Mic,
                            contentDescription = null,
                            tint = Ink500,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "跟读",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = primary,
                            maxLines = 1
                        )
                    }
                }
            }

            // 4. 实心绿圆「下一句」
            Surface(
                shape = CircleShape,
                color = Primary600,
                shadowElevation = 4.dp,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onNext)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "下一句",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DeckEmptyLibraryView(onBack: () -> Unit) {
    val isDark = isDarkAppearance()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(if (isDark) Ink800 else Color(0xFFF3F1EA)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.FormatQuote,
                contentDescription = null,
                tint = Primary600,
                modifier = Modifier.size(30.dp)
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "句子本为空",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "请先在播客单集逐字稿中收藏一些句子，再进入卡片复习模式。",
            fontSize = 13.sp,
            lineHeight = 22.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(18.dp))
        Button(
            onClick = onBack,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Primary600, contentColor = Color.White),
            contentPadding = PaddingValues(horizontal = 28.dp, vertical = 12.dp)
        ) {
            Text("返回句子本", fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun SrsDueEmptyView(
    onSwitchSequential: () -> Unit,
    onBack: () -> Unit
) {
    val isDark = isDarkAppearance()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(if (isDark) Ink800 else Color(0xFFF3F1EA)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = Primary500,
                modifier = Modifier.size(32.dp)
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "今日句子复习已完成",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "没有到期的句子。去播客里收藏新句子，或切回顺序刷自由浏览。",
            fontSize = 13.sp,
            lineHeight = 22.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(
            onClick = onBack,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Primary600, contentColor = Color.White),
            contentPadding = PaddingValues(horizontal = 28.dp, vertical = 12.dp)
        ) {
            Text("返回句子本", fontWeight = FontWeight.SemiBold)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "切回顺序刷自由浏览",
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = if (isDark) Primary400 else Primary600,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onSwitchSequential)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun DeckSummaryView(
    summary: SentenceDeckSummary,
    onRetryForgotten: () -> Unit,
    onContinueBrowsing: () -> Unit,
    onBack: () -> Unit
) {
    val isDark = isDarkAppearance()
    val subText = when {
        summary.isRetry -> "忘记的句子已重测完毕。"
        summary.mode == SentenceDeckMode.SRS -> "到期队列已清空，下次复习时间已按遗忘曲线排期。"
        else -> "已刷完一轮 ${summary.totalCount} 张，翻面打卡的句子已按遗忘曲线排期。"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(88.dp)
                .clip(CircleShape)
                .background(Primary500.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.EmojiEvents,
                contentDescription = null,
                tint = Primary500,
                modifier = Modifier.size(44.dp)
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = if (summary.isRetry) "忘记的句子重测完毕" else "本轮刷句复习完成",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subText,
            fontSize = 13.sp,
            lineHeight = 22.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))

        // 2×2 彩色四宫格统计
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SummaryStatCell("忘记", summary.forgot, DeckRateRed, Modifier.weight(1f))
                SummaryStatCell("模糊", summary.hard, DeckRateAmber, Modifier.weight(1f))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SummaryStatCell("认识", summary.good, Primary500, Modifier.weight(1f))
                SummaryStatCell("简单", summary.easy, DeckRateBlue, Modifier.weight(1f))
            }
        }

        if (summary.skipped > 0) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "另有 ${summary.skipped} 张跳过未评分，保持到期",
                fontSize = 11.5.sp,
                color = Ink400
            )
        }

        Spacer(modifier = Modifier.height(20.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = onRetryForgotten,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Primary600, contentColor = Color.White),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                modifier = Modifier.weight(1.2f)
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = "再来一轮（${summary.forgot}）",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
            if (summary.mode != SentenceDeckMode.SRS) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isDark) Ink800 else Color(0xFFF3F1EA),
                    modifier = Modifier
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onContinueBrowsing)
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "继续刷",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isDark) Ink800 else Color(0xFFF3F1EA),
                modifier = Modifier
                    .height(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onBack)
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "返回句子本",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryStatCell(
    label: String,
    count: Int,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.10f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = count.toString(),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = accent.copy(alpha = 0.72f)
            )
        }
    }
}

@Composable
private fun DeckHelpDialog(onDismiss: () -> Unit) {
    val isDark = isDarkAppearance()
    val primary = if (isDark) Primary400 else Primary600
    val iconBg = if (isDark) Primary900.copy(alpha = 0.5f) else Primary50

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "手势操作指南",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                DeckHelpRow(
                    icon = Icons.Filled.HelpOutline,
                    iconBg = iconBg,
                    iconTint = primary,
                    strong = "点击卡片空白处",
                    detail = "：翻转卡片查看译文与笔记"
                )
                DeckHelpRow(
                    icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    iconBg = iconBg,
                    iconTint = primary,
                    strong = "左滑卡片",
                    detail = "：切换到下一句"
                )
                DeckHelpRow(
                    icon = Icons.AutoMirrored.Filled.VolumeUp,
                    iconBg = iconBg,
                    iconTint = Ink500,
                    strong = "右滑卡片",
                    detail = "：重听原声音频"
                )
                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Primary600, contentColor = Color.White),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                ) {
                    Text("知道了", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun DeckHelpRow(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    strong: String,
    detail: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
        }
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)) {
                    append(strong)
                }
                append(detail)
            },
            fontSize = 13.sp,
            lineHeight = 20.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
    }
}
