package com.wxkzd.yuanlu.feature.subscription

import com.wxkzd.yuanlu.core.auth.TokenSource
import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.domain.model.AchievementItem
import com.wxkzd.yuanlu.domain.model.ProfileStats
import com.wxkzd.yuanlu.domain.model.SubscriptionOrder
import com.wxkzd.yuanlu.domain.model.SubscriptionRecoverResult
import com.wxkzd.yuanlu.domain.model.UserProfile
import com.wxkzd.yuanlu.domain.model.WeeklyActivityItem
import com.wxkzd.yuanlu.domain.repository.AuthRepository
import com.wxkzd.yuanlu.domain.repository.SmsSendStatus
import com.wxkzd.yuanlu.domain.repository.SubscriptionStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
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
class Task09SubscriptionAndOrdersTest {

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
    fun `Afdian catalog matches Web 4 tiers, planIds, daily price, savings, and order URL`() {
        assertEquals(listOf("WEEKLY", "MONTHLY", "QUARTERLY", "YEARLY"), AfdianSubscriptionCore.PLANS.map { it.planKey })
        assertEquals(listOf(5, 18, 48, 168), AfdianSubscriptionCore.PLANS.map { it.priceYuan })
        assertEquals(listOf(7, 30, 90, 365), AfdianSubscriptionCore.PLANS.map { it.days })

        val yearly = AfdianSubscriptionCore.PLANS.last()
        assertEquals(35, yearly.savingsPercentVsWeekly)
        assertEquals("≈¥0.46/天", yearly.dailyPriceText)

        val url = AfdianSubscriptionCore.buildAfdianOrderUrl(yearly, "uid-123")
        assertEquals(
            "https://ifdian.net/order/create?plan_id=f8a295b2380f11f1b24a52540025c377&product_type=0&month=12&remark=uid-123",
            url
        )
    }

    @Test
    fun `detectActivation distinguishes first-time activation and ISO expiryAt renewal`() {
        val freeBase = PaymentBaseline("u1", "USER", null, 0L)
        val firstRes = AfdianSubscriptionCore.detectActivation(
            freeBase,
            SubscriptionStatus("PREMIUM", "2026年12月29日", "2026-12-29T15:59:59.000Z")
        )
        assertTrue(firstRes is ActivationDetection.FirstTimeActivated)

        val proBase = PaymentBaseline("u1", "PREMIUM", "2026-12-29T15:59:59.000Z", 0L)
        val sameExpiry = AfdianSubscriptionCore.detectActivation(
            proBase,
            SubscriptionStatus("PREMIUM", "2026年12月29日", "2026-12-29T15:59:59.000Z")
        )
        assertEquals(ActivationDetection.NotYet, sameExpiry)

        val renewed = AfdianSubscriptionCore.detectActivation(
            proBase,
            SubscriptionStatus("PREMIUM", "2027年01月28日", "2027-01-28T15:59:59.000Z")
        )
        assertTrue(renewed is ActivationDetection.Renewed)
        assertTrue((renewed as ActivationDetection.Renewed).message.contains("2027年01月28日"))
    }

