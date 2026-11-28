package com.wxkzd.yuanlu.feature.profile

import androidx.activity.ComponentActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wxkzd.yuanlu.core.auth.TokenSource
import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.domain.model.AchievementItem
import com.wxkzd.yuanlu.domain.model.ProfileStats
import com.wxkzd.yuanlu.domain.model.UserProfile
import com.wxkzd.yuanlu.domain.model.WeeklyActivityItem
import com.wxkzd.yuanlu.domain.repository.AuthRepository
import com.wxkzd.yuanlu.domain.repository.ContentRepository
import com.wxkzd.yuanlu.domain.repository.SmsSendStatus
import com.wxkzd.yuanlu.domain.repository.SubscriptionStatus
import com.wxkzd.yuanlu.feature.favorites.FavoriteCenter
import com.wxkzd.yuanlu.theme.ThemeMode
import com.wxkzd.yuanlu.theme.YuanluTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.lang.reflect.Proxy

/**
 * 任务 02 边界真机 UI 验收测试（不触碰设备真实 auth_prefs 与生产账号）：
 * 覆盖游客态、自然到期（PREMIUM -> USER）、管理员无到期日（含控制台入口）、
 * 断网保留/重试恢复以及退出登录回到游客态。
 */
@RunWith(AndroidJUnit4::class)
class ProfileScreenSubscriptionTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private class InMemoryTokenSource(initial: String? = null) : TokenSource {
        val state = MutableStateFlow(initial)
        override val tokenFlow: Flow<String?> = state
    }

    private fun stubContentRepository(): ContentRepository =
        Proxy.newProxyInstance(
            ContentRepository::class.java.classLoader,
            arrayOf(ContentRepository::class.java)
        ) { _, _, _ -> throw UnsupportedOperationException("not expected in ProfileScreen test") } as ContentRepository

    private class FakeProfileAuthRepository(
        var profileResult: Result<UserProfile> = Result.Success(
            UserProfile(userid = "u1", nickname = "测试用户", email = "tester@example.com", role = "USER")
        ),
        var subscriptionResult: Result<SubscriptionStatus> = Result.Success(
            SubscriptionStatus("USER", null, null)
        ),
        private val onLogout: () -> Unit = {}
    ) : AuthRepository {
        var subscriptionCalls = 0

        override suspend fun getProfile(): Result<UserProfile> = profileResult
        override suspend fun getSubscriptionStatus(): Result<SubscriptionStatus> {
            subscriptionCalls++
            return subscriptionResult
        }
        override suspend fun logout() = onLogout()
        override suspend fun loginWithPassword(email: String, password: String): Result<Unit> = Result.Success(Unit)
        override suspend fun loginWithSms(phone: String, code: String): Result<Unit> = Result.Success(Unit)
        override suspend fun sendSmsCode(phone: String): Result<SmsSendStatus> = Result.Success(SmsSendStatus())
        override suspend fun sendEmailVerificationCode(email: String): Result<Unit> = Result.Success(Unit)
        override suspend fun signUp(email: String, code: String, password: String): Result<Unit> = Result.Success(Unit)
        override suspend fun updateProfile(
            nickname: String,
            bio: String,
            learnLevel: String,
            dailyStudyGoalMins: Int,
            weeklyListeningGoalHours: Int,
            weeklyWordsGoal: Int,
            avatarJpeg: ByteArray?
        ): Result<UserProfile> = profileResult
        override suspend fun getStatsOverview(): Result<ProfileStats> = Result.Error(500, "unused")
        override suspend fun getWeeklyActivity(weekOffset: Int): Result<List<WeeklyActivityItem>> = Result.Error(500, "unused")
        override suspend fun reportListeningSeconds(seconds: Int): Result<Unit> = Result.Success(Unit)
        override suspend fun getAchievements(): Result<List<AchievementItem>> = Result.Error(500, "unused")
        override suspend fun sendBindPhoneCode(phone: String): Result<SmsSendStatus> = Result.Error(500, "unused")
        override suspend fun bindPhone(phone: String, code: String): Result<Unit> = Result.Error(500, "unused")
        override suspend fun sendBindEmailCode(email: String): Result<Unit> = Result.Error(500, "unused")
        override suspend fun bindEmail(email: String, code: String, password: String): Result<Unit> = Result.Error(500, "unused")
        override suspend fun deleteAccount(): Result<Unit> = Result.Error(500, "unused")
    }

    private fun mountProfile(
        tokens: InMemoryTokenSource,
        repository: FakeProfileAuthRepository
    ): ProfileViewModel {
        val profileViewModel = ProfileViewModel(
            authRepository = repository,
            favoriteCenter = FavoriteCenter(stubContentRepository()),
            tokenSource = tokens
        )
        val userProfileViewModel = UserProfileViewModel(repository)
        composeTestRule.setContent {
            val token by tokens.state.collectAsState()
            YuanluTheme {
                ProfileScreen(
                    viewModel = profileViewModel,
                    isLoggedIn = !token.isNullOrBlank(),
                    onLogin = {},
                    themeMode = ThemeMode.SYSTEM,
                    onThemeModeChange = {},
                    userProfileViewModel = userProfileViewModel,
                    onOpenPersonalCenter = {}
                )
            }
        }
        return profileViewModel
    }

    @Test
    fun guest_to_premium_to_natural_expiry_to_logout() {
        val tokens = InMemoryTokenSource(null)
        val repository = FakeProfileAuthRepository(
            subscriptionResult = Result.Success(
                SubscriptionStatus("PREMIUM", "2027年1月1日", "2027-01-01T00:00:00Z")
            ),
            onLogout = { tokens.state.value = null }
        )
        val viewModel = mountProfile(tokens, repository)

        // 1. 游客态不请求订阅状态，显示未登录引导卡，无角色标识与控制台
        composeTestRule.onNodeWithText("未登录").assertIsDisplayed()
        assertEquals(0, repository.subscriptionCalls)
        assertEquals(0, composeTestRule.onAllNodesWithText("高级会员").fetchSemanticsNodes().size)
        assertEquals(0, composeTestRule.onAllNodesWithText("控制台").fetchSemanticsNodes().size)

        // 2. 登录为高级会员
        tokens.state.value = "token-premium"
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithText("高级会员").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("测试用户").assertIsDisplayed()
        composeTestRule.onNodeWithText("高级会员").assertIsDisplayed()
        assertEquals(0, composeTestRule.onAllNodesWithText("控制台").fetchSemanticsNodes().size)

        // 3. 短时断网保持当前会话的高级会员标识
        repository.subscriptionResult = Result.NetworkError
        composeTestRule.runOnIdle { viewModel.refreshSubscription() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("高级会员").assertIsDisplayed()

        // 4. 自然到期后刷新转为普通用户，旧标识消失
        repository.subscriptionResult = Result.Success(SubscriptionStatus("USER", null, null))
        composeTestRule.runOnIdle { viewModel.refreshSubscription() }
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithText("普通用户").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(0, composeTestRule.onAllNodesWithText("高级会员").fetchSemanticsNodes().size)

        // 5. 退出登录回到游客态
        composeTestRule.onNodeWithText("退出登录").performScrollTo().performClick()
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithText("未登录").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(0, composeTestRule.onAllNodesWithText("普通用户").fetchSemanticsNodes().size)
        assertEquals(0, composeTestRule.onAllNodesWithText("测试用户").fetchSemanticsNodes().size)
    }

    @Test
    fun admin_with_null_expiry_shows_badge_and_console_and_clears_on_logout() {
        val tokens = InMemoryTokenSource("token-admin")
        val repository = FakeProfileAuthRepository(
            profileResult = Result.Success(
                UserProfile(userid = "admin-1", nickname = "站点管理员", email = "admin@example.com", role = "USER")
            ),
            subscriptionResult = Result.Success(SubscriptionStatus("ADMIN", null, null)),
            onLogout = { tokens.state.value = null }
        )
        mountProfile(tokens, repository)

        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithText("管理员").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("管理员").assertIsDisplayed()
        composeTestRule.onNodeWithText("控制台").assertIsDisplayed()

        composeTestRule.onNodeWithText("退出登录").performScrollTo().performClick()
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithText("未登录").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(0, composeTestRule.onAllNodesWithText("管理员").fetchSemanticsNodes().size)
        assertEquals(0, composeTestRule.onAllNodesWithText("控制台").fetchSemanticsNodes().size)
    }

    @Test
    fun initial_offline_retry_recovers_profile_and_subscription_badge() {
        val tokens = InMemoryTokenSource("token-offline")
        val repository = FakeProfileAuthRepository(
            profileResult = Result.NetworkError,
            subscriptionResult = Result.NetworkError
        )
        mountProfile(tokens, repository)

        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithText("点击重试").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("网络连接失败").assertIsDisplayed()

        repository.profileResult = Result.Success(
            UserProfile(userid = "u2", nickname = "断网恢复用户", email = "recover@example.com", role = "USER")
        )
        repository.subscriptionResult = Result.Success(
            SubscriptionStatus("PREMIUM", "2027年2月1日", "2027-02-01T00:00:00Z")
        )
        composeTestRule.onNodeWithText("点击重试").performClick()

        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithText("断网恢复用户").fetchSemanticsNodes().isNotEmpty() &&
                composeTestRule.onAllNodesWithText("高级会员").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("高级会员").assertIsDisplayed()
    }
}
