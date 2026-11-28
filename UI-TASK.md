# Android UI 与未实现能力

2026-11-17 整理。以下是保留的优化目标；旧审计行号、数量和绝对化结论已去除。实施前在当前源码复核触发条件，按需求逐项推进；本轮没有实施 UI 代码。

路径均相对 app/src/main/java/com/wxkzd/yuanlu/。现有组件见 [ANDROID.md](ANDROID.md)；这里列出的 AppTopBar、SegmentedTabs 等是拟抽取名称，不是现成组件。

## 已能从当前代码确认的边界

- theme/Type.kt 仅定制 bodyLarge；Theme.kt 未接统一 Shapes/Spacing/Elevation 扩展，PlayerPalette 仍与 MaterialTheme 并存。
- ui/components/Components.kt 已有卡片、骨架、加载/错误/空态，先复用再讨论下表合并。
- PodcastDetailScreen 的 MoreVert onClick 为空；PlayerScreen 音频下载、全屏/详情播放队列、定时启播、部分订阅/个人菜单仍是 Toast/Snackbar 占位。
- 已有收藏、历史、学习路径、评测与个人报表，本清单不再把它们列为从零开发任务；Room 未形成离线数据层。

## 基础与共享组件候选

| 目标 | 保留的设计要求 |
| --- | --- |
| Typography | 补完整角色、字重/行高；收编小号 PRO/里程碑/字幕/ScoreRing 字号与隐藏输入 hack；图表内部字号可有明确例外 |
| Shapes | 8dp chip、12dp 内卡/输入/分段、16dp 主卡片、全圆胶囊；底部弹层按现有 Material 规范；迁移时避免 Int percent 重载误用 |
| Spacing | 4dp 栅格；字幕左右边距、生词缩进、排名对齐和迷你条避让用共享尺寸/inset |
| Colors | 收编 PlayerPalette、难度色、金银铜、SRS 色、scrim/premium 色；图标白色按 onPrimary/onError 语义；深色验证 |
| Elevation | 明确平铺/内容卡/浮动/动作层级，统一 tonal/shadow 与描边规则；选中/展开态升层，不重复套描边与阴影 |
| AppTopBar / SegmentedTabs | 统一返回、标题/actions 占位、截断、分段选中动画；返回可达；分段目标至少44dp |
| PrimaryPillButton | 复用按压胶囊，标准高度52dp、最小48dp；loading 替换文案并禁重复，不叠圈与灰字 |
| AppCard / RichEmptyState | 收编 HomeCard/CardShell/ProfileCard 与手写容器；空态支持 CTA，保留现有 EmptyBox 简版 |
| EpisodeRow 家族 | 合并首页/历史/收藏/路径横卡；保留进度与续播信息，统一播放量/日期/时长格式、封面圆角 |
| 其他复用 | Avatar、PRO 徽章、进度条、词典释义/音标/词源、发码倒计时组件合并 |
| SkeletonList / 热区 | 列表加载用骨架，局部弹层可用转圈；交互目标至少48dp，关闭/删除与主操作拉开间距 |

## 按页面推进

| 范围 | 待复核与优化目标 |
| --- | --- |
| home / LoginGate | LazyColumn/items、完整骨架、横卡最大宽度与露出下一卡、续播/文字链接热区；JourneyStrip 按数据生成坐标、缓存 Paint、补 semantics；登录门游客出口/协议/滚动、大字体与横屏保护 |
| discover / channel | 筛选入口层级、频道主页真实交互、金银铜和暗色、频道返回与刷新/加载统一；网格适配；列表 key 用稳定 id |
| podcast | 处理 MoreVert 死按钮，收藏/分享热区，头部滚动折叠与简介限制；“到底了”与推荐顺序；排行/普通卡合并 |
| player | 详情 CTA 续播进度/剩余时长、相关行复用；翻译/点赞/回复/关闭/skip 热区，上一集图标与真实重播语义；队列/下一集占位明确；全屏下滑收起、横屏、留白与标题保护；mini 缓冲反馈与层级；评论懒加载，拖进度时间预览，双 CTA 主次和短时长展示 |
| intensive | 单一返回入口；自适应模式 tabs；听写槽最小高与隐藏输入无障碍；字幕字号/主题统一；循环/重播与点词热区分开；游客/空态 CTA；迷你条和系统 inset 动态避让 |
| voice | disabled/Stepper 边界反馈；录音中与错误色区分；永久拒绝麦克风权限的设置入口；评分线说明；盲读文本测量防跳动；设置字号/热区/恢复默认；试用转化、共享加载/错误/空态与 padding |
| vocabulary | 复习 CTA 可达/到期卡可点/吸底入口；SRS 四档反馈色，翻面/切卡/按钮变化节奏；退出复习确认；查词弹层滚动/圆角/保存主按钮/失败重试；长词与音标释义列保护，播放热区、横滑筛选、来源截断 |
| pronunciation | 闯关 CTA 前置、空态与重复标题；排行榜 items/key/下拉刷新；顶栏统一；雷达图半径、标签/刻度/数据点/动画/主题内聚；订阅占位承接；长原句、懒加载、闯关按钮层级、权限设置入口 |
| learningpath | PRO 字号、sticky 筛选、创建按钮统一；详情行封面/序号/删除按钮适配小屏；loading/error/success 沉浸头一致；添加/编辑弹层 IME 与完成/取消出口；输入焦点/错误态、空名校验、所有者操作换行与水印裁剪 |
| profile / edit / bind | 退出确认；绑定表单滚动/IME、label/isError、手机号过滤、输入圆角；菜单图标语义；里程碑坐标数据化、空态/骨架/重试一致；编辑未保存确认、头像裁剪失败/loading/解码下沉、双 Tab 独立滚动；游客刷新、绑定入口热区与主题 |
| auth / agreements | 协议整行可点击与 AnnotatedString、窄屏换行；注册弹层 imePadding；发码宽度稳定、loading、登录注册入口可发现、Tab 截断；协议关闭按钮可达/固定、重复标题与列表缩进 |
| favorites / history | 删除独立热区与可撤销反馈；小屏卡片操作换行；最近续播入口；筛选空态与 CTA；底部 inset/mini 占位、稳定 key、计数布局；分段和骨架统一 |

## 能力待办与验收

下载/离线持久化、真实播放队列、定时启播、订阅购买与未接菜单属于功能待办，不能通过补样式宣布完成。实现时复用后端已有 REST，先核对权限与媒体签名协议。

每批验证相关 JVM 测试、Compose 组件测试，再做浅/深主题、320dp 窄屏、大字体、横屏、键盘/导航栏避让、播放器与录音前后台恢复。需要服务端/设备的检查单独记录，保留未验证边界。
