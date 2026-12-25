package com.wxkzd.yuanlu.feature.player

import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.wxkzd.yuanlu.core.auth.Permissions
import com.wxkzd.yuanlu.core.media.EpisodeDownloadManager
import com.wxkzd.yuanlu.core.media.EpisodeDownloadState
import com.wxkzd.yuanlu.domain.model.Comment
import com.wxkzd.yuanlu.domain.model.DeepDiveSentenceSource
import com.wxkzd.yuanlu.domain.model.Episode
import com.wxkzd.yuanlu.domain.model.Subtitle
import com.wxkzd.yuanlu.domain.model.TranscriptPdfFile
import com.wxkzd.yuanlu.feature.vocabulary.VocabularySheet
import java.io.File
import com.wxkzd.yuanlu.ui.components.BookmarkBorderIcon
import com.wxkzd.yuanlu.ui.components.BookmarkIcon
import com.wxkzd.yuanlu.ui.components.CoverImage
import com.wxkzd.yuanlu.ui.components.DescriptionIcon
import com.wxkzd.yuanlu.ui.components.DownloadIcon
import com.wxkzd.yuanlu.ui.components.EmptyBox
import com.wxkzd.yuanlu.ui.components.ErrorBox
import com.wxkzd.yuanlu.ui.components.HeadsetIcon
import com.wxkzd.yuanlu.ui.components.LanguagesIcon
import com.wxkzd.yuanlu.ui.components.LoadingBox
import com.wxkzd.yuanlu.ui.components.MicIcon
import com.wxkzd.yuanlu.ui.components.PremiumModalDialog
import com.wxkzd.yuanlu.ui.components.ScheduleIcon
import com.wxkzd.yuanlu.ui.components.TvIcon
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

// ---------- 远路 Web 端色板（globals.css）已抽至 PlayerPalette.kt，播放器相关页面共用 ----------

// ---------- 深浅色适配：详情页中性色按外观设置取值（修复深色模式仍为浅色底/浅色字的问题） ----------
// 浅色沿用 Web 暖纸 ink 阶梯；深色取反阶梯（背景 ink-950、分隔 ink-800、文字 ink-50/300/400）。

@Composable
private fun pageBg(): Color = if (isDarkAppearance()) Ink950 else Ink50

@Composable
private fun dividerColor(): Color = if (isDarkAppearance()) Ink800 else Ink100

@Composable
private fun softLine(): Color = if (isDarkAppearance()) Ink700 else Ink200

@Composable
private fun hintColor(): Color = if (isDarkAppearance()) Ink500 else Ink400

@Composable
private fun subTextColor(): Color = if (isDarkAppearance()) Ink400 else Ink500

@Composable
private fun bodyTextColor(): Color = if (isDarkAppearance()) Ink300 else Ink600

@Composable
private fun strongTextColor(): Color = if (isDarkAppearance()) Ink300 else Ink700

@Composable
private fun titleTextColor(): Color = if (isDarkAppearance()) Ink50 else Ink900

@Composable
private fun brandPrimary(): Color = if (isDarkAppearance()) Primary400 else Primary600

@Composable
private fun transcriptSheetBg(): Color = if (isDarkAppearance()) Ink900 else Color.White


