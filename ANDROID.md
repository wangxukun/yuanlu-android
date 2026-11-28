# Android 架构与代码索引

代码核对：2026-11-17。路径缩写：本文件中的 core/、data/、domain/、feature/、theme/、ui/ 均相对 [app/src/main/java/com/wxkzd/yuanlu](app/src/main/java/com/wxkzd/yuanlu)。构建说明见 [README.md](README.md)。

## 当前实现

已具备邮箱/手机登录与注册、发现/频道/播客详情、剧集播放与评论、后台媒体会话、迷你/全屏播放器、精听听写、查词生词复习、发音评测/弱项/闯关/达人榜、收藏/历史/学习路径、个人报表/成就与账号资料。旧“M4 待启动、后端缺 REST”已失效。

Room 只在依赖中声明，当前无 RoomDatabase/DAO 离线数据层；下载、播放队列、订阅等部分 UI 仍提示即将上线，不能以规划表当成已完成能力。

## 导航与业务入口

| 业务 | 路径 |
| --- | --- |
| 应用 / 导航 / Tab | MainActivity.kt、Navigation.kt、NavigationKeys.kt、ui/main/MainScreen.kt |
| 登录 / 会话 | feature/auth/、core/auth/TokenStore.kt、AuthSession.kt、AuthInterceptor.kt |
| 首页 / 发现 / 频道 / 播客 | feature/home/、feature/discover/、feature/podcast/ |
| 剧集详情 / 迷你 / 全屏播放器 | feature/player/PlayerScreen.kt、MiniPlayerBar.kt、FullScreenPlayerScreen.kt |
| 全局播放与上报 | core/media/PlayerController.kt、PlayerState.kt、PlaybackService.kt、ProgressReporter.kt、ListeningTimeReporter.kt |
| 字幕精听 / 听写 | feature/intensive/IntensiveListeningScreen.kt、IntensiveListeningViewModel.kt、DictationUtils.kt |
| 录音 / 评测 / 设置 | core/recorder/WavRecorder.kt、feature/voice/、core/datastore/PracticeSettingsStore.kt |
| 发音本 / 闯关 / 排行 | feature/pronunciation/ |
| 生词 / 查词 / 复习 | feature/vocabulary/、WordLookupController.kt |
| 收藏 / 历史 / 学习路径 | feature/favorites/、feature/history/、feature/learningpath/ |
| 我的 / 个人中心 / 编辑绑定 | feature/profile/；账号持久偏好 core/datastore/SettingsStore.kt |

Deep link 由 MainActivity 与 Navigation 接线：`yuanlu://speech?episodeId=&subtitleId=`、`yuanlu://intensive?episodeId=&positionMs=`。具体参数大小写与可空性查 NavigationKeys.kt / Manifest，不从旧文档生成新路由。

## 数据流与接口

Compose Screen → ViewModel → domain/repository 接口 → data/repository 实现 → data/remote Retrofit API + dto。Hilt 注入位于 data/DataModule.kt、core/network/NetworkModule.kt、core/media/MediaModule.kt。

AuthApi / ContentApi / SpeechApi 是实际端点清单；后端并非统一 /api/mobile/v1 命名空间。ApiResponse 与 Repository 适配不同响应形状，不能把全部端点强行套为同一 JSON。

AuthInterceptor 附加 Bearer；后端 core/auth/guard.ts 对每个受保护调用执行最终权限。core/auth/Permissions.kt 只用缓存角色控制显示，不是订阅事实；有效会员以服务端 ADMIN/有效订阅为准。遇到 401/403/配额按 Repository 的 Result 与页面引导处理，不只判断 HTTP 200。

PlayerController/MediaSessionService 提供单例播放状态，PlayerShellViewModel 驱动全局浮层；不要每个页面另建 ExoPlayer。字幕位置单位与音频 ms/秒换算查领域模型和 DTO，录音评测不能用播放器位置冒充录音时间。

## 协作与组件规范

- 中文沟通，新增标识符和代码注释用英文；先检索业务 Repository、ViewModel 与共享组件再扩展。与 Web/小程序共用 API/Schema，保持兼容。
- 复用 ui/components/Components.kt 的 CoverImage、SectionHeader、EpisodeRow、PodcastCard、ShimmerBox、LoadingBox、ErrorBox、EmptyBox 及格式化函数；不要再复制同功能卡片。
- 图标优先 Material Icons，缺少时参考 ui/components/AppIcons.kt 的 materialIcon + materialPath（默认填充）；普通 path 未设置 fill 会透明。
- 品牌主题在 theme/Color.kt、Theme.kt，默认关闭 dynamicColor。theme/Type.kt 仅定制 bodyLarge；feature/player/PlayerPalette.kt 仍在使用，不能声称主题/字号已全量收敛。
- 新交互目标至少 48dp；适配 IME、系统导航 inset、迷你条占位、深浅色、大字体与横屏。Shape/Spacing/Elevation 统一方案仍是 [UI-TASK.md](UI-TASK.md) 中的待办，不引用不存在的组件。
- 生命周期内收集状态、取消音频/录音/计时任务；检查换号、返回栈及进程恢复。下载缓存不因声明了 Room 依赖自动可用。

未实现能力与 UI 候选见 [UI-TASK.md](UI-TASK.md)。真实音频、麦克风、系统通知、后台恢复与网络签名 URL 需设备验证；单元测试与历史截图不能代替。
