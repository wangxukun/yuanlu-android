# 远路播客 Android 复刻规格 · 第一、二阶段源码审计

审计日期为 2026-11-28。发布目标以固定小程序快照中的可达页面、按钮回调和状态变化为准。Android 已有播客收听、精听、语音评测、生词复习及资料库主流程。影响最多页面的差异是会员判定、学习与复习配额、第三个主 Tab 的组成，以及播放队列和离线文件。

## 1. 快照、范围与判定

| 工程 | 当前检出及提交 | 审计开始时的 Git 状态 |
|---|---|---|
| yuanlu-weapp-traditional | detached HEAD，`3b94b8e62318b8c80537298a176171effd4bb972`。本地 traditional、远程跟踪引用 origin/traditional 均指向此提交 | 工作树和索引干净 |
| yuanlu-android | feature/weapp-migration，`944534413de6510a2ffa79f0e988e77ebbfafa64` | ` M .idea/deploymentTargetSelector.xml`、`AM AGENTS.md`、`?? .idea/doNotAskNotifications.xml`。AGENTS.md 已有用户工作区正文；两份审计文档为本次新建 |

证据取自这两个工作树。下文 **W** 为小程序根目录，**A** 为 Android 根目录，**K** 为 Android 的 `app/src/main/java/com/wxkzd/yuanlu/`。矩阵第一列均为 W 下的完整注册路由，追加 `.js` 可查逻辑，追加 `.wxml` 可查实际入口；Android 单元格内的路径相对 K。第 2、3 节记录客户端静态实现；第 4、6 节补入第二阶段服务端证据。S 为 yuanlu Web/后端工作树，分支 `feat/android-app`，提交 `476df311ddadd4b543565b705250995282369fa3`，有既有未跟踪 `.zcode/`。复核时 W/A 的 HEAD 与表中相同。两阶段均未运行构建、测试、线上接口或真机验收。

| 判定 | 采用的证据 |
|---|---|
| 已实现 | 指定主流程可从入口追到状态、仓库或本地动作。运行验收另记 |
| 部分实现 | 主流程的一部分可达，仍有具体行为、数据源或分支差异 |
| 未实现 | 对照已注册导航、页面回调及 API，未找到对应闭环；会提示“即将上线”的按钮也属此类 |
| 待验证 | 代码不足以判定结果，须指定设备场景、账号或响应样本。跨页运行项见第 5 节 |

## 2. 应用骨架、状态和 UI

| 层面 | 小程序基准 W | Android 现状 A / K |
|---|---|---|
| 入口、导航 | 原生 App / Page / Component、JS、WXML/WXSS，部分格式化用 WXS。W/app.json 注册 29 页、4 个原生 Tab 和后台音频。页间用 navigateTo、navigateBack、switchTab；W/utils/route.js 的 singletonNavigateTo 会回退到栈内目标，并调用 singletonReload 换参 | A/settings.gradle.kts 只包含 :app。A/app/build.gradle.kts 为 Kotlin/JVM 17、minSdk 24、compile/target 36，版本目录在 A/gradle/libs.versions.toml。K/MainActivity.kt 单 Activity + Compose，K/NavigationKeys.kt、K/Navigation.kt 用 Navigation 3 的 NavKey、rememberNavBackStack 和 NavDisplay。open 直接 add；登录、生词复习和全屏播放使用浮层。K/ui/main/MainScreen.kt 管理四个 Tab |
| 状态、登录与共享 | W/store/core.js 提供 getState/setState/subscribe；authStore.js 从 wx 存储恢复 token/userInfo；membershipStore.js 先读角色，再用订阅状态校正，成功结果缓存 5 分钟并合并在途请求。playerStore.js 订阅 audioManager 事件做跨页镜像。W/app.js 在启动及前后台切换时协调这些服务、主题和未读数 | K/YuanluApplication.kt、K/data/DataModule.kt 用 Hilt 注入；feature 下的 ViewModel 用协程和 StateFlow，Compose 侧 collectAsStateWithLifecycle。K/core/auth/AuthSession.kt 从 tokenFlow 派生会话变化；K/feature/favorites/FavoriteCenter.kt 和 K/feature/learningpath/LearningPathCenter.kt 协调跨页变更。生词复习和个人资料 VM 在导航根共享。K/core/auth/Permissions.kt 的会员判断取角色；缺订阅状态校正及统一场景弹窗 |
| 网络、解析 | W/utils/request.js 基于 wx.request，按 needAuth 带 Bearer、处理 401、保留业务错误；上传、下载、访问统计另有直接走 wx API 的路径。W/utils/api/{auth,profile,notification}.js 及页面直接调用并存 | K/core/network/NetworkModule.kt 用 Retrofit、OkHttp、kotlinx.serialization 和 BuildConfig.BASE_URL；K/core/auth/AuthInterceptor.kt 注入 Bearer，非 /api/auth/ 的 401 清 token。K/domain/repository、K/data/repository、K/data/remote 下为 Auth/Content/Speech 三组接口、实现及 DTO。接口同时有裸对象、数组和信封，错误归入 K/core/network/ApiResponse.kt 的 Result 层。debug 拦截器开 BODY，联调样本需去除凭证、录音及个人资料 |
| 播放与持久化 | W/utils/audioManager.js 控后台音频、队列、循环、倍速和睡眠；W/utils/audio-bus.js、clip-player.js、audio-clip.js、tts.js 协调短音频。W/utils/download-manager.js 保存文件和索引、合并下载、重试及 LRU 驱逐；W/utils/progress-reporter.js 有最多 50 集的本地进度表及远端上报；W/utils/subtitle-cache.js 用有时效的内存缓存复用请求 | K/core/media/MediaModule.kt 提供单例 ExoPlayer，K/core/media/PlayerController.kt 持有 PlayerState、队列播放、seek、倍速、循环和睡眠；PlaybackService.kt 声明 MediaSessionService。Application 启动 ProgressReporter 与 ListeningTimeReporter，分别约 15 秒上报位置、30 秒累计听时，并处理暂停等边界。K/core/auth/TokenStore.kt、K/core/datastore/{SettingsStore,PracticeSettingsStore}.kt 分别使用 auth_prefs、settings_prefs、practice_settings。评测录音暂存在 cacheDir；词音和评测回放亦使用 MediaPlayer。构建声明 Room，主源码未见 @Database、DAO 或建库；未见与 W 对应的集级离线索引、可重启恢复的本地进度表 |
| 设计和布局 | W/app.wxss 定义暖纸底 #FAF8F3、主绿 #1F7A5C、橙 #D98A17、深浅语义色，页面边距 32rpx、圆角 8/12/16/24rpx，导航、迷你条、sheet、modal、toast 分层；底边适配安全区。W/theme.json、W/utils/theme.js 及各页 WXSS 控制三态主题、导航色和深浅图标 | K/theme/{Color,Theme,Type,ThemeMode}.kt 提供品牌 Light/Dark、Material 3 字阶；动态取色默认关闭。K/ui/components/Components.kt 有 CoverImage、EpisodeRow、PodcastCard、SectionHeader、骨架、错误/重试及空态，CoverUrls.kt 处理封面，使用 Coil。K/feature/player/PlayerPalette.kt 另设播放器色板。对照浅/深色、字阶、封面比例、底栏/手势区、键盘与浮层，按实际设备宽度验收 rpx 与 dp/sp 的视觉结果 |

### 公共组件的复用边界

以下名称相对 W/components，组件实现在各目录的 index.js/index.wxml。保留 Android 对应的 Compose 单元；同一页面内的缺项单独排期。

| 小程序组件 | Android 对照与差额 |
|---|---|
| player/mini-player、player/player-panel | K/feature/player/{MiniPlayerBar,FullScreenPlayerScreen,PlayerShellViewModel}.kt。已有全局浮层和定时停止，播放列表、切集与详情队列待补 |
| common/channel-card、common/quota-card、premium-modal | K/feature/discover/DiscoverScreen.kt 的 ChannelCard 缺频道封面和集数口径。角色锁卡、Toast 分散于 PlayerScreen、WeaknessPracticeScreen 等，缺统一配额卡、场景化权益说明及订阅跳转 |
| ai-deep-dive、transcript-preview | K/feature/player/PlayerScreen.kt 只有字幕弹层等既有动作；缺深度解读的探测/生成态、文稿版式预览与 PDF 出口 |
| vocabulary-modal、speech-settings、voice/eval-card | K/feature/vocabulary/{VocabularySheet,WordLookupController}.kt、K/feature/voice/{SpeechSettingsSheet,SpeechEvalCard}.kt 已可复用；补查词限额、句子书签、学习/复习共用日额的反馈 |
| review/vocab-notebook、review/pron-notebook、review/speech-profile-card、review/pron-list、review/diagnostic-report-card | K/feature/vocabulary/VocabularyScreen.kt、K/feature/pronunciation/{PronunciationNotebookScreen,RadarChart}.kt 已有词表、能力画像、音素雷达和弱项列表。复习中心组合、独立诊断报告数据/趋势及会员承接缺失 |
| review/sentence-notebook、review/sentence-micro-player、sentence-tag-drawer | 精听页有句级播放定位；未见句子本、标签备注编辑及跨页复用的句子收藏回放组件 |

## 3. 页面及功能映射矩阵

