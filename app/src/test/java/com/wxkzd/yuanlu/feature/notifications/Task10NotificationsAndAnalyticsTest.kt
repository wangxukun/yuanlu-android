package com.wxkzd.yuanlu.feature.notifications

import com.wxkzd.yuanlu.core.analytics.AnalyticsTracker
import com.wxkzd.yuanlu.core.auth.TokenSource
import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.domain.model.AchievementItem
import com.wxkzd.yuanlu.domain.model.NotificationItem
import com.wxkzd.yuanlu.domain.model.NotificationListBundle
import com.wxkzd.yuanlu.domain.model.ProfileStats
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
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class Task10NotificationsAndAnalyticsTest {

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
    fun `NotificationCore resolves targetUrl, badge cap, and zh-CN relative time`() {
        assertEquals(
            NotificationTarget.Episode("ep_123"),
            NotificationCore.resolveTarget("/episode/ep_123?commentId=9")
        )
        assertEquals(
            NotificationTarget.LearningReport,
            NotificationCore.resolveTarget("/library/learning-report")
        )
        assertEquals(
            NotificationTarget.LearningReport,
            NotificationCore.resolveTarget("/charts?tab=1")
        )
        assertEquals(NotificationTarget.None, NotificationCore.resolveTarget("/unknown/path"))
        assertEquals(NotificationTarget.None, NotificationCore.resolveTarget(null))

        assertNull(NotificationCore.formatUnreadBadge(0))
        assertEquals("7", NotificationCore.formatUnreadBadge(7))
        assertEquals("99", NotificationCore.formatUnreadBadge(99))
        assertEquals("99+", NotificationCore.formatUnreadBadge(100))

        val now = NotificationCore.parseIsoUtcMillis("2026-11-29T12:00:00.000Z")!!
        assertEquals("不到 1 分钟前", NotificationCore.formatDistanceZh("2026-11-29T11:59:45.000Z", now))
        assertEquals("10 分钟前", NotificationCore.formatDistanceZh("2026-11-29T11:50:00.000Z", now))
        assertEquals("大约 1 小时前", NotificationCore.formatDistanceZh("2026-11-29T11:00:00.000Z", now))
        assertEquals("1 天前", NotificationCore.formatDistanceZh("2026-11-28T12:00:00.000Z", now))
    }

    @Test
    fun `NotificationsViewModel filters, optimistically marks read, marks all read, and deletes with center sync`() =
        runTest(dispatcher) {
            val tokenFlow = MutableStateFlow<String?>("jwt-notif")
            val tokenSource = object : TokenSource {
                override val tokenFlow: StateFlow<String?> = tokenFlow
            }
            val readIds = mutableListOf<Int>()
            val deletedIds = mutableListOf<Int>()
            var markAllCalls = 0

            val initialItems = listOf(
                NotificationItem(1, "Alice 回复了你", "2026-11-29T04:00:00.000Z", isRead = false, type = "REPLY", targetUrl = "/episode/ep_1"),
                NotificationItem(2, "新剧集上线", "2026-11-29T03:00:00.000Z", isRead = false, type = "EPISODE_UPDATE", targetUrl = "/library/learning-report"),
                NotificationItem(3, "系统公告", "2026-11-28T03:00:00.000Z", isRead = true, type = "SYSTEM", targetUrl = null)
            )
            val repo = fakeAuthRepo(
                notifications = NotificationListBundle(unreadCount = 2, notifications = initialItems),
                onRead = { readIds.add(it) },
                onMarkAll = { markAllCalls++ },
                onDelete = { deletedIds.add(it) }
            )
            val center = NotificationsCenter(repo)
            val vm = NotificationsViewModel(repo, center, tokenSource)
            runCurrent()

            assertEquals(2, vm.uiState.value.unreadCount)
            assertEquals(2, center.unreadCount.value)

            // Type filter
            vm.selectTab(NotificationFilterTab.REPLY)
            assertEquals(1, vm.uiState.value.displayedNotifications.size)
            vm.selectTab(NotificationFilterTab.ALL)

            // Click unread item -> optimistic read + center sync + target resolved
            val target = vm.onClickNotification(initialItems[0])
            runCurrent()
            assertEquals(NotificationTarget.Episode("ep_1"), target)
            assertEquals(1, vm.uiState.value.unreadCount)
            assertEquals(1, center.unreadCount.value)
            assertEquals(listOf(1), readIds)

            // Mark all read
            vm.markAllRead()
            runCurrent()
            assertEquals(1, markAllCalls)
            assertEquals(0, vm.uiState.value.unreadCount)
            assertEquals(0, center.unreadCount.value)

            // Delete item
            vm.requestDelete(initialItems[2])
            vm.confirmDelete()
            runCurrent()
            assertEquals(listOf(3), deletedIds)
            assertEquals(2, vm.uiState.value.allNotifications.size)
        }

    @Test
    fun `AnalyticsTracker deduplicates visits within 5s and enforces conversion whitelist`() {
        val repo = fakeAuthRepo()
        val tracker = AnalyticsTracker(repo)

        assertTrue(tracker.trackVisit("/discover", nowMs = 10_000L))
        assertFalse(tracker.trackVisit("discover", nowMs = 12_000L)) // within 5s -> deduped
        assertTrue(tracker.trackVisit("discover", nowMs = 15_001L))  // >5s -> allowed
        assertTrue(tracker.trackVisit("mine", nowMs = 15_500L))      // different path -> allowed
        assertFalse(tracker.trackVisit("   ", nowMs = 16_000L))      // blank -> ignored

        assertTrue(tracker.trackConversion("SUBSCRIBE_PAGE_VIEW", "android_mine"))
        assertFalse(tracker.trackConversion("UNKNOWN_EVENT", "android_mine"))

        // Verify kotlinx.serialization (encodeDefaults=false) ALWAYS emits "platform":"android"
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        val encoded = json.encodeToString(
            com.wxkzd.yuanlu.data.remote.dto.TrackVisitRequestDto.serializer(),
            com.wxkzd.yuanlu.data.remote.dto.TrackVisitRequestDto(path = "home", platform = "android")
        )
        assertTrue(encoded.contains("\"platform\":\"android\""))
    }

    private fun fakeAuthRepo(
        notifications: NotificationListBundle = NotificationListBundle(),
        onRead: (Int) -> Unit = {},
        onMarkAll: () -> Unit = {},
        onDelete: (Int) -> Unit = {}
    ): AuthRepository = object : AuthRepository {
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
        override suspend fun getNotifications() = Result.Success(notifications)
        override suspend fun markNotificationRead(notificationId: Int): Result<Unit> {
            onRead(notificationId)
            return Result.Success(Unit)
        }
        override suspend fun markAllNotificationsRead(): Result<Unit> {
            onMarkAll()
            return Result.Success(Unit)
        }
        override suspend fun deleteNotification(notificationId: Int): Result<Unit> {
            onDelete(notificationId)
            return Result.Success(Unit)
        }
    }
}
