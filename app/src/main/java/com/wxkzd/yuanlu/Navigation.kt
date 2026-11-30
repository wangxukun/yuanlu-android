package com.wxkzd.yuanlu

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.wxkzd.yuanlu.feature.auth.AppViewModel
import com.wxkzd.yuanlu.feature.auth.LoginSheet
import com.wxkzd.yuanlu.feature.discover.ChannelRoute
import com.wxkzd.yuanlu.feature.discover.ChannelListRoute
import com.wxkzd.yuanlu.feature.discover.SearchRoute
import com.wxkzd.yuanlu.feature.favorites.FavoritesRoute
import com.wxkzd.yuanlu.feature.history.HistoryRoute
import com.wxkzd.yuanlu.feature.intensive.IntensiveListeningRoute
import com.wxkzd.yuanlu.feature.learningpath.LearningPathDetailRoute
import com.wxkzd.yuanlu.feature.learningpath.LearningPathsRoute
import com.wxkzd.yuanlu.feature.player.FullScreenPlayerScreen
import com.wxkzd.yuanlu.feature.player.MiniPlayerBar
import com.wxkzd.yuanlu.feature.player.PlayerRoute
import com.wxkzd.yuanlu.feature.player.PlayerShellViewModel
import com.wxkzd.yuanlu.feature.pronunciation.PronunciationNotebookRoute
import com.wxkzd.yuanlu.feature.pronunciation.PronunciationNotebookViewModel
import com.wxkzd.yuanlu.feature.pronunciation.SpeechLeaderboardRoute
import com.wxkzd.yuanlu.feature.pronunciation.WeaknessPracticeRoute
import com.wxkzd.yuanlu.feature.podcast.PodcastDetailRoute
import com.wxkzd.yuanlu.feature.profile.PersonalCenterRoute
import com.wxkzd.yuanlu.feature.profile.UserProfileViewModel
import com.wxkzd.yuanlu.feature.sentence.SentenceDeckRoute
import com.wxkzd.yuanlu.feature.sentence.SentenceShadowingRoute
import com.wxkzd.yuanlu.feature.voice.SpeechEvalRoute
import com.wxkzd.yuanlu.feature.vocabulary.VocabularyReviewScreen
import com.wxkzd.yuanlu.feature.vocabulary.VocabularyViewModel
import com.wxkzd.yuanlu.theme.ThemeMode
import com.wxkzd.yuanlu.ui.components.AppUpdateDialog
import com.wxkzd.yuanlu.ui.components.LocalPremiumModalTracker
import com.wxkzd.yuanlu.ui.main.MainScreen

/** Main Tab 底部导航栏高度（Material3 NavigationBar 默认 80dp），迷你条在其上方悬浮 */
private val BOTTOM_NAV_HEIGHT = 80.dp

/**
 * 游客模式（对齐 Web）：未登录也进入主界面，公开内容可浏览；
 * 受限入口（首页/生词本/我的菜单）引导登录，登录弹层全局挂载。
 */
@Composable
fun MainNavigation(
    appViewModel: AppViewModel = hiltViewModel(),
    pendingDeepLink: MutableState<Uri?> = mutableStateOf(null)
) {
    val isLoggedIn by appViewModel.isLoggedIn.collectAsStateWithLifecycle()
    val showLoginSheet by appViewModel.showLoginSheet.collectAsStateWithLifecycle()
    val themeMode by appViewModel.themeMode.collectAsStateWithLifecycle()
    val unreadNotificationCount by appViewModel.unreadNotificationCount.collectAsStateWithLifecycle()
    val updateState by appViewModel.updateState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        appViewModel.checkUpdateOnLaunch()
    }

    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        appViewModel.onForeground()
    }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_PAUSE) {
        appViewModel.onBackground()
    }

    when (isLoggedIn) {
        null -> Box(modifier = Modifier.fillMaxSize())
        else -> AppNavHost(
            isLoggedIn = isLoggedIn == true,
            onLogin = appViewModel::showLogin,
            themeMode = themeMode,
            onThemeModeChange = appViewModel::setThemeMode,
            unreadNotificationCount = unreadNotificationCount,
            onTrackVisit = appViewModel::trackVisit,
            onTrackConversion = appViewModel::trackConversion,
            isCheckingUpdate = updateState.isChecking,
            updateMessage = updateState.snackbarMessage,
            onCheckUpdate = appViewModel::checkUpdateManually,
            onConsumeUpdateMessage = appViewModel::consumeUpdateSnackbar,
            pendingDeepLink = pendingDeepLink
        )
    }

    // 全局登录弹层（对齐 Web 的全局 ModalProvider），登录成功由 AppViewModel 自动收起
    if (showLoginSheet && isLoggedIn == false) {
        LoginSheet(onDismiss = appViewModel::hideLogin)
    }

    // 全局应用更新弹窗（冷启动静默检查 / 关于页手动检查共用）
    updateState.dialogState?.let { dialogState ->
        AppUpdateDialog(
            state = dialogState,
            onStartDownload = appViewModel::startUpdateDownload,
            onCancelDownload = appViewModel::cancelUpdateDownload,
            onIgnoreVersion = appViewModel::ignoreUpdateVersion,
            onDismiss = appViewModel::dismissUpdateDialog
        )
    }
}

