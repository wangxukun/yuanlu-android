# 远路播客 Android 迁移任务板

## 当前交接 · 2026-11-28

**任务 06 已结项提交（`dc8e7bc`）；任务 07（对齐精听、评测、句子跟读与发音诊断）代码实现、单测与真机仪器化测试已全部通过，新包已安装至真机，待用户线上手工验收后提交；`yuanlu` 后端 B1/B2/B4/B6 改动已由用户提交、推送并发布至线上。**

| 交接项 | 记录 |
|---|---|
| Git | Android 当前分支 `feature/weapp-migration`，基于任务 06 提交 `dc8e7bc`，任务 07 改动未提交；`.idea/deploymentTargetSelector.xml`、`.idea/doNotAskNotifications.xml` 保持不提交。参考 Worktree `yuanlu-weapp-traditional` 为 detached HEAD `3b94b8e62318b8c80537298a176171effd4bb972`（干净）。后端 `yuanlu` B1/B2/B4/B6 已由用户提交、推送并发布至线上。 |
| 任务 07 交付范围（Android） | 修改 9 个生产文件（`SpeechRepository.kt`、`SpeechRepositoryImpl.kt`、`IntensiveListeningViewModel.kt`、`IntensiveListeningScreen.kt`、`Navigation.kt`、`ReviewHubScreen.kt`、`SpeechEvalViewModel.kt`、`SpeechEvalScreen.kt`、`SpeechEvalCard.kt`、`WeaknessPracticeViewModel.kt` 共 10 处）+ 新增单测 `Task07SpeechAndIntensiveTest.kt`。 |
| 已实现（任务 07） | 1. **精听页游客 180 秒试听边界与登录后自动恢复**：`IntensiveListeningViewModel` 监听 `tokenStore.tokenFlow` 追踪游客态，播放触达 `180_000ms` 自动暂停并弹出「试听 3 分钟已结束」去登录弹窗（点击 180 秒后字幕亦拦截提示登录）；非专属剧集允许游客在 0–180 秒内正常播原声；游客态触发登录返回后自动重拉完整字幕、音频与句子收藏集合；有无词级时间戳均保持听写/定位可用。<br>2. **学习/复习共享评测日池与 +1 缓冲口径对齐**：`SpeechQuotaInfo` 补全 `remaining: Int?`、`isPremium`、`displayUsed`（展示上限封顶 `limit`）；`SpeechEvalViewModel`（`scenario="learn"`）、`WeaknessPracticeViewModel`（`scenario="review"`）与 `SentenceShadowingViewModel`（`scenario="review"`）均在加载时预检 `GET /api/speech/quota?scenario=...`、评测后刷新同一日池；仅在 `quota.exhausted == true` 时拦截（保留后端 `used=5, exhausted=false` +1 缓冲，会员 `remaining=null` / `isPremium=true` 不限次），HTTP 403 立即标为 `exhausted=true`；语音评测页顶部新增免费用户今日剩余配额与近 5 条历史试用提示胶囊。<br>3. **音频互斥与历史明细 403/404 区分**：`SpeechEvalViewModel` 与 `WeaknessPracticeViewModel` 注入全局 `PlayerController`，开始录音与播放原声/AI 音频前自动暂停全局播客播放；`GET /api/speech/detail` 明确区分 403（会员专属逐词音素明细提示）与 404（无逐词明细）。<br>4. **跟读/弱项返回自动刷新**：`ReviewHubScreen` 监听 `Lifecycle.Event.ON_RESUME`，从影子跟读、弱项闯关或语音评测页返回复习主 Tab 时自动刷新句子本与发音弱项本状态；诊断报告卡与发音达人榜链路保持可达。 |
| 已执行的构建和测试（任务 07） | `:app:testDebugUnitTest` 通过，**31 套件 248 条（0 失败、0 错误、0 跳过）**（新增 `Task07SpeechAndIntensiveTest` 覆盖 `SpeechQuotaInfo` 缓冲/会员口径、`QuotaStatusCard` 80%/100% 阈值、`DiagnosticReportCard` 音素提示归一化及 `SpeechRepositoryImpl` `scenario` 传参/诊断 403）。`:app:assembleDebug`、`:app:assembleDebugAndroidTest` 通过，已安装至华为 LYA-AL00（Android 10）；`adb shell am instrument` 直跑真机仪器化测试 **19/19 通过**：`ReviewHubAndSentenceTest`（7/7）、`EpisodeDetailComponentsTest`（4/4）、`DiscoverAndSearchScreenTest`（3/3）、`PlaybackServiceTest`（1/1）、`FullScreenPlayerQueueTest`（1/1）、`ProfileScreenSubscriptionTest`（3/3）。 |
| 未执行的线上真机手工验收 | 1. 游客态进非专属剧集精听页播放至 180 秒（或点 180 秒后字幕）触发试听弹窗 → 登录后自动恢复完整字幕与音频；<br>2. 免费账号在精听语音评测（`learn`）、影子跟读（`review`）、弱项闯关（`review`）间验证共享 5 次/日池（含 `used=5` 缓冲与 `exhausted` 拦截）、录音/原声与全局播客音频互斥、免费近 5 条历史回放及 403 会员提示；<br>3. 弱项闯关达标或句子跟读完成后返回「复习」Tab 核对列表与配额自动刷新，核对 AI 发音诊断报告与发音达人榜入口；<br>4. 结合已发布的线上后端顺带抽检 B1（专属资源）、B2（收藏归属）、B4（统计/踢下线）实效。 |
| 下一位 AI 工具 | 等待用户确认任务 07 真机验收通过后，再提交任务 07 并进入任务 08 · 学习路径、个人中心、报表与“我的”。 |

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
| 07 · 对齐精听、评测、句子跟读与发音诊断（DONE） | 依赖 01–03、06。复用 K/feature/intensive、voice、pronunciation 的状态、WavRecorder 与 SpeechEvalCard | 已补齐精听页游客 180 秒试听边界与登录后自动恢复、学习（`learn`）/复习（`review`）共享日池预检刷新与 +1 缓冲/会员无上限口径、录音与原声播放对全局 `PlayerController` 音频互斥、`GET /api/speech/detail` 403/404 区分及跟读/弱项返回自动刷新；248 条单测与 19 条真机仪器化测试通过，用户确认验收通过。 |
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

详细证据与运行待确认项见 [迁移规格第 6 节](MIGRATION_SPEC.md)。`yuanlu` 后端 B1/B2/B4/B6 已提交并发布至线上。
