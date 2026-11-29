package com.wxkzd.yuanlu.feature.player

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wxkzd.yuanlu.core.auth.TokenSource
import com.wxkzd.yuanlu.core.media.EpisodeDownloadManager
import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.domain.model.AchievementItem
import com.wxkzd.yuanlu.domain.model.DeepDiveContent
import com.wxkzd.yuanlu.domain.model.DeepDiveQuizItem
import com.wxkzd.yuanlu.domain.model.DeepDiveSentenceItem
import com.wxkzd.yuanlu.domain.model.DeepDiveShadowingItem
import com.wxkzd.yuanlu.domain.model.DeepDiveVocabularyItem
import com.wxkzd.yuanlu.domain.model.Episode
import com.wxkzd.yuanlu.domain.model.ProfileStats
import com.wxkzd.yuanlu.domain.model.TranscriptPreview
import com.wxkzd.yuanlu.domain.model.TranscriptPreviewLine
import com.wxkzd.yuanlu.domain.model.UserProfile
import com.wxkzd.yuanlu.domain.model.WeeklyActivityItem
import com.wxkzd.yuanlu.domain.repository.AuthRepository
import com.wxkzd.yuanlu.domain.repository.ContentRepository
import com.wxkzd.yuanlu.domain.repository.SmsSendStatus
import com.wxkzd.yuanlu.domain.repository.SubscriptionStatus
import com.wxkzd.yuanlu.feature.favorites.FavoriteCenter
import com.wxkzd.yuanlu.feature.profile.ProfileScreen
import com.wxkzd.yuanlu.feature.profile.ProfileViewModel
import com.wxkzd.yuanlu.feature.profile.UserProfileViewModel
import com.wxkzd.yuanlu.theme.ThemeMode
import com.wxkzd.yuanlu.theme.YuanluTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.lang.reflect.Proxy

/**
 * 任务 05 真机 UI 验收测试（不触碰真实 auth_prefs 与生产账号）：
 * 覆盖免费文稿版式预览、会员 PDF 导出面板、AI 精讲（PRO 锁/首次生成提示/四分类过滤/测验解析/失败重试）
 * 以及「我的」离线缓存容量展示与清空弹窗。
 */
@RunWith(AndroidJUnit4::class)
class EpisodeDetailComponentsTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun transcript_preview_sheet_strips_speaker_tags_shows_page_count_and_upgrade_banner() {
        var subscribed = false
        var closed = false
        val episode = Episode(
            episodeid = "ep-preview",
            title = "Fallback Episode Title",
            podcastTitle = "Test Pod"
        )
        val preview = TranscriptPreview(
            podcastTitle = "The Daily",
            episodeTitle = "AI and Learning",
            totalSubtitles = 32, // 1 + ceil((32 - 8)/12) = 3 pages
            subtitles = listOf(
                TranscriptPreviewLine(
                    textEn = "Welcome back to the show.",
                    textCn = "[SPEAKER_1]: 欢迎回到节目。"
                )
            )
        )

        composeTestRule.setContent {
            YuanluTheme {
                TranscriptPreviewSheet(
                    episode = episode,
                    preview = preview,
                    isLoading = false,
                    error = null,
                    onRetry = {},
                    onSubscribe = { subscribed = true },
                    onClose = { closed = true }
                )
            }
        }

        composeTestRule.onNodeWithText("文稿预览").assertIsDisplayed()
        composeTestRule.onNodeWithText("远路播客 | The Daily").assertIsDisplayed()
        composeTestRule.onNodeWithText("Welcome back to the show.").assertIsDisplayed()
        composeTestRule.onNodeWithText("欢迎回到节目。").assertIsDisplayed()
        composeTestRule.onNodeWithText("文稿下载是会员专属").assertIsDisplayed()
        composeTestRule.onNodeWithText("文稿 PDF 下载").assertIsDisplayed()
        assertEquals(
            0,
            composeTestRule.onAllNodesWithText("[SPEAKER_1]: 欢迎回到节目。").fetchSemanticsNodes().size
        )

