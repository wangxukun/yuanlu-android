package com.wxkzd.yuanlu.feature.review

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wxkzd.yuanlu.domain.model.PhonemeStat
import com.wxkzd.yuanlu.domain.model.SavedSentence
import com.wxkzd.yuanlu.domain.model.Subtitle
import com.wxkzd.yuanlu.domain.model.VocabularyItem
import com.wxkzd.yuanlu.feature.pronunciation.DiagnosticReportCard
import com.wxkzd.yuanlu.feature.sentence.SentenceCore
import com.wxkzd.yuanlu.feature.sentence.SentenceDeckMode
import com.wxkzd.yuanlu.feature.sentence.SentenceDeckScreen
import com.wxkzd.yuanlu.feature.sentence.SentenceDeckSummary
import com.wxkzd.yuanlu.feature.sentence.SentenceDeckUiState
import com.wxkzd.yuanlu.feature.sentence.SentenceNotebookContent
import com.wxkzd.yuanlu.feature.sentence.SentenceNotebookUiState
import com.wxkzd.yuanlu.feature.sentence.SentenceShadowingScreen
import com.wxkzd.yuanlu.feature.sentence.SentenceShadowingUiState
import com.wxkzd.yuanlu.feature.sentence.SentenceTagDrawerContent
import com.wxkzd.yuanlu.feature.sentence.SentenceViewMode
import com.wxkzd.yuanlu.feature.vocabulary.VocabularyListContent
import com.wxkzd.yuanlu.feature.vocabulary.VocabularyUiState
import com.wxkzd.yuanlu.feature.voice.SpeechEvalUiState
import com.wxkzd.yuanlu.theme.YuanluTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 任务 06 真机 UI 验收测试（不触碰真实 auth_prefs 与生产账号）：
 * 覆盖句子本小程序对齐样式（三指标卡、绿色复习横幅、卡片详情/简洁清单双模式、标签筛选、展开笔记）、
 * 标签笔记编辑抽屉、句子本影子跟读页（5 圆钮 + 上/下一句 + 完成跟读）及刷句复习页（三模式 + 翻面打卡 + 总结）。
 */