每个注册页只列一次。判定针对表内主流程；独立搜索与内联搜索、词卡与句卡、学习报告与个人概览分别计项。缺页的 Android 证据以现有入口、最近功能及 K/Navigation.kt 的注册表交叉判断。

| 小程序注册路由 | Android 页面或入口 | 判定 | 已有行为及具体差异 |
|---|---|---|---|
| pages/home/index | feature/home/HomeScreen.kt、HomeViewModel.kt；ui/main/MainScreen.kt | 已实现 | 游客登录引导；登录后并取资料、概览、两周活动、历史、生词和近期剧集，按 derivedLevel/learnLevel 推荐，有继续听、最新、路径及历史入口。分别验收首次进入和播放后返回刷新 |
| pages/discover/index | feature/discover/DiscoverScreen.kt、DiscoverViewModel.kt | 部分实现 | 热门、精选、新上架、频道、内联防抖搜索及标签筛选已接。W 从播客实际 tags 聚合并取 /api/channels；Android 另取 /api/tag/list 并在客户端按 platform 分组，缺“全部搜索结果”跳转 |
| pages/search/search | feature/discover/DiscoverScreen.kt 内联结果 | 未实现 | 相同搜索仓库方法可复用；缺携 q 独立进入、提交/清空、结果到详情及空态返回发现的独立页面 |
| pages/channel/all/index | feature/discover/ChannelListScreen.kt | 部分实现 | 已有频道列表和点击；沿用本地聚合的名称/播客数。W/utils/channels.js 与 common/channel-card 消费品牌封面、集数和服务端列表顺序 |
| pages/channel/index | feature/discover/ChannelScreen.kt、ChannelViewModel.kt | 部分实现 | 按名称请求详情、打开热门节目/单集已接。Android 错误态 retry() 将同一名称交回 load()，随即被 loadedName 判重返回；W 的重试可重新发起请求 |
| pages/podcast/podcast | feature/podcast/PodcastDetailScreen.kt、PodcastDetailViewModel.kt | 部分实现 | 播客资料、剧集分页、收藏、关联入口已接；Android 有排序。W 提供小程序分享卡片；Android ACTION_SEND 发送标题/简介，尚缺分享后直达对应内容 |
| pages/episode/episode | feature/player/PlayerScreen.kt、PlayerViewModel.kt | 部分实现 | 信息、相关集、起播、翻译、收藏、分享文本、评论/回复/点赞、进评测已接。缺评论删除/举报、AI 解读、会员离线音频及文件管理、普通用户文稿预览与会员 A5 PDF 分流；当前文稿按钮给登录用户打开字幕层 |
| pages/intensive-listening/index | feature/intensive/IntensiveListeningScreen.kt、IntensiveListeningViewModel.kt、DictationUtils.kt | 部分实现 | 字幕定位、跟随高亮、双语、单句循环、听写、点词收藏已接。W 还支持收藏句子并加标签、扫光/跟随偏好、游客 180 秒处暂停与登录后恢复。Android 无音频时可退至字幕预览，深链与正常入口的试听行为需逐项核对 |
| pages/speech-eval/index | feature/voice/SpeechEvalScreen.kt、SpeechEvalViewModel.kt | 部分实现 | 有选句过滤、原声/慢速、录音、评分、回放、词/音素诊断、历史恢复及设置。缺 learn 配额预检与升级、句子书签回写等；当前后端限制历史条数，而非本集可练前五句 |
| pages/review/index | ui/main/MainScreen.kt、feature/vocabulary/VocabularyScreen.kt、feature/pronunciation/PronunciationNotebookScreen.kt | 部分实现 | W 第三 Tab 内滑动切换生词、句子、发音。Android 第三 Tab 只有生词本；发音弱项本从“我的”进入，句子本缺失。应复用两套已有界面和登录态 |
| pages/review/vocab-review/index | feature/vocabulary/VocabularyReviewScreen.kt、VocabularyViewModel.kt；Navigation.kt 全屏层 | 部分实现 | 到期队列、发音、翻卡、四档提交、总结和忘词重练已有；W 总结页另有公众号入口，查词/发音配额接统一会员说明 |
| pages/review/deck/index | 第三 Tab 的 VocabularyReviewScreen.kt 处理单词 | 未实现 | 句子卡包含原声、顺序/标签/SRS 模式、四档回写、总结/重来并可进跟读；应使用 sentences 数据与复习状态 |
| pages/review/shadowing/index | feature/voice/SpeechEvalCard.kt 可复用 | 未实现 | 缺从收藏句子出发、补齐所属剧集字幕、逐句跟读、review 配额与完成返回；已有按剧集的评测入口 |
| pages/review/practice/index | feature/pronunciation/WeaknessPracticeScreen.kt、WeaknessPracticeViewModel.kt | 部分实现 | 弱项按题录音打分、前后题、达标及重试已接。缺 review 日池预检、试用末题结算及可操作的升级入口；Android 把 errors 的 403 映为整页锁定 |
| pages/review/leaderboard/index | feature/pronunciation/SpeechLeaderboardScreen.kt、SpeechLeaderboardViewModel.kt | 已实现 | 周期和指标切换、榜单缓存、本人排名、错误重试；从发音弱项本可达 |
| pages/mine/index | feature/profile/ProfileScreen.kt、ProfileViewModel.kt | 部分实现 | 账号卡、学习资料库、三态外观、退出已接；缺收听分钟/掌握生词/收藏句子/连续打卡四项看板。订阅、消息、帮助调用 comingSoon，缺离线容量/清理、未读红点及关注入口。控制台在基准也只提示 |
| pages/auth/index | feature/auth/LoginSheet.kt、LoginViewModel.kt、AgreementDialog.kt | 已实现 | 短信登录、邮箱密码登录、邮箱注册验码并自动登录、协议和倒计时有对应流程。Android 用弹层返回原上下文；来源归因另列第 4 节 |
| pages/library/favorites/index | feature/favorites/FavoritesScreen.kt、FavoritesViewModel.kt、FavoriteCenter.kt | 已实现 | 播客/单集双列表、搜索、取消收藏、进入详情与空态去发现；详情与列表通过收藏中心同步 |
| pages/library/history/index | feature/history/HistoryScreen.kt、HistoryViewModel.kt | 已实现 | 状态筛选、时间分组、加载更多和进入原剧集已接；断点续播依赖播放器与进度上报，见第 5 节 |
| pages/library/paths/index | feature/learningpath/LearningPathsScreen.kt、LearningPathsViewModel.kt | 部分实现 | 我的/公开集合、搜索、创建已有；缺 AI 生成路径及免费创建上限的会员承接 |
| pages/library/paths/detail | feature/learningpath/LearningPathDetailScreen.kt、LearningPathDetailViewModel.kt | 部分实现 | 路径 CRUD 中的编辑/删除、搜集添加/移除、顺序/随机播放、系统分享链接已接。专属剧集筛除/播放要与动态权益同步，W 的锁定动作可进入会员弹窗 |
| pages/profile/index | feature/profile/PersonalCenterScreen.kt、UserProfileViewModel.kt、BindAccountSheets.kt | 部分实现 | 旅程统计、本/上周活动、里程碑、绑定手机/邮箱、注销确认已接；缺学习报表入口。概览周图与独立报告需分别验收 |
| pages/profile/edit | feature/profile/EditProfileDialog.kt、UserProfileViewModel.kt | 已实现 | 资料、水平、目标及头像保存有实现。Android Photo Picker 选图、居中方裁、以 multipart 保存；小程序按有无头像分两条提交路径。方法和返回差异见第 6 节 |
| pages/profile/learning-report/index | feature/profile/PersonalCenterScreen.kt 仅概览 | 未实现 | W 有基础统计/近七日走势、会员月季年趋势、全年热力图和学习建议，免费锁卡下另有关联公众号位 |
| pages/notifications/index | feature/profile/ProfileScreen.kt 消息占位 | 未实现 | 缺消息类型过滤、全量列表本地分页、单条/全部已读、长按删除、点击跳目标和“我的”红点联动 |
| pages/contact/index | feature/profile/ProfileScreen.kt 帮助占位 | 未实现 | W 从关于页打开，三字段校验、匿名提交、失败保留输入、成功提示后返回 |
| pages/about/index | feature/profile/ProfileScreen.kt 帮助占位 | 未实现 | 缺品牌页、站点复制、联系入口和公众号二维码；原生承接见第 4 节 |
| pages/subscription/index | feature/profile/ProfileScreen.kt 订阅占位；core/auth/Permissions.kt | 未实现 | W 有周/月/季/年档、份数、协议、下单、防重复、支付处理中及轮询权益，续费对比到期日。Android 无购买与回流页面 |
| pages/subscription/orders/index | feature/profile/ProfileScreen.kt、Navigation.kt 均无订单目的地 | 未实现 | W 从订阅页进入，登录后回原页，处理订单状态、金额、空态、重试与刷新。现有订单接口返回当前账号的微信订单；Android 新渠道待确认 |

覆盖校验：矩阵的 29 条路由与 W/app.json 逐项匹配，无重复。按上述主流程口径，已实现 6 页，部分实现 14 页，未实现 9 页；待验证的运行行为单列于第 5 节。

## 4. 微信能力与 Android 原生适配

