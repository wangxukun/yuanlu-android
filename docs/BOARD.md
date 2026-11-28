# 远路播客 Android 迁移任务板

## 当前交接 · 2026-11-28

**任务 06（复习主 Tab 与句子数据闭环）已完成验收并准备结项提交，即将进入任务 07（对齐精听、评测、句子跟读与发音诊断）；`yuanlu` 后端 B1/B2/B4/B6 改动已由用户提交、推送并发布至线上。**

| 交接项 | 记录 |
|---|---|
| Git | Android 当前分支 `feature/weapp-migration`，基于任务 05 提交 `4027297`，任务 06 改动未提交；`.idea/deploymentTargetSelector.xml`、`.idea/doNotAskNotifications.xml` 保持不提交。参考 Worktree `yuanlu-weapp-traditional` 为 detached HEAD `3b94b8e62318b8c80537298a176171effd4bb972`（干净）。后端 `yuanlu` 分支 `feat/android-app`（基于 `476df311ddadd4b543565b705250995282369fa3`）已完成 B1/B2/B4/B6 16 处改动（未提交、未推送/部署）。 |
| `yuanlu` 后端改动（已获授权） | 1. **B1 专属资源一致**：`lib/data.ts` 统一转发 `Cookie` + `Authorization`（含 `fetchEpisodeById` 供字幕/PDF 内部取数）；`lib/podcast-service.ts` 改用 `authWithMobile()`；`core/channel/channel.service.ts` 接入 `authWithMobile()` + `isPremiumUser()` 对无权用户剥离专享剧集媒体；`app/api/episode/transcript-preview/route.ts` 补 `canAccessEpisode` 门禁。<br>2. **B2 收藏归属**：`app/api/{podcast,episode}/favorite/{find-unique,insert,delete}/route.ts` 全部接入 `requireAuth()` 并以会话 `userid` 为唯一归属，兼容旧客户端传 `userid` 参数但对跨号越权返回 403。<br>3. **B4-1/B4-2**：`app/api/track-visit/route.ts` 支持可选 `platform: "android"`（或 `X-Client-Platform`）写入 `android/` 前缀，缺省维持 `wxapp/`；`mobile-token.service.ts`、`auth/mobile/token/route.ts`、`guard.ts` 写入并温和校验 `sessionVersion`（仅对带版本号的新 Token 执行踢下线，存量老 Token 兼容放行）。<br>4. **B6 邮箱注册无感加固**：`app/api/auth/verify-code/route.ts` 验证通过后覆写 `VERIFIED:` 前缀并设 10 分钟注册窗口；`app/api/auth/sign-up/route.ts` 强制核验并在事务内建号后一次性删除验证码记录，无需改动 DB 表结构与客户端参数。<br>校验：`npx tsc --noEmit` 与受改动 16 个文件的 `npx eslint` 均 **0 错误**。 |
| 任务 06 交付范围（Android） | 17 个修改生产文件 + 12 个新增生产文件（`SentenceDtos.kt`、`SentenceCore.kt`、`SentenceCenter.kt`、`SentenceClipPlayer.kt`、`SentenceTagDrawer.kt`、`SentenceNotebookViewModel.kt`、`SentenceNotebookScreen.kt`、`SentenceShadowingViewModel.kt`、`SentenceShadowingScreen.kt`、`SentenceDeckViewModel.kt`、`SentenceDeckScreen.kt`、`ReviewHubScreen.kt`）+ 新增单测 `SentenceReviewLoopTest.kt` 与真机 UI 测试 `ReviewHubAndSentenceTest.kt`。 |
| 已实现（任务 06） | 1. 复习主 Tab 与生词本对齐：`MainScreen.kt` 第三 Tab 升级为「复习」，`ReviewHubScreen` 顶部三 Tab 图标居左对齐小程序；`VocabularyScreen` 移除顶部冗余标题/描述、将「开始复习」重构为全宽居中按钮，并新增免费用户「生词本容量 / 今日收藏生词」双栏 `QuotaStatusCard`。<br>2. 共享句子数据源与双入口同步：对接 `/api/sentences/{keys,toggle,list,meta,review,delete}` 全部 6 接口；单例 `SentenceCenter`（含登出/换号自动清空）打通精听页与语音评测页书签收藏及 `SentenceTagDrawer` 编辑，支持乐观更新与 403/断网回滚。<br>3. 句子本与多源原声修复：`SentenceNotebookScreen/ViewModel` 严格复刻小程序视觉（去除左上标题、补齐三指标卡图标、深绿「复习计划已就绪」横幅与全宽白底「开始复习」、免费用户「句子本容量 / 今日复习评测」双栏 `QuotaStatusCard`、统一控板单行搜索框/剧集下拉/「卡片详情｜简洁清单」切换/标签筛选、卡片详情 5 图标 + 折叠译文笔记、简洁清单单卡序号 + 3 图标）；`SentenceClipPlayer` 对齐小程序 `utils/audio-clip.js` 音源优先级（本机离线音频 → `/api/episode/subtitles` 15 分钟缓存剧集完整签名直链与缺失 `endTime` 字幕三阶校准 → `/api/episode/detail` 兜底 → 末尾才回退 `clipAudioUrl` 并从切片 `0ms` 起播而非用剧集时间轴 `clipOffset` 越界 seek），同时通过 `OnSeekCompleteListener` 护航远程 HTTP Range 异步 seek（避免缓冲期瞬时 `!isPlaying` 误杀播放器）并支持单句循环，根治部分句子点击无声问题。<br>4. 影子跟读、刷句复习与发音诊断卡复刻：新增独立 `SentenceShadowingScreen/ViewModel`（注册 `SentenceShadowingNav`，按收藏句列表 `(1/N)` 遍历、顶部 5 圆钮 `AI朗读/原声播放/慢速播放/收藏书签/单句循环`、衬线英文字体与内联 `文A` 译文开关、`scenario="review"` 评测与配额预检、底部 `上一句/下一句/完成跟读`）；重构 `SentenceDeckScreen/ViewModel` 严格复刻小程序刷句页；发音弱项本新增 `DiagnosticReportCard`（「AI 发音诊断报告」卡 + 右上角琥珀 `PRO` 徽章、空态「诊断数据积累中」、有数据态免费 Top3+专项建议/其余锁定引导、PRO Top10 + `/api/speech/diagnostic` 近 6 个月进步曲线）。 |
| 已执行的构建和测试（任务 06） | `:app:testDebugUnitTest` 通过，**30 套件 244 条（0 失败、0 错误、0 跳过）**（`SentenceReviewLoopTest` 覆盖 SRS/高亮/四路筛选/跨页同步与失败回滚/刷句重练/6 接口解析/`SentenceClipPlayer` 缺失 `endTime` 字幕校准）。`:app:assembleDebug`、`:app:assembleDebugAndroidTest` 通过，已安装至华为 LYA-AL00（Android 10）；`adb shell am instrument` 直跑真机仪器化测试 **19/19 通过**：`ReviewHubAndSentenceTest`（7/7，覆盖句子本双模式/双栏配额卡/标签笔记抽屉/影子跟读 5 钮与完成跟读/刷句复习翻面打卡总结/生词本双栏配额卡/AI 发音诊断报告卡空态与锁定态）、`EpisodeDetailComponentsTest`（4/4）、`DiscoverAndSearchScreenTest`（3/3）、`PlaybackServiceTest`（1/1）、`FullScreenPlayerQueueTest`（1/1）、`ProfileScreenSubscriptionTest`（3/3）。 |
| 未执行的线上真机手工验收 | 1. Android 真机线上账号复测：精听页收藏句子 → 切语音评测页核对同一句书签即时同步 → 切第三 Tab「复习→句子本」编辑标签/笔记、筛选、播放跨集原声、进刷句卡流完成四档打卡与重练、删除句子；<br>2. `yuanlu` 后端改动尚未部署到线上服务器，B1/B2/B4/B6 需待后端提交部署后做跨端线上实测。 |
| 下一位 AI 工具 | 等待用户确认 `yuanlu` 后端改动提交意见及任务 06 真机验收授权后，再提交任务 06 并进入任务 07 · 对齐精听、评测、句子跟读与发音诊断。 |

