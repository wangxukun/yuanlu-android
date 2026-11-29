package com.wxkzd.yuanlu

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable data object Main : NavKey

@Serializable data class PodcastDetailNav(val podcastid: String) : NavKey

/** 频道名可能含空格等字符，作为 encoded path segment 传递 */
@Serializable data class ChannelNav(val name: String) : NavKey

@Serializable data class PlayerNav(val episodeid: String) : NavKey

/**
 * 精听页：由全屏播放器「精听模式」按钮进入，
 * 携带当前 episodeId + playbackPosition（ms），进入后同步接续播放。
 */
@Serializable data class IntensiveListeningNav(
    val episodeid: String,
    val positionMs: Long = 0L
) : NavKey

@Serializable data object ChannelListNav : NavKey

/** 独立播客搜索结果页（支持从发现页内联搜索带入初始关键词 q） */
@Serializable data class SearchNav(val query: String = "") : NavKey

/** 个人中心（旅程数据/里程碑/最近听过/账号与安全），需登录 */
@Serializable data object PersonalCenterNav : NavKey

/** 学习报表（近 7 天简报 + PRO 月/季/年趋势、全年热力图与智能建议），需登录 */
@Serializable data object LearningReportNav : NavKey

/** 关注公众号 / 关于远路播客（复刻小程序 pages/about/index） */
@Serializable data object OfficialAccountNav : NavKey

/** 帮助与支持 / 联系我们（复刻小程序 pages/contact/index） */
@Serializable data object ContactSupportNav : NavKey

/** 会员订阅页（B3：爱发电网页版同款渠道 + 轮询/回前台检测 + 自助找回） */
@Serializable data object SubscriptionNav : NavKey

/** 会员订单记录页（GET /api/user/subscription/orders） */
@Serializable data object OrdersNav : NavKey

/** 消息通知页（复刻小程序 pages/notifications） */
@Serializable data object NotificationsNav : NavKey

/** 我的收藏（播客系列/单集双 Tab，复刻 Web /library/favorites），需登录 */
@Serializable data object FavoritesNav : NavKey

/** 收听历史（过滤/时间分组/断点续播入口，复刻 Web /library/history），需登录 */
@Serializable data object ListeningHistoryNav : NavKey

/** 学习路径列表（我的集合/发现双 Tab + 搜索 + 创建，复刻 Web /library/learning-paths），需登录 */
@Serializable data object LearningPathsNav : NavKey

/** 学习路径详情（播放全部/剧集清单，拥有者可编辑/删除/添加/移除剧集），携带路径 id */
@Serializable data class LearningPathDetailNav(val pathId: Int) : NavKey


/**
 * 语音评测：由剧集详情「语音评测」按钮进入，携带当前 episodeId；
 * 发音弱项本的弱项句子卡片进入时额外携带 subtitleId，
 * 直接定位该句录音卡（对齐 Web /episode/{id}?practice=true&subtitleId= 参数）。
 */
@Serializable data class SpeechEvalNav(
    val episodeid: String,
    val subtitleId: Int? = null
) : NavKey

/** 发音弱项本主页（能力画像/音素诊断/弱项列表，复刻 Web /library/pronunciation），需登录 */
@Serializable data object PronunciationNotebookNav : NavKey

/** 发音闯关复习（逐题录音评测流转，复刻 Web /library/pronunciation/practice），PRO 会员功能 */
@Serializable data object WeaknessPracticeNav : NavKey

/** 发音达人榜（周期×维度双 Tab 排行，复刻 Web /library/pronunciation/leaderboard），需登录 */
@Serializable data object SpeechLeaderboardNav : NavKey

/** 刷句卡片流复习页（顺序/按标签/SRS 遗忘曲线 + 跨集原声回放），需登录 */
@Serializable data class SentenceDeckNav(val focusSubtitleId: Int? = null) : NavKey

/** 句子本影子跟读评测页（复刻小程序 pages/review/shadowing，按收藏句列表逐句跟读），需登录 */
@Serializable data class SentenceShadowingNav(
    val sentenceId: Int? = null,
    val subtitleId: Int? = null
) : NavKey