| 基准行为和证据 | 可复用的 Android 实现、需决定或补齐的行为 |
|---|---|
| 手机/邮箱是账号入口；W/utils/wxpay.js 购买前通过 wx.login 和 W/utils/api/auth.js 的 bindWxAccount 绑定微信身份，之后下单、拉起 wx.requestVirtualPayment；W/pages/subscription/index.js 以权益更新确认到账 | 保留 LoginSheet 和 TokenStore。已有微信订单的归属与返回结构见第 6 节；Android 新渠道、商品对应关系和验单方案待用户决定；可先实现读取权益及到期状态。支付返回、取消、重复点击、回调缺失、续费及回前台均需能恢复 |
| W/utils/entry-source.js 处理 scene/src、通过 /api/wxacode 解析剧集目标并在建号时携带来源；W/utils/{visit-reporter,track}.js 分别上报页面访问与转化事件 | K/MainActivity.kt、K/Navigation.kt 已消费 yuanlu://speech 与 yuanlu://intensive。对接分享/通知目标时映射到已有 NavKey，验证冷启动、singleTop、返回及重复进入。signupSource 可用于建号；访问路径的平台前缀需用户决定，见 B4 |
| W/pages/{podcast/podcast,episode/episode}.js 使用微信分享菜单和 onShareAppMessage；路径详情复制 Web 链接。W/pages/about/index.wxml 用 official-account 和可长按二维码；报表锁卡、词卡复习总结也有公众号位 | 播客、单集、路径已有系统分享 Intent。补可落地的内容链接；品牌页可展示现有二维码并提供复制/分享等原生操作。公众号关注及归因方式待产品确认，分别覆盖三个入口 |
| 后台音频、InnerAudioContext、录音授权与临时文件：W/utils/{audioManager,audio-bus,tts,recorder}.js、W/components/voice/eval-card/index.js | 复用 Media3、WavRecorder、RECORD_AUDIO 运行时授权、MediaPlayer 回放。验证主音频/词音/原声/自录互斥，拒绝授权后的恢复，退后台、来电、耳机拔出、锁屏和通知控制 |
| W/utils/download-manager.js 与 W/pages/episode/episode.js 使用 downloadFile、用户文件系统、文件导出/分享和 openDocument；“我的”聚合容量 | Android 可用应用私有文件保存离线集，用系统文档选择器导出、受控 content URI 分享/打开。保留签名地址获取与实际文件下载两步、缓存优先、重试、LRU 和手动清理；音频与 PDF 的签发、下载及缓存边界见 4.2 |
| W/pages/profile/edit.js 用 chooseMedia、Canvas 裁切并 uploadFile；W/pages/profile/index.js、learning-report/index.js 和 review 组件绘制图表 | Android 已有系统选图、压缩、资料 multipart 上传与 RadarChart。复用现有 Compose 图表和主题，对照图表周期、空数据、像素密度和深色可读性 |
| W/utils/notification-badge.js 操作“我的”Tab 红点；W/utils/theme.js 更新系统栏和 tabBar，表单处理键盘高度和安全区域 | K/ui/main/MainScreen.kt 可承接未读状态；站内通知红点与 MediaSession 播放通知各有用途。K/MainActivity.kt 已启用 edge-to-edge，表单、录音卡、迷你条与底部导航叠放需要实机验收 |

### 4.1 第二阶段核实的会话与权限边界

- **Web 会话。** NextAuth 的 credentials 登录进入 JWT Session，Cookie 会话有效期配置为 30 天。jwt 回调会在强制刷新或距上次角色核查超过 5 分钟时同步数据库，并检查 sessionVersion；过期/被踢的 Web 会话由代理和业务处理。Cookie 名的清理覆盖 authjs.session-token 及其安全前缀变体。见 [auth.ts](../../yuanlu/auth.ts)、[auth.config.ts](../../yuanlu/auth.config.ts)、[路由代理](../../yuanlu/proxy.ts)。
- **Android 与固定小程序。** 手机号+LOGIN 验证码可登录并首次建号，邮箱+密码走已有账号。服务端按字段组合选择分支。小程序 type 随包传入；返回的 role 是签发时快照。移动 JWT 使用 HS256、issuer yuanlu-mobile、有效 30 天，服务端核验签名、issuer、到期和所需身份。此次在该登录链路未找到 refresh token/换发端点；到期需重登。沿用 Android TokenStore 及 Bearer，不复制浏览器 Cookie。见 [登录路由](../../yuanlu/app/api/auth/mobile/token/route.ts)、[移动签发与校验](../../yuanlu/core/auth/mobile-token.service.ts)、[Android 拦截器](../app/src/main/java/com/wxkzd/yuanlu/core/auth/AuthInterceptor.kt)。
- **路由级鉴权。** authWithMobile 先读 Web Cookie，再尝试 Bearer，两者都无效时可降为游客；requireAuth 要求会话，无会话 401；requirePremium 叠加会员门禁，无权益 403。Bearer 还会查用户存在性、isLoginAllowed、角色、订阅与当前 sessionVersion。移动令牌没有签发时的 sessionVersion 声明，故 Web 的“踢出旧会话”和移动端的撤销语义不能视为相同。若产品要求即时跨端踢出，须经用户确认后变更服务端。见 [鉴权守卫](../../yuanlu/core/auth/guard.ts)。
- **Premium。** ADMIN 直通；其他用户由 PREMIUM 订阅的 endDate > now 判定。role=PREMIUM 的历史字符串不足以授权。状态接口返回派生 role、展示用 expiryDate、精确 expiryAt。Android 以账号为键保存短时权益状态，退出/换号清空，前台回流及购买恢复时刷新；业务接口的 403 优先于缓存。会员过期不应触发全局退出；匿名登录接口的 401 也不应清掉另一有效会话。见 [展示角色派生](../../yuanlu/lib/premium-role.ts)、[订阅状态](../../yuanlu/app/api/user/subscription/status/route.ts)、[小程序会员缓存](../../yuanlu-weapp-traditional/store/membershipStore.js)。
- **响应解析。** K/core/network/ApiResponse.kt 的通用 code 为 Int?，Result.Error 主要携带 HTTP 整数与文案；若干接口的业务码实际为字符串，有的在 error。新增分支应同时保留 HTTP 状态、业务码和 message；HTTP 200 的 success:false、裸数组/对象、204、PDF 要按端点处理。保留现有正常 DTO，避免整库更换解析器。

### 4.2 媒体资源、签名与续播

| 资源 | 签发、有效期与访问条件 | Android 适配与边界 |
|---|---|---|
| 在线单集、封面、字幕文件 | detail 对有文件名的可见资源生成 3 小时签名。公开集详情可给游客媒体地址；专属集无权限时媒体字段先被清空，元数据和锁标保留。列表分页、收藏与历史中的签名封面通常也是 3 小时；搜索入路径的封面为 1 小时。单位均为秒，具体按调用点。见 [剧集详情](../../yuanlu/app/api/episode/detail/route.ts)、[剧集服务](../../yuanlu/core/episode/episode.service.ts)、[收藏](../../yuanlu/core/favorites/favorites.service.ts)、[历史](../../yuanlu/core/listening-history/listening-history.service.ts)。 | W 播放顺序为本地文件→episode.audioUrl→subtitles 顶层 audioUrl；A 的 PlayerViewModel 从字幕响应取音频，游客可见详情但经该入口可能只有文字。游客 180 秒拦截是 W 的精听交互；服务端签名 URL 的 TTL 和音频可播放的时长是两个不同维度。 |
| 字幕合并与精听 | subtitles 调 fetchEpisodeById/mergeSubtitles；优先双语数据，有英文/中文轨的回退逻辑。合并异常可返回空数组。游客按 start < 180 裁剪且顶层 audioUrl=null；登录后只为可访问的集签音频 3 小时。内部 fetchEpisodeById 调回 detail 只转发 Cookie，外层 Bearer 有效的专属集会员也可能得到缺失的字幕文件。见 [字幕路由](../../yuanlu/app/api/episode/subtitles/route.ts)、[服务端资源读取](../../yuanlu/lib/data.ts)。 | 音频可用与字幕可用分开呈现。游客、免费账号、有效 Bearer 会员和 Web Cookie 会员各做同一集对照。专属集字幕/PDF 差异列入 B1，不在客户端绕过权限。 |
| 音频离线、文稿 | episode/download 要求会员，以对象名签附件链接 **1 小时**；文稿预览为登录后前5句，预览封面/用于合并的字幕对象签 5 分钟；会员 PDF 路由返回二进制，生成时用的封面地址签 5 分钟。见 [音频下载](../../yuanlu/app/api/episode/download/route.ts)、[文稿预览](../../yuanlu/app/api/episode/transcript-preview/route.ts)、[PDF](../../yuanlu/app/api/episode/transcript-pdf/route.ts)。 | 同源 API 带 Bearer，异源 OSS/词音请求避免转发账户头。W 下载重试复用同一条直链，尚未形成过期重签闭环。建议 A 按集保存文件，不把签名串当持久标识。失效时重新取同源业务接口、保留播放位置并有限重试；401 处理会话、业务403处理权益，避免反复刷新。缓存退出/到期后的使用策略待确认。 |
| 评测、头像、短音频 | practice-data 的剧集媒体及可见历史录音/明细通常签 3 小时；speech/detail 在服务端读取历史 OSS 明细时可重新签 1 小时；语料 clip 绑定默认签 1 小时；移动会话的头像按文件名签 3 小时。第三方词典 speakUrl 及 W 的 dictvoice 降级无可由本仓库保证的有效期。见 [评测数据](../../yuanlu/app/api/speech/practice-data/route.ts)、[历史明细](../../yuanlu/app/api/speech/detail/route.ts)、[语料片段](../../yuanlu/core/corpus/clip-attach.core.ts)、[词音逻辑](../../yuanlu-weapp-traditional/utils/tts.js)。 | W 的字幕缓存以账号态/集区分，TTL 15 分钟、至多2项，独立于 OSS 到期。A 遇失效重取业务数据、清旧引用并重绑播放器/图片。lib/oss.ts 的签名封装异常时可能回退为对象名或空串，应校验结果可供网络加载；真实 CDN 缓存、失效状态码及设备恢复待确认。见 [签名封装](../../yuanlu/lib/oss.ts)、[小程序字幕缓存](../../yuanlu-weapp-traditional/utils/subtitle-cache.js)。 |

