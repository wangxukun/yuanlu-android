package com.wxkzd.yuanlu.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wxkzd.yuanlu.domain.model.EvalPhase
import com.wxkzd.yuanlu.domain.model.Subtitle
import com.wxkzd.yuanlu.feature.voice.SpeechEvalCard
import com.wxkzd.yuanlu.feature.voice.SpeechEvalUiState
import com.wxkzd.yuanlu.theme.YuanluTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PremiumModalAndEvalLockTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun premium_modal_renders_weapp_scenario_tracks_open_and_triggers_cta_and_dismiss() {
        var trackedSource: String? = null
        var subscribeClicks = 0
        var dismissClicks = 0
        var visible by mutableStateOf(true)

        composeTestRule.setContent {
            YuanluTheme {
                CompositionLocalProvider(
                    LocalPremiumModalTracker provides { src -> trackedSource = src }
                ) {
                    if (visible) {
                        PremiumModalDialog(
                            source = "stats_report",
                            onDismiss = {
                                dismissClicks++
                                visible = false
                            },
                            onSubscribe = { subscribeClicks++ }
                        )
                    }
                }
            }
        }

        composeTestRule.onNodeWithText("学习报表是 PRO 会员专属").assertIsDisplayed()
        composeTestRule.onNodeWithText("月/季/年趋势报表").assertIsDisplayed()
        composeTestRule.onNodeWithText("全年学习热力图").assertIsDisplayed()
        composeTestRule.onNodeWithText("智能学习建议").assertIsDisplayed()
        composeTestRule.onNodeWithText("PRO 低至 ¥0.46/天").assertIsDisplayed()
        composeTestRule.onNodeWithText("暂不开通").assertIsDisplayed()
        assertEquals("stats_report", trackedSource)

        composeTestRule.onNodeWithText("解锁学习报表").performClick()
        assertEquals(1, subscribeClicks)
        assertEquals(1, dismissClicks)
    }

    @Test
    fun speech_eval_card_quota_exhausted_renders_locked_ui_and_opens_modal_on_click() {
        var lockedClicks = 0
        val uiState = SpeechEvalUiState(
            isLoading = false,
            subtitles = listOf(
                Subtitle(
                    id = 1,
                    start = 0.0,
                    end = 3.0,
                    textEn = "Hello and welcome to The English We Speak.",
                    textCn = "你好，欢迎来到《我们说的英语》。"
                )
            ),
            index = 0,
            phase = EvalPhase.IDLE
        )

        composeTestRule.setContent {
            YuanluTheme {
                SpeechEvalCard(
                    state = uiState,
                    onToggleRecording = {},
                    onAiReading = {},
                    onPlayOriginal = {},
                    onPlayUserAudio = {},
                    onRetryRecording = {},
                    onSelectWord = {},
                    onPlayDictVoice = { _, _ -> },
                    onPlayWordOriginal = {},
                    onPlayWordMe = {},
                    isQuotaExhausted = true,
                    onQuotaLockedClick = { lockedClicks++ }
                )
            }
        }

        composeTestRule.onNodeWithText("今日免费跟读评测已用完").assertIsDisplayed()
        composeTestRule.onNodeWithText("升级会员解锁无限评测，把每个弱音磨到满分").assertIsDisplayed()
        composeTestRule.onNodeWithText("解锁无限评测").assertIsDisplayed().performClick()
        assertEquals(1, lockedClicks)
    }

    @Test
    fun vocabulary_and_sentence_quota_modals_render_exact_weapp_copy_and_cta() {
        var source by mutableStateOf("vocabulary_total")
        var subscribeClicks = 0

        composeTestRule.setContent {
            YuanluTheme {
                PremiumModalDialog(
                    source = source,
                    onDismiss = {},
                    onSubscribe = { subscribeClicks++ }
                )
            }
        }

        composeTestRule.onNodeWithText("生词本已经攒满了").assertIsDisplayed()
        composeTestRule.onNodeWithText("生词无限收藏").assertIsDisplayed()
        composeTestRule.onNodeWithText("词典无限查询").assertIsDisplayed()
        composeTestRule.onNodeWithText("发音弱项追踪").assertIsDisplayed()
        composeTestRule.onNodeWithText("¥5/7天起 · 低至 ¥0.46/天").assertIsDisplayed()
        composeTestRule.onNodeWithText("解锁无限收藏").performClick()
        assertEquals(1, subscribeClicks)

        composeTestRule.runOnIdle { source = "sentence_quota" }
        composeTestRule.onNodeWithText("这句先帮你记下了").assertIsDisplayed()
        composeTestRule.onNodeWithText("句子无限收藏").assertIsDisplayed()
        composeTestRule.onNodeWithText("标签整理与组卷").assertIsDisplayed()
        composeTestRule.onNodeWithText("暂存书签自动入库").assertIsDisplayed()
        composeTestRule.onNodeWithText("PRO ¥5/7天起").assertIsDisplayed()
        composeTestRule.onNodeWithText("无限收藏 · ¥5/7天起").performClick()
        assertEquals(2, subscribeClicks)
    }

    @Test
    fun guest_unlock_footer_button_displays_weapp_label_and_triggers_login() {
        var loginClicks = 0
        composeTestRule.setContent {
            YuanluTheme {
                com.wxkzd.yuanlu.feature.intensive.GuestUnlockFooterButton(
                    onClick = { loginClicks++ }
                )
            }
        }
        composeTestRule.onNodeWithText("登录后解锁全部字幕").assertIsDisplayed().performClick()
        assertEquals(1, loginClicks)
    }
}
