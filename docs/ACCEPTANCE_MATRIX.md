# 远路播客 Android 迁移 29 页验收矩阵（任务 11）

- **汇总日期**：2026-11-29
- **小程序基准快照**：`yuanlu-weapp-traditional` @ `3b94b8e62318b8c80537298a176171effd4bb972`（`app.json` 共注册 29 页）
- **Android 验收基线**：`yuanlu-android` 分支 `feature/weapp-migration` @ `64fa28f`（任务 01–10 均已由用户验收提交）
- **全量自动化回归（2026-11-29 实跑）**：
  - JVM 单元测试（`:app:testDebugUnitTest`）：**35 套件 270 条全部通过（0 失败 / 0 错误 / 0 跳过）**
  - 真机仪器化测试（华为 LYA-AL00，Android 10，`adb shell am instrument`）：**10 套件 28/28 通过（23.6s）**
    - `PremiumModalAndEvalLockTest` (4/4)、`NotificationsUiTest` (1/1)、`SubscriptionAndOrdersUiTest` (2/2)、`LearningReportAndMineStatsTest` (2/2)、`ReviewHubAndSentenceTest` (7/7)、`EpisodeDetailComponentsTest` (4/4)、`DiscoverAndSearchScreenTest` (3/3)、`PlaybackServiceTest` (1/1)、`FullScreenPlayerQueueTest` (1/1)、`ProfileScreenSubscriptionTest` (3/3)
- **任务 11 验收补齐**：
  - 1:1 复刻微信小程序全量 15 场景订阅触墙弹窗（`PremiumModalDialog`）、居中 A5 文稿预览拦截弹窗（`TranscriptPreviewSheet`）与语音评测免费额度用完锁定态（虚线琥珀锁圆 +「∞ 解锁无限评测」胶囊）；
  - 1:1 复刻未登录游客公开剧集前 3 分钟音频试听 + 精读同步字幕与尾部「登录后解锁全部字幕」绿色胶囊按钮（取消旧版点击仅弹静态字幕层逻辑）。

---

## 一、29 页迁移验收矩阵（逐行对齐 `W/app.json`）

> 统计：**29 / 29 页主流程均已实现并完成对应任务验收**（原审计基线：已实现 6 / 部分实现 14 / 未实现 9 → 现全部补齐为 **29 页已实现**）。