Web 有单独的 /api/episode/audio-proxy，用于有 Cookie 的同源 Range 读取。该处理器直接调用 auth()。W 与 Android 在线播放的对应入口是上表的业务接口和返回的直链。见 [Web 音频代理](../../yuanlu/app/api/episode/audio-proxy/route.ts)。

Web 客户端也从字幕响应的顶层取 audioUrl，并从 data 取句子。订阅回流则比较新旧 expiryAt 的时间戳，固定 W 仍比较 expiryDate 展示文本；同日内时间变化可能在 W 上无法区分。Android 可直接消费后端已有的 expiryAt。见 [Web 字幕消费](../../yuanlu/lib/client/episode-audio.ts)、[Web 权益回流](../../yuanlu/lib/client/subscription-activation.ts)、[固定小程序轮询](../../yuanlu-weapp-traditional/utils/wxpay.js)。

## 5. 跨页面功能、风险及验证边界

| 功能 | 状态 | 证据、风险与验证方法 |
|---|---|---|
| 主播放、寻址、倍速、循环、定时停止、路径自动连播 | 已实现 | K/core/media/PlayerController.kt、K/feature/learningpath/LearningPathDetailViewModel.kt 调用 playAll；K/feature/player/PlayerShellViewModel.kt 接全局控件。W/components/player/player-panel/index.js 与 Android 的“定时启播”都仅提示，不列入缺项 |
| 全屏播放列表和手动切集 | 部分实现 | W/utils/audioManager.js 支持前后切集，W 的面板可点队列，单集起播可带相关集。K/feature/player/FullScreenPlayerScreen.kt 的上一集 seek 到 0，下一集和队列显示 Toast。复用已有队列，验证从单集与路径两种入口进入、切集后封面/字幕/进度跟随 |
| 后台播放和系统控件 | 待验证 | A/app/src/main/AndroidManifest.xml 声明 mediaPlayback 前台服务、通知权限；K/core/media/PlaybackService.kt 绑定共享播放器。常规起播代码直接调 PlayerController，未在主源码检出启动该服务或连接 MediaController 的调用。用真实系统验证退后台、灭屏、锁屏/通知控制及服务重建；仅有声明不足以验收 |
| 进度、听时和离线续播 | 部分实现 | W/utils/{progress-reporter,listening-reporter}.js 和 K/core/media 两个 Reporter 均区分位置与听时。W 在本地节流保存、断网可读缓存；Android 主要从剧集返回的进度恢复。验证暂停、拖动、切集、播完、退出重启、切账号、断网后历史和周统计的一致性 |
| 在线字幕、词典及复习闭环 | 部分实现 | W/utils/{intensive-core,subtitle-cache,vocab-core,srs}.js；K/feature/intensive、K/feature/vocabulary。词表可搜/筛/排序、改掌握状态、删除及复习回写；句子收藏→标签备注→句卡/跟读→回写整条链缺失。字幕有无词级时间、游客转登录及签名过期均需对照 |
| 会员/试用/配额的跨页一致性 | 部分实现 | W/store/membershipStore.js、W/components/{premium-modal,common/quota-card} 与 K/core/auth/Permissions.kt。过期或续费后静态角色可能与权益状态不同。W 单集 onPractice 只先守登录，Android 对已登录且锁定的专属集先 Toast；服务端 practice-data 对专属集执行 canAccessEpisode，实际账号与签名行为待联调 |
| 录音评测与跨入口日额 | 部分实现 | K/core/recorder/WavRecorder.kt 产 16 kHz 单声道 PCM16/WAV，K/data/remote/dto/SpeechDtos.kt 的 EvaluateRequestDto 无 scenario。W/pages/speech-eval/index.js 的学习提交也未显式传 scenario，但 W/components/voice/eval-card/index.js 的复习提交会传，且两条入口分别查 learn/review 配额。服务端将非 review 归 learn，跨场景共计每日使用量。Android 缺字段会误记入口；验证两端剩余次数同步、耗尽与超时重复提交 |
| 运行时与 UI 等价性 | 待验证 | 对四个主入口和核心浮层分别验游客/免费/有效会员/过期账号、浅深色、离线、空态、错误与返回；优先比较精听 180 秒边界、切集换参、评测时主音频是否仍在响、弱项回流、长列表滚动和底边遮挡。资料提交另测无头像、有头像、首次建档及绑定后刷新 |

回归依据包括 W/scripts/test-episode-player.js、test-mini-player.js、test-speech-eval.js、test-srs.js、test-wxpay.js 等行为用例；Android 已有 A/app/src/test/java/com/wxkzd/yuanlu/ 下的 core/media、feature、data 测试及 A/app/src/androidTest/java/com/wxkzd/yuanlu/ui/components/ComponentsTest.kt。它们提供已有断言和样本，本次未产生测试通过记录。

## 6. 第二阶段 API 契约（服务端源码）

依据固定 W 运行代码中的 URL、请求封装及直接上传/下载，与 S 工作树的 Next.js 路由导出、服务层和 A 的 Retrofit 注解/DTO 交叉核查。下表共 **84 个不同路径**，其中 83 个来自固定小程序调用，另列 Android 使用的 tag/list；相同路径的读写分列，共 87 行。内部支付回调、Web 专用代理和第三方媒体链接分别标注，不作为 Android 业务调用。表内链接指向此快照对应工作树文件。

**读表约定**：GET 参数在 query 或路径中；无特殊说明的 POST/PATCH 为 JSON。E(x) 表示 {success:true,data:x}，可带 message 等字段；“裸”表示直接返回对象/数组。字段为客户端复刻所需及关键附加字段，完整映射可沿每行的后端源码查阅。“登录”采用 4.1 的双端守卫；“会员”要求 ADMIN 或有效订阅。成功 HTTP 状态、JSON 内 status 和业务 code 是不同维度。

### 6.1 身份、资料与权益

W 的认证、资料与权益调用见 `utils/api/auth.js`、`utils/api/profile.js`、`store/membershipStore.js`，注册来源另见 `utils/entry-source.js`。Android 对照 K/data/remote/AuthApi.kt、dto/LoginRequest.kt、dto/ProfileDtos.kt 与 K/data/repository/AuthRepositoryImpl.kt。

