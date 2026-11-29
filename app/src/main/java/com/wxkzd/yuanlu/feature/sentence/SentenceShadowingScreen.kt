package com.wxkzd.yuanlu.feature.sentence

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wxkzd.yuanlu.domain.model.EvalPhase
import com.wxkzd.yuanlu.feature.player.Ink200
import com.wxkzd.yuanlu.feature.player.Ink400
import com.wxkzd.yuanlu.feature.player.Ink700
import com.wxkzd.yuanlu.feature.player.Primary400
import com.wxkzd.yuanlu.feature.player.Primary600
import com.wxkzd.yuanlu.feature.player.isDarkAppearance
import com.wxkzd.yuanlu.feature.vocabulary.VocabularySheet
import com.wxkzd.yuanlu.feature.voice.SpeechEvalCard
import com.wxkzd.yuanlu.ui.components.EmptyBox
import com.wxkzd.yuanlu.ui.components.ErrorBox
import com.wxkzd.yuanlu.ui.components.LoadingBox
import com.wxkzd.yuanlu.ui.components.PremiumModalDialog
import kotlinx.coroutines.flow.StateFlow

@Composable
fun SentenceShadowingRoute(
    sentenceId: Int? = null,
    subtitleId: Int? = null,
    onBack: () -> Unit,
    onOpenSubscription: () -> Unit = {},
    viewModel: SentenceShadowingViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val wordSheet by viewModel.wordSheet.collectAsStateWithLifecycle()
    val toast by viewModel.toast.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshQuotaOnResume()
    }

    LaunchedEffect(sentenceId, subtitleId) {
        viewModel.load(initialSentenceId = sentenceId, initialSubtitleId = subtitleId)
    }
    LaunchedEffect(toast) {
        toast?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.consumeToast()
        }
    }
    DisposableEffect(Unit) {
        onDispose { viewModel.stopPlayback() }
    }

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.startRecording()
        else Toast.makeText(context, "无法访问麦克风，请检查权限设置", Toast.LENGTH_SHORT).show()
    }

    fun requestMicThenRecord() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) viewModel.startRecording()
        else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    SentenceShadowingScreen(
        state = state,
        highlightPositionMs = viewModel.highlightPositionMs,
        savedWords = viewModel.savedWords,
        onBack = onBack,
        onRetryLoad = { viewModel.load(sentenceId, subtitleId, force = true) },
        onPrev = viewModel::prevSentence,
        onNextOrFinish = {
            if (viewModel.nextSentence()) onBack()
        },
        onToggleRecording = {
            if (state.evalState.phase == EvalPhase.RECORDING) viewModel.stopAndEvaluate()
            else if (state.quotaLocked) viewModel.openPremiumModal("review_eval_quota")
            else requestMicThenRecord()
        },
        onQuotaLockedClick = { viewModel.openPremiumModal("review_eval_quota") },
        onAiReading = viewModel::toggleAiReading,
        onPlayOriginal = viewModel::playOriginal,
        onToggleBookmark = viewModel::toggleBookmark,
        onToggleLoop = viewModel::toggleLoop,
        onPlayUserAudio = viewModel::playUserAudio,
        onRetryRecording = viewModel::retryRecording,
        onSelectWord = viewModel::selectWord,
        onPlayDictVoice = viewModel::playDictVoice,
        onPlayWordOriginal = viewModel::playWordOriginal,
        onPlayWordMe = viewModel::playWordMe,
        onWordClick = viewModel::onWordClick
    )

    wordSheet?.let { sheet ->
        VocabularySheet(
            sheet = sheet,
            episodeTitle = state.evalState.episodeTitle,
            onSave = viewModel::saveCurrentWord,
            onClose = viewModel::closeWordSheet
        )
    }

    state.premiumModalSource?.let { source ->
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

/**
 * 句子本「影子跟读」页面（严格复刻微信小程序 pages/review/shadowing）：
 * - 顶栏：返回 + 居中「影子跟读」；
 * - 进度区：「AI 影子跟读评测 (current/total)」 + 全宽圆角绿色进度条；
 * - 中央评测卡：顶部 5 圆钮（AI朗读 / 原声播放 / 慢速播放 / 收藏书签 / 单句循环）+ 衬线粗体英文 + 内联译文开关 + 录音评测；
 * - 底栏：左「< 上一句」胶囊 + 右「下一句 >」胶囊（末句切换为实心绿色「完成跟读」按钮）。
 */
@Composable
internal fun SentenceShadowingScreen(
    state: SentenceShadowingUiState,
    highlightPositionMs: StateFlow<Long?>? = null,
    savedWords: StateFlow<Set<String>?>? = null,
    onBack: () -> Unit,
    onRetryLoad: () -> Unit,
    onPrev: () -> Unit,
    onNextOrFinish: () -> Unit,
    onToggleRecording: () -> Unit,
    onQuotaLockedClick: () -> Unit = {},
    onAiReading: () -> Unit,
    onPlayOriginal: (Float) -> Unit,
    onToggleBookmark: () -> Unit,
    onToggleLoop: () -> Unit,
    onPlayUserAudio: () -> Unit,
    onRetryRecording: () -> Unit,
    onSelectWord: (Int?) -> Unit,
    onPlayDictVoice: (String, Boolean) -> Unit,
    onPlayWordOriginal: (String) -> Unit,
    onPlayWordMe: (Int) -> Unit,
    onWordClick: (String, Double) -> Unit
) {
    val isDark = isDarkAppearance()
    val primary = if (isDark) Primary400 else Primary600

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // 顶栏：返回 | 影子跟读
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "返回",
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(
                text = "影子跟读",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(48.dp))
        }

        when {
            state.isLoading -> LoadingBox()
            state.error != null -> ErrorBox(message = state.error, onRetry = onRetryLoad)
            state.sentences.isEmpty() -> EmptyBox("句子本为空，请先收藏一些句子再来进行影子跟读。")
            else -> {
                // 标题 + 进度条（AI 影子跟读评测 (1/2)）
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "AI 影子跟读评测 (${state.index + 1}/${state.total})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    LinearProgressIndicator(
                        progress = { state.progress },
                        color = primary,
                        trackColor = if (isDark) Ink700 else Ink200.copy(alpha = 0.6f),
                        strokeCap = StrokeCap.Round,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }

                // 评测卡主区域
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    if (state.isSentenceLoading) {
                        LoadingBox()
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            SpeechEvalCard(
                                state = state.evalState,
                                onToggleRecording = onToggleRecording,
                                onAiReading = onAiReading,
                                onPlayOriginal = onPlayOriginal,
                                onPlayUserAudio = onPlayUserAudio,
                                onRetryRecording = onRetryRecording,
                                onSelectWord = onSelectWord,
                                onPlayDictVoice = onPlayDictVoice,
                                onPlayWordOriginal = onPlayWordOriginal,
                                onPlayWordMe = onPlayWordMe,
                                highlightPositionMs = highlightPositionMs,
                                savedWords = savedWords,
                                onWordClick = onWordClick,
                                isBookmarked = state.isBookmarked,
                                onToggleBookmark = onToggleBookmark,
                                isLooping = state.isLooping,
                                onToggleLoop = onToggleLoop,
                                useSerifFont = true,
                                isQuotaExhausted = state.quotaLocked,
                                onQuotaLockedClick = onQuotaLockedClick
                            )
                        }
                    }
                }

                // 底部导航：左「< 上一句」 | 右「下一句 >」或「完成跟读」
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val prevEnabled = state.index > 0 && state.evalState.phase != EvalPhase.EVALUATING
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.Transparent,
                        border = BorderStroke(
                            1.dp,
                            if (prevEnabled) (if (isDark) Ink700 else Ink200)
                            else (if (isDark) Ink700.copy(alpha = 0.4f) else Ink200.copy(alpha = 0.55f))
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .let { if (prevEnabled) it.clickable(onClick = onPrev) else it }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = null,
                                tint = if (prevEnabled) primary else Ink400,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "上一句",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (prevEnabled) primary else Ink400
                            )
                        }
                    }

                    if (state.isLast) {
                        Button(
                            onClick = onNextOrFinish,
                            enabled = state.evalState.phase != EvalPhase.EVALUATING,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(containerColor = Primary600, contentColor = Color.White),
                            modifier = Modifier.height(42.dp)
                        ) {
                            Text(
                                text = "完成跟读",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp)
                            )
                        }
                    } else {
                        val nextEnabled = state.evalState.phase != EvalPhase.EVALUATING
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color.Transparent,
                            border = BorderStroke(1.dp, if (isDark) Ink700 else Ink200),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .let { if (nextEnabled) it.clickable(onClick = onNextOrFinish) else it }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "下一句",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = primary
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
