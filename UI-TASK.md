# UI 全局优化任务清单（UI-TASK.md）

> **来源**：《项目全局 UI 分析与优化建议报告》—— 2026-09 对全项目 UI 的全量走查（覆盖 theme / ui/components / ui/main / feature 共 11 个模块、28 个 UI 文件、约 2.5 万行 Compose 代码，结论均附 `文件:行号` 证据）。
> **路径约定**：`feature/xxx` 指 `app/src/main/java/com/wxkzd/yuanlu/feature/xxx`，`theme/`、`ui/` 同理。
> **工作规则**：本清单为分析产出，本身不含代码；逐项实施前需在对话中确认，按阶段顺序推进。完成任务后勾选并在行尾标注日期。

---

## 总览

| 阶段 | 内容 | 任务数 | 依赖 |
|---|---|---|---|
| Phase 0 | 设计令牌基建（字体/圆角/间距/色彩/阴影） | 5 | 无，最先做 |
| Phase 1 | 共享组件沉淀 | 8 | Phase 0 |
| Phase 2 | 逐页重构 | 11 组 | Phase 0/1（部分页面可并行） |

**已确认的全局性问题（8 类）**：
① 设计令牌缺失（Typography 仅覆盖 bodyLarge；圆角 16 种；间距 20+ 档裸 dp；硬编码字号 12 处含 8/9sp）
② 双轨色彩体系（MaterialTheme vs PlayerPalette，播放器三件套 colorScheme 使用率 0%，全项目 200+ 处手写 isDark 分支）
③ 组件复用度低（横向剧集卡 5 套、分段 Tab 8 套、空态 7+ 套、顶栏 8 套手绘）
④ 触控目标大面积不达标（20+ 处 < 48dp，最小 16dp）
⑤ 状态设计三套口径（骨架屏 / 转圈 / 手写 Box 随机分布）
⑥ 响应式适配为零（无 WindowSizeClass；固定宽度 300/200/140/110/26dp；4 个弹层无 imePadding）
⑦ 视觉焦点与死按钮（MoreVert 空实现、播放列表/下一集 Toast 占位、error 色语义过载）
⑧ 卡片阴影/描边体系混乱（4 种浮起机制、6 种描边色、阴影 1/2/4dp 无语义档位）

---

## Phase 0 · 设计令牌基建（影响所有页面，最先实施）

### T0.1 Typography 补全
- [ ] 补全 `theme/Type.kt` 全部 15 个字体角色（现仅 bodyLarge，其余为注释掉的默认值，`theme/Type.kt:20-35`），字重、行高一并定义，消灭散落各页的 20+ 处手动 `FontWeight.Bold` 覆盖
- [ ] 收编硬编码字号（含可读性硬伤）：8sp×2（`feature/learningpath/LearningPathsScreen.kt:377`、`LearningPathDetailScreen.kt:617`）、9sp×2（`MiniPlayerBar.kt:184`、PersonalCenterScreen 里程碑标签）、10sp×4、11sp、12sp、14sp 冗余、17sp×5（精听正文）、20/24sp 字幕三档（`SpeechEvalCard.kt:257-261`）、26sp、30sp ScoreRing（`:855`）、1sp hack（`IntensiveListeningScreen.kt:771`）
- [ ] 验收：全项目 grep `fontSize =` 仅剩 theme/ 与图表组件内部

### T0.2 Shape（圆角）令牌
- [ ] MaterialTheme 注入 `Shapes`，圆角从 16 种收敛为 4 档：**小 8dp（chip/角标）/ 中 12dp（按钮/内卡/输入框）/ 卡片 16dp（主卡片）/ 全圆（胶囊统一用 `CircleShape` 或 percent，禁止 `RoundedCornerShape(50)` Int 重载魔法数）**
- [ ] 迁移映射：卡片 14/16/20/24dp → 16；分段 Tab 容器 9/10/14/16dp → 12；9dp 算术奇值（`SpeechLeaderboardScreen.kt:249`）废除；ModalBottomSheet 保留 M3 默认 28dp
- [ ] 验收：全项目圆角值仅来自 Shapes 令牌