@Composable
private fun AppNavHost(
    isLoggedIn: Boolean,
    onLogin: () -> Unit,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    unreadNotificationCount: Int = 0,
    onTrackVisit: (String) -> Unit = {},
    onTrackConversion: (String, String, Map<String, String>?) -> Unit = { _, _, _ -> },
    isCheckingUpdate: Boolean = false,
    updateMessage: String? = null,
    onCheckUpdate: () -> Unit = {},
    onConsumeUpdateMessage: () -> Unit = {},
    pendingDeepLink: MutableState<Uri?> = mutableStateOf(null)
) {
    val backStack = rememberNavBackStack(Main)

    // deep link 消费：支持 yuanlu://speech|intensive|episode|podcast 与分享落地 https://www.wxkzd.com/episode|podcast/{id}
    LaunchedEffect(pendingDeepLink.value) {
        val uri = pendingDeepLink.value ?: return@LaunchedEffect
        val key = parseDeepLinkToNavKey(
            scheme = uri.scheme,
            host = uri.host,
            path = uri.path,
            queryParam = uri::getQueryParameter
        )
        if (key != null) {
            backStack.add(key)
            pendingDeepLink.value = null
        }
    }

    // 全局播放壳（Activity 作用域）：迷你条可见性/播放状态的唯一来源，
    // 任意页面起播后浮条在全局导航切换间保持一致显示。
    val shellViewModel: PlayerShellViewModel = hiltViewModel()
    val playerState by shellViewModel.playerState.collectAsStateWithLifecycle()
    val showMiniPlayer by shellViewModel.showMiniPlayer.collectAsStateWithLifecycle()
    val hasTrack = playerState.currentEpisode != null

    // 生词本 VM（Activity 作用域）：Tab 列表页与全局复习层共享同一状态源
    val vocabularyViewModel: VocabularyViewModel = hiltViewModel()
    val vocabularyState by vocabularyViewModel.uiState.collectAsStateWithLifecycle()

    // 个人中心 VM（Activity 作用域）：个人中心页持有全部数据，
    // 「我的」Tab 观察其 profileRevision 在资料保存后刷新用户卡
    val userProfileViewModel: UserProfileViewModel = hiltViewModel()

    // Main Tab 选中项提升到导航层：收藏页空态「去发现」需在返回 Main 的同时切到发现 Tab
    var mainSelectedTab by rememberSaveable { mutableIntStateOf(0) }

    var isFullScreenPlayerOpen by rememberSaveable { mutableStateOf(false) }
    var intensiveScrollRequestToken by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(hasTrack) {
        // 无在播音轨时兜底收起全屏播放器
        if (!hasTrack) isFullScreenPlayerOpen = false
    }

    fun open(key: NavKey) {
        if (key is IntensiveListeningNav) {
            val top = backStack.lastOrNull()
            if (top is IntensiveListeningNav && top.episodeid == key.episodeid) {
                // 单例模式：当前栈顶已是该剧集精听页，不重复入栈，仅触发立即滚动定位
                intensiveScrollRequestToken++
                return
            }
            // 移除历史栈中所有精听页实例，保证全栈至多存在 1 个精听页
            backStack.removeAll { it is IntensiveListeningNav }
            intensiveScrollRequestToken++
        }
        backStack.add(key)
    }

    fun back() {
        if (backStack.size > 1) backStack.removeLastOrNull()
    }

    val topKey = backStack.lastOrNull()
    val context = androidx.compose.ui.platform.LocalContext.current

    // 同步游客态给全局播放器：未登录用户全局限制试听前 3 分钟（180s）
    LaunchedEffect(isLoggedIn) {
        shellViewModel.setGuestMode(!isLoggedIn)
    }
    LaunchedEffect(Unit) {
        shellViewModel.guestLimitNotice.collect {
            android.widget.Toast.makeText(
                context,
                "未登录用户最多试听前 3 分钟，登录后解锁完整内容",
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
    }
    // B4-1 页面访问统计：切页/切 Tab 上报独立 android/ 前缀（5 秒防重，204 静默）
    LaunchedEffect(topKey, mainSelectedTab) {
        val visitPath = when (val k = topKey) {
            is Main -> when (mainSelectedTab) {
                0 -> "home"
                1 -> "discover"
                2 -> "review"
                else -> "mine"
            }
            is PodcastDetailNav -> "podcast/${k.podcastid}"
            is ChannelNav -> "channel/${k.name}"
            is PlayerNav -> "episode/${k.episodeid}"
            is IntensiveListeningNav -> "intensive/${k.episodeid}"
            is ChannelListNav -> "channels"
            is SearchNav -> "search"
            is PersonalCenterNav -> "profile"
            is LearningReportNav -> "learning-report"
            is OfficialAccountNav -> "about"
            is ContactSupportNav -> "contact"
            is SubscriptionNav -> "subscription"
            is OrdersNav -> "subscription/orders"
            is NotificationsNav -> "notifications"
            is FavoritesNav -> "library/favorites"
            is ListeningHistoryNav -> "library/history"
            is LearningPathsNav -> "library/paths"
            is LearningPathDetailNav -> "library/paths/${k.pathId}"
            is SpeechEvalNav -> "speech-eval/${k.episodeid}"
            is PronunciationNotebookNav -> "review/pronunciation"
            is WeaknessPracticeNav -> "review/weakness-practice"
            is SpeechLeaderboardNav -> "review/leaderboard"
            is SentenceDeckNav -> "review/sentence-deck"
            is SentenceShadowingNav -> "review/shadowing"
            else -> null
        }
        if (visitPath != null) onTrackVisit(visitPath)
        if (topKey is SubscriptionNav) {
            onTrackConversion("SUBSCRIBE_PAGE_VIEW", "android_subscribe", null)
        }
    }
    // 精听页底部播放控制由全局迷你播放条接管（替代页内控制条），仅展开全屏播放器时收起
    val miniPlayerVisible = showMiniPlayer && !isFullScreenPlayerOpen

    CompositionLocalProvider(
        LocalPremiumModalTracker provides { source ->
            onTrackConversion("PREMIUM_MODAL_OPEN", source, null)
        }
    ) {
    Box(modifier = Modifier.fillMaxSize()) {
        NavDisplay(
            backStack = backStack,
            onBack = { back() },
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator()
            ),
            entryProvider = entryProvider {
                entry<Main> {
                    MainScreen(
                        isLoggedIn = isLoggedIn,
                        onLogin = onLogin,
                        onOpenPodcast = { open(PodcastDetailNav(it)) },
                        onOpenChannel = { open(ChannelNav(it)) },
                        onOpenEpisode = { open(PlayerNav(it)) },
                        onViewAllChannels = { open(ChannelListNav) },
                        onOpenSearch = { open(SearchNav(it)) },
                        themeMode = themeMode,
                        onThemeModeChange = onThemeModeChange,
                        vocabularyViewModel = vocabularyViewModel,
                        userProfileViewModel = userProfileViewModel,
                        onOpenPersonalCenter = { open(PersonalCenterNav) },
                        selectedTab = mainSelectedTab,
                        onSelectTab = { mainSelectedTab = it },
                        onOpenFavorites = { open(FavoritesNav) },
                        onOpenListeningHistory = { open(ListeningHistoryNav) },
                        onOpenLearningPaths = { open(LearningPathsNav) },
                        onOpenPronunciationNotebook = { open(PronunciationNotebookNav) },
                        onOpenOfficialAccount = { open(OfficialAccountNav) },
                        onOpenSubscription = { open(SubscriptionNav) },
                        onOpenNotifications = { open(NotificationsNav) },
                        unreadNotificationCount = unreadNotificationCount,
                        onOpenSentenceDeck = { open(SentenceDeckNav()) },
                        onOpenSentenceShadowing = { sentenceId, subtitleId ->
                            open(SentenceShadowingNav(sentenceId = sentenceId, subtitleId = subtitleId))
                        },
                        onOpenWeaknessPractice = { open(WeaknessPracticeNav) },
                        onOpenSpeechLeaderboard = { open(SpeechLeaderboardNav) },
                        onOpenSpeechEval = { episodeid, subtitleId ->
                            open(SpeechEvalNav(episodeid, subtitleId))
                        }
                    )
                }
                // 个人中心：复刻 Web /auth/personal-center（旅程数据/里程碑/账号与安全）
                entry<PersonalCenterNav> {
                    PersonalCenterRoute(
                        viewModel = userProfileViewModel,
                        onBack = { back() },
                        onOpenLearningReport = { open(LearningReportNav) }
                    )
                }
                // 学习报表：复刻小程序 pages/profile/learning-report（近 7 天简报 + PRO 全年报表）
                entry<LearningReportNav> {
                    com.wxkzd.yuanlu.feature.profile.LearningReportRoute(
                        onBack = { back() },
                        onOpenSubscription = { open(SubscriptionNav) }
                    )
                }
                // 关注公众号 / 关于远路播客（复刻小程序 pages/about/index）
                entry<OfficialAccountNav> {
                    com.wxkzd.yuanlu.feature.profile.OfficialAccountScreen(
                        onBack = { back() },
                        onOpenContact = { open(ContactSupportNav) },
                        isCheckingUpdate = isCheckingUpdate,
                        updateMessage = updateMessage,
                        onCheckUpdate = onCheckUpdate,
                        onConsumeUpdateMessage = onConsumeUpdateMessage
                    )
                }
                // 帮助与支持 / 联系我们（复刻小程序 pages/contact/index）
                entry<ContactSupportNav> {
                    com.wxkzd.yuanlu.feature.profile.ContactSupportRoute(
                        onBack = { back() }
                    )
                }
                // 会员订阅页（B3 爱发电网页版同款渠道 + 轮询/回前台检测 + 自助找回）
                entry<SubscriptionNav> {
                    com.wxkzd.yuanlu.feature.subscription.SubscriptionRoute(
                        onBack = { back() },
                        onLogin = onLogin,
                        onOpenOrders = { open(OrdersNav) }
                    )
                }
                // 订单记录页（GET /api/user/subscription/orders）
                entry<OrdersNav> {
                    com.wxkzd.yuanlu.feature.subscription.OrdersRoute(
                        onBack = { back() },
                        onLogin = onLogin,
                        onGoSubscribe = { open(SubscriptionNav) }
                    )
                }
                // 消息通知页（复刻小程序 pages/notifications）
                entry<NotificationsNav> {
                    com.wxkzd.yuanlu.feature.notifications.NotificationsRoute(
                        onBack = { back() },
                        onLogin = onLogin,
                        onOpenEpisode = { open(PlayerNav(it)) },
                        onOpenLearningReport = { open(LearningReportNav) }
                    )
                }
                // 我的收藏：复刻 Web /library/favorites（播客系列/单集双 Tab + 取消收藏）
                entry<FavoritesNav> {
                    FavoritesRoute(
                        onBack = { back() },
                        onOpenPodcast = { open(PodcastDetailNav(it)) },
                        onOpenEpisode = { open(PlayerNav(it)) },
                        onGoDiscover = {
                            // 空态引导：切到发现 Tab 并退回主界面
                            mainSelectedTab = 1
                            back()
                        }
                    )
                }
                // 收听历史：复刻 Web /library/history（过滤/时间分组/继续播放）
                entry<ListeningHistoryNav> {
                    HistoryRoute(
                        onBack = { back() },
                        onOpenEpisode = { open(PlayerNav(it)) }
                    )
                }
                // 学习路径：复刻 Web /library/learning-paths（我的集合/发现双 Tab + 创建）
                entry<LearningPathsNav> {
                    LearningPathsRoute(
                        onBack = { back() },
                        onOpenPath = { open(LearningPathDetailNav(it)) },
                        onOpenSubscription = { open(SubscriptionNav) }
                    )
                }
                // 学习路径详情：播放全部/剧集清单；拥有者可编辑/删除/添加/移除剧集
                entry<LearningPathDetailNav> { key ->
                    LearningPathDetailRoute(
                        pathId = key.pathId,
                        onBack = { back() },
                        onOpenEpisode = { open(PlayerNav(it)) }
                    )
                }
                entry<PodcastDetailNav> { key ->
                    PodcastDetailRoute(
                        podcastid = key.podcastid,
                        onBack = { back() },
                        onOpenPodcast = { open(PodcastDetailNav(it)) },
                        onOpenChannel = { open(ChannelNav(it)) },
                        onOpenEpisode = { open(PlayerNav(it)) }
                    )
                }
                entry<ChannelNav> { key ->
                    ChannelRoute(
                        name = key.name,
                        onBack = { back() },
                        onOpenPodcast = { open(PodcastDetailNav(it)) },
                        onOpenEpisode = { open(PlayerNav(it)) }
                    )
                }
                entry<PlayerNav> { key ->
                    PlayerRoute(
                        episodeid = key.episodeid,
                        onBack = { back() },
                        onLogin = onLogin,
                        onOpenPodcast = { open(PodcastDetailNav(it)) },
                        onOpenEpisode = { open(PlayerNav(it)) },
                        onOpenSpeechEval = { open(SpeechEvalNav(it)) },
                        onOpenSubscription = { open(SubscriptionNav) }
                    )
                }
                // 语音评测：剧集详情「语音评测」按钮进入（复刻 Web ImmersiveSpeechPractice）；
                // 发音弱项本句子卡片携带 subtitleId 直达定位该句录音卡
                entry<SpeechEvalNav> { key ->
                    SpeechEvalRoute(
                        episodeid = key.episodeid,
                        focusSubtitleId = key.subtitleId,
                        onBack = { back() },
                        onOpenSubscription = { open(SubscriptionNav) }
                    )
                }
                // 发音弱项本：能力画像/复习计划/音素诊断/弱项列表（复刻 Web /library/pronunciation）
                entry<PronunciationNotebookNav> {
                    val notebookViewModel: PronunciationNotebookViewModel = hiltViewModel()
                    // 从闯关复习/达人榜返回时刷新弱项列表（达标句子已被移出弱项集）
                    LaunchedEffect(Unit) { notebookViewModel.onReenter() }
                    PronunciationNotebookRoute(
                        onBack = { back() },
                        onOpenPractice = { open(WeaknessPracticeNav) },
                        onOpenLeaderboard = { open(SpeechLeaderboardNav) },
                        onOpenSpeechEval = { episodeid, subtitleId ->
                            open(SpeechEvalNav(episodeid, subtitleId))
                        },
                        onOpenSubscription = { open(SubscriptionNav) },
                        viewModel = notebookViewModel
                    )
                }
                // 发音闯关复习：弱项句子逐题录音评测（复刻 Web /library/pronunciation/practice）
                entry<WeaknessPracticeNav> {
                    WeaknessPracticeRoute(
                        onExit = { back() },
                        onOpenSubscription = { open(SubscriptionNav) }
                    )
                }
                // 发音达人榜：周期×维度双 Tab 排行 + 我的排名（复刻 Web /library/pronunciation/leaderboard）
                entry<SpeechLeaderboardNav> {
                    SpeechLeaderboardRoute(
                        onBack = { back() }
                    )
                }
                // 刷句卡片流复习页（顺序/按标签/SRS 遗忘曲线 + 跨集原声回放）
                entry<SentenceDeckNav> { key ->
                    SentenceDeckRoute(
                        focusSubtitleId = key.focusSubtitleId,
                        onBack = { back() },
                        onOpenShadowing = { sentenceId, subtitleId ->
                            open(SentenceShadowingNav(sentenceId = sentenceId, subtitleId = subtitleId))
                        }
                    )
                }
                // 句子本影子跟读评测页（按收藏句逐句跟读，复刻小程序 pages/review/shadowing）
                entry<SentenceShadowingNav> { key ->
                    SentenceShadowingRoute(
                        sentenceId = key.sentenceId,
                        subtitleId = key.subtitleId,
                        onBack = { back() },
                        onOpenSubscription = { open(SubscriptionNav) }
                    )
                }
                // 精听页：全屏播放器字幕按钮携带进度进入（单例）
                entry<IntensiveListeningNav> { key ->
                    IntensiveListeningRoute(
                        episodeid = key.episodeid,
                        playbackPositionMs = key.positionMs,
                        scrollRequestToken = intensiveScrollRequestToken,
                        onBack = { back() },
                        onLogin = onLogin,
                        onOpenSubscription = { open(SubscriptionNav) }
                    )
                }
                entry<ChannelListNav> {
                    ChannelListRoute(
                        onBack = { back() },
                        onOpenChannel = { open(ChannelNav(it)) }
                    )
                }
                entry<SearchNav> { key ->
                    SearchRoute(
                        initialQuery = key.query,
                        onBack = { back() },
                        onOpenPodcast = { open(PodcastDetailNav(it)) },
                        onGoDiscover = {
                            mainSelectedTab = 1
                            while (backStack.size > 1) backStack.removeLastOrNull()
                        }
                    )
                }
            }
        )

        // ---- 全局迷你播放条：通栏贴底（左右 0 外边距），Main Tab 时紧贴底部导航上缘 ----
        AnimatedVisibility(
            visible = miniPlayerVisible,
            enter = slideInVertically(
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
            ) { it } + fadeIn(),
            exit = slideOutVertically(animationSpec = tween(200)) { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            MiniPlayerBar(
                state = playerState,
                onTogglePlay = shellViewModel::togglePlayPause,
                onClick = { isFullScreenPlayerOpen = true },
                onClose = {
                    shellViewModel.stop()
                    // 关闭底部播放条时同步关闭精听模式页面
                    backStack.removeAll { it is IntensiveListeningNav }
                },
                modifier = Modifier.padding(bottom = if (topKey is Main) BOTTOM_NAV_HEIGHT else 0.dp),
                // Main Tab 的 NavigationBar 已消费手势区 inset；其余页面由迷你条自处理（背景仍铺满）
                applyNavigationInsets = topKey !is Main
            )
        }

        // ---- 全屏播放器：从迷你条平滑展开（底部弹入沉浸层，复刻 Web MobilePlayerSheet） ----
        AnimatedVisibility(
            visible = isFullScreenPlayerOpen && hasTrack,
            enter = slideInVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ) { it } + fadeIn(tween(220)),
            exit = slideOutVertically(animationSpec = tween(240)) { it } + fadeOut(tween(200)),
            modifier = Modifier.fillMaxSize()
        ) {
            FullScreenPlayerScreen(
                state = playerState,
                onCollapse = { isFullScreenPlayerOpen = false },
                onClosePlayer = {
                    shellViewModel.stop()
                    backStack.removeAll { it is IntensiveListeningNav }
                },
                onTogglePlay = shellViewModel::togglePlayPause,
                onSeekTo = shellViewModel::seekTo,
                onOpenEpisode = { episodeid ->
                    // 封面点击 → 剧集详情页（对齐 Web router.push(/episode/[id])）
                    isFullScreenPlayerOpen = false
                    open(PlayerNav(episodeid))
                },
                onOpenIntensive = { episodeid, playbackPositionMs ->
                    // 精听按钮：收起全屏播放器并携带当前进度进入精听页
                    isFullScreenPlayerOpen = false
                    open(IntensiveListeningNav(episodeid, playbackPositionMs))
                },
                onCyclePlaybackRate = shellViewModel::cyclePlaybackRate,
                onToggleLoopMode = shellViewModel::toggleLoopMode,
                onApplySleepConfig = shellViewModel::applySleepConfig,
                onCancelSleepTimer = shellViewModel::cancelSleepTimer,
                onSkipPrevious = { shellViewModel.skipToPrevious() },
                onSkipNext = shellViewModel::skipToNext,
                onSelectQueueIndex = shellViewModel::playQueueIndex
            )
        }

        // ---- 全屏卡片复习层：挂在迷你条/全屏播放器之上（复刻 Web ReviewModal 全屏形态） ----
        AnimatedVisibility(
            visible = vocabularyState.isReviewOpen,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.fillMaxSize()
        ) {
            VocabularyReviewScreen(
                state = vocabularyState,
                onFlip = vocabularyViewModel::flipCard,
                onSubmit = vocabularyViewModel::submitReview,
                onPrevCard = vocabularyViewModel::goToPrevCard,
                onNextCard = vocabularyViewModel::goToNextCard,
                onClose = vocabularyViewModel::closeReview,
                onRetry = vocabularyViewModel::retryForgotten
            )
        }
    }
    }
}

/**
 * 统一解析原生深链与分享落地链接（纯函数，无 Android Uri 依赖，便于单测验证）：
 * - yuanlu://speech?episodeId=&subtitleId= → SpeechEvalNav
 * - yuanlu://intensive?episodeId=&positionMs= → IntensiveListeningNav
 * - yuanlu://episode?id= 或 yuanlu://episode/{id} → PlayerNav
 * - yuanlu://podcast?id= 或 yuanlu://podcast/{id} → PodcastDetailNav
 * - https://www.wxkzd.com/episode/{id} → PlayerNav
 * - https://www.wxkzd.com/podcast/{id} → PodcastDetailNav
 */
internal fun parseDeepLinkToNavKey(
    scheme: String?,
    host: String?,
    path: String?,
    queryParam: (String) -> String?
): NavKey? {
    val cleanSegments = path.orEmpty().trim('/').split('/').filter { it.isNotBlank() }
    return when (scheme?.lowercase()) {
        "yuanlu" -> when (host?.lowercase()) {
            "speech" -> {
                val epId = queryParam("episodeId")?.takeIf { it.isNotBlank() }
                    ?: queryParam("id")?.takeIf { it.isNotBlank() }
                    ?: cleanSegments.firstOrNull()
                epId?.let { SpeechEvalNav(it, queryParam("subtitleId")?.toIntOrNull()) }
            }
            "intensive" -> {
                val epId = queryParam("episodeId")?.takeIf { it.isNotBlank() }
                    ?: queryParam("id")?.takeIf { it.isNotBlank() }
                    ?: cleanSegments.firstOrNull()
                epId?.let { IntensiveListeningNav(it, queryParam("positionMs")?.toLongOrNull() ?: 0L) }
            }
            "episode" -> {
                val epId = queryParam("id")?.takeIf { it.isNotBlank() }
                    ?: queryParam("episodeId")?.takeIf { it.isNotBlank() }
                    ?: cleanSegments.firstOrNull()
                epId?.let(::PlayerNav)
            }
            "podcast" -> {
                val podId = queryParam("id")?.takeIf { it.isNotBlank() }
                    ?: queryParam("podcastId")?.takeIf { it.isNotBlank() }
                    ?: cleanSegments.firstOrNull()
                podId?.let(::PodcastDetailNav)
            }
            else -> null
        }
        "https", "http" -> {
            if (host.equals("www.wxkzd.com", ignoreCase = true) ||
                host.equals("wxkzd.com", ignoreCase = true)
            ) {
                val type = cleanSegments.getOrNull(0)?.lowercase()
                val targetId = cleanSegments.getOrNull(1)?.takeIf { it.isNotBlank() }
                when {
                    type == "episode" && targetId != null -> PlayerNav(targetId)
                    type == "podcast" && targetId != null -> PodcastDetailNav(targetId)
                    type == "library" &&
                        cleanSegments.getOrNull(1)?.equals("learning-paths", ignoreCase = true) == true &&
                        cleanSegments.getOrNull(2)?.toIntOrNull() != null ->
                        LearningPathDetailNav(cleanSegments[2].toInt())
                    else -> null
                }
            } else {
                null
            }
        }
        else -> null
    }
}
