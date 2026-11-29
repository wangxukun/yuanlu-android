package com.wxkzd.yuanlu.feature.notifications

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.wxkzd.yuanlu.domain.model.NotificationItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class NotificationsUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun notificationsScreenRendersTabsUnreadCountAndMarkAllRead() {
        var markedAll = false
        var selectedTab = NotificationFilterTab.ALL
        composeRule.setContent {
            MaterialTheme {
                NotificationsScreen(
                    state = NotificationsUiState(
                        isLoggedIn = true,
                        isLoading = false,
                        unreadCount = 2,
                        allNotifications = listOf(
                            NotificationItem(1, "Alice 回复了你的评论", "2026-11-29T04:00:00.000Z", isRead = false, type = "REPLY"),
                            NotificationItem(2, "新节目已上线", "2026-11-29T03:00:00.000Z", isRead = false, type = "EPISODE_UPDATE")
                        )
                    ),
                    onBack = {},
                    onLogin = {},
                    onSelectTab = { selectedTab = it },
                    onMarkAllRead = { markedAll = true },
                    onRetry = {},
                    onRefresh = {},
                    onLoadMore = {},
                    onClickItem = {},
                    onLongClickItem = {},
                    onConfirmDelete = {},
                    onDismissDelete = {}
                )
            }
        }

        composeRule.onNodeWithText("消息通知").assertIsDisplayed()
        composeRule.onNodeWithText("2 条未读").assertIsDisplayed()
        composeRule.onNodeWithText("Alice 回复了你的评论").assertIsDisplayed()
        composeRule.onNodeWithText("全部已读").assertIsDisplayed().performClick()
        assertTrue(markedAll)
        composeRule.onNodeWithText("评论").assertIsDisplayed().performClick()
        assertEquals(NotificationFilterTab.COMMENT, selectedTab)
    }
}