### T0.3 Spacing（间距）令牌
- [ ] 建立 4dp 栅格间距常量（4/8/12/16/20/24/32），收敛现有 20+ 档裸 dp
- [ ] 清理不对称/魔法间距：精听列表左 12 右 16（`IntensiveListeningScreen.kt:429-430`）、生词卡魔法缩进 `start=44.dp`（`VocabularySheet.kt:293`）、达人榜 38dp 对齐（`SpeechLeaderboardScreen.kt:120`）、列表底部避让魔数 96dp/88dp/63dp（Home/Vocabulary/精听，改共享 MiniBar 常量或 inset 计算）

### T0.4 色彩并轨（消灭 PlayerPalette 双轨）
- [ ] Ink/Primary/Accent 阶梯并入主题扩展色（`ExtendedColors` + LocalCompositionProvider），删除全项目 200+ 处手写 `if (isDark)` 三元分支
- [ ] 跨包引用治理：生词本 15 个常量（`VocabularyScreen.kt:77-92`）、精听 18 个、语音评测 4 个 accent（`SpeechEvalCard.kt:87-90`）全部改走主题
- [ ] 语义色令牌化并消灭重复定义：难度五色（`PlayerScreen.kt:657-663` / `PodcastDetailScreen.kt:556-560` / `HomeScreen.kt:80-84` 三份）、金银铜（`DiscoverScreen.kt:66-68`、`SpeechLeaderboardScreen.kt:57-59`）、SRS 四档色（`VocabularyReviewScreen.kt:87,90`）、黑纱 scrim `0x99000000`×4 处、双橙统一（`Color.kt:18` 的 0xFFD98A17 vs `ProfileScreen.kt:131,377` 的 0xFFB96F0F，建议新增 premium 扩展色）
- [ ] `Color.White` 图标 tint 全部换 `onPrimary/onError`（`SpeechEvalCard.kt:638,646,1106`、`EditProfileDialog.kt:447`、学习路径沉浸头 10 处等）
- [ ] 验收：全项目 grep `Color(0x` 仅剩 theme/ 目录

### T0.5 Elevation（阴影）令牌 —— 四档语义层级
- [ ] 定义 CardLevel：**L0=0dp 平铺（列表行/表单组，用描边区分）/ L1=1dp 常规内容卡（90% 卡片）/ L2=3dp 浮动元素（吸底操作栏/迷你播放条/吸底排名卡）/ L3=6dp 悬浮动作（FAB/浮动按钮/拖拽中）**
- [ ] 阴影策略统一：浅色用真实投影（低透明度柔和影）；深色用 `shadowElevation + tonalElevation` 组合（M3 推荐，深色靠色调差）；现有 tonalElevation 孤岛（CardShell `PronunciationNotebookScreen.kt:770-772`、SpeechEvalCard.kt:138-139、底部栏 2dp ×2）并入体系
- [ ] 描边规则配套收敛：6 种描边色（outlineVariant / outline / outline×0.5 / outline×0.4 / primary×0.25 / secondary×0.3）统一为 outlineVariant 一档且仅 L0 使用；确立「L1+ 有影不描边」；消灭「又描边又投影」（`LearningPathDetailScreen.kt:433-434`）
- [ ] 保留并推广生词卡「展开态升一档」的动态 elevation 为全局选中/展开规则（`VocabularyScreen.kt:599`）

---

## Phase 1 · 共享组件沉淀（收编 5+ 套重复实现）

### T1.1 AppTopBar
- [ ] 统一 48dp 高、返回钮规范（IconButton+ArrowBack）、居中/左对齐二选一、尾部 actions 占位对齐，替换 8 套手绘顶栏；修复 ChannelScreen/ChannelListScreen **无返回按钮**问题（`ChannelScreen.kt:67`、`ChannelListScreen.kt:26`）；达人榜 56dp 双行顶栏（`SpeechLeaderboardScreen.kt:84`）并入

### T1.2 SegmentedTabs
- [ ] 收编 8 套分段控件（生词本 9dp、收藏 16/12dp、精听固定 200dp、登录 14/10dp、学习路径、个人中心周切换、语音设置 10/8dp、历史过滤器），统一 12dp 圆角、选项高 ≥44dp、maxLines=1+Ellipsis、选中动画

### T1.3 PrimaryPillButton（主按钮统一）
- [ ] 以 `LoginGateScreen.kt:94` 的 PressablePillButton 为基座上移 ui/components，高度统一 ≥48dp（52dp 标准档），替换 Home 40dp 版、生词横幅白底版、学习路径 44dp/12dp 版；loading 态统一为「替换文案式」（范本 `LearningPathFormDialog.kt:172-177`），废除叠加式（`LoginSheet.kt:326-332`、`BindAccountSheets.kt:395-401`）