两阶段源码审计已完成。第一阶段核对页面，第二阶段对照服务端路由、服务层与两端实际调用。W/app.json 的 29 个页面中，**6 个主流程已实现、14 个部分实现、9 个未实现**。锁屏播放、音频互斥、账号权限和真实接口效果等跨页结果另外列为**待验证**。这些数字按页面主流程统计，不代表通过验收的比例。证据、Git 快照、路径缩写与完整矩阵见 [迁移规格](MIGRATION_SPEC.md)。

| 事项 | 状态 | 交接依据 |
|---|---|---|
| 基准和已有实现盘点 | 源码审计已完成 | W 的固定提交 3b94b8e62318b8c80537298a176171effd4bb972；Android 的 feature/weapp-migration 起点 944534413de6510a2ffa79f0e988e77ebbfafa64。既有 IDE 差异、AGENTS.md 的暂存/工作区状态见规格第 1 节 |
| 后端接口契约 | 源码审计已完成 | 后端 feat/android-app @ 476df311ddadd4b543565b705250995282369fa3。规格第 6 节逐项列出 84 个路径的守卫、输入、响应和适配。部署版本、实际网络样本、账号及支付渠道待确认 |
| 构建、自动化测试、真机和视觉对照 | 任务 02 主流程已验证 | 任务 02 的构建、单测和真机结果见当前交接。其余模块按各任务验收。 |