| 方法、路径和源码 | 认证 | 请求 | 成功结构与错误分支 | Android 处理 |
|---|---|---|---|---|
| `POST /api/auth/mobile/token` · [后端](../../yuanlu/app/api/auth/mobile/token/route.ts) · [小程序](../../yuanlu-weapp-traditional/utils/api/auth.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/AuthApi.kt) | 公开 | JSON：phone+code 或 email+password；W 另传 type，短信新用户可附 signupSource | E({userid,email,phone,role,nickname,token,expiresAt})；凭据错误按分支 400/401，禁登 403 | 复用现有登录。DTO 仅取 token；到期为 ISO 字符串；W 尝试读取 data.user 再回退，本路由的身份字段在 data 同层 |
| `POST /api/auth/sms/send` · [后端](../../yuanlu/app/api/auth/sms/send/route.ts) · [小程序](../../yuanlu-weapp-traditional/utils/api/auth.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/AuthApi.kt) | 公开 | JSON：phone,scene；W 用 LOGIN/BIND | {success:true} 或 HTTP 200 {success:false,code,error,requireCaptcha…}，缺参 400 | 保留冷却、风控及错误文案；以 success 决定是否已发送 |
| `POST /api/auth/send-verification-code` · [后端](../../yuanlu/app/api/auth/send-verification-code/route.ts) · [小程序](../../yuanlu-weapp-traditional/utils/api/auth.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/AuthApi.kt) | 公开 | JSON：email | {success,message,…}；错误可在业务体内 | 保留邮箱注册第一步 |
| `POST /api/auth/verify-code` · [后端](../../yuanlu/app/api/auth/verify-code/route.ts) · [小程序](../../yuanlu-weapp-traditional/utils/api/auth.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/AuthApi.kt) | 公开 | JSON：email,code | {success,message,status,…}；status 写在 JSON | 先检查 success 再继续注册 |
| `POST /api/auth/sign-up` · [后端](../../yuanlu/app/api/auth/sign-up/route.ts) · [小程序](../../yuanlu-weapp-traditional/utils/api/auth.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/AuthApi.kt) | 公开 | JSON：email,password,signupSource? | {success,message,status,…}；没有登录 token | 注册成功再请求 mobile/token；需要渠道归因时补 signupSource |
| `POST /api/auth/sms/bind` · [后端](../../yuanlu/app/api/auth/sms/bind/route.ts) · [小程序](../../yuanlu-weapp-traditional/utils/api/profile.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/AuthApi.kt) | 登录 | JSON：phone,code | {success,message}，失败含 error | 仅处理当前用户，发码用 BIND |
| `POST /api/auth/bind-email/send` · [后端](../../yuanlu/app/api/auth/bind-email/send/route.ts) · [小程序](../../yuanlu-weapp-traditional/utils/api/profile.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/AuthApi.kt) | 登录 | JSON：email | {success,message} 或 {success:false,error} | 复用个人中心发码 |
| `POST /api/auth/bind-email/confirm` · [后端](../../yuanlu/app/api/auth/bind-email/confirm/route.ts) · [小程序](../../yuanlu-weapp-traditional/utils/api/profile.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/AuthApi.kt) | 登录 | JSON：email,code,password | {success,message} 或 {success:false,error} | 绑定后刷新资料 |
| `GET /api/user/profile` · [后端](../../yuanlu/app/api/user/profile/route.ts) · [小程序](../../yuanlu-weapp-traditional/utils/api/profile.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/AuthApi.kt) | 登录 | 无 | 裸 profile 行、嵌套 User、avatarUrl、derivedLevel；未建档 404 | 保留 Android 的首次建档兜底；401 单独处理 |
| `POST/PUT /api/user/profile` · [后端](../../yuanlu/app/api/user/profile/route.ts) · [小程序](../../yuanlu-weapp-traditional/utils/api/profile.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/AuthApi.kt) | 登录 | W 纯文本 POST JSON、头像 POST multipart；A PUT multipart。nickname,bio,learnLevel,dailyStudyGoalMins,weeklyListeningGoalHours,weeklyWordsGoal；avatar 文件可选 | E(更新后的资料)。POST 非 JSON 转交 PUT；JSON 和表单归入同一保存逻辑 | 保留 PUT multipart，不需要新增后端别名；测有/无头像及保存后刷新 |
| `DELETE /api/user/self-delete` · [后端](../../yuanlu/app/api/user/self-delete/route.ts) · [小程序](../../yuanlu-weapp-traditional/utils/api/profile.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/AuthApi.kt) | 登录 | 无 | {success,message} 或 {success:false,error} | 保留二次确认，成功清理本地会话 |
| `GET /api/user/subscription/status` · [后端](../../yuanlu/app/api/user/subscription/status/route.ts) · [小程序](../../yuanlu-weapp-traditional/store/membershipStore.js) | 登录 | 无 | 裸 {role,expiryDate,expiryAt}；后两者可 null，分别为显示日期、ISO 到期时间；401/404 | 新增裸 DTO，刷新 role 作展示、expiryAt 作续费前后比较；保留管理员无到期日 |

### 6.2 发现、剧集、资源和评论

W 入口为 `pages/discover/index.js`、`pages/search/search.js`、`utils/channels.js`、`pages/channel/index.js`、`pages/podcast/podcast.js`、`pages/home/index.js` 与 `pages/episode/episode.js`。字幕另见 `utils/subtitle-cache.js`，下载见 `utils/download-manager.js`，解读见 `components/ai-deep-dive/index.js`。Android 对照 K/data/remote/ContentApi.kt、dto/ContentDtos.kt、dto/CommentDtos.kt 和 K/feature/player/PlayerViewModel.kt。