@RunWith(AndroidJUnit4::class)
class ReviewHubAndSentenceTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private fun sampleSentence(
        id: Int,
        en: String,
        zh: String,
        tags: List<String>,
        note: String? = null
    ) = SavedSentence(
        id = id,
        episodeid = "ep-$id",
        episodeTitle = "Podcast Ep $id",
        subtitleId = id * 10,
        startTime = 12.0,
        endTime = 18.0,
        enText = en,
        zhText = zh,
        note = note,
        tags = tags
    )

    @Test
    fun sentence_notebook_matches_miniprogram_cards_compact_modes_and_actions() {
        val s1 = sampleSentence(1, "Keep moving forward.", "继续前进。", listOf("地道表达"), note = "激励表达")
        val s2 = sampleSentence(2, "Let us circle back tomorrow.", "明天再跟进。", listOf("商务职场"))
        var currentState by mutableStateOf(
            SentenceNotebookUiState(
                isLoading = false,
                isMember = true,
                allSentences = listOf(s1, s2),
                filteredSentences = listOf(s1, s2),
                stats = SentenceCore.SentenceStats(sentenceCount = 2, vocabCount = 3, tagCount = 2, dueCount = 2),
                tagCloud = SentenceCore.tagCloud(listOf(s1, s2)),
                episodeOptions = SentenceCore.episodeOptions(listOf(s1, s2))
            )
        )
        var deckStarted = false
        var playedId = -1
        var loopedId = -1
        var shadowingSentenceId = -1

        composeTestRule.setContent {
            YuanluTheme {
                SentenceNotebookContent(
                    state = currentState,
                    playingKey = null,
                    loadingAudioKey = null,
                    loopingKeys = emptySet(),
                    onSearchChange = {},
                    onFilterEpisode = {},
                    onFilterTag = { tag ->
                        currentState = currentState.copy(
                            filterTag = tag,
                            filteredSentences = SentenceCore.filterSentences(currentState.allSentences, tag = tag)
                        )
                    },
                    onClearFilters = {
                        currentState = currentState.copy(filterTag = "ALL", filteredSentences = currentState.allSentences)
                    },
                    onViewModeChange = { mode ->
                        currentState = currentState.copy(viewMode = mode)
                    },
                    onToggleExpand = { id ->
                        currentState = currentState.copy(
                            expandedSentenceId = if (currentState.expandedSentenceId == id) null else id
                        )
                    },
                    onTogglePlay = { playedId = it.id },
                    onToggleLoop = { loopedId = it.id },
                    onOpenEditor = {},
                    onRequestDelete = {},
                    onStartDeck = { deckStarted = true },
                    onOpenEpisode = {},
                    onOpenShadowing = { sentence -> shadowingSentenceId = sentence.id },
                    onGoDiscover = {}
                )
            }
        }

        // Redundant top-left "句子本" header removed; 3 stat cards + green banner shown
        assertEquals(0, composeTestRule.onAllNodesWithText("PRO 无限收藏 · 已收 2 句").fetchSemanticsNodes().size)
        composeTestRule.onNodeWithText("关键句").assertIsDisplayed()
        composeTestRule.onNodeWithText("联动词汇").assertIsDisplayed()
        composeTestRule.onNodeWithText("分类标签").assertIsDisplayed()
        composeTestRule.onNodeWithText("复习计划已就绪").assertIsDisplayed()
        composeTestRule.onNodeWithText("开始复习").assertIsDisplayed().performClick()
        assertTrue(deckStarted)

        // Tag filter narrows to business sentence
        composeTestRule.onNodeWithText("商务职场 (1)").performClick()
        assertEquals(0, composeTestRule.onAllNodesWithText("Keep moving forward.").fetchSemanticsNodes().size)
        composeTestRule.onNodeWithText("Let us circle back tomorrow.").assertIsDisplayed()

        // Play, loop, shadowing callbacks fire
        composeTestRule.onNodeWithContentDescription("播放原声").performClick()
        assertEquals(2, playedId)
        composeTestRule.onNodeWithContentDescription("单句循环").performClick()
        assertEquals(2, loopedId)
        composeTestRule.onNodeWithContentDescription("影子跟读").performClick()
        assertEquals(2, shadowingSentenceId)

        // Reset via "全部 (2)" & expand translation/note on sentence 1
        composeTestRule.onNodeWithText("全部 (2)").performClick()
        composeTestRule.onNodeWithText("Keep moving forward.").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("查看中文翻译 & 笔记")[0].performClick()
        composeTestRule.onNodeWithText("参考译文").assertIsDisplayed()
        composeTestRule.onNodeWithText("激励表达").assertIsDisplayed()

        // Switch to compact list mode -> numbered row + translation directly visible
        composeTestRule.onNodeWithText("简洁清单").performClick()
        assertEquals(SentenceViewMode.COMPACT, currentState.viewMode)
        composeTestRule.onNodeWithText("1.").assertIsDisplayed()
        composeTestRule.onNodeWithText("继续前进。").assertIsDisplayed()
    }

    @Test
    fun sentence_tag_drawer_toggles_tags_and_saves_note() {
        val sentence = sampleSentence(1, "Break a leg!", "祝你好运！", listOf("地道表达"))
        var savedTags: List<String> = emptyList()
        var savedNote: String? = null

        composeTestRule.setContent {
            YuanluTheme {
                SentenceTagDrawerContent(
                    sentence = sentence,
                    isSaving = false,
                    onSave = { tags, note ->
                        savedTags = tags
                        savedNote = note
                    },
                    onDismiss = {}
                )
            }
        }

        composeTestRule.onNodeWithText("高频俚语").performClick()
        composeTestRule.onNodeWithText("保存标签与笔记").performClick()
        assertTrue("地道表达" in savedTags && "高频俚语" in savedTags)
        assertEquals(null, savedNote)
    }

    @Test
    fun sentence_shadowing_screen_shows_5_action_buttons_progress_and_finish_button() {
        val s1 = sampleSentence(1, "First sentence.", "第一句。", listOf("地道表达"))
        val s2 = sampleSentence(2, "Second sentence.", "第二句。", listOf("地道表达"))
        var finished = false
        var bookmarked = true
        var looping = false

        var state by mutableStateOf(
            SentenceShadowingUiState(
                isLoading = false,
                sentences = listOf(s1, s2),
                index = 0,
                isBookmarked = true,
                isLooping = false,
                evalState = SpeechEvalUiState(
                    isLoading = false,
                    subtitles = listOf(Subtitle(id = 10, start = 12.0, end = 18.0, textEn = s1.enText, textCn = s1.zhText)),
                    index = 0
                )
            )
        )

        composeTestRule.setContent {
            YuanluTheme {
                SentenceShadowingScreen(
                    state = state,
                    onBack = {},
                    onRetryLoad = {},
                    onPrev = {},
                    onNextOrFinish = {
                        if (state.isLast) {
                            finished = true
                        } else {
                            state = state.copy(
                                index = 1,
                                evalState = SpeechEvalUiState(
                                    isLoading = false,
                                    subtitles = listOf(Subtitle(id = 20, start = 12.0, end = 18.0, textEn = s2.enText, textCn = s2.zhText)),
                                    index = 0
                                )
                            )
                        }
                    },
                    onToggleRecording = {},
                    onAiReading = {},
                    onPlayOriginal = {},
                    onToggleBookmark = {
                        bookmarked = !bookmarked
                        state = state.copy(isBookmarked = bookmarked)
                    },
                    onToggleLoop = {
                        looping = !looping
                        state = state.copy(isLooping = looping)
                    },
                    onPlayUserAudio = {},
                    onRetryRecording = {},
                    onSelectWord = {},
                    onPlayDictVoice = { _, _ -> },
                    onPlayWordOriginal = {},
                    onPlayWordMe = {},
                    onWordClick = { _, _ -> }
                )
            }
        }

        composeTestRule.onNodeWithText("影子跟读").assertIsDisplayed()
        composeTestRule.onNodeWithText("AI 影子跟读评测 (1/2)").assertIsDisplayed()
        composeTestRule.onNodeWithText("AI朗读").assertIsDisplayed()
        composeTestRule.onNodeWithText("原声播放").assertIsDisplayed()
        composeTestRule.onNodeWithText("慢速播放").assertIsDisplayed()
        composeTestRule.onNodeWithText("收藏书签").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithText("单句循环").assertIsDisplayed().performClick()
        assertTrue(!bookmarked && looping)

        // Move to last sentence -> button becomes "完成跟读"
        composeTestRule.onNodeWithText("下一句").performClick()
        composeTestRule.onNodeWithText("AI 影子跟读评测 (2/2)").assertIsDisplayed()
        composeTestRule.onNodeWithText("完成跟读").assertIsDisplayed().performClick()
        assertTrue(finished)
    }

    @Test
    fun sentence_deck_matches_miniprogram_layout_flips_rates_and_shows_summary() {
        val card = sampleSentence(1, "Practice makes perfect.", "熟能生巧。", listOf("地道表达"), note = "谚语")
        var state by mutableStateOf(
            SentenceDeckUiState(
                isLoading = false,
                isMember = true,
                mode = SentenceDeckMode.SRS,
                deck = listOf(card),
                currentIndex = 0,
                isFlipped = false
            )
        )
        var retried = false
        var replayed = false
        var shadowedId = -1

        composeTestRule.setContent {
            YuanluTheme {
                SentenceDeckScreen(
                    state = state,
                    playingKey = null,
                    loadingAudioKey = null,
                    onBack = {},
                    onRetryLoad = {},
                    onSelectMode = {},
                    onSelectTag = {},
                    onToggleFlip = { state = state.copy(isFlipped = !state.isFlipped) },
                    onReplay = { replayed = true },
                    onNext = {},
                    onSubmitRating = { q ->
                        state = state.copy(
                            sessionDone = true,
                            summary = SentenceDeckSummary(
                                forgot = if (q == 0) 1 else 0,
                                good = if (q == 2) 1 else 0,
                                totalCount = 1,
                                mode = SentenceDeckMode.SRS
                            )
                        )
                    },
                    onRetryForgotten = { retried = true },
                    onContinueBrowsing = {},
                    onOpenShadowing = { sid, _ -> shadowedId = sid }
                )
            }
        }

        composeTestRule.onNodeWithText("刷句复习").assertIsDisplayed()
        composeTestRule.onNodeWithText("1 / 1").assertIsDisplayed()
        composeTestRule.onNodeWithText("原句精听与复习").assertIsDisplayed()
        composeTestRule.onNodeWithText("Practice makes perfect.").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("重听原音").performClick()
        assertTrue(replayed)

        // Open shadowing callback
        composeTestRule.onNodeWithText("跟读").performClick()
        assertEquals(1, shadowedId)

        // Flip card -> translation + 4-level SRS buttons appear inside card back
        composeTestRule.onNodeWithText("看译文").performClick()
        composeTestRule.onNodeWithText("中文翻译参考").assertIsDisplayed()
        composeTestRule.onNodeWithText("熟能生巧。").assertIsDisplayed()
        composeTestRule.onNodeWithText("忘记").performClick()

        // Summary screen shows forgotten count and retry button
        composeTestRule.onNodeWithText("本轮刷句复习完成").assertIsDisplayed()
        composeTestRule.onNodeWithText("再来一轮（1）").performClick()
        assertTrue(retried)
    }

    @Test
    fun vocabulary_list_omits_redundant_header_and_renders_full_width_start_review_button() {
        var started = false
        val item = VocabularyItem(
            vocabularyid = 1,
            word = "salmon",
            definition = "[n.] 鲑鱼，三文鱼",
            contextSentence = "All seafood is wild-caught.",
            status = "LEARNING"
        )
        val state = VocabularyUiState(
            isLoading = false,
            vocabulary = listOf(item)
        )

        composeTestRule.setContent {
            YuanluTheme {
                VocabularyListContent(
                    state = state,
                    onSearch = {},
                    onTab = {},
                    onSort = {},
                    onToggleExpand = {},
                    onStartReview = { started = true },
                    onPlayUrl = {},
                    onRequestDelete = {},
                    onToggleStatus = {}
                )
            }
        }

        assertEquals(
            0,
            composeTestRule.onAllNodesWithText("管理你的生词收藏并进行科学的间隔复习。").fetchSemanticsNodes().size
        )
        composeTestRule.onNodeWithText("总计").assertIsDisplayed()
        composeTestRule.onNodeWithText("生词本容量").assertIsDisplayed()
        composeTestRule.onNodeWithText("今日收藏生词").assertIsDisplayed()
        composeTestRule.onNodeWithText("开始复习").assertIsDisplayed().performClick()
        assertTrue(started)
    }

    @Test
    fun sentence_notebook_shows_dual_quota_card_for_free_users() {
        val s1 = sampleSentence(1, "Better services cost money.", "更好的服务需要花钱。", listOf("地道表达"))
        val state = SentenceNotebookUiState(
            isLoading = false,
            isMember = false,
            evalQuotaUsed = 0,
            evalQuotaLimit = 5,
            allSentences = listOf(s1),
            filteredSentences = listOf(s1),
            stats = SentenceCore.SentenceStats(sentenceCount = 1, vocabCount = 0, tagCount = 1, dueCount = 1),
            tagCloud = SentenceCore.tagCloud(listOf(s1)),
            episodeOptions = SentenceCore.episodeOptions(listOf(s1))
        )

        composeTestRule.setContent {
            YuanluTheme {
                SentenceNotebookContent(
                    state = state,
                    playingKey = null,
                    loadingAudioKey = null,
                    onSearchChange = {},
                    onFilterEpisode = {},
                    onFilterTag = {},
                    onClearFilters = {},
                    onViewModeChange = {},
                    onToggleExpand = {},
                    onTogglePlay = {},
                    onOpenEditor = {},
                    onRequestDelete = {},
                    onStartDeck = {},
                    onOpenEpisode = {},
                    onOpenShadowing = {},
                    onGoDiscover = {}
                )
            }
        }

        composeTestRule.onNodeWithText("句子本容量").assertIsDisplayed()
        composeTestRule.onNodeWithText("1/30 · 还能收藏 29 句").assertIsDisplayed()
        composeTestRule.onNodeWithText("今日复习评测").assertIsDisplayed()
        composeTestRule.onNodeWithText("0/5 · 剩5次").assertIsDisplayed()
    }

    @Test
    fun diagnostic_report_card_renders_pro_badge_empty_and_populated_states() {
        var stats by mutableStateOf<List<PhonemeStat>>(emptyList())

        composeTestRule.setContent {
            YuanluTheme {
                DiagnosticReportCard(
                    phonemeStats = stats,
                    isPremium = false
                )
            }
        }

        composeTestRule.onNodeWithText("AI 发音诊断报告").assertIsDisplayed()
        composeTestRule.onNodeWithText("PRO").assertIsDisplayed()
        composeTestRule.onNodeWithText("诊断数据积累中").assertIsDisplayed()

        // Populated with 4 phonemes -> Top 3 visible + 1 locked prompt
        stats = listOf(
            PhonemeStat("θ", 52, 8, 5),
            PhonemeStat("v", 65, 6, 3),
            PhonemeStat("r", 72, 10, 2),
            PhonemeStat("æ", 78, 5, 1)
        )
        composeTestRule.onNodeWithText("/θ/").assertIsDisplayed()
        composeTestRule.onNodeWithText("还有 1 个薄弱音素的专项建议已锁定").assertIsDisplayed()
    }
}