### T1.4 AppCard
- [ ] 收编 5 套容器（HomeCard `HomeScreen.kt:946`、CardShell `PronunciationNotebookScreen.kt:767`、ProfileCard `PersonalCenterScreen.kt:1297`、历史/收藏/路径三处手写 `Row+background+border`），参数 `elevation: CardLevel / corner: Shape / border: 无|默认`；MenuCard 系补 L1 解决浅色下隐形（`ProfileScreen.kt:391-400`）

### T1.5 RichEmptyState（空态统一）
- [ ] 以收藏页空态（`FavoritesScreen.kt:554-607`：虚线框+图标+文案+CTA）为范本，替换 7+ 套实现（共享 EmptyBox 纯文字、发音本 3 份卡内空态、达人榜 EmptyBoard、闯关 emoji 空态等）；支持可选 CTA；纯文字 EmptyBox 保留为简版

### T1.6 EpisodeRow 家族合并
- [ ] 5 套横向剧集卡合并为一（共享 EpisodeRow / HomeHorizontalEpisodeCard / HistoryRowCard / CollectionEpisodeRow / PathEpisodeRow），统一 12dp 封面圆角、**必须携带进度条**（续播核心信息，现仅共享版有，`Components.kt:189-197`）；统一播放量单位口径（「1.1万」vs「1.1k listens」二选一）
- [ ] 顺带收编：日期/时长格式化 3 份（formatPublishDate/formatChineseDate/formatBadgeDuration）、Avatar 2 份、PRO 徽章 3 份、进度条 2 套（LinearProgressIndicator vs MilestoneProgressBar）

### T1.7 列表骨架统一（SkeletonList）
- [ ] 统一加载范式为骨架屏（ShimmerBox 已存在但多数页未用）；转圈 LoadingBox 仅保留给弹层/局部；废除手写 Box+ProgressIndicator 3 处（`ChannelListScreen.kt:42-44`、`WeaknessPracticeScreen.kt:104-109`、`SpeechEvalScreen.kt:146-148`）

### T1.8 触控热区兜底
- [ ] 全局兜底：小热区控件统一扩至 ≥48dp（详见附录 A 清单）；建议引入 `minimumInteractiveComponentSize` 或统一 padding 策略；破坏性操作（关闭/删除）与相邻主操作拉开 ≥16dp 间距

---

## Phase 2 · 逐页重构任务

> 每组开工前在对话中确认方案，完成后勾选。

### 2.1 首页 + 游客登录门（feature/home、feature/auth/LoginGateScreen）
痛点：硬编码色 14 处；整页非懒加载；ContinueCard 固定 300dp；文字链接 20dp 热区；JourneyStrip 越界崩溃风险。
- [ ] 色彩切主题扩展色（曙光橙阶梯+难度五色，`HomeScreen.kt:69-84`）
- [ ] 首页改 LazyColumn（推荐/最新区 items 化，`:141,824-831`）；补齐骨架屏缺失的横滑区/列表区占位（`:1032-1050`）
- [ ] ContinueCard 宽度策略改 `widthIn(max)`+露出下一卡 25%（`:741`）；ResumeCard 封面加最大宽度约束（`:318-320`）
- [ ] 「查看历史/查看学习路径」文字链接扩 48dp 热区（`:713,528`）；ResumeButton 高度提到 ≥48dp（`:386`）
- [ ] JourneyStrip 坐标数据驱动（7 天硬编码 `:564-572` 会越界崩溃）+ remember Paint（`:669`）+ semantics 无障碍描述
- [ ] 登录门：加「随便看看」次级出口、Column 加 verticalScroll（大字号/横屏裁切，`LoginGateScreen.kt:60-62`）、补「登录即同意协议」合规文案、插画随 fontScale 缩放

