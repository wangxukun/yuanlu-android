package com.wxkzd.yuanlu.feature.profile

import com.wxkzd.yuanlu.FakeContentRepository
import com.wxkzd.yuanlu.FakeTokenSource
import com.wxkzd.yuanlu.domain.repository.SubscriptionStatus
import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.feature.favorites.FavoriteCenter
import com.wxkzd.yuanlu.domain.model.AchievementItem
import com.wxkzd.yuanlu.domain.model.ProfileStats
import com.wxkzd.yuanlu.domain.model.UserProfile
import com.wxkzd.yuanlu.domain.model.WeeklyActivityItem
import com.wxkzd.yuanlu.domain.repository.AuthRepository
import com.wxkzd.yuanlu.domain.repository.SmsSendStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {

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
    fun `auth state login loads profile`() = runTest(dispatcher) {
        val repository = FakeAuthRepository(
            profile = UserProfile(
                userid = "u1",
                nickname = "远路客",
                email = "a@b.com",
                role = "PREMIUM"
            )
        )
        val tokens = FakeTokenSource()
        val viewModel = ProfileViewModel(repository, FavoriteCenter(FakeContentRepository()), tokens)
        tokens.login()
        runCurrent()

        assertEquals("远路客", viewModel.uiState.value.profile?.nickname)
        assertEquals("PREMIUM", viewModel.uiState.value.profile?.role)
    }

    @Test
    fun `auth state guest clears profile`() = runTest(dispatcher) {
        val repository = FakeAuthRepository()
        val tokens = FakeTokenSource()
        val viewModel = ProfileViewModel(repository, FavoriteCenter(FakeContentRepository()), tokens)
        tokens.login()
        runCurrent()
        assertEquals("远路客", viewModel.uiState.value.profile?.nickname)

        tokens.logout()
        runCurrent()
        assertNull(viewModel.uiState.value.profile)
    }

    @Test
    fun `logout clears profile`() = runTest(dispatcher) {
        val tokens = FakeTokenSource()
        val repository = FakeAuthRepository(onLogout = tokens::logout)
        val viewModel = ProfileViewModel(repository, FavoriteCenter(FakeContentRepository()), tokens)
        tokens.login()
        runCurrent()
        viewModel.logout()
        runCurrent()

        assertNull(viewModel.uiState.value.profile)
        assertEquals(1, repository.logoutCalls)
    }

    @Test
    fun `subscription refresh follows the current session`() = runTest(dispatcher) {
        val repository = FakeAuthRepository()
        val tokens = FakeTokenSource()
        val viewModel = ProfileViewModel(repository, FavoriteCenter(FakeContentRepository()), tokens)
        runCurrent()
        viewModel.refreshSubscription()
        assertEquals(0, repository.subscriptionCalls)

        val premium = SubscriptionStatus("PREMIUM", "2027年1月1日", "2027-01-01T00:00:00Z")
        repository.subscription = Result.Success(premium)
        tokens.login("first")
        runCurrent()
        assertEquals(premium, viewModel.uiState.value.subscription)

        repository.subscription = Result.NetworkError
        viewModel.refreshSubscription()
        runCurrent()
        assertEquals(premium, viewModel.uiState.value.subscription)

        val expired = SubscriptionStatus("USER", null, null)
        repository.subscription = Result.Success(expired)
        viewModel.refreshSubscription()
        runCurrent()
        assertEquals(expired, viewModel.uiState.value.subscription)

        repository.subscription = Result.NetworkError
        tokens.login("second")
        runCurrent()
        assertNull(viewModel.uiState.value.subscription)

        val admin = SubscriptionStatus("ADMIN", null, null)
        repository.subscription = Result.Success(admin)
        viewModel.refreshSubscription()
        runCurrent()
        assertEquals(admin, viewModel.uiState.value.subscription)

        tokens.logout()
        runCurrent()
        assertNull(viewModel.uiState.value.subscription)
    }

    @Test
    fun `load error surfaces message and retry works`() = runTest(dispatcher) {
        val repository = FakeAuthRepository(profileError = "请先登录")
        val tokens = FakeTokenSource()
        val viewModel = ProfileViewModel(repository, FavoriteCenter(FakeContentRepository()), tokens)
        tokens.login()
        runCurrent()
        assertEquals("请先登录", viewModel.uiState.value.error)
        assertNull(viewModel.uiState.value.subscription)

        val premium = SubscriptionStatus("PREMIUM", "2027年1月1日", "2027-01-01T00:00:00Z")
        repository.profileError = null
        repository.subscription = Result.Success(premium)
        viewModel.retry()
        runCurrent()
        assertEquals("远路客", viewModel.uiState.value.profile?.nickname)
        assertEquals(premium, viewModel.uiState.value.subscription)
    }

    @Test
    fun `401 403 404 clear subscription while 500 preserves last same session value`() = runTest(dispatcher) {
        val repository = FakeAuthRepository()
        val tokens = FakeTokenSource()
        val viewModel = ProfileViewModel(repository, FavoriteCenter(FakeContentRepository()), tokens)
        val premium = SubscriptionStatus("PREMIUM", "2027年1月1日", "2027-01-01T00:00:00Z")
        repository.subscription = Result.Success(premium)
        tokens.login("session-1")
        runCurrent()
        assertEquals(premium, viewModel.uiState.value.subscription)

        repository.subscription = Result.Error(500, "Internal Server Error")
        viewModel.refreshSubscription()
        runCurrent()
        assertEquals(premium, viewModel.uiState.value.subscription)

        for (code in listOf(401, 403, 404)) {
            repository.subscription = Result.Success(premium)
            viewModel.refreshSubscription()
            runCurrent()
            assertEquals(premium, viewModel.uiState.value.subscription)

            repository.subscription = Result.Error(code, "err-$code")
            viewModel.refreshSubscription()
            runCurrent()
            assertNull("HTTP $code should clear subscription", viewModel.uiState.value.subscription)
        }
    }

    @Test
    fun `in flight subscription from previous session cannot overwrite switched account`() = runTest(dispatcher) {
        val firstResponse = CompletableDeferred<Result<SubscriptionStatus>>()
        val secondResponse = CompletableDeferred<Result<SubscriptionStatus>>()
        val queue = ArrayDeque(listOf(firstResponse, secondResponse))
        val repository = FakeAuthRepository(
            subscriptionProvider = { queue.removeFirst().await() }
        )
        val tokens = FakeTokenSource()
        val viewModel = ProfileViewModel(repository, FavoriteCenter(FakeContentRepository()), tokens)

        tokens.login("account-A")
        runCurrent()
        assertEquals(1, repository.subscriptionCalls)

        // 并发重复刷新去重：在途期间再次调用不发新请求
        viewModel.refreshSubscription()
        runCurrent()
        assertEquals(1, repository.subscriptionCalls)

        // 换号后旧请求延迟返回 PREMIUM，不得污染新账号
        tokens.login("account-B")
        runCurrent()
        assertEquals(2, repository.subscriptionCalls)

        firstResponse.complete(Result.Success(SubscriptionStatus("PREMIUM", "2027年1月1日", "2027-01-01T00:00:00Z")))
        runCurrent()
        assertNull(viewModel.uiState.value.subscription)

        val freeUser = SubscriptionStatus("USER", null, null)
        secondResponse.complete(Result.Success(freeUser))
        runCurrent()
        assertEquals(freeUser, viewModel.uiState.value.subscription)
    }

    @Test
    fun `pull to refresh recovers both profile and subscription after transient network error`() = runTest(dispatcher) {
        val repository = FakeAuthRepository()
        val tokens = FakeTokenSource()
        val viewModel = ProfileViewModel(repository, FavoriteCenter(FakeContentRepository()), tokens)
        val premium = SubscriptionStatus("PREMIUM", "2027年1月1日", "2027-01-01T00:00:00Z")
        repository.subscription = Result.Success(premium)
        tokens.login("session-1")
        runCurrent()
        assertEquals(premium, viewModel.uiState.value.subscription)

        repository.subscription = Result.NetworkError
        viewModel.refresh()
        runCurrent()
        assertEquals(premium, viewModel.uiState.value.subscription)

        val expired = SubscriptionStatus("USER", null, null)
        repository.subscription = Result.Success(expired)
        viewModel.refresh()
        runCurrent()
        assertEquals(expired, viewModel.uiState.value.subscription)
    }
}

