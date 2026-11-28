# 远路播客 Android 开发规范

## 项目目标

在现有 yuanlu-android 工程基础上，复刻远路播客微信小程序 traditional 版本的功能、UI、交互及业务逻辑，复用 yuanlu 后端 API。

## 工作空间

根目录：D:\yuanlu-workspace

| 目录 | 职责 | 修改权限 |
|---|---|---|
| yuanlu-android | Android 开发目标 | 允许 |
| yuanlu-weapp-traditional | 小程序复刻基准 | 禁止修改 |
| yuanlu-weapp | 小程序正常开发工程 | 禁止修改 |
| yuanlu | Web 与后端 API | 默认禁止修改 |

## 复刻基准

- 参考目录：yuanlu-weapp-traditional
- 固定快照：`3b94b8e62318b8c80537298a176171effd4bb972`。2026-11-28 核对时工作树为 detached HEAD，本地 `traditional` 与远程跟踪引用 `origin/traditional` 均指向该提交。复核时以完整哈希为准。
- Android 第一阶段审计起点：`feature/weapp-migration`，`944534413de6510a2ffa79f0e988e77ebbfafa64`。工作区既有差异见 [迁移规格](docs/MIGRATION_SPEC.md)，执行顺序见 [任务板](docs/BOARD.md)。
- 不得擅自更新复刻基准。
- 不得使用 yuanlu-weapp/master 作为复刻参考。

## 架构约束

- 优先复用 Android 已有架构、组件和依赖。
- 当前为单 `:app` 模块，沿用 Kotlin、Compose Material 3、Navigation 3、Hilt、ViewModel/StateFlow、Repository/Retrofit、DataStore 与 Media3。新增功能先检查现有路由、仓库与播放器状态源。
- 禁止未经确认进行整体重构或更换技术栈。
- 以真实后端源码为 API 契约依据。
- 第二阶段契约见 [迁移规格第 6 节](docs/MIGRATION_SPEC.md)，对应后端快照 `476df311ddadd4b543565b705250995282369fa3`。复用同源 API 时按路由区分移动 Bearer 和 Web Cookie、裸响应与信封、HTTP 状态与业务错误；跨域媒体请求只使用签发的资源地址，不附账号凭证。
- 会员界面按当前账号的订阅状态刷新；权限执行以业务接口为准。需要变更后端的事项先在 [任务板](docs/BOARD.md) 标明依赖与用户决定。
- 不得猜测 API 路径、参数、响应结构和权限规则。
- 微信专属能力应使用 Android 原生方式等价实现。
- 不得使用 Mock 或硬编码数据冒充已完成功能。
- 禁止泄露密钥、Token、用户隐私及生产环境配置。

## 开发流程

开始任务前：

1. 读取本文件及 docs/BOARD.md。
2. 检查 Android Git 状态及当前分支。
3. 验证参考 Worktree 的 Commit 和工作区状态。
4. 根据当前任务查阅 docs/MIGRATION_SPEC.md 对应章节。
5. 分析现有实现，明确修改范围。

开发过程中：

- 每次只处理一个明确任务。
- 不覆盖用户或其他 AI 工具已有改动。
- 不进行与当前任务无关的重构。
- 后端需要修改时，记录为阻塞项并等待用户确认。

完成任务后：

1. 检查代码差异。
2. 执行适用的构建与测试。
3. 更新 BOARD.md 中对应任务及最新交接。
4. 仅在复刻规格变化或发现原规格错误时更新 MIGRATION_SPEC.md。
5. 经用户授权后，将代码与 BOARD.md 一起提交。

## 验收规则

- 区分代码实现、构建通过及实际功能验收。
- 未执行的测试必须明确标记。
- 未通过验收的任务不得标记为 DONE。
- 音频、字幕、认证及权限功能必须进行针对性测试。

## 多 AI 工具协作

Antigravity、Zcode、Codex 共用本规范及 Git 工作区。

不依赖任何工具的历史聊天记录。

同一工作目录禁止多个 AI 工具同时写入。

未经授权禁止执行破坏性 Git 操作、推送、合并、发布及修改生产环境。
