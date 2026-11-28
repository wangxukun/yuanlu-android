# 远路播客 Android 迁移任务板

## 当前交接 · 2026-11-28

**任务 03（后台服务、播放队列与续播）已完成（DONE）；下一任务为 04 · 对齐发现、频道与搜索。**

| 交接项 | 记录 |
|---|---|
| Git | Android 当前分支 `feature/weapp-migration`，准备提交任务 03（基于 `07768a7`）。参考 Worktree `yuanlu-weapp-traditional` 为 detached HEAD `3b94b8e62318b8c80537298a176171effd4bb972`（干净），后端 `yuanlu` 位于 `feat/android-app` `476df311ddadd4b543565b705250995282369fa3`（未改动）。 |
| 任务 03 交付范围 | 14 个生产 Kotlin 文件（含新增 `LocalProgressStore.kt`）、3 个 JVM 测试文件（含新增 `PlaybackQueueAndResumeTest.kt`）、2 个真机仪器化测试文件（`PlaybackServiceTest.kt`、`FullScreenPlayerQueueTest.kt`）及本任务板。IDE 本地改动 `.idea/deploymentTargetSelector.xml` 与未跟踪 `.idea/doNotAskNotifications.xml` 保持不提交。 |
| 已实现（任务 03） | 1. 后台服务与媒体会话：`PlaybackService` 配置回跳 `MainActivity` 的 `sessionActivity` 及 `onTaskRemoved` 暂停退出/播放保活策略；`PlayerController` 起播/恢复时懒连接 `MediaController` 至 `PlaybackService`，并为每条 `MediaItem` 填充标题/播客名/封面 `MediaMetadata`。<br>2. 播放队列与切集联动：`PlayerState` 暴露 `queue`/`currentQueueIndex`/`hasPrevious`/`hasNext`；单集起播携带同播客相关剧集入队（支持后到追尾无打断合并），学习路径按洗牌后首集续播；`FullScreenPlayerScreen` 与 `Navigation.kt` 替换原占位 Toast 为「播放列表」底部弹层及真实上一集/下一集切集；修复队列自动切集时「播完本集/按集数」睡眠定时未暂停问题；`IntensiveListeningViewModel` 监听切集自动重载剧集与字幕，`PlayerViewModel`/精听高亮均绑定当前剧集 ID。<br>3. 本地续播与上报加固：新增按账号隔离的 DataStore 本地进度缓存 `LocalProgressStore`（每账号 LRU 50 条）与统一 `PlaybackResumePolicy`（跳过 ≤30s、距尾 ≤15s、已完播，断网未同步优先本地）；`ProgressReporter` 修复游客切集误发远端请求、补齐队列自动连播距尾 ≤5s 记 `isFinished=true`、加 `Mutex` 串行化 PATCH 防乱序覆盖；`ListeningTimeReporter` 改为按令牌追踪会话，播放中登出/换号立即停表并丢弃上一账号未上报秒数，防重复生命周期双计。 |
| 已执行的构建和测试 | `:app:testDebugUnitTest` 通过，**213 条（0 失败、0 错误、0 跳过）**（新增 13 条覆盖队列逻辑、睡眠结算、断点续播/LRU、游客切集防泄漏、自动连播完播标记、断网本地同步、PATCH 串行序及听时重复事件/换号隔离）。`:app:assembleDebug`、`:app:assembleDebugAndroidTest` 通过，已安装至华为 LYA-AL00（Android 10）。通过 `adb shell am instrument` 直跑真机仪器化测试 **5/5 通过**：`PlaybackServiceTest`（1/1）、`FullScreenPlayerQueueTest`（1/1）、`ProfileScreenSubscriptionTest`（3/3）。用户确认任务 03 验收通过。 |
| 阻塞与待验证 | 任务 03 已结项（专属剧集用例另依赖 B1，离线保留策略见 B5）。后续任务的后端决策仍见 B1–B6。 |
| 下一位 AI 工具 | 进入任务 04：对接 `/api/channels` 统一发现与全部频道排序/封面/计数、按播客真实 tags 派生发现筛选标签、补独立搜索结果页与内联关键词带入，并修复频道详情同名失败重试。 |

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
| 04 · 对齐发现、频道与搜索 | 依赖 01 的频道/搜索契约。沿用 K/feature/discover，注册独立搜索目的地 | 发现与全部频道读同源排序、封面和计数；标签对应实际列表；内联关键词能带入全部结果页，进详情后可回；同名频道首次请求失败后点重试会重新请求 |
| 05 · 补齐剧集详情、离线与文稿 | 依赖 01–03；专属字幕/PDF 等价验收需 B1 结论，离线保留策略见 B5。沿用 K/feature/player、content 仓库与“我的”离线容量入口；参考 W/utils/download-manager.js、W/components/{transcript-preview,ai-deep-dive} | 音频缓存有进度、并发去重、重试、离线命中、移除及容量展示；验证签名过期与磁盘不足。免费用户看版式预览，会员导出/打开 PDF。解读探测/生成、评论删除/举报及分享落地各有成功与失败反馈 |
| 06 · 复习主 Tab 与句子数据闭环 | 依赖 01–02 的句子、配额和权限。组合现有 K/ui/main/MainScreen.kt、feature/vocabulary、feature/pronunciation；把精听/评测收藏动作接到同一数据源 | 第三 Tab 可切生词/句子/发音；生词原有筛选、四档复习继续可用。两处收藏同一句状态一致，支持标签、备注、筛选、删除，失败能回滚；句卡顺序/标签/SRS、总结重练及跨集原声回放可达 |
| 07 · 对齐精听、评测、句子跟读与发音诊断 | 依赖 01–03、06。复用 K/feature/intensive、voice、pronunciation 的状态、WavRecorder 与 SpeechEvalCard | 游客试听边界与登录后恢复符合核实契约；有无词级时间均能听写/定位。学习/复习用各自 scenario 预检并刷新同一日池，处理 used=5 尚有缓冲、exhausted 及会员 remaining=null；测试录音权限、拒绝重试、超时、历史回放、免费近5条历史与最多3条弱项试用结算。句子跟读与弱项达标返回后刷新，诊断报告和达人榜可达 |
| 08 · 学习路径、个人中心、报表与“我的” | 依赖 01–02，收藏句数另依赖 06、离线容量依赖 05。沿用 K/feature/learningpath、profile | 基础收藏、历史、路径编辑/播放及账号绑定回归；验证首次资料/头像保存。补路径创建配额与 AI 生成；“我的”有收听分钟、掌握生词、收藏句子、连续打卡。个人中心可进报告，免费近七日与会员长周期、热力图及建议均按真实数据呈现 |
| 09 · 订阅、订单及权益回流 | 读取权益依赖 02；交易实施依赖 01 和 B3 的用户决策。复用登录/会员状态与来源导航 | 档位/份数/协议与核实商品一致。覆盖取消、重复点击、回调缺失、处理中、到账/续费、查询订单和返回触发权益刷新；使用经确认的测试渠道验收 |
| 10 · 消息、关于、联系与平台入口 | 消息和匿名表单依赖 01；访问统计独立渠道依赖 B4；分享和扫码目标复用 K/Navigation.kt、MainActivity.kt。对照 W/utils/notification-core.js 和 W/pages/{notifications,about,contact} | 类型过滤、单条/全部已读、删除与 Tab 红点同步，点击支持的目标能返回。关于→联系完整可提交；公众号三个承接位、分享/深链和注册来源按确认的 Android 方式落地；区分访问与转化事件 |
| 11 · 按矩阵验收 | 每个模块交付时即跑对应回归，最后汇总 29 行。使用现有测试与尺寸/深浅主题对照 | 为每项记录源码状态、构建/测试结果和运行证据。重点复走“发现→单集→精听→收藏句→复习”，“评测→弱项→闯关”，“会员入口→订单→返回解锁”。检查离线、登录切换、前后台及键盘/系统栏遮挡 |

## 需要用户确认的后端事项

| 事项 | 决定与影响范围 |
|---|---|
| B1 · 专属资源 | 确认是否修正服务端内部取数对 Bearer 身份的传递，并统一频道、剧集、字幕/PDF 的权益投影。影响 03、05、07 的专属内容验收 |
| B2 · 收藏归属 | 确认是否将旧读写路由统一绑定会话用户，保留旧客户端兼容过渡。影响收藏隔离验收 |
| B3 · Android 支付 | 决定渠道、订单展示范围及验单/退款职责，再确定后端工作。仅阻塞 09 的原生交易闭环 |
| B4 · 渠道与撤销 | 分别决定 Android 访问统计的命名空间，以及是否要求即时踢出移动设备。影响 10 的归因与会话增强，不影响正常 Bearer 登录 |
| B5 · 游客与离线 | 决定是否要求服务端仅发试听片段，以及付费缓存到期、退出或换号后的保留策略。影响 03/05 的最终验收 |
| B6 · 邮箱注册 | 确认是否加强服务端验码与建号的绑定。影响注册流程的端到端验收，可独立于 02 的只读权益任务 |

详细证据与运行待确认项见 [迁移规格第 6 节](MIGRATION_SPEC.md)。上述事项均未修改后端。