### 2.2 发现页 + 频道 + 播客详情（feature/discover、feature/podcast）
痛点：筛选 Chips 位置错误；装饰胶囊假按钮；详情页死按钮与固定头挤压。
- [ ] 筛选 Chip 行上移至「全部播客」SectionHeader 正下方或吸顶（`DiscoverScreen.kt:239-262`）
- [ ] 「频道主页」胶囊删除或改为真可点（`:408-431`）
- [ ] 金银铜/描边 7 处硬编码色入主题并验证暗色（`:66-74`）
- [ ] 频道页/频道列表页补 AppTopBar 返回（见 T1.1）；统一与发现页相同的下拉刷新/加载范式（`:91` 转圈 vs 发现页骨架）
- [ ] 详情页删除 MoreVert 死按钮（`PodcastDetailScreen.kt:182`）；收藏/分享触达 22dp→48dp（`:400-407`）
- [ ] 详情页固定头改滚动折叠（顶栏 48dp+头卡常驻不折叠，`:164-207`；简介展开 heightIn 280dp `:343`）
- [ ] 「已经到底了」移出推荐区之前或删除（`:227-243` 之后还有推荐 `:246-267`）
- [ ] RankedPodcastCard 与 PodcastCard 合并（rank 参数化，`:307-368`）；双列网格改 LazyVerticalGrid/Adaptive（5 处 chunked(2)）；ChannelList `key = it.name` 重名崩溃风险改用稳定 id（`ChannelListScreen.kt:56`）

### 2.3 播放器三件套（feature/player）—— 使用频率最高，优先级最高
痛点：续播上下文断裂；触控重灾区；死按钮占主控制排；横屏破版。
- [ ] 详情页 CTA 加进度条+动态文案（「继续播放 · 剩余 xx 分钟」），相关剧集列表复用带进度条 EpisodeRow（现 RelatedEpisodeRow `:1190-1258` 丢进度）
- [ ] 触控修复：点赞 16/18dp（`PlayerScreen.kt:1061,1148`）、回复/收起文字 20dp、TranslateButton 36dp（`:624-637`）、IconActionBox 40dp（`:757-777`）、全屏关闭 32dp（`FullScreenPlayerScreen.kt:167-182`）、Skip 36dp、迷你条关闭 32dp 且距播放钮仅 12dp（`MiniPlayerBar.kt:125,217-230`）——全部 ≥48dp，破坏性按钮加间距
- [ ] SkipPrevious 图标语义修复（显示上一集却执行重播，`FullScreenPlayerScreen.kt:401-409`）
- [ ] 「播放列表/下一集」死按钮处理：移入菜单或加禁用态+「即将上线」标识（`:285-288,415-425`）
- [ ] 实现全屏播放器下滑收起手势（拖把已暗示，`:198-204`）；上部 weight(1f) 空白区优化（`:187`）
- [ ] 全屏播放器横屏紧凑布局分支（固定 Column 横屏破版）
- [ ] 迷你条补缓冲态反馈；浅色层级强化（阴影/模糊替代 1dp 边框，`:81-117`）；fontSize 硬编码 5 处（含 9sp/10sp）入 typography
- [ ] 评论区 LazyColumn 化（`PlayerScreen.kt:997-1007` Column+forEach 嵌单 item）；难度五色入主题（`:657-663`）；进度条拖动加时间气泡预览；`Color(0xFFF2EFE8)` 色板漂移修正（`FullScreenPlayerScreen.kt:118` vs Ink100）
- [ ] 双主 CTA 层级：开始精听/语音评测区分主次（`:687-705`）；长标题 maxLines 保护（`:436-441`）；时长显示修复除法取整（`:419` 30 秒显示「0分钟」）

### 2.4 精听页（feature/intensive）
- [ ] 合并双返回钮（下箭头+X 同调 onBack，`IntensiveListeningScreen.kt:180-200`）
- [ ] ModeTabs 固定 200dp 改自适应宽（`:336`，320dp 屏零余量）+ 文本截断
- [ ] 听写槽固定 26dp 高改 `heightIn(min)`（`:815`，大字体溢出裁切）；透明输入框 `alpha(0f)+1sp` hack 的无障碍语义修复（`:769-782`）
- [ ] 17sp 正文字号五处复制入 typography（`:458,578,733,743,834`）
- [ ] 单句循环 28dp/听写重播 26dp 扩触达并与点词手势拉开（`:614-620,702-711`）
- [ ] 色彩切主题（18 个 PlayerPalette 常量 + 30 处 isDark，colorScheme 使用率 0%）；空态/游客提示条补 CTA（`:171,223,204-218`）
- [ ] MiniBarHeight=63dp 与注释不符修正（`:114-115`），三处硬编码避让改共享常量；列表 contentPadding 左右对称（`:429-430`）