| 方法、路径和源码 | 认证 | 请求 | 成功结构与错误分支 | Android 处理 |
|---|---|---|---|---|
| `GET /api/podcast/list` · [后端](../../yuanlu/app/api/podcast/list/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/discover/index.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 可选会话 | 无 | 裸 Podcast[]（podcastid,title,platform,tags,coverUrl,统计等）；异常路径可返回含 error/status 的对象 | 已有。按实际返回的播客 tags 聚合筛选项 |
| `GET /api/podcast/detail` · [后端](../../yuanlu/app/api/podcast/detail/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/podcast/podcast.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 公开；个性化用 Web Cookie | query id | 裸播客详情，含单集与用户相关投影；缺参 400、未找到 404 | lib/podcast-service.ts 调 auth()，Bearer 用户不可依赖嵌入的收藏/历史；沿用单独读取收藏状态与剧集分页 |
| `GET /api/podcast/search` · [后端](../../yuanlu/app/api/podcast/search/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/search/search.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 公开 | q，limit 可选，默认20、上限50 | E(播客摘要[])，空关键词 E([]) | 沿用搜索，补独立结果页 |
| `GET /api/tag/list` · [后端](../../yuanlu/app/api/tag/list/route.ts) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 公开 | query? | 裸标签数组，按名称排序、最多20 | Android 已调；固定 W 的发现筛选实际从播客 tags 派生 |
| `GET /api/channels` · [后端](../../yuanlu/app/api/channels/route.ts) · [小程序](../../yuanlu-weapp-traditional/utils/channels.js) | 公开 | 无 | E([{name,coverUrl,podcastCount,episodeCount,totalPlays}]) | 新增列表 DTO；保留服务端排序，不用本地 platform 分组替代 |
| `GET /api/channel/[name]` · [后端](../../yuanlu/app/api/channel/%5Bname%5D/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/channel/index.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 公开 | 路径 name | E({platformName,podcastCount,topShows,topEpisodes,…})；无频道 404 | 已有详情；按频道名编码一次，修复同名失败重试；媒体权限见下文 |
| `GET /api/episode/list` · [后端](../../yuanlu/app/api/episode/list/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/home/index.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 可选会话 | page,pageSize；W 首页 1,50，成对有效才分页，上限100 | 裸已发布 Episode[]；分页走推荐排序并补签封面，无参为全量模式 | 保持裸数组解析，区分业务错误对象 |
| `GET /api/episode/detail` · [后端](../../yuanlu/app/api/episode/detail/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/episode/episode.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 可选会话 | id | 裸剧集、嵌套 podcast、媒体字段和可空 userState{progressSeconds,isFinished,lastListenAt,isFavorited}；缺 id/内部错误体可含 status，缺行也需检查标识 | 已有；用 episodeid 校验详情，续播从 userState 读。普通集详情与字幕接口发放音频的条件不同 |
| `GET /api/episode/list-by-podcastid` · [后端](../../yuanlu/app/api/episode/list-by-podcastid/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/episode/episode.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 可选会话 | podcastId,page=1,limit=20,search?,sort=asc/desc；W 首页另传 ascending=false | E({episodes,total,hasMore})，每集含元信息/可用媒体/用户态 | A 已映射升降序到 sort；后端不读 ascending，W 该请求实际走默认 desc |
| `GET /api/episode/subtitles` · [后端](../../yuanlu/app/api/episode/subtitles/route.ts) · [小程序](../../yuanlu-weapp-traditional/utils/subtitle-cache.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 可选会话 | id | {success,data:[{id,start,end,textEn,textCn,words?,speaker?…}],audioUrl:null或字符串}。时间为秒，音频在顶层；字幕合并失败可空数组 | A 以该接口取播放 URL。允许有音频无字幕、也允许有字幕无音频；访客与专属处理见资源表 |
| `GET /api/episode/download` · [后端](../../yuanlu/app/api/episode/download/route.ts) · [小程序](../../yuanlu-weapp-traditional/utils/download-manager.js) | 会员 | episodeid | {success:true,downloadUrl}；签名解析失败可 500 | 新增签名 DTO 和下载任务；取 URL 为同源认证，下载二进制为第二次请求 |
| `GET /api/episode/transcript-preview` · [后端](../../yuanlu/app/api/episode/transcript-preview/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/episode/episode.js) | 登录 | episodeid | E({podcastTitle,episodeTitle,coverUrl,subtitles:[{textEn,textCn}],totalSubtitles})，最多前5句 | 新增预览；区分全集字幕、试看时长与文稿样张 |
| `GET /api/episode/transcript-pdf` · [后端](../../yuanlu/app/api/episode/transcript-pdf/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/episode/episode.js) | 会员 | episodeid,format；W 传 A5，默认 A4 | 成功为 application/pdf、附件文件名和字节长度；失败为 JSON | 分流 MIME/状态码；可导出与打开文件 |
| `GET /api/episode/deep-dive` · [后端](../../yuanlu/app/api/episode/deep-dive/route.ts) · [小程序](../../yuanlu-weapp-traditional/components/ai-deep-dive/index.js) | 登录且会员 | episodeid,probe=1 可选 | 探测 E({cached})，正文 E({content,cached})；权限 403，主流程缺集404、无字幕422、生成失败503 | 新增两段读取与长请求状态；点展开后才生成 |
| `GET /api/comment/list` · [后端](../../yuanlu/app/api/comment/list/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/episode/episode.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 可选会话 | episodeid | 裸评论树数组，含作者、回复及当前用户点赞态；缺参400 | 复用 CommentDto，游客不显示个人点赞态 |
| `POST /api/comment/create` · [后端](../../yuanlu/app/api/comment/create/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/episode/episode.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 登录且可评论 | JSON：episodeid,content,parentId? | 裸新评论（含作者头像），无权限403、内容无效400 | 已有；顶级评论与回复共用 |
| `POST /api/comment/like` · [后端](../../yuanlu/app/api/comment/like/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/episode/episode.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 登录 | JSON：commentId 数字 | {liked:boolean}，切换当前状态 | 已有，勿自动重放 toggle |
| `POST /api/comment/delete` · [后端](../../yuanlu/app/api/comment/delete/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/episode/episode.js) | 登录；作者/管理员 | JSON：commentId | {success:true}；403/404 | 补删除及本地列表刷新 |
| `POST /api/comment/report` · [后端](../../yuanlu/app/api/comment/report/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/episode/episode.js) | 公开 | JSON：commentId,commentText；W 还带 reporterName,reportTime,commentAt,targetUrl,authorName | {success,message}；缺参400 | 补举报并区分提交结果 |

### 6.3 收藏、收听历史、进度和学习统计

W 见 `pages/library/favorites/index.js`、`pages/podcast/podcast.js`、`pages/episode/episode.js`、`pages/library/history/index.js`、`utils/progress-reporter.js`、`utils/listening-reporter.js`、`utils/api/profile.js`。Android 对照 ContentApi.kt、AuthApi.kt、K/core/media 下两种 Reporter 与 K/feature/favorites/FavoriteCenter.kt。

| 方法、路径和源码 | 认证 | 请求 | 成功结构与错误分支 | Android 处理 |
|---|---|---|---|---|
| `GET /api/user/favorites` · [后端](../../yuanlu/app/api/user/favorites/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/library/favorites/index.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 登录 | 无；会话决定用户 | E({podcasts,episodes})；列表 DTO 用 id/thumbnailUrl，单集有 podcastId、已格式化 duration 等 | 沿用 FavoriteDtos；列表字段与详情不同 |
| `GET /api/podcast/favorite/find-unique` · [后端](../../yuanlu/app/api/podcast/favorite/find-unique/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/podcast/podcast.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 当前处理器无登录守卫 | query podcastid,userid | {success,message,podcast_favorite:{isFavorited:true}或null}；未收藏 success:false | 现有调用只查本人；归属加固见决策表 |
| `POST /api/podcast/favorite/insert` · [后端](../../yuanlu/app/api/podcast/favorite/insert/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/podcast/podcast.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 登录 | 表单 podcastid,userid | {success,message,…}；失败可 HTTP 200 | 保留 @FormUrlEncoded，并按 success 决定回滚 |
| `DELETE /api/podcast/favorite/delete` · [后端](../../yuanlu/app/api/podcast/favorite/delete/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/library/favorites/index.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 登录 | 表单体 podcastid,userid | {success,message,…} | 保留带请求体的 @HTTP DELETE，勿转 JSON |
| `GET /api/episode/favorite/find-unique` · [后端](../../yuanlu/app/api/episode/favorite/find-unique/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/episode/episode.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 当前处理器无登录守卫 | query episodeid,userid | {success,message,episode_favorite:{isFavorited:true}或null} | 本人查询；剧集详情也可提供 userState |
| `POST /api/episode/favorite/insert` · [后端](../../yuanlu/app/api/episode/favorite/insert/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/episode/episode.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 登录 | 表单 episodeid,userid | {success,message,…} | 沿用收藏中心乐观更新/失败回滚 |
| `DELETE /api/episode/favorite/delete` · [后端](../../yuanlu/app/api/episode/favorite/delete/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/episode/episode.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 登录 | 表单体 episodeid,userid | {success,message,…} | 沿用带体 DELETE；所有收藏写入需要一致归属 |
| `GET /api/user/history` · [后端](../../yuanlu/app/api/user/history/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/library/history/index.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 登录 | page 默认1，pageSize 默认20、上限50，status=all/in-progress/finished | E({items,total,hasMore})；项含 historyid,listenAt,progressSeconds,isFinished,episode{…,durationSeconds,thumbnailUrl} | 沿用分页及分组；按秒恢复，避免解析展示用 duration 字符串 |
| `POST/PATCH /api/episode/[episodeid]/progress` · [后端](../../yuanlu/app/api/episode/%5Bepisodeid%5D/progress/route.ts) · [小程序](../../yuanlu-weapp-traditional/utils/progress-reporter.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 登录 | 路径 episodeid；JSON：progressSeconds 数值秒,isFinished?。W POST 是 PATCH 别名，A PATCH | {success,message,data:history}；按当前用户/剧集查旧记录更新或新建，位置保留毫秒精度，小数单位仍为秒 | 末次更新覆盖进度和完成标志；串行冲刷，切集时保留原集 id，不让旧上报覆盖新位置 |
| `POST /api/auth/update-activity` · [后端](../../yuanlu/app/api/auth/update-activity/route.ts) · [小程序](../../yuanlu-weapp-traditional/utils/listening-reporter.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/AuthApi.kt) | 登录；复核会话版本 | JSON：seconds 为新增听时，先取整 | {ok:true}；401 可能 SessionExpired。更新活跃时间并按中国日期增量累计，达每日目标计打卡 | 与绝对播放位置分开；避免对未知结果盲目重试。A AuthInterceptor 将 /api/auth/ 全部排除在自动清会话之外，本接口401也要区分 |
| `GET /api/user/stats/overview` · [后端](../../yuanlu/app/api/user/stats/overview/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/home/index.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/AuthApi.kt) | 登录 | 无；服务端可识别 platform=weapp，固定 W 的 profile 封装未附该参数 | 裸 {totalHours,totalListeningSeconds,savedSentenceCount,streakDays,wordsLearned,speechEvalCount,speechHighScoreCount,bestPronunciation…} | 复用 AuthApi；看板优先使用秒数/句数，区分小时和分钟 |
| `GET /api/user/stats/weekly-activity` · [后端](../../yuanlu/app/api/user/stats/weekly-activity/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/home/index.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/AuthApi.kt) | 登录 | weekOffset，W 用0本周、1上周 | 裸 {weeklyActivity:[{day,minutes}]} | 复用；用 minutes 绘图 |
| `GET /api/user/stats/learning-report` · [后端](../../yuanlu/app/api/user/stats/learning-report/route.ts) · [小程序](../../yuanlu-weapp-traditional/utils/api/profile.js) | 登录；会员扩展跨度 | 无 | 裸 {days:[{date,minutes,wordsLearned,isActive}],streakDays,dailyGoalMins}；免费7天，会员365天 | 新增 DTO；30/90/365 为本地视图切片，日期按中国时区 |
| `GET /api/user/achievements` · [后端](../../yuanlu/app/api/user/achievements/route.ts) · [小程序](../../yuanlu-weapp-traditional/utils/api/profile.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/AuthApi.kt) | 登录 | 无；可选 platform=weapp | 裸成就数组，含 key,name,icon,unlocked 等 | 复用 AuthApi，角色和成就字段分开处理 |

### 6.4 词典、生词、收藏句与语音评测

W 见 `components/vocabulary-modal/index.js`、`utils/tts.js`、`components/review/{vocab-notebook,sentence-notebook,pron-notebook,diagnostic-report-card}/index.js`、`components/sentence-tag-drawer/index.js`、`pages/review/{deck,vocab-review,practice,shadowing,leaderboard}/index.js`、`pages/speech-eval/index.js` 与 `components/voice/eval-card/index.js`。Android 对照 ContentApi.kt、SpeechApi.kt、dto/SpeechDtos.kt、K/data/repository/SpeechRepositoryImpl.kt。

| 方法、路径和源码 | 认证 | 请求 | 成功结构与错误分支 | Android 处理 |
|---|---|---|---|---|
| `GET /api/dict/[word]` · [后端](../../yuanlu/app/api/dict/%5Bword%5D/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/speech-eval/index.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 可选会话 | 路径 word，URL 编码 | E(词条及 corpusExamples)；登录免费查词额度与游客限流有不同错误（403/429） | 复用词典，支持可选扩展字段并区分额度/频率限制 |
| `POST /api/dictionary/youdao` · [后端](../../yuanlu/app/api/dictionary/youdao/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/episode/episode.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 登录 | JSON：word（词或文本） | 裸 {word,definition,speakUrl,dictUrl,webUrl,mobileUrl}；查词达限403 | 保留翻译/发音；错误显示入口场景，失败 URL 不持久当作有效音频 |
| `GET /api/vocabulary/words` · [后端](../../yuanlu/app/api/vocabulary/words/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/intensive-listening/index.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 登录 | 无 | E(去重小写字符串[]) | 已有，用作词命中集合 |
| `GET /api/vocabulary/all` · [后端](../../yuanlu/app/api/vocabulary/all/route.ts) · [小程序](../../yuanlu-weapp-traditional/components/review/vocab-notebook/index.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 登录 | 无 | E(本人词条[]，含 vocabularyid,word,definition,status,proficiency,nextReviewAt 等) | 已有，同一列表派生待复习、掌握、筛选与排序 |
| `POST /api/vocabulary/add` · [后端](../../yuanlu/app/api/vocabulary/add/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/intensive-listening/index.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 登录；免费限量 | JSON：word,episodeid 必填；definition,contextSentence,translation,timestamp,speakUrl,dictUrl,webUrl,mobileUrl 可选 | E(新增词条)；重复400，累计/每日达限403及字符串业务码 | 已有。累计50、每日5，分别处理两种配额；以服务端为准 |
| `POST /api/vocabulary/status` · [后端](../../yuanlu/app/api/vocabulary/status/route.ts) · [小程序](../../yuanlu-weapp-traditional/components/review/vocab-notebook/index.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 登录且本人记录 | JSON：vocabularyid,status=LEARNING/MASTERED | E(更新结果) 加 message；400/403/404 | 已有；按返回更新本地卡片 |
| `POST /api/vocabulary/delete` · [后端](../../yuanlu/app/api/vocabulary/delete/route.ts) · [小程序](../../yuanlu-weapp-traditional/components/review/vocab-notebook/index.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 登录且本人记录 | JSON：vocabularyid | {success,message}；删除他人或无记录403/404 | 已有；成功后移出队列与词表 |
| `POST /api/vocabulary/review` · [后端](../../yuanlu/app/api/vocabulary/review/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/review/vocab-review/index.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 登录且本人记录 | JSON：vocabularyid,quality=0..3 | E(含 proficiency,nextReviewAt 的结果) | 已有；保存成功后应用服务端复习日期 |
| `GET /api/sentences/keys` · [后端](../../yuanlu/app/api/sentences/keys/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/intensive-listening/index.js) | 登录 | episodeid | E({subtitleIds,allTags}) | 新增；与剧集、用户绑定缓存 |
| `POST /api/sentences/toggle` · [后端](../../yuanlu/app/api/sentences/toggle/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/intensive-listening/index.js) | 登录；免费容量限制 | JSON：episodeid,startTime,endTime,enText；subtitleId?,zhText?；时间为秒 | E({saved,sentence,totalCount?…})；免费30句，容量墙403/SENTENCE_QUOTA_EXCEEDED | 新增；多入口共用收藏状态，失败回滚。切换动作不能盲目重试 |
| `GET /api/sentences/list` · [后端](../../yuanlu/app/api/sentences/list/route.ts) · [小程序](../../yuanlu-weapp-traditional/components/review/sentence-notebook/index.js) | 登录 | W 通常全取；服务端可接 episodeid,tag,from,to,q | E(句子数组)，id,episodeid,subtitleId,起止秒、中英、tags,note,proficiency,nextReviewAt 等，附可用语料片段信息 | 新增；识别信封，区分收藏 id 与字幕 id |
| `POST /api/sentences/meta` · [后端](../../yuanlu/app/api/sentences/meta/route.ts) · [小程序](../../yuanlu-weapp-traditional/components/sentence-tag-drawer/index.js) | 登录且本人记录 | JSON：id,tags?,note?；最多10标签、每个20字符，备注最多2000字符 | E(更新句子) 加 message | 新增；回写标签、笔记到句本及抽屉 |
| `POST /api/sentences/review` · [后端](../../yuanlu/app/api/sentences/review/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/review/deck/index.js) | 登录且本人记录 | JSON：id,quality=0..3 | E({proficiency,nextReviewAt,…}) | 新增；沿用词卡的评分交互，提交用句子 id |
| `POST /api/sentences/delete` · [后端](../../yuanlu/app/api/sentences/delete/route.ts) · [小程序](../../yuanlu-weapp-traditional/components/review/sentence-notebook/index.js) | 登录且本人记录 | JSON：id 整数 | {success,message}；无记录/无权按错误分支 | 新增；同步收藏态及复习队列 |
| `GET /api/speech/practice-data` · [后端](../../yuanlu/app/api/speech/practice-data/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/speech-eval/index.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/SpeechApi.kt) | 登录；专属集须会员 | id；W/A 另附 t 防缓存 | E({episode,subtitles,previousRecords,isTrialMode:false,isPremium,historyTotal})。字幕 startSeconds/endSeconds；免费近5条历史；详细历史及自录音频字段按权益下发 | 已有；补 isPremium/historyTotal。去除“只能练前5句”的假设，处理可空录音/明细 |
| `POST /api/speech/evaluate` · [后端](../../yuanlu/app/api/speech/evaluate/route.ts) · [小程序](../../yuanlu-weapp-traditional/components/voice/eval-card/index.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/SpeechApi.kt) | 登录；全局跟读日额 | JSON：episodeId,targetText,audioBase64；subtitleId?,rate 默认16000,scenario?；W 学习省略，复习显式 review | E({score,details,recognitionId})；额度耗尽 HTTP403，业务标志位于 error（另有 message） | A 的 EvaluateRequestDto 缺 scenario，复习会记成 learn；补场景及错误解析。提交包含评测和落库，不自动重发 |
| `GET /api/speech/quota` · [后端](../../yuanlu/app/api/speech/quota/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/review/practice/index.js) | 登录 | scenario=learn/review；非 review 归 learn | E({scenario,used,limit,remaining,exhausted,isPremium})；两入口同池。免费 limit=5，服务端另有1次缓冲；会员 remaining=null | 新增。以 exhausted 决定能否提交，不用客户端 limit-used 推算；两处显示同步 |
| `GET /api/speech/detail` · [后端](../../yuanlu/app/api/speech/detail/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/speech-eval/index.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/SpeechApi.kt) | 会员；本人记录或管理员 | id=recognitionid；W/A 附 t | E(历史评测明细 JSON)；无记录/明细404，权益/归属403 | 复用 SpeechApi；区分会员限制与历史记录已无明细 |
| `GET /api/speech/notebook` · [后端](../../yuanlu/app/api/speech/notebook/route.ts) · [小程序](../../yuanlu-weapp-traditional/components/review/pron-notebook/index.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/SpeechApi.kt) | 登录 | 无 | E({isPremium,weakThreshold,profile,phonemeStats,totalErrors,isTrialMode,errors}) | 已有；以试用切片和总数展示，不按本地角色整页锁死 |
| `GET /api/speech/errors` · [后端](../../yuanlu/app/api/speech/errors/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/review/practice/index.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/SpeechApi.kt) | 登录；免费有试用 | 无 | {success,data:[弱项记录及关联剧集、字幕],weakThreshold,totalErrors,isTrialMode}，免费最多3条；无权的专属集音频置空 | A 的 ErrorsResponseDto/仓库只消费列表，补齐顶层元数据，复习结算须能接受200试用数据 |
| `GET /api/speech/diagnostic` · [后端](../../yuanlu/app/api/speech/diagnostic/route.ts) · [小程序](../../yuanlu-weapp-traditional/components/review/diagnostic-report-card/index.js) | 会员 | 无 | E({phonemes,trend})，无权益403 | 新增诊断报告；与 notebook 自带的音素概览分开 |
| `GET /api/speech/leaderboard` · [后端](../../yuanlu/app/api/speech/leaderboard/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/review/leaderboard/index.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/SpeechApi.kt) | 登录 | period=daily/weekly，metric=count/score；默认 weekly,score | E({period,metric,entries,me,…}) | 已有；维持按周期×维度的缓存 |

### 6.5 学习路径、通知、支持、归因及微信交易

W 路径在 `pages/library/paths/{index,detail}.js`；通知在 `utils/api/notification.js`；反馈在 `pages/contact/index.js`；归因与交易在 `utils/{entry-source,track,visit-reporter,wxpay}.js`、`utils/api/auth.js`、`pages/subscription/orders/index.js`。Android 已有路径 CRUD 使用 ContentApi.kt、dto/LearningPathDtos.kt；消息、渠道统计和交易尚无对应 Android API。

| 方法、路径和源码 | 认证 | 请求 | 成功结构与错误分支 | Android 处理 |
|---|---|---|---|---|
| `GET /api/learning-paths/mine` · [后端](../../yuanlu/app/api/learning-paths/mine/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/library/paths/index.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 登录 | 无 | E(当前用户路径摘要[]，含 pathid,pathName,isPublic,itemCount 等) | 复用路径列表 |
| `GET /api/learning-paths/public` · [后端](../../yuanlu/app/api/learning-paths/public/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/library/paths/index.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 登录 | 无 | E(公开路径摘要[])；public 指路径可见范围 | 保留会话要求及游客引导 |
| `POST /api/learning-paths` · [后端](../../yuanlu/app/api/learning-paths/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/library/paths/index.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 登录；免费上限1条 | JSON：pathName,description?,isPublic? | E({pathid})；达限403/PATH_QUOTA_EXCEEDED | 复用；保存成功刷新 mine 并支持容量提示 |
| `GET /api/learning-paths/[pathid]` · [后端](../../yuanlu/app/api/learning-paths/%5Bpathid%5D/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/library/paths/detail.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 登录；本人或可见公开路径 | 路径整数 pathid | E(路径详情与 items[]、关联 episode 等)；私有路径非本人403，不存在404 | 已有；按 id 打开，空项与不可访问要分开 |
| `POST/PATCH /api/learning-paths/[pathid]` · [后端](../../yuanlu/app/api/learning-paths/%5Bpathid%5D/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/library/paths/detail.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 登录且所有者 | W POST 为 PATCH 别名，A PATCH；JSON：pathName,description?,isPublic? | {success,message} | 保留 PATCH 与跨页刷新 |
| `DELETE /api/learning-paths/[pathid]` · [后端](../../yuanlu/app/api/learning-paths/%5Bpathid%5D/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/library/paths/detail.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 登录且所有者 | 路径 pathid | {success,message} | 已有；成功后退出详情 |
| `POST /api/learning-paths/[pathid]/episodes` · [后端](../../yuanlu/app/api/learning-paths/%5Bpathid%5D/episodes/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/library/paths/detail.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 登录且所有者 | 路径 pathid，JSON：episodeid | {success,message}；重复/无权/单集不存在有独立分支 | 保留添加后刷新 |
| `DELETE /api/learning-paths/[pathid]/episodes/[itemId]` · [后端](../../yuanlu/app/api/learning-paths/%5Bpathid%5D/episodes/%5BitemId%5D/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/library/paths/detail.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 登录且所有者 | 路径 pathid,itemId（路径条目 id） | {success,message}；无权/无条目有独立分支 | 已有；不要传 episodeid 替代 itemId |
| `GET /api/episode/search-for-path` · [后端](../../yuanlu/app/api/episode/search-for-path/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/library/paths/detail.js) · [Android](../app/src/main/java/com/wxkzd/yuanlu/data/remote/ContentApi.kt) | 登录 | query；空串返回空数组 | E(可添加的剧集摘要[]) | 沿用路径编辑器搜索 |
| `POST /api/learning-paths/generate` · [后端](../../yuanlu/app/api/learning-paths/generate/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/library/paths/index.js) | 登录且会员 | JSON：topic | E({pathid,pathName,itemCount})；403 权益、生成失败可503 | 新增生成和回流；结果未知时先刷新路径列表，避免重复创建 |
| `GET /api/notification/list` · [后端](../../yuanlu/app/api/notification/list/route.ts) · [小程序](../../yuanlu-weapp-traditional/utils/api/notification.js) | 登录 | 无 | 裸 {notifications,unreadCount}；服务端全量，W 分页在本地 | 新增；列表与 Tab 红点共用计数 |
| `POST/PATCH /api/notification/read` · [后端](../../yuanlu/app/api/notification/read/route.ts) · [小程序](../../yuanlu-weapp-traditional/utils/api/notification.js) | 登录且本人 | W POST 为 PATCH 别名；JSON：notificationId 或 all:true | {success:true}；单条错误可403/404 | 新增；更新列表与未读数 |
| `POST/DELETE /api/notification/delete` · [后端](../../yuanlu/app/api/notification/delete/route.ts) · [小程序](../../yuanlu-weapp-traditional/utils/api/notification.js) | 登录且本人 | W POST 为 DELETE 别名；JSON：notificationIds 数组；后端亦收 notificationId 或 all | {success:true,count?} | 新增；按确认的消息删除，保留 DELETE body 或等价 POST |
| `POST /api/contact` · [后端](../../yuanlu/app/api/contact/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/contact/index.js) | 公开 | JSON：email,subject,message | {success,message}；参数/邮件发送失败另返错误 | 新增表单，保留输入与错误反馈 |
| `POST /api/track` · [后端](../../yuanlu/app/api/track/route.ts) · [小程序](../../yuanlu-weapp-traditional/utils/track.js) | 可选会话 | JSON：eventType,source,metadata?，事件名须在白名单 | 成功204空体；非法事件400，部分记录失败也204 | 复用业务事件语义；不要把204当 JSON 或支付成功凭据 |
| `POST /api/track-visit` · [后端](../../yuanlu/app/api/track-visit/route.ts) · [小程序](../../yuanlu-weapp-traditional/utils/visit-reporter.js) | 可选会话 | JSON：path | 204空体；当前记录路径固定加 wxapp/ 前缀 | Android 不能直接套用同一渠道归因；见待决事项 |
| `GET /api/wxacode` · [后端](../../yuanlu/app/api/wxacode/route.ts) · [小程序](../../yuanlu-weapp-traditional/utils/entry-source.js) | 公开读 | scene 短码 | E({scene,targetType,episodeId,articleNo})；非法400、未找到404 | 用于微信入站码解析；Android 自身分享使用原生深链目标，不能假设自动取得 scene |
| `POST /api/user/wx/bind` · [后端](../../yuanlu/app/api/user/wx/bind/route.ts) · [小程序](../../yuanlu-weapp-traditional/utils/api/auth.js) | 登录 + 微信小程序一次性 code | JSON：code | {success,message} 或 400；服务端交换并保存微信绑定信息，不向客户端发 sessionKey | 仅微信购买准备步骤；Android 手机/邮箱登录无需此接口 |
| `POST /api/wxpay/order` · [后端](../../yuanlu/app/api/wxpay/order/route.ts) · [小程序](../../yuanlu-weapp-traditional/utils/wxpay.js) | 登录 + 已建立微信支付身份 | JSON：planKey,buyQuantity(1..99) | E({outTradeNo,signData,paySig,signature})；金额与 SKU 在服务端生成 | 仅供小程序虚拟支付签名；Android 原生支付协议待确认 |
| `GET /api/wxpay/orders` · [后端](../../yuanlu/app/api/wxpay/orders/route.ts) · [小程序](../../yuanlu-weapp-traditional/pages/subscription/orders/index.js) | 登录 | 无 | E({orders:[{outTradeNo,planKey,planName,buyQuantity,amountYuan,daysGranted,status,statusLabel,createAt}]})；仅当前账号微信订单，按时间倒序最多100条 | 可承接已有微信订单（金额为元字符串）；Android 新渠道订单范围需产品确认 |

### 6.6 后端事项与用户决策

| 编号 | 从当前源码可确认的差异 | 用户决定、建议与依赖 |
|---|---|---|
| B1 专属内容的跨端一致性 | lib/data.ts 的内部详情读取只转发 Cookie；lib/podcast-service.ts 的个性化只读 auth()。频道详情的媒体组装另走 core/channel/channel.service.ts，未见与详情相同的专属媒体过滤。Android 有权会话可能在不同入口得到不同资源或状态。 | **用户已确认（是，2026-11-28）**：服务端应统一传递已验证的访问者（支持 Bearer）并复用专属资源筛选，敏感资源最终由服务端控制。改动落点在 `yuanlu` 仓库（需另行授权改动后实施）；验收用同一专属集对照游客、免费、会员、管理员和过期账号，包括字幕、封面/音频投影、PDF 及播客收藏态。 |
| B2 收藏归属 | 本人资料库依赖会话，两个目标的旧版 find-unique 与表单增删仍依赖客户端 userid，读写归属约束不一致。 | **用户已确认（是，2026-11-28）**：服务端将旧版读写路由统一绑定当前会话用户，并保留既有客户端字段的兼容过渡；改动落点在 `yuanlu` 仓库（需另行授权改动后实施）。在此之前移动端继续固定使用当前账号并在换号时清缓存。 |
| B3 原生支付及订单 | 已有微信小程序 bind→order→requestVirtualPayment→权益轮询，以及网页版爱发电支付（`https://ifdian.net/order/create` 四档 `WEEKLY/MONTHLY/QUARTERLY/YEARLY` + `remark=userid` → `/api/afdian/webhook` 自动激活 + `/api/user/subscription/recover` 自助找回）。 | **用户已确认（2026-11-28）：Android 支付走爱发电网页版相同渠道**。任务 09 直接复用网页版爱发电套餐（`lib/afdian-plans.ts`、`subscribe-client.tsx`）、外跳支付与 `GET /api/user/subscription/status` 回前台/轮询/手动刷新，并接入 `POST /api/user/subscription/recover`（订单号+可选金额）自助找回，无需新建后端下单接口。见 [套餐规则](../../yuanlu/lib/afdian-plans.ts)、[网页订阅页](../../yuanlu/app/%28main%29/auth/subscribe/subscribe-client.tsx)、[爱发电恢复](../../yuanlu/app/api/user/subscription/recover/route.ts)。 |
| B4 来源与会话 | track-visit 固定将 path 记为 wxapp/；移动 JWT 与 Web 的强制下线版本语义有差别。 | **用户已确认并授权修改 `yuanlu`（2026-11-28）**：B4-1 `/api/track-visit` 新增可选 `platform: "android"` 写入 `android/` 前缀（缺省保持 `wxapp/` 兼容老小程序）；B4-2 移动 JWT 签发写入 `sessionVersion`，校验仅当 Token 含 `sessionVersion` 且与库内不一致时返 401（温和兼容老 Token）。 |
| B5 游客与缓存策略 | 公开集详情、字幕和下载返回的资源及限制各不相同；180 秒试听系页面控制。离线文件一旦落盘，不会随签名 TTL 自动删除。 | **用户已确认（2026-11-28）**：B5-1 游客 180 秒保持客户端拦截；B5-2 离线音频采用**方案 C（严格随到期与退出失效）**，Android 侧按账号隔离并在退出、换号或服务端确认非会员/到期时自动清理并禁用离线命中（断网保留同账号有效会话缓存以支持飞行模式）。 |
| B6 邮箱建号 | 两端客户端均先验码再注册；在本快照的注册处理器未见对这次验码结果的服务端绑定。 | **用户已确认并授权修改 `yuanlu`（2026-11-28）**：采用服务端无感加固，`verify-code` 验证成功后记录已验状态，`sign-up` 校验有效已验记录并在建号后一次性删除，兼容既有客户端请求参数。 |

**待确认的运行事实**包括生产部署是否等同上述提交、真实账号/SKU 和商户配置、专属与带词级时间戳的测试资源、OSS/CDN 实际签发与过期响应、并发/弱网时进度及评测的重复写入表现。此次只核对本地源码，没有调用线上接口、产生订单或写入数据库。建议下一次联调以脱敏样本验证这些边界。

开发顺序与验收见 [任务板](BOARD.md)。
