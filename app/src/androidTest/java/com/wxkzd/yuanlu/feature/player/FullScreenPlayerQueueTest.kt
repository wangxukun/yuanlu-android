package com.wxkzd.yuanlu.feature.player

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wxkzd.yuanlu.core.media.LoopMode
import com.wxkzd.yuanlu.core.media.PlayerState
import com.wxkzd.yuanlu.domain.model.Episode
import com.wxkzd.yuanlu.theme.YuanluTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 任务 03 真机 UI 验收测试：全屏播放器查看播放列表、点选切集、上一集/下一集切换。
 */
@RunWith(AndroidJUnit4::class)
class FullScreenPlayerQueueTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val queue = listOf(
        Episode(episodeid = "e1", title = "Episode Alpha", podcastTitle = "Podcast One", duration = 600),
        Episode(episodeid = "e2", title = "Episode Beta", podcastTitle = "Podcast One", duration = 700),
        Episode(episodeid = "e3", title = "Episode Gamma", podcastTitle = "Podcast One", duration = 800)
    )

    @Test
    fun queue_sheet_and_skip_next_prev_switch_current_episode() {
        composeTestRule.setContent {
            var state by remember {
                mutableStateOf(
                    PlayerState(
                        currentEpisode = queue[0],
                        queue = queue,
                        currentQueueIndex = 0,
                        isPlaying = true,
                        duration = 600_000L
                    )
                )
            }
            YuanluTheme {
                FullScreenPlayerScreen(
                    state = state,
                    onCollapse = {},
                    onClosePlayer = {},
                    onTogglePlay = {},
                    onSeekTo = {},
                    onOpenEpisode = {},
                    onOpenIntensive = { _, _ -> },
                    onCyclePlaybackRate = {},
                    onToggleLoopMode = {},
                    onApplySleepConfig = {},
                    onCancelSleepTimer = {},
                    onSkipPrevious = {
                        if (state.currentQueueIndex > 0) {
                            val idx = state.currentQueueIndex - 1
                            state = state.copy(currentEpisode = queue[idx], currentQueueIndex = idx)
                        }
                    },
                    onSkipNext = {
                        if (state.currentQueueIndex < queue.lastIndex) {
                            val idx = state.currentQueueIndex + 1
                            state = state.copy(currentEpisode = queue[idx], currentQueueIndex = idx)
                            true
                        } else {
                            false
                        }
                    },
                    onSelectQueueIndex = { idx ->
                        state = state.copy(currentEpisode = queue[idx], currentQueueIndex = idx)
                    }
                )
            }
        }

        // 1. 初始展示第一集与底部播放列表图标
        composeTestRule.onNodeWithText("Episode Alpha").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("播放列表").assertIsDisplayed().performClick()

        // 2. 弹层展示全部队列与「正在播放」状态，点击第二集切播并收起弹层
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithText("Episode Beta").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("正在播放").assertIsDisplayed()
        composeTestRule.onNodeWithText("Episode Beta").performClick()

        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithText("Episode Beta").fetchSemanticsNodes().size == 1 &&
                composeTestRule.onAllNodesWithText("正在播放").fetchSemanticsNodes().isEmpty()
        }
        composeTestRule.onNodeWithText("Episode Beta").assertIsDisplayed()

        // 3. 点击下一集切到第三集，再点击上一集回到第二集
        composeTestRule.onNodeWithContentDescription("下一集").performClick()
        composeTestRule.onNodeWithText("Episode Gamma").assertIsDisplayed()

        composeTestRule.onNodeWithContentDescription("上一集").performClick()
        composeTestRule.onNodeWithText("Episode Beta").assertIsDisplayed()
        assertEquals(0, composeTestRule.onAllNodesWithText("Episode Gamma").fetchSemanticsNodes().size)
    }
}