@Composable
fun PlayerRoute(
    episodeid: String,
    onBack: () -> Unit,
    onLogin: () -> Unit,
    onOpenPodcast: (String) -> Unit,
    onOpenEpisode: (String) -> Unit,
    onOpenSpeechEval: (String) -> Unit,
    onOpenSubscription: () -> Unit = {},
    viewModel: PlayerViewModel = hiltViewModel()
) {
    LaunchedEffect(episodeid) {
        viewModel.load(episodeid)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshSubscriptionOnResume()
    }
    PlayerScreen(
        onBack = onBack,
        onLogin = onLogin,
        onOpenPodcast = onOpenPodcast,
        onOpenEpisode = onOpenEpisode,
        onOpenSpeechEval = onOpenSpeechEval,
        onOpenSubscription = onOpenSubscription,
        viewModel = viewModel
    )
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    onBack: () -> Unit,
    onLogin: () -> Unit,
    onOpenPodcast: (String) -> Unit,
    onOpenEpisode: (String) -> Unit,
    onOpenSpeechEval: (String) -> Unit,
    onOpenSubscription: () -> Unit = {},
    viewModel: PlayerViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val playerState by viewModel.playerState.collectAsStateWithLifecycle()
    val subtitles by viewModel.subtitles.collectAsStateWithLifecycle()
    val activeSubtitleIndex by viewModel.activeSubtitleIndex.collectAsStateWithLifecycle()
    val toast by viewModel.toast.collectAsStateWithLifecycle()
    val pendingPdfExport by viewModel.pendingPdfExport.collectAsStateWithLifecycle()
    val wordSheet by viewModel.wordSheet.collectAsStateWithLifecycle()
    val deepDiveAudio by viewModel.deepDiveAudio.collectAsStateWithLifecycle()
    val context = LocalContext.current

    DisposableEffect(Unit) {
        onDispose { viewModel.stopDeepDiveAudio() }
    }

    var pdfToSave by remember { mutableStateOf<TranscriptPdfFile?>(null) }
    var commentToDelete by remember { mutableStateOf<Comment?>(null) }
    var commentToReport by remember { mutableStateOf<Comment?>(null) }
    var showRemoveDownloadDialog by remember { mutableStateOf(false) }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val file = pdfToSave
        pdfToSave = null
        if (uri == null || file == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(file.bytes)
                out.flush()
            } ?: error("无法打开目标文件")
        }.onSuccess {
            Toast.makeText(context, "文稿 PDF 已导出", Toast.LENGTH_SHORT).show()
        }.onFailure { err ->
            Toast.makeText(context, "导出失败：${err.message ?: "写入异常"}", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(pendingPdfExport) {
        val pending = pendingPdfExport ?: return@LaunchedEffect
        viewModel.consumePendingPdfExport()
        val safeName = pending.file.fileName.replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .ifBlank { "transcript.pdf" }
        when (pending.mode) {
            PdfExportMode.SAVE -> {
                pdfToSave = pending.file
                savePdfLauncher.launch(safeName)
            }
            PdfExportMode.OPEN -> {
                runCatching {
                    val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
                    val target = File(exportDir, safeName)
                    target.writeBytes(pending.file.bytes)
                    val uri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        target
                    )
                    val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, "application/pdf")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    try {
                        context.startActivity(viewIntent)
                    } catch (_: ActivityNotFoundException) {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "application/pdf"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "打开或分享文稿 PDF"))
                    }
                }.onFailure { err ->
                    Toast.makeText(context, "打开 PDF 失败：${err.message ?: "请尝试导出到本地"}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    LaunchedEffect(toast) {
        toast?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.consumeToast()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(pageBg())
            .statusBarsPadding()
    ) {
        when {
            uiState.isLoading -> LoadingBox()
            uiState.error != null -> ErrorBox(message = uiState.error!!, onRetry = viewModel::retry)
            uiState.episode == null -> EmptyBox("未找到该剧集")
            else -> {
                val episode = uiState.episode!!
                val isPlayingThis =
                    playerState.currentEpisode?.episodeid == episode.episodeid && playerState.isPlaying

                EpisodeDetailContent(
                    state = uiState,
                    episode = episode,
                    isPlayingThis = isPlayingThis,
                    hasOfflineAudio = uiState.downloadState is EpisodeDownloadState.Downloaded,
                    onBack = onBack,
                    onLogin = onLogin,
                    onOpenPodcast = onOpenPodcast,
                    onOpenEpisode = onOpenEpisode,
                    onOpenSpeechEval = onOpenSpeechEval,
                    onTogglePlayback = viewModel::togglePlayback,
                    onStartListening = viewModel::startIntensiveListening,
                    onDownloadAudio = viewModel::downloadAudio,
                    onRequestRemoveDownload = { showRemoveDownloadDialog = true },
                    onOpenTranscript = viewModel::openTranscriptEntry,
                    onDeepDiveHeaderClick = viewModel::onDeepDiveHeaderClick,
                    onCollapseDeepDive = viewModel::onCollapseDeepDive,
                    onDeepDiveChipClick = viewModel::onDeepDiveChipClick,
                    onPickDeepDiveQuizOption = viewModel::pickDeepDiveQuizOption,
                    onRetryDeepDive = viewModel::loadDeepDive,
                    deepDiveAudio = deepDiveAudio,
                    onPronounceDeepDiveWord = viewModel::onPronounceDeepDiveWord,
                    onLookupDeepDiveWord = viewModel::onDeepDiveWordLookup,
                    onPlayDeepDiveSentence = viewModel::onPlayDeepDiveSentence,
                    onToggleDeepDiveSentenceBookmark = viewModel::onToggleDeepDiveSentenceBookmark,
                    onTranslateTitle = viewModel::translateTitle,
                    onTranslateDescription = viewModel::translateDescription,
                    onSubmitComment = viewModel::submitComment,
                    onToggleLike = viewModel::toggleCommentLike,
                    onRequestDeleteComment = { commentToDelete = it },
                    onRequestReportComment = { commentToReport = it },
                    onToggleFavorite = viewModel::toggleFavorite,
                    onAddRelatedToQueue = viewModel::addRelatedToQueue,
                    onOpenPremiumModal = viewModel::openPremiumModal
                )
            }
        }
    }

    // ---- 在线双语字幕弹层 ----
    if (uiState.isTranscriptOpen && uiState.episode != null) {
        ModalBottomSheet(
            onDismissRequest = { viewModel.setTranscriptOpen(false) },
            containerColor = transcriptSheetBg()
        ) {
            TranscriptSheet(
                subtitles = subtitles,
                activeIndex = activeSubtitleIndex,
                audioUnavailable = uiState.audioUrl.isNullOrBlank() &&
                    uiState.downloadState !is EpisodeDownloadState.Downloaded,
                isGuest = !uiState.isLoggedIn,
                onLogin = onLogin,
                onSubtitleClick = viewModel::seekToSubtitle,
                onClose = { viewModel.setTranscriptOpen(false) }
            )
        }
    }

    // ---- 免费用户文稿版式预览弹窗（1:1 复刻小程序居中弹窗 + 会员拦截卡） ----
    if (uiState.isTranscriptPreviewOpen && uiState.episode != null) {
        Dialog(
            onDismissRequest = { viewModel.setTranscriptPreviewOpen(false) },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                TranscriptPreviewSheet(
                    episode = uiState.episode!!,
                    preview = uiState.transcriptPreview,
                    isLoading = uiState.isTranscriptPreviewLoading,
                    error = uiState.transcriptPreviewError,
                    onRetry = viewModel::openTranscriptPreview,
                    onSubscribe = onOpenSubscription,
                    onViewOnlineSubtitles = { viewModel.setTranscriptOpen(true) },
                    onClose = { viewModel.setTranscriptPreviewOpen(false) }
                )
            }
        }
    }

    // ---- 剧集侧会员触墙弹窗（AI 精讲 / 音频下载 / 专享剧集 / 词句配额） ----
    uiState.premiumModalSource?.let { source ->
        PremiumModalDialog(
            source = source,
            onDismiss = viewModel::dismissPremiumModal,
            onSubscribe = onOpenSubscription
        )
    }

    // ---- AI 精讲查词弹窗（收藏成功后全局自动关闭） ----
    wordSheet?.let { sheet ->
        VocabularySheet(
            sheet = sheet,
            episodeTitle = uiState.episode?.title,
            onSave = viewModel::onSaveWordFromSheet,
            onClose = viewModel::onCloseWordSheet
        )
    }

    // ---- 会员文稿 PDF 导出/打开弹层 ----
    if (uiState.isTranscriptMemberSheetOpen && uiState.episode != null) {
        ModalBottomSheet(
            onDismissRequest = { viewModel.setTranscriptMemberSheetOpen(false) },
            containerColor = transcriptSheetBg()
        ) {
            TranscriptMemberSheet(
                isExportingPdf = uiState.isExportingPdf,
                onOpenPdf = { viewModel.exportTranscriptPdf(PdfExportMode.OPEN) },
                onSavePdf = { viewModel.exportTranscriptPdf(PdfExportMode.SAVE) },
                onViewOnlineSubtitles = { viewModel.setTranscriptOpen(true) },
                onClose = { viewModel.setTranscriptMemberSheetOpen(false) }
            )
        }
    }

    // ---- 移除本集离线音频确认弹窗 ----
    if (showRemoveDownloadDialog) {
        val sizeText = (uiState.downloadState as? EpisodeDownloadState.Downloaded)?.let {
            EpisodeDownloadManager.formatCacheSize(it.sizeBytes, 1)
        } ?: ""
        AlertDialog(
            onDismissRequest = { showRemoveDownloadDialog = false },
            title = { Text("管理离线音频") },
            text = {
                Text(
                    if (sizeText.isNotEmpty()) "本集已离线缓存（$sizeText），断网时也可直接收听。是否移除本地缓存？"
                    else "本集已离线缓存，是否移除本地缓存？"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRemoveDownloadDialog = false
                        viewModel.removeDownloadedAudio()
                    }
                ) {
                    Text("移除缓存", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRemoveDownloadDialog = false }) { Text("保留") }
            }
        )
    }

    // ---- 删除评论确认弹窗 ----
    commentToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { commentToDelete = null },
            title = { Text("删除评论") },
            text = { Text("确定要删除这条评论吗？删除后将无法恢复。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        commentToDelete = null
                        viewModel.deleteComment(target.commentid)
                    }
                ) {
                    Text("删除", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { commentToDelete = null }) { Text("取消") }
            }
        )
    }

    // ---- 举报评论确认弹窗 ----
    commentToReport?.let { target ->
        AlertDialog(
            onDismissRequest = { commentToReport = null },
            title = { Text("举报评论") },
            text = { Text("确定要举报该评论吗？管理员将尽快核实处理。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        commentToReport = null
                        viewModel.reportComment(target)
                    }
                ) {
                    Text("确认举报", color = brandPrimary(), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { commentToReport = null }) { Text("取消") }
            }
        )
    }
}