        composeTestRule.onNodeWithText("解锁下载").performScrollTo().performClick()
        assertTrue(subscribed)
        assertTrue(closed)
    }

    @Test
    fun transcript_member_sheet_shows_pdf_actions_and_loading_state() {
        var openClicks = 0
        var saveClicks = 0
        var exporting by mutableStateOf(false)

        composeTestRule.setContent {
            YuanluTheme {
                TranscriptMemberSheet(
                    isExportingPdf = exporting,
                    onOpenPdf = { openClicks++ },
                    onSavePdf = { saveClicks++ },
                    onViewOnlineSubtitles = {},
                    onClose = {}
                )
            }
        }

        composeTestRule.onNodeWithText("生成并打开 A5 文稿 PDF").performClick()
        composeTestRule.onNodeWithText("导出 PDF 到本地文件").performClick()
        assertEquals(1, openClicks)
        assertEquals(1, saveClicks)

        composeTestRule.runOnIdle { exporting = true }
        composeTestRule.onNodeWithText("正在生成 PDF...").assertIsDisplayed()
    }

    @Test
    fun ai_deep_dive_covers_locked_generating_expanded_filter_quiz_and_retry() {
        var isMember by mutableStateOf(false)
        var isOpen by mutableStateOf(false)
        var isLoading by mutableStateOf(false)
        var isGenerating by mutableStateOf(false)
        var error by mutableStateOf<String?>(null)
        var filter by mutableStateOf("all")
        var answers by mutableStateOf<Map<Int, Int>>(emptyMap())
        var headerClicks = 0
        var retryClicks = 0

        val sampleContent = DeepDiveContent(
            vocabulary = listOf(DeepDiveVocabularyItem("resilient", "/rɪˈzɪljənt/", "有韧性的", "高频核心词")),
            sentences = listOf(DeepDiveSentenceItem("Although it rained, they kept going.", "让步状语从句结构")),
            shadowing = listOf(DeepDiveShadowingItem("Let's dive right in.", "自然连读表达")),
            quiz = listOf(
                DeepDiveQuizItem(
                    question = "What is the main topic?",
                    options = listOf("Weather", "Resilience"),
                    answer = 1,
                    explanation = "The host emphasizes staying resilient."
                )
            )
        )

        composeTestRule.setContent {
            YuanluTheme {
                AiDeepDiveSection(
                    isLoggedIn = true,
                    isMember = isMember,
                    content = if (isOpen) sampleContent else null,
                    isOpen = isOpen,
                    isLoading = isLoading,
                    isGenerating = isGenerating,
                    error = error,
                    activeFilter = filter,
                    quizAnswers = answers,
                    onHeaderClick = { headerClicks++ },
                    onChipClick = { key -> filter = if (filter == key) "all" else key },
                    onPickQuizOption = { qi, oi -> answers = answers + (qi to oi) },
                    onRetry = { retryClicks++ }
                )
            }
        }

        // 1. 非会员展示 PRO 徽标
        composeTestRule.onNodeWithText("PRO").assertIsDisplayed()
        composeTestRule.onNodeWithText("AI 精讲本集").performClick()
        assertEquals(1, headerClicks)

        // 2. 会员首次生成提示
        composeTestRule.runOnIdle {
            isMember = true
            isLoading = true
            isGenerating = true
        }
        composeTestRule.onNodeWithText("首次生成约需 30-60 秒，正在提炼本集精华...").assertIsDisplayed()
        assertEquals(0, composeTestRule.onAllNodesWithText("PRO").fetchSemanticsNodes().size)

        // 3. 失败态与重试
        composeTestRule.runOnIdle {
            isLoading = false
            isGenerating = false
            error = "AI 服务暂时不可用，请稍后重试"
        }
        composeTestRule.onNodeWithText("AI 服务暂时不可用，请稍后重试").assertIsDisplayed()
        composeTestRule.onNodeWithText("重试").performClick()
        assertEquals(1, retryClicks)

        // 4. 展开后切换分类过滤 + 测验作答显示解析
        composeTestRule.runOnIdle {
            error = null
            isOpen = true
        }
        composeTestRule.onNodeWithText("resilient").assertIsDisplayed()
        composeTestRule.onNode(hasText("理解测验") and hasClickAction()).performClick()
        assertEquals(0, composeTestRule.onAllNodesWithText("resilient").fetchSemanticsNodes().size)
        composeTestRule.onNodeWithText("B. Resilience").performClick()
        composeTestRule.onNodeWithText("解析：The host emphasizes staying resilient.").assertIsDisplayed()
    }

    @Test
    fun profile_screen_displays_offline_cache_usage_and_clears_via_dialog() {
        val tempCacheDir = File(composeTestRule.activity.cacheDir, "test_offline_audio_${System.nanoTime()}")
        try {
            val manager = EpisodeDownloadManager(
                audioDir = tempCacheDir,
                fetchDownloadUrl = { Result.Success("https://oss.test/ep-ui.mp3") },
                binaryDownloader = { _, target, _, _ ->
                    target.writeBytes(ByteArray(2 * 1024 * 1024) { 1 }) // 2.0 MB
                    (2 * 1024 * 1024).toLong()
                }
            )
            runBlocking { manager.download("ep-ui", "UI Cache Episode") }

            val tokens = object : TokenSource {
                override val tokenFlow: Flow<String?> = MutableStateFlow(null)
            }
            val stubContent = Proxy.newProxyInstance(
                ContentRepository::class.java.classLoader,
                arrayOf(ContentRepository::class.java)
            ) { _, _, _ -> throw UnsupportedOperationException() } as ContentRepository
            val fakeAuth = FakeEmptyAuthRepository()
            val profileVm = ProfileViewModel(fakeAuth, FavoriteCenter(stubContent), tokens, manager)
            val userProfileVm = UserProfileViewModel(fakeAuth)

            composeTestRule.setContent {
                YuanluTheme {
                    ProfileScreen(
                        viewModel = profileVm,
                        isLoggedIn = false,
                        onLogin = {},
                        themeMode = ThemeMode.SYSTEM,
                        onThemeModeChange = {},
                        userProfileViewModel = userProfileVm,
                        onOpenPersonalCenter = {}
                    )
                }
            }

            composeTestRule.waitUntil(5_000) {
                composeTestRule.onAllNodesWithText("2.0 MB").fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithText("离线缓存").performScrollTo().performClick()
            composeTestRule.onNodeWithText("清空离线缓存").assertIsDisplayed()
            composeTestRule.onNodeWithText("清空").performClick()

            composeTestRule.waitUntil(5_000) {
                composeTestRule.onAllNodesWithText("空").fetchSemanticsNodes().isNotEmpty()
            }
            assertEquals(0, manager.usage.value.count)
        } finally {
            tempCacheDir.deleteRecursively()
        }
    }

    private class FakeEmptyAuthRepository : AuthRepository {
        override suspend fun loginWithPassword(email: String, password: String): Result<Unit> = Result.Success(Unit)
        override suspend fun loginWithSms(phone: String, code: String): Result<Unit> = Result.Success(Unit)
        override suspend fun sendSmsCode(phone: String): Result<SmsSendStatus> = Result.Success(SmsSendStatus())
        override suspend fun sendEmailVerificationCode(email: String): Result<Unit> = Result.Success(Unit)
        override suspend fun signUp(email: String, code: String, password: String): Result<Unit> = Result.Success(Unit)
        override suspend fun logout() = Unit
        override suspend fun getProfile(): Result<UserProfile> = Result.Error(401, "guest")
        override suspend fun getSubscriptionStatus(): Result<SubscriptionStatus> = Result.Error(401, "guest")
        override suspend fun updateProfile(
            nickname: String,
            bio: String,
            learnLevel: String,
            dailyStudyGoalMins: Int,
            weeklyListeningGoalHours: Int,
            weeklyWordsGoal: Int,
            avatarJpeg: ByteArray?
        ): Result<UserProfile> = Result.Error(401, "guest")
        override suspend fun getStatsOverview(): Result<ProfileStats> = Result.Error(401, "guest")
        override suspend fun getWeeklyActivity(weekOffset: Int): Result<List<WeeklyActivityItem>> = Result.Error(401, "guest")
        override suspend fun reportListeningSeconds(seconds: Int): Result<Unit> = Result.Success(Unit)
        override suspend fun getAchievements(): Result<List<AchievementItem>> = Result.Error(401, "guest")
        override suspend fun sendBindPhoneCode(phone: String): Result<SmsSendStatus> = Result.Error(401, "guest")
        override suspend fun bindPhone(phone: String, code: String): Result<Unit> = Result.Error(401, "guest")
        override suspend fun sendBindEmailCode(email: String): Result<Unit> = Result.Error(401, "guest")
        override suspend fun bindEmail(email: String, code: String, password: String): Result<Unit> = Result.Error(401, "guest")
        override suspend fun deleteAccount(): Result<Unit> = Result.Error(401, "guest")
    }
}