| # | 小程序注册路由 (`W/app.json`) | Android 实现落点 (`K/...`) | 交付任务 / 提交 | 源码状态 | 自动化测试覆盖 |
|---|---|---|---|---|---|
| 1 | `pages/home/index` | `feature/home/HomeScreen.kt`、`HomeViewModel.kt` | 基线 + 任务 09 (`554f0c3`) | 已实现 | `HomeViewModelTest`（移除进首页自动下拉刷新） |
| 2 | `pages/discover/index` | `feature/discover/DiscoverScreen.kt`、`DiscoverViewModel.kt` | 任务 04 (`6eb12f2`) | 已实现 | `DiscoverAndSearchScreenTest` (3/3) |
| 3 | `pages/search/search` | `feature/discover/SearchScreen.kt`、`SearchViewModel.kt`、`SearchNav` | 任务 04 (`6eb12f2`) | 已实现 | `DiscoverAndSearchScreenTest` |
| 4 | `pages/channel/all/index` | `feature/discover/ChannelListScreen.kt`、`ChannelListViewModel.kt` | 任务 04 (`6eb12f2`) | 已实现 | `DiscoverViewModelTest`（`/api/channels` 封面/集数） |
| 5 | `pages/channel/index` | `feature/discover/ChannelScreen.kt`、`ChannelViewModel.kt` | 任务 04 (`6eb12f2`) | 已实现 | `ChannelViewModelTest`（同名重试与单次编码） |
| 6 | `pages/podcast/podcast` | `feature/podcast/PodcastDetailScreen.kt`、`PodcastDetailViewModel.kt` | 任务 05 (`4027297`) | 已实现 | `NavigationDeepLinkTest`（分享深链直达） |
| 7 | `pages/episode/episode` | `feature/player/PlayerScreen.kt`、`PlayerViewModel.kt`、`EpisodeDownloadManager.kt` | 任务 03 (`21d163b`) + 任务 05 (`4027297`) | 已实现 | `EpisodeDetailComponentsTest` (4/4)、`PlaybackServiceTest` (1/1)、`FullScreenPlayerQueueTest` (1/1) |
| 8 | `pages/intensive-listening/index` | `feature/intensive/IntensiveListeningScreen.kt`、`IntensiveListeningViewModel.kt` | 任务 06 (`dc8e7bc`) + 任务 07 (`89ba6d5`) + 任务 10 (`64fa28f`) | 已实现 | `DictationUtilsTest`、`SentenceReviewLoopTest`、`Task07SpeechAndIntensiveTest` |
| 9 | `pages/speech-eval/index` | `feature/voice/SpeechEvalScreen.kt`、`SpeechEvalViewModel.kt`、`SpeechEvalCard.kt` | 任务 06 (`dc8e7bc`) + 任务 07 (`89ba6d5`) | 已实现 | `Task07SpeechAndIntensiveTest`（`learn` 日池/+1 缓冲/音频互斥/403-404） |
| 10 | `pages/review/index` | `feature/review/ReviewHubScreen.kt`、`ui/main/MainScreen.kt`、`feature/sentence/SentenceNotebookScreen.kt` | 任务 06 (`dc8e7bc`) + 任务 07 (`89ba6d5`) | 已实现 | `ReviewHubAndSentenceTest` (7/7)、`SentenceReviewLoopTest` |
| 11 | `pages/review/vocab-review/index` | `feature/vocabulary/VocabularyReviewScreen.kt`、`VocabularyScreen.kt`、`VocabularyViewModel.kt` | 任务 06 (`dc8e7bc`) | 已实现 | `VocabularyViewModelTest`、`ReviewHubAndSentenceTest` |
| 12 | `pages/review/deck/index` | `feature/sentence/SentenceDeckScreen.kt`、`SentenceDeckViewModel.kt`、`SentenceDeckNav` | 任务 06 (`dc8e7bc`) | 已实现 | `SentenceReviewLoopTest`、`ReviewHubAndSentenceTest` |
| 13 | `pages/review/shadowing/index` | `feature/sentence/SentenceShadowingScreen.kt`、`SentenceShadowingViewModel.kt`、`SentenceShadowingNav` | 任务 06 (`dc8e7bc`) | 已实现 | `ReviewHubAndSentenceTest` |
| 14 | `pages/review/practice/index` | `feature/pronunciation/WeaknessPracticeScreen.kt`、`WeaknessPracticeViewModel.kt` | 任务 07 (`89ba6d5`) | 已实现 | `Task07SpeechAndIntensiveTest`（`review` 日池/音频互斥） |
| 15 | `pages/review/leaderboard/index` | `feature/pronunciation/SpeechLeaderboardScreen.kt`、`SpeechLeaderboardViewModel.kt` | 基线 + 任务 07 复核 | 已实现 | 既有单测 + 入口可达验证 |
| 16 | `pages/mine/index` | `feature/profile/ProfileScreen.kt`、`ProfileViewModel.kt` | 任务 02 (`07768a7`) + 任务 05 (`4027297`) + 任务 08 (`8cd6dd8`) + 任务 10 (`64fa28f`) | 已实现 | `ProfileScreenSubscriptionTest` (3/3)、`ProfileViewModelTest` |
| 17 | `pages/auth/index` | `feature/auth/LoginSheet.kt`、`LoginViewModel.kt`、`AgreementDialog.kt` | 基线 + 任务 08 (`8cd6dd8`) | 已实现 | `LoginViewModelTest`（邮箱登录免重复勾选协议） |
| 18 | `pages/library/favorites/index` | `feature/favorites/FavoritesScreen.kt`、`FavoritesViewModel.kt`、`FavoriteCenter.kt` | 基线 + 后端 B2 | 已实现 | `FavoritesViewModelTest` |
| 19 | `pages/library/history/index` | `feature/history/HistoryScreen.kt`、`HistoryViewModel.kt` | 基线 + 任务 03 (`21d163b`) | 已实现 | `HistoryViewModelTest`、`PlaybackResumePolicyTest` |
| 20 | `pages/library/paths/index` | `feature/learningpath/LearningPathsScreen.kt`、`LearningPathsViewModel.kt` | 任务 08 (`8cd6dd8`) | 已实现 | `LearningPathsViewModelTest`（1 条配额/PRO AI 生成与回退） |
| 21 | `pages/library/paths/detail` | `feature/learningpath/LearningPathDetailScreen.kt`、`LearningPathDetailViewModel.kt` | 任务 03 (`21d163b`) + 任务 08 (`8cd6dd8`) | 已实现 | `LearningPathDetailLogicTest`（动态订阅专属剧集过滤） |
| 22 | `pages/profile/index` | `feature/profile/PersonalCenterScreen.kt`、`UserProfileViewModel.kt`、`BindAccountSheets.kt` | 任务 08 (`8cd6dd8`) | 已实现 | `UserProfileViewModelTest` |
| 23 | `pages/profile/edit` | `feature/profile/EditProfileDialog.kt`、`UserProfileViewModel.kt` | 任务 08 (`8cd6dd8`) | 已实现 | `UserProfileViewModelTest`（弹窗内错误直出 + 防 OOM 裁剪） |
| 24 | `pages/profile/learning-report/index` | `feature/profile/LearningReportScreen.kt`、`LearningReportViewModel.kt`、`LearningReportCore.kt` | 任务 08 (`8cd6dd8`) | 已实现 | `Task08ProfileAndReportTest`、`LearningReportAndMineStatsTest` (2/2) |
| 25 | `pages/notifications/index` | `feature/notifications/NotificationsScreen.kt`、`NotificationsViewModel.kt`、`NotificationsCenter.kt` | 任务 10 (`64fa28f`) | 已实现 | `Task10NotificationsAndAnalyticsTest`、`NotificationsUiTest` (1/1) |
| 26 | `pages/contact/index` | `feature/profile/ContactSupportScreen.kt`、`ContactSupportViewModel.kt` | 任务 08 (`8cd6dd8`) | 已实现 | `Task08ProfileAndReportTest`（`ContactFormValidator`） |
| 27 | `pages/about/index` | `feature/profile/OfficialAccountScreen.kt`、`res/drawable/official_account_qr.jpg` | 任务 08 (`8cd6dd8`) + 任务 10 (`64fa28f`) | 已实现 | 关注公众号二维码/浏览器打开官网/进帮助与支持 |
| 28 | `pages/subscription/index` | `feature/subscription/SubscriptionScreen.kt`、`SubscriptionViewModel.kt`、`AfdianSubscriptionCore.kt` | 任务 09 (`554f0c3`) | 已实现 | `Task09SubscriptionAndOrdersTest`、`SubscriptionAndOrdersUiTest` (2/2) |
| 29 | `pages/subscription/orders/index` | `feature/subscription/OrdersScreen.kt`、`OrdersViewModel.kt`（爱发电渠道 `GET /api/user/subscription/orders`） | 任务 09 (`554f0c3`) | 已实现 | `Task09SubscriptionAndOrdersTest`、`SubscriptionAndOrdersUiTest` |

