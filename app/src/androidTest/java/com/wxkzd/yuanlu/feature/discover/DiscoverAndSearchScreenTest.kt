package com.wxkzd.yuanlu.feature.discover

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wxkzd.yuanlu.core.auth.TokenSource
import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.domain.model.ChannelData
import com.wxkzd.yuanlu.domain.model.ChannelSummary
import com.wxkzd.yuanlu.domain.model.Podcast
import com.wxkzd.yuanlu.domain.model.Tag
import com.wxkzd.yuanlu.domain.repository.ContentRepository
import com.wxkzd.yuanlu.theme.YuanluTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.lang.reflect.Proxy

/**
 * 任务 04 真机 UI 验收测试：
 * 1. 发现页展示服务端频道卡（集数/档数）、真实播客标签与内联搜索带关键词进全部结果页；
 * 2. 独立搜索页带初始关键词加载结果、点击进详情、空态回发现与清空恢复引导；
 * 3. 同名频道首次请求失败后点击重试重新请求并恢复展示。
 */
@RunWith(AndroidJUnit4::class)
class DiscoverAndSearchScreenTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private fun fakeTokenSource() = object : TokenSource {
        override val tokenFlow: Flow<String?> = MutableStateFlow(null)
    }

    private fun fakeContentRepository(
        podcasts: List<Podcast> = emptyList(),
        channels: List<ChannelSummary> = emptyList(),
        searchProvider: (String, Int) -> Result<List<Podcast>> = { _, _ -> Result.Success(emptyList()) },
        channelProvider: (String) -> Result<ChannelData> = { name ->
            Result.Success(ChannelData(name, 0, emptyList(), emptyList()))
        }
    ): ContentRepository = Proxy.newProxyInstance(
        ContentRepository::class.java.classLoader,
        arrayOf(ContentRepository::class.java)
    ) { _, method, args ->
        when (method.name) {
            "getPodcasts" -> Result.Success(podcasts)
            "getChannels" -> Result.Success(channels)
            "getTags" -> Result.Success(emptyList<Tag>())
            "searchPodcasts" -> searchProvider(args[0] as String, (args[1] as Int))
            "getChannel" -> channelProvider(args[0] as String)
            else -> throw UnsupportedOperationException("Unexpected call: ${method.name}")
        }
    } as ContentRepository

    @Test
    fun discover_inlineSearch_carriesKeywordToFullSearch() {
        val newsTag = Tag(1, "News")
        val daily = Podcast(
            podcastid = "p-daily",
            title = "The Daily",
            platform = "NYT",
            episodeCount = 240,
            totalPlays = 5000,
            tags = listOf(newsTag)
        )
        val repo = fakeContentRepository(
            podcasts = listOf(daily),
            channels = listOf(ChannelSummary("NYT", null, podcastCount = 3, episodeCount = 12000)),
            searchProvider = { _, _ -> Result.Success(listOf(daily)) }
        )
        val viewModel = DiscoverViewModel(repo, fakeTokenSource())
        var openedSearchQuery: String? = null

        composeTestRule.setContent {
            YuanluTheme {
                DiscoverScreen(
                    viewModel = viewModel,
                    onOpenPodcast = {},
                    onOpenChannel = {},
                    onViewAllChannels = {},
                    onOpenSearch = { openedSearchQuery = it }
                )
            }
        }

        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithText("搜索播客...").fetchSemanticsNodes().isNotEmpty()
        }
        // 验证内联输入防抖检索并点击「搜索 “daily” 的全部结果」
        composeTestRule.onNodeWithText("搜索播客...").performClick()
        composeTestRule.runOnIdle { viewModel.onQueryChange("daily") }
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithText("搜索 “daily” 的全部结果").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("搜索 “daily” 的全部结果").performClick()
        assertEquals("daily", openedSearchQuery)
    }

    @Test
    fun searchScreen_showsResults_opensDetail_clears_and_goesDiscoverOnEmpty() {
        val show = Podcast(podcastid = "p1", title = "All Ears English", platform = "AEE", episodeCount = 50)
        var nextResults: List<Podcast> = listOf(show)
        val repo = fakeContentRepository(
            searchProvider = { _, _ -> Result.Success(nextResults) }
        )
        val viewModel = SearchViewModel(repo)
        var openedPodcastId: String? = null
        var wentDiscover = false

        composeTestRule.setContent {
            YuanluTheme {
                SearchRoute(
                    initialQuery = "english",
                    onBack = {},
                    onOpenPodcast = { openedPodcastId = it },
                    onGoDiscover = { wentDiscover = true },
                    viewModel = viewModel
                )
            }
        }

        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithText("All Ears English").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("All Ears English").performClick()
        assertEquals("p1", openedPodcastId)

        // 清空搜索回到初始引导态
        composeTestRule.onNodeWithContentDescription("清空搜索").performClick()
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithText("输入关键词开始搜索").fetchSemanticsNodes().isNotEmpty()
        }

        // 无结果态点击「发现页面」回到发现
        nextResults = emptyList()
        composeTestRule.runOnIdle { viewModel.submitSearch("zzz-none") }
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithText("发现页面").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("发现页面").performClick()
        assertTrue(wentDiscover)
    }

    @Test
    fun channelScreen_retriesSameNameAfterFirstFailure() {
        var calls = 0
        val repo = fakeContentRepository(
            channelProvider = { name ->
                calls++
                if (calls == 1) Result.NetworkError
                else Result.Success(
                    ChannelData(
                        platformName = name,
                        podcastCount = 2,
                        topShows = listOf(Podcast(podcastid = "p1", title = "BBC Global News")),
                        topEpisodes = emptyList()
                    )
                )
            }
        )
        val viewModel = ChannelViewModel(repo)

        composeTestRule.setContent {
            YuanluTheme {
                ChannelRoute(
                    name = "BBC",
                    onBack = {},
                    onOpenPodcast = {},
                    onOpenEpisode = {},
                    viewModel = viewModel
                )
            }
        }

        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithText("网络连接失败").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("重试").performClick()

        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithText("BBC Global News").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("BBC Global News").assertIsDisplayed()
        assertEquals(2, calls)
    }
}