/**
 * 剧集详情页（对齐 Web 端 episode/[id] 移动端布局）：
 * Hero 封面（角标+播放键）→ 元信息/标题（翻译）/播客链接 → 开始精听/语音评测 +
 * 音频/文稿/收藏/分享 → 节目介绍（翻译+显示全部）→ 互动讨论 → 相关剧集/查看更多。
 */
@Composable
private fun EpisodeDetailContent(
    state: EpisodeDetailUiState,
    episode: Episode,
    isPlayingThis: Boolean,
    hasOfflineAudio: Boolean,
    onBack: () -> Unit,
    onLogin: () -> Unit,
    onOpenPodcast: (String) -> Unit,
    onOpenEpisode: (String) -> Unit,
    onOpenSpeechEval: (String) -> Unit,
    onTogglePlayback: () -> Unit,
    onStartListening: () -> Unit,
    onDownloadAudio: () -> Unit,
    onRequestRemoveDownload: () -> Unit,
    onOpenTranscript: () -> Unit,
    onDeepDiveHeaderClick: () -> Unit,
    onCollapseDeepDive: () -> Unit,
    onDeepDiveChipClick: (String) -> Unit,
    onPickDeepDiveQuizOption: (Int, Int) -> Unit,
    onRetryDeepDive: () -> Unit,
    deepDiveAudio: DeepDiveAudioState?,
    onPronounceDeepDiveWord: (key: String, word: String, accent: String) -> Unit,
    onLookupDeepDiveWord: (word: String, contextEn: String, contextCn: String, timestampSec: Double, requireDefinition: Boolean) -> Unit,
    onPlayDeepDiveSentence: (key: String, source: DeepDiveSentenceSource) -> Unit,
    onToggleDeepDiveSentenceBookmark: (text: String, translation: String?, source: DeepDiveSentenceSource) -> Unit,
    onTranslateTitle: () -> Unit,
    onTranslateDescription: () -> Unit,
    onSubmitComment: (String, Int?) -> Unit,
    onToggleLike: (Int) -> Unit,
    onRequestDeleteComment: (Comment) -> Unit,
    onRequestReportComment: (Comment) -> Unit,
    onToggleFavorite: () -> Unit,
    onAddRelatedToQueue: (Episode) -> Unit,
    onOpenPremiumModal: (String) -> Unit
) {
    val context = LocalContext.current
    val isLocked = Permissions.isExclusiveLockedForUser(episode.isExclusive, state.isLoggedIn, state.userRole)
    val isMember = Permissions.isMember(state.userRole)
    val audioUnavailable = !hasOfflineAudio && state.audioUrl.isNullOrBlank()

    fun handlePlayTap(listen: Boolean) {
        when {
            hasOfflineAudio -> if (listen) onStartListening() else onTogglePlayback()
            episode.isExclusive && !state.isLoggedIn -> onLogin()
            isLocked -> onOpenPremiumModal("exclusive_play")
            audioUnavailable -> Toast.makeText(context, "音频暂不可用，请稍后重试", Toast.LENGTH_SHORT).show()
            else -> if (listen) onStartListening() else onTogglePlayback()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 32.dp)
    ) {
        // ---- 顶部导航 ----
        item(key = "topbar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = strongTextColor())
                }
                Text(
                    text = "剧集详情",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = titleTextColor(),
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(48.dp))
            }
        }

        // ---- Hero：16:9 封面 + 角标 + 播放键 ----
        item(key = "hero") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.dp, dividerColor(), RoundedCornerShape(16.dp))
                    .clickable { handlePlayTap(listen = false) }
            ) {
                CoverImage(
                    url = episode.coverUrl,
                    contentDescription = episode.title,
                    modifier = Modifier.fillMaxSize(),
                    cornerRadius = 16.dp,
                    fallbackUrl = episode.coverFallbackUrl
                )
                // 左上：PRO + 播放数
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (episode.isExclusive) ProBadge()
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .background(Color(0xCC14141E), RoundedCornerShape(4.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = HeadsetIcon,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.8f),
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = String.format(Locale.US, "%,d", episode.playCount),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }
                // 右上：难度
                episode.difficulty?.takeIf { it.isNotBlank() }?.let { level ->
                    Text(
                        text = level,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = difficultyColor(level),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp)
                            .background(Color(0xF2FFFFFF), RoundedCornerShape(4.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                // 右下：56dp 圆形播放键
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(12.dp)
                        .size(56.dp)
                        .background(brandPrimary(), CircleShape)
                        .clickable { handlePlayTap(listen = false) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when {
                            isPlayingThis -> Icons.Filled.Pause
                            isLocked -> Icons.Filled.Lock
                            else -> Icons.Filled.PlayArrow
                        },
                        contentDescription = if (isPlayingThis) "暂停" else "播放",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }

        // ---- 元信息：标签 / 日期 / 时长 ----
        item(key = "meta") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                episode.tags.firstOrNull()?.let { tag ->
                    Text(
                        text = tag.name.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = brandPrimary(),
                        modifier = Modifier
                            .background(brandPrimary().copy(alpha = 0.05f), RoundedCornerShape(50))
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.DateRange, contentDescription = null, tint = subTextColor(), modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = episode.publishAt?.let { formatChineseDate(it) } ?: "未知日期",
                        style = MaterialTheme.typography.bodySmall,
                        color = subTextColor()
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(ScheduleIcon, contentDescription = null, tint = subTextColor(), modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${episode.duration / 60}分钟",
                        style = MaterialTheme.typography.bodySmall,
                        color = subTextColor()
                    )
                }
            }
        }

        // ---- 标题 + 翻译 ----
        item(key = "title") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = episode.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = titleTextColor()
                    )
                    state.translatedTitle?.let { translated ->
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = translated,
                            style = MaterialTheme.typography.titleSmall,
                            color = bodyTextColor()
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                TranslateButton(
                    busy = state.isTranslatingTitle,
                    active = state.translatedTitle != null,
                    // 游客点翻译直接引导登录（对齐 Web 未登录弹登录框）
                    onClick = { if (!state.isLoggedIn) onLogin() else onTranslateTitle() }
                )
            }
        }

        // ---- 所属播客 ----
        item(key = "podcast_link") {
            episode.podcastid?.let { podcastid ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .padding(start = 16.dp, top = 10.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onOpenPodcast(podcastid) }
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                ) {
                    Icon(TvIcon, contentDescription = null, tint = brandPrimary(), modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = episode.podcastTitle ?: "远路英语",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = brandPrimary()
                    )
                }
            }
        }

        // ---- 操作区：开始精听 / 语音评测 + 音频 / 文稿 / 收藏 / 分享 ----
        item(key = "actions") {
            ActionSection(
                isPlayingThis = isPlayingThis,
                isLocked = isLocked,
                downloadState = state.downloadState,
                isFavorited = state.isFavorited,
                isFavoriteBusy = state.isFavoriteBusy,
                onListening = { handlePlayTap(listen = true) },
                onPractice = {
                    when {
                        !state.isLoggedIn -> onLogin()
                        isLocked -> onOpenPremiumModal("exclusive_play")
                        else -> onOpenSpeechEval(episode.episodeid)
                    }
                },
                onDownloadAudio = {
                    when (state.downloadState) {
                        is EpisodeDownloadState.Downloaded -> onRequestRemoveDownload()
                        is EpisodeDownloadState.Downloading -> Toast.makeText(context, "正在下载离线音频...", Toast.LENGTH_SHORT).show()
                        else -> when {
                            !state.isLoggedIn -> {
                                Toast.makeText(context, "音频下载仅对会员开放，请先登录", Toast.LENGTH_SHORT).show()
                                onLogin()
                            }
                            !isMember -> onOpenPremiumModal("episode_audio_download")
                            else -> onDownloadAudio()
                        }
                    }
                },
                onTranscript = {
                    if (!state.isLoggedIn) {
                        Toast.makeText(context, "请先登录后查看文稿", Toast.LENGTH_SHORT).show()
                        onLogin()
                    } else {
                        onOpenTranscript()
                    }
                },
                onFavorite = {
                    if (!state.isLoggedIn) {
                        Toast.makeText(context, "请先登录后收藏", Toast.LENGTH_SHORT).show()
                    } else {
                        onToggleFavorite()
                    }
                },
                onShare = {
                    val shareUrl = "https://www.wxkzd.com/episode/${episode.episodeid}"
                    val text = "剧集「${episode.title}」- ${episode.podcastTitle ?: "远路英语"}\n$shareUrl"
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, episode.title)
                        putExtra(Intent.EXTRA_TEXT, text)
                    }
                    runCatching {
                        context.startActivity(Intent.createChooser(sendIntent, "分享剧集"))
                    }.onFailure {
                        Toast.makeText(context, "未找到可用的分享应用", Toast.LENGTH_SHORT).show()
                    }
                }
            )
        }

        // ---- AI 精讲本集（PRO 专属，探测缓存→按需生成→四分类过滤与测验） ----
        item(key = "ai_deep_dive") {
            AiDeepDiveSection(
                isLoggedIn = state.isLoggedIn,
                isMember = isMember,
                content = state.deepDiveContent,
                isOpen = state.isDeepDiveOpen,
                isLoading = state.isDeepDiveLoading,
                isGenerating = state.isDeepDiveGenerating,
                error = state.deepDiveError,
                activeFilter = state.deepDiveFilter,
                quizAnswers = state.deepDiveQuizAnswers,
                savedWords = state.deepDiveSavedWords,
                savedSubtitleIds = state.deepDiveSavedSubtitleIds,
                savedRanges = state.deepDiveSavedRanges,
                pendingSentenceKeys = state.deepDivePendingSentenceKeys,
                activeAudio = deepDiveAudio,
                onHeaderClick = {
                    if (!state.isLoggedIn) onLogin()
                    onDeepDiveHeaderClick()
                },
                onCollapse = onCollapseDeepDive,
                onChipClick = { key ->
                    if (!state.isLoggedIn) onLogin()
                    onDeepDiveChipClick(key)
                },
                onPickQuizOption = onPickDeepDiveQuizOption,
                onRetry = onRetryDeepDive,
                onPronounceWord = onPronounceDeepDiveWord,
                onLookupWord = onLookupDeepDiveWord,
                onPlaySentence = onPlayDeepDiveSentence,
                onToggleSentenceBookmark = onToggleDeepDiveSentenceBookmark
            )
        }

        // ---- 节目介绍（翻译 + 显示全部/收起） ----
        item(key = "show_notes") {
            ShowNotesSection(
                description = episode.description,
                translated = state.translatedDesc,
                isTranslating = state.isTranslatingDesc,
                onTranslate = { if (!state.isLoggedIn) onLogin() else onTranslateDescription() }
            )
        }

        // ---- 互动讨论 ----
        item(key = "comments_header") {
            Text(
                text = "互动讨论",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = titleTextColor(),
                modifier = Modifier.padding(start = 16.dp, top = 32.dp, bottom = 8.dp)
            )
        }
        item(key = "comment_form") {
            if (state.isLoggedIn) {
                CommentForm(
                    isSubmitting = state.isSubmittingComment,
                    onSubmit = { onSubmitComment(it, null) }
                )
            } else {
                LoginPromptBox(onLogin = onLogin)
            }
        }
        item(key = "comments_list") {
            CommentsList(
                comments = state.comments,
                isLoading = state.isLoadingComments,
                currentUserId = state.currentUserId,
                isAdmin = Permissions.isAdmin(state.userRole),
                onToggleLike = onToggleLike,
                onReply = { content, parentId -> onSubmitComment(content, parentId) },
                onDelete = onRequestDeleteComment,
                onReport = onRequestReportComment
            )
        }

        // ---- 相关剧集 + 查看更多 ----
        if (state.relatedEpisodes.isNotEmpty()) {
            item(key = "related_header") {
                Text(
                    text = "相关剧集",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = titleTextColor(),
                    modifier = Modifier.padding(start = 16.dp, top = 32.dp, bottom = 8.dp)
                )
            }
            itemsIndexed(state.relatedEpisodes, key = { _, ep -> "related_${ep.episodeid}" }) { index, ep ->
                RelatedEpisodeRow(
                    episode = ep,
                    index = index,
                    podcastTitle = episode.podcastTitle,
                    onClick = { onOpenEpisode(ep.episodeid) },
                    onAdd = { onAddRelatedToQueue(ep) }
                )
            }
            item(key = "related_more") {
                val podcastid = episode.podcastid
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(brandPrimary().copy(alpha = 0.05f))
                        .border(1.dp, brandPrimary().copy(alpha = 0.1f), RoundedCornerShape(12.dp))
                        .clickable { podcastid?.let(onOpenPodcast) }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "查看更多内容",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = brandPrimary(),
                        letterSpacing = 2.sp
                    )
                }
            }
        }
    }
}