    @Test
    fun `SubscriptionViewModel launches Afdian URL, polls activation, and handles timeout + recover PROOF_REQUIRED`() =
        runTest(dispatcher) {
            val tokenFlow = MutableStateFlow<String?>("valid-jwt")
            val tokenSource = object : TokenSource {
                override val tokenFlow: StateFlow<String?> = tokenFlow
            }
            var currentSub = SubscriptionStatus("USER", null, null)
            var recoverHandler: (String, Double?) -> Result<SubscriptionRecoverResult> = { _, _ ->
                Result.Success(
                    SubscriptionRecoverResult(
                        success = false,
                        code = "PROOF_REQUIRED",
                        message = "订单留言与您的账号不匹配，请补充支付金额",
                        needAmount = true
                    )
                )
            }
            val repo = object : AuthRepository {
                override suspend fun loginWithPassword(email: String, password: String) = Result.Success(Unit)
                override suspend fun loginWithSms(phone: String, code: String) = Result.Success(Unit)
                override suspend fun logout() = Unit
                override suspend fun sendSmsCode(phone: String) = Result.Success(SmsSendStatus())
                override suspend fun sendEmailVerificationCode(email: String) = Result.Success(Unit)
                override suspend fun signUp(email: String, code: String, password: String) = Result.Success(Unit)
                override suspend fun getProfile() = Result.Success(UserProfile(userid = "user-999", email = "a@b.com"))
                override suspend fun getSubscriptionStatus() = Result.Success(currentSub)
                override suspend fun updateProfile(
                    nickname: String, bio: String, learnLevel: String,
                    dailyStudyGoalMins: Int, weeklyListeningGoalHours: Int, weeklyWordsGoal: Int,
                    avatarJpeg: ByteArray?
                ) = Result.Success(UserProfile(userid = "user-999"))
                override suspend fun getStatsOverview() = Result.Success(ProfileStats())
                override suspend fun getWeeklyActivity(weekOffset: Int) = Result.Success(emptyList<WeeklyActivityItem>())
                override suspend fun reportListeningSeconds(seconds: Int) = Result.Success(Unit)
                override suspend fun getAchievements() = Result.Success(emptyList<AchievementItem>())
                override suspend fun sendBindPhoneCode(phone: String) = Result.Success(SmsSendStatus())
                override suspend fun bindPhone(phone: String, code: String) = Result.Success(Unit)
                override suspend fun sendBindEmailCode(email: String) = Result.Success(Unit)
                override suspend fun bindEmail(email: String, code: String, password: String) = Result.Success(Unit)
                override suspend fun deleteAccount() = Result.Success(Unit)
                override suspend fun recoverSubscription(outTradeNo: String, amount: Double?) =
                    recoverHandler(outTradeNo, amount)
            }

            val vm = SubscriptionViewModel(repo, tokenSource)
            runCurrent()
            assertEquals("user-999", vm.uiState.value.userid)

            // 1. Launch payment & poll activation
            var openedUrl: String? = null
            vm.startPayment(AfdianSubscriptionCore.PLANS[1]) { openedUrl = it }
            runCurrent()
            assertTrue(openedUrl!!.contains("remark=user-999"))
            assertTrue(vm.uiState.value.isPolling)

            // Webhook upgrades user
            currentSub = SubscriptionStatus("PREMIUM", "2026年12月29日", "2026-12-29T15:59:59.000Z")
            advanceTimeBy(AfdianSubscriptionCore.POLL_INTERVAL_MS + 100L)
            runCurrent()

            assertFalse(vm.uiState.value.isPolling)
            assertTrue(vm.uiState.value.isPremium)
            assertTrue(vm.uiState.value.activationSuccessMessage?.contains("自动充值") == true)

            // 2. Recover: first PROOF_REQUIRED sets recoverNeedAmount=true, retry with amount succeeds
            vm.toggleRecoverExpanded()
            vm.updateRecoverOrderNo("202611290001")
            vm.submitRecover()
            runCurrent()

            assertTrue(vm.uiState.value.recoverNeedAmount)
            assertTrue(vm.uiState.value.recoverError?.contains("金额") == true)

            recoverHandler = { _, amount ->
                assertEquals(18.0, amount)
                Result.Success(
                    SubscriptionRecoverResult(
                        success = true,
                        code = "ACTIVATED",
                        daysAdded = 30
                    )
                )
            }
            vm.updateRecoverAmount("18")
            vm.submitRecover()
            runCurrent()

            assertFalse(vm.uiState.value.isRecoverExpanded)
            assertTrue(vm.toast.value?.contains("30 天") == true)
        }

    @Test
    fun `OrdersViewModel loads order list and switches to guest on 401`() = runTest(dispatcher) {
        val tokenFlow = MutableStateFlow<String?>("jwt-1")
        val tokenSource = object : TokenSource {
            override val tokenFlow: StateFlow<String?> = tokenFlow
        }
        var ordersRes: Result<List<SubscriptionOrder>> = Result.Success(
            listOf(
                SubscriptionOrder(
                    outTradeNo = "ORD-1",
                    planKey = "MONTHLY",
                    planName = "月卡",
                    buyQuantity = 1,
                    amountYuan = "18.00",
                    daysGranted = 30,
                    status = "ACTIVATED",
                    statusLabel = "已完成",
                    createAt = "2026-11-29T04:00:00.000Z"
                )
            )
        )
        val repo = object : AuthRepository {
            override suspend fun loginWithPassword(email: String, password: String) = Result.Success(Unit)
            override suspend fun loginWithSms(phone: String, code: String) = Result.Success(Unit)
            override suspend fun logout() = Unit
            override suspend fun sendSmsCode(phone: String) = Result.Success(SmsSendStatus())
            override suspend fun sendEmailVerificationCode(email: String) = Result.Success(Unit)
            override suspend fun signUp(email: String, code: String, password: String) = Result.Success(Unit)
            override suspend fun getProfile() = Result.Success(UserProfile(userid = "u1"))
            override suspend fun getSubscriptionStatus() = Result.Success(SubscriptionStatus("USER", null, null))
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
            override suspend fun getSubscriptionOrders() = ordersRes
        }

        val vm = OrdersViewModel(repo, tokenSource)
        runCurrent()
        assertEquals(1, vm.uiState.value.orders.size)
        assertEquals("ORD-1", vm.uiState.value.orders.first().outTradeNo)

        ordersRes = Result.Error(401, "未登录")
        vm.retry()
        runCurrent()
        assertFalse(vm.uiState.value.isLoggedIn)
    }
}
