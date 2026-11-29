package com.wxkzd.yuanlu.feature.profile

import com.wxkzd.yuanlu.LearningPathDetailNav
import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.domain.model.AchievementItem
import com.wxkzd.yuanlu.domain.model.LearningReportData
import com.wxkzd.yuanlu.domain.model.LearningReportDay
import com.wxkzd.yuanlu.domain.model.ProfileStats
import com.wxkzd.yuanlu.domain.model.UserProfile
import com.wxkzd.yuanlu.domain.model.WeeklyActivityItem
import com.wxkzd.yuanlu.domain.repository.AuthRepository
import com.wxkzd.yuanlu.domain.repository.SmsSendStatus
import com.wxkzd.yuanlu.domain.repository.SubscriptionStatus
import com.wxkzd.yuanlu.parseDeepLinkToNavKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class Task08ProfileAndReportTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `ProfileStats prefers totalListeningSeconds over totalHours for minutes`() {
        val withSeconds = ProfileStats(totalHours = 0.2, totalListeningSeconds = 850L, savedSentenceCount = 12)
        assertEquals(14, withSeconds.totalListeningMinutes)
        assertEquals(12, withSeconds.savedSentenceCount)

        val fallback = ProfileStats(totalHours = 1.5, totalListeningSeconds = 0L)
        assertEquals(90, fallback.totalListeningMinutes)
    }

    @Test
    fun `LearningReportCore computes brief stats, heatmap alignment, and rule suggestions`() {
        // 2026-11-23 is Monday (0) .. 2026-11-29 is Sunday (6)
        val days = listOf(
            LearningReportDay("2026-11-23", minutes = 30, wordsLearned = 2, isActive = true),
            LearningReportDay("2026-11-24", minutes = 15, wordsLearned = 0, isActive = true),
            LearningReportDay("2026-11-25", minutes = 0, wordsLearned = 0, isActive = false),
            LearningReportDay("2026-11-26", minutes = 40, wordsLearned = 3, isActive = true),
            LearningReportDay("2026-11-27", minutes = 20, wordsLearned = 1, isActive = true),
            LearningReportDay("2026-11-28", minutes = 10, wordsLearned = 0, isActive = true),
            LearningReportDay("2026-11-29", minutes = 25, wordsLearned = 0, isActive = true)
        )
        val brief = LearningReportCore.computeBriefStats(days, streakDays = 4)
        assertEquals(140, brief.totalMins)
        assertEquals(2, brief.hours)
        assertEquals(20, brief.minsPart)
        assertEquals(6, brief.activeDays)
        assertEquals(4, brief.streakDays)
        assertEquals(6, brief.wordsLearned)

        val heatmap = LearningReportCore.buildHeatmapGrid(days)
        assertEquals(1, heatmap.weeks.size)
        assertEquals("11月", heatmap.weeks.first().monthLabel)
        assertEquals(40, heatmap.maxMinutes)
        assertEquals(0, heatmap.weeks.first().cells[2].level)
        assertEquals(4, heatmap.weeks.first().cells[3].level)

        val tips = LearningReportCore.generateSmartSuggestions(days, streakDays = 4, dailyGoalMins = 25)
        assertTrue(tips.size in 1..3)
        assertTrue(tips.first().contains("连续打卡 4 天"))
        assertTrue(tips.any { it.contains("低于目标 25 分钟") })
        assertTrue(tips.any { it.contains("稳定性很好") })
    }

    @Test
    fun `LearningReportViewModel gates PRO sections and refreshes when upgraded on resume`() = runTest(dispatcher) {
        var currentRole = "USER"
        var reportCalls = 0
        val repo = object : AuthRepository {
            override suspend fun loginWithPassword(email: String, password: String) = Result.Success(Unit)
            override suspend fun loginWithSms(phone: String, code: String) = Result.Success(Unit)
            override suspend fun logout() = Unit
            override suspend fun sendSmsCode(phone: String) = Result.Success(SmsSendStatus())
            override suspend fun sendEmailVerificationCode(email: String) = Result.Success(Unit)
            override suspend fun signUp(email: String, code: String, password: String) = Result.Success(Unit)
            override suspend fun getProfile() = Result.Success(UserProfile(userid = "u1"))
            override suspend fun getSubscriptionStatus() = Result.Success(SubscriptionStatus(currentRole, null, null))
            override suspend fun updateProfile(
                nickname: String, bio: String, learnLevel: String,
                dailyStudyGoalMins: Int, weeklyListeningGoalHours: Int, weeklyWordsGoal: Int,
                avatarJpeg: ByteArray?
            ) = Result.Success(UserProfile(userid = "u1"))
            override suspend fun getStatsOverview() = Result.Success(ProfileStats())
            override suspend fun getWeeklyActivity(weekOffset: Int) = Result.Success(emptyList<WeeklyActivityItem>())
            override suspend fun reportListeningSeconds(seconds: Int) = Result.Success(Unit)
            override suspend fun getAchievements() = Result.Success(emptyList<AchievementItem>())
            override suspend fun sendBindPhoneCode(phone: String) = Result.Success(SmsSendStatus())
            override suspend fun bindPhone(phone: String, code: String) = Result.Success(Unit)
            override suspend fun sendBindEmailCode(email: String) = Result.Success(Unit)
            override suspend fun bindEmail(email: String, code: String, password: String) = Result.Success(Unit)
            override suspend fun deleteAccount() = Result.Success(Unit)
            override suspend fun getLearningReport(): Result<LearningReportData> {
                reportCalls++
                val count = if (currentRole == "PREMIUM") 90 else 7
                val days = (1..count).map { i ->
                    LearningReportDay(date = "2026-09-%02d".format((i % 28) + 1), minutes = 15, isActive = true)
                }
                return Result.Success(LearningReportData(days = days, streakDays = 3, dailyGoalMins = 20))
            }
        }

        val vm = LearningReportViewModel(repo)
        runCurrent()

        assertFalse(vm.uiState.value.isPremium)
        assertTrue(vm.uiState.value.suggestions.isEmpty())
        assertEquals(1, reportCalls)

        // Simulate user upgrading to PRO and returning to screen
        currentRole = "PREMIUM"
        vm.refreshSubscriptionOnResume()
        runCurrent()

        assertTrue(vm.uiState.value.isPremium)
        assertEquals(2, reportCalls)
        assertEquals(90, vm.uiState.value.trendDays.size)
        assertTrue(vm.uiState.value.suggestions.isNotEmpty())
    }

    @Test
    fun `parseDeepLinkToNavKey supports shared learning path web URL`() {
        val nav = parseDeepLinkToNavKey(
            scheme = "https",
            host = "www.wxkzd.com",
            path = "/library/learning-paths/42",
            queryParam = { null }
        )
        assertEquals(LearningPathDetailNav(42), nav)
    }

    @Test
    fun `ContactFormValidator enforces email, subject, and message rules`() {
        assertEquals("邮箱不能为空", ContactFormValidator.validateEmail(""))
        assertEquals("请输入有效的邮箱地址", ContactFormValidator.validateEmail("bad-email"))
        assertEquals(null, ContactFormValidator.validateEmail("user@example.com"))

        assertEquals("主题不能为空", ContactFormValidator.validateSubject(""))
        assertEquals(null, ContactFormValidator.validateSubject("播放反馈"))

        assertEquals("留言内容至少需要10个字符", ContactFormValidator.validateMessage("太短了"))
        assertEquals(null, ContactFormValidator.validateMessage("这是一条超过十个字符的完整反馈留言内容。"))
        assertTrue(ContactFormValidator.isFormValid("user@example.com", "播放反馈", "这是一条超过十个字符的完整反馈留言内容。"))
    }
}