/** 翻译按钮：Languages 图标 / 加载中转圈；已有译文时高亮 */
@Composable
private fun TranslateButton(busy: Boolean, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (active) brandPrimary().copy(alpha = 0.1f) else Color.Transparent)
            .clickable { onClick() }
            .padding(8.dp)
    ) {
        if (busy) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = brandPrimary())
        } else {
            Icon(LanguagesIcon, contentDescription = "翻译", tint = if (active) brandPrimary() else hintColor(), modifier = Modifier.size(20.dp))
        }
    }
}

/** PRO 专属徽章：曙光橙描边小胶囊（对齐 Web 端 ProBadge） */
@Composable
private fun ProBadge() {
    Text(
        text = "PRO",
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.ExtraBold,
        color = Accent700,
        letterSpacing = 1.5.sp,
        modifier = Modifier
            .border(1.dp, Accent300, RoundedCornerShape(50))
            .background(Accent100.copy(alpha = 0.95f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 2.dp)
    )
}

/** 难度配色，对齐 Web 端 lib/difficulty.ts：A 远青 / B1 黛蓝 / B2 曙光橙 / C 陶土红 */
private fun difficultyColor(level: String): Color = when {
    level.contains("A") -> Color(0xFF1F7A5C)
    level.contains("B1") -> Color(0xFF4A7FA5)
    level.contains("B2") -> Color(0xFFB96F0F)
    level.contains("C") -> Color(0xFFD2503F)
    else -> Color(0xFF44403C)
}

/** 操作区：上排主按钮（开始精听/语音评测），下排图标按钮（音频/文稿/收藏/分享） */
@Composable
private fun ActionSection(
    isPlayingThis: Boolean,
    isLocked: Boolean,
    downloadState: EpisodeDownloadState,
    isFavorited: Boolean,
    isFavoriteBusy: Boolean,
    onListening: () -> Unit,
    onPractice: () -> Unit,
    onDownloadAudio: () -> Unit,
    onTranscript: () -> Unit,
    onFavorite: () -> Unit,
    onShare: () -> Unit
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
        HorizontalDivider(color = dividerColor())
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PrimaryCtaButton(
                icon = when {
                    isPlayingThis -> Icons.Filled.Pause
                    isLocked -> Icons.Filled.Lock
                    else -> Icons.Filled.PlayArrow
                },
                label = if (isPlayingThis) "暂停" else "开始精听",
                container = brandPrimary(),
                onClick = onListening,
                modifier = Modifier.weight(1f)
            )
            PrimaryCtaButton(
                // 语音评测：仅"专属剧集+已登录非会员"显示锁，其余恒为麦克风
                icon = if (isLocked) Icons.Filled.Lock else MicIcon,
                label = "语音评测",
                container = Accent500,
                onClick = onPractice,
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val (downloadLabel, downloadTint) = when (downloadState) {
                is EpisodeDownloadState.Downloading -> {
                    val txt = if (downloadState.isRetrying) "重试中" else "${downloadState.progress}%"
                    txt to brandPrimary()
                }
                is EpisodeDownloadState.Downloaded -> "已缓存" to brandPrimary()
                is EpisodeDownloadState.Failed -> "重试下载" to MaterialTheme.colorScheme.error
                EpisodeDownloadState.NotDownloaded -> "音频" to subTextColor()
            }
            IconActionBox(
                icon = DownloadIcon,
                label = downloadLabel,
                onClick = onDownloadAudio,
                tint = downloadTint,
                modifier = Modifier.weight(1f)
            )
            IconActionBox(icon = DescriptionIcon, label = "文稿", onClick = onTranscript, modifier = Modifier.weight(1f))
            IconActionBox(
                icon = if (isFavorited) BookmarkIcon else BookmarkBorderIcon,
                label = "收藏",
                onClick = onFavorite,
                enabled = !isFavoriteBusy,
                tint = if (isFavorited) brandPrimary() else subTextColor(),
                modifier = Modifier.weight(1f)
            )
            IconActionBox(icon = Icons.Filled.Share, label = "分享", onClick = onShare, modifier = Modifier.weight(1f))
        }
        HorizontalDivider(color = dividerColor())
    }
}