## 建议开发顺序

01 的源码审计已完成。02 的客户端实现、单测和真机主流程联调已完成，边界场景见当前交接。03–11 待开发或待验收。04 的公开发现页和 03 的播放器实机基线可独立进行。B1–B6 是需要决定的后端事项，仅影响对应功能。

| 顺序 / 任务 | 依赖与改动落点 | 完成条件 |
|---|---|---|
| 01 · 接口源码审计（已完成） | 固定 W、Android 客户端及当前 S 工作树 | 逐项列出处理器、调用方及 Android 适配要求；已确认共享评测日额、历史试用裁剪、资源 TTL、进度/通知别名与资料写入。线上样本留给模块联调 |
| 02 · 接入只读订阅状态（DONE） | 依赖 01；沿用 AuthApi、AuthRepository、tokenFlow，使用 GET /api/user/subscription/status 驱动“我的”角色标识 | Debug 构建、200 条单测、真机 UI 边界测试（含管理员/自然到期/断网重试/退出回游客）及线上回前台刷新/换号已通过，用户确认结项。 |
| 03 · 核实后台服务并补播放队列与续播（DONE） | 先实机复核现有链路；依赖 01 的进度/听时契约，专属用例另依赖 02/B1。落点 K/core/media、K/feature/player 及 K/Navigation.kt | 已完成后台服务 `MediaController` 接线与 `MediaMetadata`、单集/路径队列与上下集切换、切集字幕联动、本地续播缓存及进度/听时上报加固；213 条单测与 5 条真机仪器化测试通过，用户确认验收通过。 |
| 04 · 对齐发现、频道与搜索（DONE） | 依赖 01 的频道/搜索契约。沿用 K/feature/discover，注册独立搜索目的地 | 已对接 `/api/channels` 同源频道与封面/计数、按播客真实 tags 派生筛选、补齐内联搜索栏与独立搜索页 `SearchNav` 并修复同名频道重试与单次路径编码；219 条单测与 8 条真机测试通过，用户确认验收通过。 |
| 05 · 补齐剧集详情、离线与文稿（DONE） | 依赖 01–03；离线策略已按 B5-2 方案 C 落地。沿用 K/feature/player、content 仓库与“我的”离线容量入口；参考 W/utils/download-manager.js、W/components/{transcript-preview,ai-deep-dive} | 已完成离线音频缓存（含 B5-2 账号隔离/退出/到期自动清理）与「我的」容量清理、免费版式预览与会员 A5 PDF 打开/导出、AI 精讲探测与生成、评论删除/举报及分享落地深链；238 条单测与 12 条真机仪器化测试通过，用户确认验收通过。 |
| 06 · 复习主 Tab 与句子数据闭环（DONE） | 依赖 01–02 的句子、配额和权限。组合现有 K/ui/main/MainScreen.kt、feature/vocabulary、feature/pronunciation；把精听/评测收藏动作接到同一数据源 | 已将第三 Tab 升级为「复习」（生词/句子/发音弱项三 Tab），建成共享 `SentenceCenter` 与精听/评测双入口收藏及失败回滚、标签/笔记抽屉、小程序 1:1 复刻句子本（双视图/单句循环/多源音频回退）、独立影子跟读页、刷句复习页、生词/句子双栏配额卡及 AI 发音诊断报告卡；244 条单测与 19 条真机仪器化测试通过，用户确认验收通过。 |
| 07 · 对齐精听、评测、句子跟读与发音诊断 | 依赖 01–03、06。复用 K/feature/intensive、voice、pronunciation 的状态、WavRecorder 与 SpeechEvalCard | 游客试听边界与登录后恢复符合核实契约；有无词级时间均能听写/定位。学习/复习用各自 scenario 预检并刷新同一日池，处理 used=5 尚有缓冲、exhausted 及会员 remaining=null；测试录音权限、拒绝重试、超时、历史回放、免费近5条历史与最多3条弱项试用结算。句子跟读与弱项达标返回后刷新，诊断报告和达人榜可达 |
| 08 · 学习路径、个人中心、报表与“我的” | 依赖 01–02，收藏句数另依赖 06、离线容量依赖 05。沿用 K/feature/learningpath、profile | 基础收藏、历史、路径编辑/播放及账号绑定回归；验证首次资料/头像保存。补路径创建配额与 AI 生成；“我的”有收听分钟、掌握生词、收藏句子、连续打卡。个人中心可进报告，免费近七日与会员长周期、热力图及建议均按真实数据呈现 |
| 09 · 订阅、订单及权益回流 | 读取权益依赖 02；已确认走网页版同款爱发电渠道（B3），复用 `https://ifdian.net/order/create`（四档 `WEEKLY/MONTHLY/QUARTERLY/YEARLY` + `remark=userid`）、`GET /api/user/subscription/status` 回前台/轮询/手动刷新及 `POST /api/user/subscription/recover` 自助找回；订单页承接既有 `GET /api/wxpay/orders` 或按确认范围展示 | 档位/时长/留言 `userid` 与网页版一致；覆盖跳转爱发电、取消、重复点击、回前台/轮询检测 `expiryAt` 到账与续费、超时手动刷新及凭订单号/金额自助找回 |
| 10 · 消息、关于、联系与平台入口 | 消息和匿名表单依赖 01；访问统计独立渠道依赖 B4；分享和扫码目标复用 K/Navigation.kt、MainActivity.kt。对照 W/utils/notification-core.js 和 W/pages/{notifications,about,contact} | 类型过滤、单条/全部已读、删除与 Tab 红点同步，点击支持的目标能返回。关于→联系完整可提交；公众号三个承接位、分享/深链和注册来源按确认的 Android 方式落地；区分访问与转化事件 |
| 11 · 按矩阵验收 | 每个模块交付时即跑对应回归，最后汇总 29 行。使用现有测试与尺寸/深浅主题对照 | 为每项记录源码状态、构建/测试结果和运行证据。重点复走“发现→单集→精听→收藏句→复习”，“评测→弱项→闯关”，“会员入口→订单→返回解锁”。检查离线、登录切换、前后台及键盘/系统栏遮挡 |