### 2.5 语音评测（feature/voice）
- [ ] 统一 disabled 视觉：评测中四圆钮零反馈（`SpeechEvalCard.kt:1099`）、Stepper 边界可点无效（`SpeechSettingsSheet.kt:147-169`）——降透明度+灰图标
- [ ] error 红语义过载治理：录音中主钮/停止提示/音量条改 primary 系动态反馈，红色仅留失败与低分（`:577-668`）
- [ ] 麦克风权限永久拒绝：内联横幅+「去设置」跳转（现仅 Toast，`SpeechEvalScreen.kt:91`）
- [ ] 字幕三档字号/ScoreRing 30sp 入 typography（`SpeechEvalCard.kt:257-261,855`）
- [ ] 试用解锁卡补转化 CTA（`SpeechEvalScreen.kt:272-298`）；三套分数线（85/60/80）统一说明入口
- [ ] 盲读模糊条宽度启发式改 TextMeasurer 实测（`SpeechEvalCard.kt:283`），消除揭示时布局跳动（`:904`）
- [ ] 设置面板：组标题字号升 titleSmall 解决层级颠倒（`SpeechSettingsSheet.kt:220-228`）、Stepper 30dp/Segmented 26dp 扩触达、加「恢复默认」
- [ ] 手写 Loading/Empty 复用共享组件（`SpeechEvalScreen.kt:146-159`）；ErrorBox 双重 padding 24dp 修复（`:149-151`）

### 2.6 生词本三件套（feature/vocabulary）—— 核心学习动线
- [ ] 复习入口升级：横幅整体可点+按钮全宽（`VocabularyScreen.kt:387-410`）、「待复习」统计卡可点、dueCount>0 时吸底 CTA（现唯一入口在列表顶部，下滚不可达）
- [ ] SRS 四档按钮按档位着色（忘记=error 淡底/困难=橙/良好=中性/简单=primary 淡底，现四钮仅 20dp 图标着色，`VocabularyReviewScreen.kt:791-814`）
- [ ] footer 1↔4 按钮高度跳变加 AnimatedContent 过渡（`:704-776`）；翻面动画 600ms 提速并统一切卡节奏（`:349` vs `:311`）
- [ ] 关闭复习加进度保护确认（32dp 钮+BackHandler 直接弃整轮，`:249,142`）
- [ ] 查词弹层：内容 verticalScroll（现不可滚，`VocabularySheet.kt:136-340` 小屏裁切）、恢复圆角+把手弹层形态（现 RectangleShape+fillMaxSize，`:133-134`）、「保存生词」升实心主按钮（现 36dp 幽灵图标与关闭同权重，`:150-183`）、查询失败与无数据区分+重试（`:206-218`）
- [ ] 列表行单词 Row 加 weight 保护音标胶囊（长单词挤压消失，`VocabularyScreen.kt:613-649`）；释义列同款修复（`:854-881`、Review `:509-536`、Sheet 同）
- [ ] 释义/词源/音标三件套抽共享 VocabularyDefinitionCard/PhoneticRow/EtymologyCard（三文件逐行重复且样式漂移）
- [ ] 播放发音 16dp 图标扩触达（`VocabularySheet.kt:233,246`、Review `:667-675`）；加载态转圈改骨架；排序 chips Row 加横向滚动/自适应（`:550`）；来源文本 maxLines 补 Ellipsis（`VocabularySheet.kt:324-330`）

### 2.7 发音弱项本四件套（feature/pronunciation）
- [ ] 「开始闯关复习」CTA 前置（现第三卡片首屏不可见，`PronunciationNotebookScreen.kt:447`）或吸底
- [ ] 删除重复标题（TopBar+StatsPanelHeader 双「发音弱项本」，`:108` vs `:335`）；weakCount=0 合并双完成空态（`:465-493` vs `:593-620`）
- [ ] 达人榜伪 LazyColumn 改 items+key（`SpeechLeaderboardScreen.kt:174-196`）+ 补下拉刷新（时效榜单）
- [ ] 三屏顶栏统一 48dp（48 居中/48 左对齐/56 双行 → AppTopBar）
- [ ] 雷达图优化（`RadarChart.kt`）：半径公式改比例式（现 34dp 魔数压到 76dp，图小标签大 `:48-49`）、标签入 typography+溢出保护（`:39,102-108`）、加刻度值/数据点/入场动画、深浅色内聚（现调用方两处重复传参 `:208-209,524-525`）
- [ ] 付费 CTA 接订阅路由（两处 Toast 兜底断转化，`PronunciationNotebookScreen.kt:641`、`WeaknessPracticeScreen.kt:276`；未上线改禁用态+「敬请期待」）
- [ ] 硬编码色 13 处入主题（网格色四值重复定义两遍 `:208-209,524-525`）；weakSentence 原句 maxLines=1 放宽（`:731`）；主页 verticalScroll+forEach 改懒加载（`:132,623-628`）；闯关页顶栏标题截断保护（`WeaknessPracticeScreen.kt:129-133`）；「完成复习」与「下一题」视觉区分（`:218-227`）；权限拒绝加去设置引导（`:88`）