@Composable
private fun PrimaryCtaButton(
    icon: ImageVector,
    label: String,
    container: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(container)
            .clickable { onClick() }
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
    }
}

@Composable
private fun IconActionBox(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = subTextColor()
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, dividerColor(), RoundedCornerShape(12.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(vertical = 10.dp)
            .alpha(if (enabled) 1f else 0.5f),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
    }
}

/** 节目介绍：3 行截断 + 显示全部/收起内容 + 简介 translate 按钮 */
@Composable
private fun ShowNotesSection(
    description: String?,
    translated: String?,
    isTranslating: Boolean,
    onTranslate: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var truncated by remember { mutableStateOf(false) }
    val display = translated ?: (description?.takeIf { it.isNotBlank() } ?: return)

    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "节目介绍",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = titleTextColor(),
                modifier = Modifier.weight(1f)
            )
            TranslateButton(busy = isTranslating, active = translated != null, onClick = onTranslate)
        }
        HorizontalDivider(
            color = softLine(),
            modifier = Modifier.padding(top = 8.dp, bottom = 12.dp)
        )
        Text(
            text = display,
            style = MaterialTheme.typography.bodyLarge,
            color = bodyTextColor(),
            lineHeight = 28.sp,
            maxLines = if (expanded) Int.MAX_VALUE else 3,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) truncated = it.hasVisualOverflow }
        )
        if (!expanded && truncated) {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(pageBg())
                        .border(1.dp, dividerColor(), RoundedCornerShape(50))
                        .clickable { expanded = true }
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "显示全部",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = brandPrimary()
                    )
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = brandPrimary(), modifier = Modifier.size(16.dp))
                }
            }
        } else if (expanded) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .align(Alignment.CenterHorizontally)
                    .clickable { expanded = false }
            ) {
                Text(
                    text = "收起内容",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = brandPrimary()
                )
                Icon(Icons.Filled.KeyboardArrowUp, contentDescription = null, tint = brandPrimary(), modifier = Modifier.size(16.dp))
            }
        }
    }
}