## 后端事项与用户决策

| 事项 | 状态与决定 / 影响范围 |
|---|---|
| B1 · 专属资源 | **用户已确认并授权修改 `yuanlu`**：修正服务端内部取数对 Bearer 身份的传递（`lib/data.ts`、`lib/podcast-service.ts` 等），并统一频道、剧集、字幕/PDF 的权益投影。 |
| B2 · 收藏归属 | **用户已确认并授权修改 `yuanlu`**：将旧收藏读写路由（`podcast/episode` 的 `find-unique` / `insert` / `delete`）统一绑定当前会话用户，保留旧客户端传参兼容过渡。 |
| B3 · Android 支付 | **用户已确认（走爱发电网页版相同渠道）**：任务 09 直接复用网页版爱发电方案（`https://ifdian.net/order/create` 四档 `WEEKLY/MONTHLY/QUARTERLY/YEARLY` + `remark=userid` 外跳支付，Webhook 自动发放，回前台/轮询 `GET /api/user/subscription/status` 比对 `expiryAt` 到账/续费，支持 `POST /api/user/subscription/recover` 自助找回），**无需新增后端支付下单接口**。 |
| B4 · 渠道与撤销 | **用户已确认并授权修改 `yuanlu`**：B4-1 访问统计 `/api/track-visit` 支持独立 `android/` 前缀（默认保持 `wxapp/` 兼容老小程序）；B4-2 移动 JWT 补 `sessionVersion` 温和兼容（仅对携带 `sessionVersion` 的新 Token 执行版本比对踢下线，兼容老 Token）。 |
| B5 · 游客与离线 | **用户已确认**：B5-1 游客 180 秒试听保持客户端拦截（不改后端）；B5-2 离线音频采用**方案 C（严格随到期与退出失效）**，已在 Android 任务 05 按 `userid` 隔离并在退出/换号/服务端确认非会员（含到期）时清空禁用。 |
| B6 · 邮箱注册 | **用户已确认并授权修改 `yuanlu`**：采用服务端无感加固（`verify-code` 校验通过后落库标记/窗口期，`sign-up` 核验已验证状态后一次性消费删除验证码，兼容老客户端请求参数）。 |

详细证据与运行待确认项见 [迁移规格第 6 节](MIGRATION_SPEC.md)。目前 `yuanlu` 后端尚未改动。
