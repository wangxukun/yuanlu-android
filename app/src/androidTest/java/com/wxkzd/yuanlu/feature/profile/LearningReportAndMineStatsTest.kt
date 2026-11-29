package com.wxkzd.yuanlu.feature.profile

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.wxkzd.yuanlu.domain.model.LearningReportData
import com.wxkzd.yuanlu.domain.model.LearningReportDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class LearningReportAndMineStatsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleDays = listOf(
        LearningReportDay("2026-11-23", minutes = 25, wordsLearned = 3, isActive = true),
        LearningReportDay("2026-11-24", minutes = 35, wordsLearned = 2, isActive = true),
        LearningReportDay("2026-11-25", minutes = 0, wordsLearned = 0, isActive = false),
        LearningReportDay("2026-11-26", minutes = 20, wordsLearned = 1, isActive = true),
        LearningReportDay("2026-11-27", minutes = 30, wordsLearned = 4, isActive = true),
        LearningReportDay("2026-11-28", minutes = 15, wordsLearned = 0, isActive = true),
        LearningReportDay("2026-11-29", minutes = 20, wordsLearned = 2, isActive = true)
    )

    @Test
    fun freeLearningReportShowsBriefStatsAndProLockCard() {
        var unlockedClicked = false
        composeRule.setContent {
            MaterialTheme {
                LearningReportScreen(
                    state = LearningReportUiState(
                        isLoading = false,
                        isPremium = false,
                        report = LearningReportData(days = sampleDays, streakDays = 4, dailyGoalMins = 20)
                    ),
                    onBack = {},
                    onRetry = {},
                    onSelectRange = {},
                    onUnlockClick = { unlockedClicked = true },
                    onDismissProPrompt = {}
                )
            }
        }

        composeRule.onNodeWithText("学习报表").assertIsDisplayed()
        composeRule.onNodeWithText("近 7 天时长").assertIsDisplayed()
        composeRule.onNodeWithText("2小时25分").assertIsDisplayed()
        composeRule.onNodeWithText("6 / 7 天").assertIsDisplayed()
        composeRule.onNodeWithText("解锁学习报表").assertIsDisplayed().performClick()
        assertTrue(unlockedClicked)
    }

    @Test
    fun proLearningReportShowsTrendControlsHeatmapAndSuggestions() {
        var selectedRange = TrendRange.QUARTER
        composeRule.setContent {
            MaterialTheme {
                LearningReportScreen(
                    state = LearningReportUiState(
                        isLoading = false,
                        isPremium = true,
                        report = LearningReportData(days = sampleDays, streakDays = 4, dailyGoalMins = 20),
                        selectedRange = selectedRange
                    ),
                    onBack = {},
                    onRetry = {},
                    onSelectRange = { selectedRange = it },
                    onUnlockClick = {},
                    onDismissProPrompt = {}
                )
            }
        }

        composeRule.onNodeWithText("趋势报表").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("月").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(TrendRange.MONTH, selectedRange)
        composeRule.onNodeWithText("全年学习热力图").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("智能学习建议").performScrollTo().assertIsDisplayed()
    }
}