### 2.8 学习路径三件套（feature/learningpath）
- [ ] PRO 角标 8sp 升 labelSmall（`LearningPathsScreen.kt:377`、`LearningPathDetailScreen.kt:617`）
- [ ] Tab+搜索改 stickyHeader（现首 item 滚出视口，`LearningPathsScreen.kt:196-237`；收藏页同款问题一并处理）
- [ ] 两个「创建」按钮形制统一（44dp/12dp vs 40dp/胶囊，`:170` vs `:502`）
- [ ] 详情页剧集行自适应重构：固定占位约 242dp 压缩文本列至 118dp（页边 32+序号 20+封面 120+间距/卡内 40+删除钮 30，`LearningPathDetailScreen.kt:594-654`）；序号列 `widthIn(min)`（三位数溢出 `:600`）；删除钮 30dp→40dp+独立点击区（`:680-694`）
- [ ] 三态共享沉浸头骨架（现 loading/error 无绿头、成功瞬间闪现，`:124-159`）
- [ ] AddEpisodeDialog 补 imePadding/navigationBarsPadding+「完成」按钮（`:756-910`）；LearningPathFormDialog 同补 ime（`:66-73`）
- [ ] 自绘输入框三处抽共享 TokenTextField（带 focus/error 态，现无 focus 反馈）；FormDialog 名称为空加错误文案（`:82-87,163`）、isSubmitting 保留取消出口（`:153`）
- [ ] 拥有者操作栏小屏挤压处理（播放全部无截断保护，`:440-568`）；水印越界绘制加 clip（`:312-315`）；封面 140dp/描边双层裁剪清理（`:345,354`）

### 2.9 我的 + 个人中心 + 编辑资料 + 绑定弹层（feature/profile）
- [ ] 退出登录加二次确认（现一键执行，`ProfileScreen.kt:180`，复用注销确认模式 `BindAccountSheets.kt:254-309`）
- [ ] 绑定邮箱弹层补 verticalScroll+imePadding（键盘遮挡确认密码与提交，`BindAccountSheets.kt:143-248`，对齐 EditProfileDialog 范本）
- [ ] 绑定表单输入框加 label/isError 字段联动（现仅 placeholder、错误集中展示无法定位，`:81-226`）；输入框圆角统一（4dp 默认 vs 编辑资料 12dp）；手机号过滤非数字（`:81-90`）；TextButton 嵌 trailingIcon 撑高问题（`:100-108,164-172`）
- [ ] 菜单图标色语义分组（现随机轮转彩虹菜单，「控制台」用 error 色，`ProfileScreen.kt:128-163`）；双橙统一（`:131,377`）
- [ ] 个人中心：里程碑 ys 硬编码 5 元素数据驱动（`:894-900` 数量变更即崩）、stats null 补空态（`:523`）、loading 统一骨架（`:515` vs `:655`）、错误重试按钮化（`:333-340`）、BindButton 扩触达+真胶囊（`:1287`）、图标底 Box 两份同构收编（`:595` vs `:1250`）、成就空态统一
- [ ] 编辑资料：关闭加未保存提示（`:97`）、头像裁剪失败提示+loading（`:373-382`）、解码失败占位（`:409-419`）、双 Tab 独立滚动状态（`:172-177`）、主线程 remember 解码下沉（`:409-411`）
- [ ] 未登录态下拉刷新假交互修复（`ProfileScreen.kt:101-104`）；「点击重试」热区扩 48dp（`:341-348`）；「✓」文本字符换 Icons.Filled.Check（`:485`）；骨架头像 cornerRadius=32 魔法数改 CircleShape（`:273`）