private class FakeAuthRepository(
    var profileError: String? = null,
    profile: UserProfile = UserProfile(userid = "u1", nickname = "远路客"),
    private val onLogout: () -> Unit = {},
    private val subscriptionProvider: (suspend () -> Result<SubscriptionStatus>)? = null
) : AuthRepository {
    var subscription: Result<SubscriptionStatus> = Result.NetworkError
    var subscriptionCalls = 0

    override suspend fun getSubscriptionStatus(): Result<SubscriptionStatus> {
        subscriptionCalls++
        return subscriptionProvider?.invoke() ?: subscription
    }
    override suspend fun reportListeningSeconds(seconds: Int): Result<Unit> =
        Result.Success(Unit)
    private val profileResult = profile
    var logoutCalls = 0
    override suspend fun loginWithPassword(email: String, password: String): Result<Unit> =
        Result.Success(Unit)
    override suspend fun loginWithSms(phone: String, code: String): Result<Unit> =
        Result.Success(Unit)
    override suspend fun logout() {
        onLogout()
        logoutCalls++
    }
    override suspend fun sendSmsCode(phone: String): Result<SmsSendStatus> =
        Result.Success(SmsSendStatus())
    override suspend fun sendEmailVerificationCode(email: String): Result<Unit> =
        Result.Error(600, "not implemented in fake")
    override suspend fun signUp(email: String, code: String, password: String): Result<Unit> =
        Result.Error(600, "not implemented in fake")
    override suspend fun sendBindPhoneCode(phone: String): Result<SmsSendStatus> =
        Result.Error(600, "not implemented in fake")
    override suspend fun bindPhone(phone: String, code: String): Result<Unit> =
        Result.Error(600, "not implemented in fake")
    override suspend fun sendBindEmailCode(email: String): Result<Unit> =
        Result.Error(600, "not implemented in fake")
    override suspend fun bindEmail(email: String, code: String, password: String): Result<Unit> =
        Result.Error(600, "not implemented in fake")
    override suspend fun deleteAccount(): Result<Unit> =
        Result.Error(600, "not implemented in fake")
    override suspend fun getProfile(): Result<UserProfile> =
        profileError?.let { Result.Error(401, it) } ?: Result.Success(profileResult)
    override suspend fun updateProfile(
        nickname: String,
        bio: String,
        learnLevel: String,
        dailyStudyGoalMins: Int,
        weeklyListeningGoalHours: Int,
        weeklyWordsGoal: Int,
        avatarJpeg: ByteArray?
    ): Result<UserProfile> = Result.Error(600, "not implemented")
    override suspend fun getStatsOverview(): Result<ProfileStats> =
        Result.Error(600, "not implemented")
    override suspend fun getWeeklyActivity(weekOffset: Int): Result<List<WeeklyActivityItem>> =
        Result.Error(600, "not implemented")
    override suspend fun getAchievements(): Result<List<AchievementItem>> =
        Result.Error(600, "not implemented")
}
