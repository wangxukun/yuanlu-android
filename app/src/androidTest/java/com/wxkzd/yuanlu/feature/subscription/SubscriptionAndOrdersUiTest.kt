package com.wxkzd.yuanlu.feature.subscription

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.wxkzd.yuanlu.domain.model.SubscriptionOrder
import com.wxkzd.yuanlu.domain.model.UserProfile
import com.wxkzd.yuanlu.domain.repository.SubscriptionStatus
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SubscriptionAndOrdersUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun subscriptionScreenShowsUidCardPlansTimeoutRecheckAndRecoverToggle() {
        var recheckClicked = false
        var recoverToggled = false
        composeRule.setContent {
            MaterialTheme {
                SubscriptionScreen(
                    state = SubscriptionUiState(
                        isLoggedIn = true,
                        isLoading = false,
                        profile = UserProfile(userid = "uid-demo-01", email = "demo@wxkzd.com"),
                        subscription = SubscriptionStatus("PREMIUM", "2026年12月31日", "2026-12-31T15:59:59.000Z"),
                        pollTimedOut = true
                    ),
                    onBack = {},
                    onLogin = {},
                    onOpenOrders = {},
                    onCopyUid = {},
                    onSelectPlan = {},
                    onManualRecheck = { recheckClicked = true },
                    onDismissSuccessBanner = {},
                    onToggleRecover = { recoverToggled = true },
                    onRecoverOrderNoChange = {},
                    onRecoverAmountChange = {},
                    onSubmitRecover = {}
                )
            }
        }

        composeRule.onNodeWithText("您的高级会员有效期至：2026年12月31日").assertIsDisplayed()
        composeRule.onNodeWithText("手动刷新支付状态").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(recheckClicked)
        composeRule.onNodeWithText("uid-demo-01").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("年度会员").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("支付完成但会员未到账？自助找回付款").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(recoverToggled)
    }

    @Test
    fun ordersScreenDisplaysOrderCardAndStatus() {
        composeRule.setContent {
            MaterialTheme {
                OrdersScreen(
                    state = OrdersUiState(
                        isLoggedIn = true,
                        isLoading = false,
                        orders = listOf(
                            SubscriptionOrder(
                                outTradeNo = "AFDIAN202611290001",
                                planKey = "YEARLY",
                                planName = "年度会员",
                                buyQuantity = 1,
                                amountYuan = "168.00",
                                daysGranted = 365,
                                status = "ACTIVATED",
                                statusLabel = "已完成",
                                channel = "AFDIAN",
                                createAt = "2026-11-29T04:00:00.000Z",
                                claimedAt = "2026-11-29T04:05:00.000Z"
                            )
                        )
                    ),
                    onBack = {},
                    onLogin = {},
                    onRetry = {},
                    onRefresh = {},
                    onGoSubscribe = {}
                )
            }
        }

        composeRule.onNodeWithText("年度会员").assertIsDisplayed()
        composeRule.onNodeWithText("爱发电").assertIsDisplayed()
        composeRule.onNodeWithText("已找回").assertIsDisplayed()
        composeRule.onNodeWithText("¥168.00").assertIsDisplayed()
        composeRule.onNodeWithText("已完成").assertIsDisplayed()
        composeRule.onNodeWithText("AFDIAN202611290001").assertIsDisplayed()
    }
}