---

## 二、后端配套事项（B1–B6）核结状态

| 编号 | 事项 | 落点与状态 |
|---|---|---|
| B1 | 专属资源 Bearer 鉴权一致 | `yuanlu` 已提交、推送并部署上线 |
| B2 | 收藏归属统一绑定会话 `userid` | `yuanlu` 已提交、推送并部署上线 |
| B3 | Android 支付走网页版爱发电渠道 | 已在 Android 任务 09 与 `yuanlu`（新增 `GET /api/user/subscription/orders` 与网页订单页）对齐 |
| B4 | `android/` 独立访问前缀 + `sessionVersion` 温和兼容 | 后端已上线，Android 任务 10 已修复 `platform` 序列化并附加 `X-Client-Platform: android` |
| B5 | 游客 180 秒客户端拦截 + 离线音频方案 C | 已在 Android 任务 05 & 任务 07 落地 |
| B6 | 邮箱注册服务端无感加固 | `yuanlu` 已提交、推送并部署上线 |

---

## 三、最终真机全链路手工复走清单（请用户在真机确认）

1. **主链路 A（内容与复习闭环）**：`发现 → 频道/搜索 → 播客/单集详情（离线音频/文稿预览或 PDF/AI 精讲/评论）→ 精听（听写/单句循环/收藏句子）→ 复习 Tab（生词本/句子本双视图与原声播放/影子跟读/刷句复习）`
2. **主链路 B（评测与诊断闭环）**：`单集语音评测（共享日池/录音与播客音频互斥/近 5 条历史）→ 复习·发音弱项本（AI 发音诊断报告/弱项闯关/发音达人榜）→ 返回复习页自动刷新`
3. **主链路 C（会员、订单与系统闭环）**：`我的（用户卡进个人中心/1×4 指标/学习报表/消息通知红点与 99+ 角标）→ 我的订阅（爱发电外跳/轮询与自助找回/爱发电订单记录）→ 关注公众号（浏览器打开官网/帮助与支持提交）`
4. **横切质量项**：浅色/深色主题切换可读性、退出登录/换号后缓存与离线音频清理、锁屏/后台播放与队列切集、底部导航/迷你播放条/输入法键盘无遮挡。