/** 未登录：虚线引导框（对齐 Web 端 CommentForm 未登录态） */
@Composable
private fun LoginPromptBox(onLogin: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .border(1.dp, softLine(), RoundedCornerShape(16.dp))
            .padding(vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(dividerColor(), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.Person, contentDescription = null, tint = hintColor(), modifier = Modifier.size(24.dp))
        }
        Text(
            text = "登录后参与讨论，记录你的学习点滴",
            style = MaterialTheme.typography.bodyMedium,
            color = subTextColor()
        )
        Button(
            onClick = onLogin,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(containerColor = brandPrimary())
        ) {
            Text(text = "立即登录", fontWeight = FontWeight.Bold)
        }
    }
}

/** 评论输入：头像 + 多行输入 + 字数 + 发布 */
@Composable
private fun CommentForm(
    isSubmitting: Boolean,
    onSubmit: (String) -> Unit
) {
    var content by remember { mutableStateOf("") }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(brandPrimary().copy(alpha = 0.1f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "我",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = brandPrimary()
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            OutlinedTextField(
                value = content,
                onValueChange = { if (it.length <= 500) content = it },
                placeholder = { Text("分享你的见解或疑问...") },
                shape = RoundedCornerShape(16.dp),
                minLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 110.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                if (content.isNotEmpty()) {
                    Text(
                        text = "${content.length}",
                        style = MaterialTheme.typography.labelSmall,
                        color = hintColor()
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                }
                Button(
                    onClick = {
                        onSubmit(content)
                        content = ""
                    },
                    enabled = content.isNotBlank() && !isSubmitting,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = brandPrimary())
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = Color.White)
                    } else {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("发布", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentsList(
    comments: List<Comment>,
    isLoading: Boolean,
    currentUserId: String?,
    isAdmin: Boolean,
    onToggleLike: (Int) -> Unit,
    onReply: (String, Int) -> Unit,
    onDelete: (Comment) -> Unit,
    onReport: (Comment) -> Unit
) {
    when {
        isLoading -> Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 40.dp),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = brandPrimary().copy(alpha = 0.4f))
        }
        comments.isEmpty() -> Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 40.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "还没有人发言，来抢沙发吧！",
                style = MaterialTheme.typography.bodyMedium,
                color = hintColor()
            )
        }
        else -> Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            comments.forEachIndexed { index, comment ->
                CommentItem(
                    comment = comment,
                    currentUserId = currentUserId,
                    isAdmin = isAdmin,
                    onToggleLike = onToggleLike,
                    onReply = onReply,
                    onDelete = onDelete,
                    onReport = onReport
                )
                if (index < comments.lastIndex) {
                    HorizontalDivider(color = dividerColor().copy(alpha = 0.6f))
                }
            }
        }
    }
}