### 2.10 登录弹层 + 协议页（feature/auth）
- [ ] 协议行改 AnnotatedString+整行可点（现 Checkbox+4 Text 拼接窄屏溢出、仅勾选框可点，`LoginSheet.kt:397-424`）
- [ ] LoginSheet 补 imePadding（注册 4 字段键盘遮挡，`:73-79`）
- [ ] loading 改替换文案式（灰字+白圈叠加打架，`:326-332`）；「获取验证码」固定 minWidth 防宽度跳变（`:149,191`）
- [ ] 登录↔注册切换入口提升可发现性（全宽灰字 TextButton，`:228-238,267-275`）
- [ ] Tab 文本截断保护（`:385`）；倒计时/发码组件与 BindAccountSheets 合并共享（`:136-151,178-193`）
- [ ] 协议页顶栏加 Close 图标+关闭按钮固定底部（现唯一出口埋在长文末尾，`AgreementDialog.kt:56-129`）；删重复标题；Bullets 悬挂缩进（`:101-106`）

### 2.11 收藏页 + 历史页（feature/favorites、feature/history）
- [ ] 删除钮 30dp→40dp+独立点击区（整卡 clickable 包裹，`FavoritesScreen.kt:383,535`）；删除改 Snackbar 撤销（现仅 Toast）
- [ ] 单集卡小屏挤压：140dp 封面+三段固定操作行（320dp 屏文本区约 112dp，`:446-547`）——操作行 wrap 化或收溢出菜单
- [ ] 历史页实现「最近播放」置顶高亮卡+续播 CTA（注释承诺未实现，`HistoryScreen.kt:63-66`；现续播暗示仅 10dp 徽章 `:350-363`）
- [ ] 空过滤器白屏 bug 修复（切"已完成"无结果时纯空白，条件用 items 全量判断，`:171`）；空态补「去发现」CTA（`:172`）
- [ ] 底部 contentPadding 补 navigationBars+MiniBar 让位（`:148,180`）；stickyHeader/items key 防撞（分页重名即崩，`:162-165`）
- [ ] 「全部 (N)」计数恒显防宽度跳变（`:224`）；过滤段触控 36dp→44dp+（`:214-231`）
- [ ] 两页分段控件接入共享 SegmentedTabs；首屏加载统一骨架（`:104` vs 首页）

---

## 附录 A：触控目标不达标清单（< 48dp，随各页任务修复）

| 位置 | 尺寸 | 说明 |
|---|---|---|
| `PlayerScreen.kt:1148,1061` | 16 / 18dp | 嵌套回复/评论点赞（最高优先） |
| `VocabularySheet.kt:233,246`、`VocabularyReviewScreen.kt:667-675` | 16dp | US/UK 发音播放 |
| `VocabularyScreen.kt:537-545` | 18dp | 清空搜索 |
| `IntensiveListeningScreen.kt:702-711,614-620` | 26 / 28dp | 听写重播/单句循环 |
| `FavoritesScreen.kt:383,535` | 30dp | 删除收藏 |
| `SpeechLeaderboardScreen.kt:252`、`PronunciationNotebookScreen.kt:354` | ≈30dp | 榜单 pill / 达人榜入口 |
| `SpeechSettingsSheet.kt:328` | 30dp | Stepper 圆钮 |
| `FullScreenPlayerScreen.kt:167-182`、`MiniPlayerBar.kt:217-230`、`VocabularyReviewScreen.kt:249` 等 | 32dp | 各类关闭钮 |
| `VocabularySheet.kt:150-183` | 36dp | 保存生词 |
| `SpeechEvalScreen.kt:113-136`、`PodcastDetailScreen.kt:400-407`、`LearningPathDetailScreen.kt:478-498` | 36-40dp | 收起/收藏分享/添加剧集 |
| `HomeScreen.kt:386,713,528` | ≈20-40dp | 续播按钮/文字链接 |

## 附录 B：跨页一致性对照（Phase 1 验收用）

- 圆角：仅 8/12/16/全圆 四档
- 主按钮：52dp 胶囊（PrimaryPillButton），loading=替换文案式
- 卡片：AppCard（L0 描边 / L1 投影），无「又描边又投影」
- 空态：RichEmptyState（图标+文案+可选 CTA）
- 加载：列表页骨架屏 / 弹层局部转圈
- 顶栏：AppTopBar 48dp 统一返回规范
- 单位：播放量/时长单一口径
- 无障碍：触控 ≥48dp、TalkBack 描述、色对比（含 alpha 叠加层）验证