/** 单条评论：头像 / 昵称 / 时间 / 气泡 / 点赞 / 回复 / 删除 / 举报（含嵌套回复） */
@Composable
private fun CommentItem(
    comment: Comment,
    currentUserId: String?,
    isAdmin: Boolean,
    onToggleLike: (Int) -> Unit,
    onReply: (String, Int) -> Unit,
    onDelete: (Comment) -> Unit,
    onReport: (Comment) -> Unit
) {
    var replying by remember { mutableStateOf(false) }
    var replyContent by remember { mutableStateOf("") }
    val canDeleteRoot = isAdmin || (!currentUserId.isNullOrBlank() && comment.userid == currentUserId)

    Column(modifier = Modifier.padding(vertical = 12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Avatar(url = comment.avatarUrl, name = comment.nickname, size = 40)
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = comment.nickname ?: "远路学友",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = strongTextColor(),
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = comment.commentAt?.let { formatCommentDate(it) } ?: "",
                        style = MaterialTheme.typography.labelSmall,
                        color = hintColor()
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = comment.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = strongTextColor(),
                    modifier = Modifier
                        .background(dividerColor().copy(alpha = 0.55f), RoundedCornerShape(topStart = 2.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 16.dp))
                        .padding(12.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.ThumbUp,
                        contentDescription = "点赞",
                        tint = if (comment.isLiked) brandPrimary() else hintColor(),
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { onToggleLike(comment.commentid) }
                    )
                    if (comment.likesCount > 0) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${comment.likesCount}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (comment.isLiked) brandPrimary() else hintColor()
                        )
                    }
                    Spacer(modifier = Modifier.width(20.dp))
                    Text(
                        text = "回复",
                        style = MaterialTheme.typography.labelSmall,
                        color = hintColor(),
                        modifier = Modifier.clickable { replying = !replying }
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(
                        text = "举报",
                        style = MaterialTheme.typography.labelSmall,
                        color = hintColor(),
                        modifier = Modifier.clickable { onReport(comment) }
                    )
                    if (canDeleteRoot) {
                        Spacer(modifier = Modifier.width(16.dp))
                        Text(
                            text = "删除",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.clickable { onDelete(comment) }
                        )
                    }
                }

                // 回复输入
                if (replying) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = replyContent,
                            onValueChange = { replyContent = it },
                            placeholder = { Text("回复 ${comment.nickname ?: "TA"}...") },
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                onReply(replyContent, comment.commentid)
                                replyContent = ""
                                replying = false
                            },
                            enabled = replyContent.isNotBlank()
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "发送回复", tint = brandPrimary())
                        }
                    }
                }

                // 嵌套回复
                comment.replies.forEach { reply ->
                    val canDeleteReply = isAdmin || (!currentUserId.isNullOrBlank() && reply.userid == currentUserId)
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Avatar(url = reply.avatarUrl, name = reply.nickname, size = 28)
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = reply.nickname ?: "远路学友",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = strongTextColor(),
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = reply.commentAt?.let { formatCommentDate(it) } ?: "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = hintColor()
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = reply.text,
                                style = MaterialTheme.typography.bodySmall,
                                color = strongTextColor(),
                                modifier = Modifier
                                    .background(dividerColor().copy(alpha = 0.55f), RoundedCornerShape(topStart = 2.dp, topEnd = 12.dp, bottomStart = 12.dp, bottomEnd = 12.dp))
                                    .padding(10.dp)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.ThumbUp,
                                    contentDescription = "点赞",
                                    tint = if (reply.isLiked) brandPrimary() else hintColor(),
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { onToggleLike(reply.commentid) }
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Text(
                                    text = "举报",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = hintColor(),
                                    modifier = Modifier.clickable { onReport(reply) }
                                )
                                if (canDeleteReply) {
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Text(
                                        text = "删除",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.clickable { onDelete(reply) }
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

/** 头像：有图用图，无图取昵称首字 */
@Composable
private fun Avatar(url: String?, name: String?, size: Int) {
    val shape = CircleShape
    if (!url.isNullOrBlank() && url.startsWith("http")) {
        AsyncImage(
            model = url,
            contentDescription = name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(size.dp).clip(shape)
        )
    } else {
        Box(
            modifier = Modifier
                .size(size.dp)
                .background(softLine(), shape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = name?.take(1)?.uppercase() ?: "远",
                style = if (size >= 40) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = strongTextColor()
            )
        }
    }
}

/** 相关剧集行：16:9 封面 + EPISODE n + 标题 + 播客名 + 加入列表按钮 */
@Composable
private fun RelatedEpisodeRow(
    episode: Episode,
    index: Int,
    podcastTitle: String?,
    onClick: () -> Unit,
    onAdd: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(112.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
        ) {
            CoverImage(
                url = episode.coverUrl,
                contentDescription = episode.title,
                modifier = Modifier.fillMaxSize(),
                cornerRadius = 12.dp,
                fallbackUrl = episode.coverFallbackUrl
            )
            if (episode.isExclusive) {
                Box(modifier = Modifier.padding(6.dp)) {
                    ProBadge()
                }
            }
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "EPISODE ${index + 1}",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = brandPrimary(),
                letterSpacing = 2.sp
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = episode.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = strongTextColor(),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(TvIcon, contentDescription = null, tint = hintColor(), modifier = Modifier.size(12.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = podcastTitle ?: "远路英语",
                    style = MaterialTheme.typography.labelSmall,
                    color = hintColor(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        IconButton(onClick = onAdd) {
            Icon(Icons.Filled.Add, contentDescription = "加入播放列表", tint = hintColor())
        }
    }
}

/** 文稿弹层：双语字幕，当前句高亮、点击跳播；音频不可用时给出引导 */
@Composable
private fun TranscriptSheet(
    subtitles: List<Subtitle>,
    activeIndex: Int,
    audioUnavailable: Boolean,
    isGuest: Boolean,
    onLogin: () -> Unit,
    onSubtitleClick: (Subtitle) -> Unit,
    onClose: () -> Unit
) {
    val listState = rememberLazyListState()

    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0) {
            listState.animateScrollToItem(activeIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 560.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "文稿",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = titleTextColor(),
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "收起",
                style = MaterialTheme.typography.labelLarge,
                color = brandPrimary(),
                modifier = Modifier.clickable { onClose() }
            )
        }
        if (audioUnavailable) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .background(brandPrimary().copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isGuest) "登录后可收听完整内容，当前仅展示前 3 分钟字幕。"
                    else "PRO剧集仅对会员开放，升级会员即可解锁收听。",
                    style = MaterialTheme.typography.bodySmall,
                    color = strongTextColor(),
                    modifier = Modifier.weight(1f)
                )
                if (isGuest) {
                    Text(
                        text = "立即登录",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = brandPrimary(),
                        modifier = Modifier.clickable { onLogin() }
                    )
                }
            }
        }
        if (subtitles.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 40.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "暂无字幕",
                    style = MaterialTheme.typography.bodyMedium,
                    color = hintColor()
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(subtitles, key = { _, sub -> sub.id }) { index, subtitle ->
                    val isActive = index == activeIndex
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !audioUnavailable) { onSubtitleClick(subtitle) }
                            .background(
                                color = if (isActive) brandPrimary().copy(alpha = 0.1f) else Color.Transparent,
                                shape = RoundedCornerShape(8.dp)
                            )
                            .padding(12.dp)
                    ) {
                        Text(
                            text = subtitle.textEn,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                            color = titleTextColor()
                        )
                        subtitle.textCn?.takeIf { it.isNotBlank() }?.let { cn ->
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = cn,
                                style = MaterialTheme.typography.bodyMedium,
                                color = bodyTextColor()
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------- 日期/文案格式化 ----------

/** "2026-08-01T12:00:00.000Z" -> "2026年8月1日"（对齐 Web formatChineseDate） */
private fun formatChineseDate(iso: String): String {
    return try {
        val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
        parser.timeZone = TimeZone.getTimeZone("UTC")
        val formatter = SimpleDateFormat("yyyy年M月d日", Locale.CHINA)
        formatter.format(parser.parse(iso) ?: return iso.take(10))
    } catch (e: Exception) {
        iso.take(10)
    }
}

/** 评论时间："M月d日 HH:mm"（对齐 Web 端 zh-CN 本地化样式） */
private fun formatCommentDate(iso: String): String {
    return try {
        val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
        parser.timeZone = TimeZone.getTimeZone("UTC")
        val formatter = SimpleDateFormat("M月d日 HH:mm", Locale.CHINA)
        formatter.format(parser.parse(iso) ?: return "")
    } catch (e: Exception) {
        ""
    }
}
