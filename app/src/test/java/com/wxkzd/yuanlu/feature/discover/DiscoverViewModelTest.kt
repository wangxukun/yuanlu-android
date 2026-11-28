package com.wxkzd.yuanlu.feature.discover

import com.wxkzd.yuanlu.FakeContentRepository
import com.wxkzd.yuanlu.FakeTokenSource
import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.domain.model.ChannelSummary
import com.wxkzd.yuanlu.domain.model.Podcast
import com.wxkzd.yuanlu.domain.model.Tag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DiscoverViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun podcast(
        id: String,
        plays: Int = 0,
        editorPick: Boolean = false,
        createAt: String? = null,
        platform: String? = null,
        tags: List<Tag> = emptyList()
    ) = Podcast(
        podcastid = id,
        title = id,
        totalPlays = plays,
        isEditorPick = editorPick,
        createAt = createAt,
        platform = platform,
        tags = tags
    )

    @Test
    fun `load derives trending picks new shows podcast tags and preserves server channels order`() = runTest(dispatcher) {
        val news = Tag(1, "News")
        val tech = Tag(2, "Tech")
        val unusedGlobalTag = Tag(99, "UnusedGlobal")
        val podcasts = listOf(
            podcast("a", plays = 100, editorPick = true, createAt = "2026-08-01T00:00:00.000Z", platform = "Spotify", tags = listOf(news, tech)),
            podcast("b", plays = 500, createAt = "2026-08-20T00:00:00.000Z", platform = "Spotify", tags = listOf(news)),
            podcast("c", plays = 300, createAt = "2026-07-01T00:00:00.000Z", platform = "Apple Podcasts", tags = listOf(news)),
            podcast("d", plays = 50, editorPick = true, platform = null)
        )
        // 服务端按 channel sortOrder 排好序：Apple Podcasts 在前，且带品牌封面和集数
        val serverChannels = listOf(
            ChannelSummary("Apple Podcasts", "https://cdn.example.com/apple.png", podcastCount = 1, episodeCount = 420, totalPlays = 300),
            ChannelSummary("Spotify", "https://cdn.example.com/spotify.png", podcastCount = 2, episodeCount = 12800, totalPlays = 600)
        )
        val repo = DiscoverFakeRepository(
            podcasts = podcasts,
            channels = Result.Success(serverChannels),
            globalTags = listOf(unusedGlobalTag)
        )
        val viewModel = DiscoverViewModel(repo, FakeTokenSource("jwt-u1"))
        runCurrent()

        val state = viewModel.uiState.value
        assertEquals(listOf("b", "c", "a", "d"), state.trending.map { it.podcastid })
        assertEquals(listOf("a", "d"), state.editorPicks.map { it.podcastid })
        assertEquals(listOf("b", "a", "c"), state.newPodcasts.map { it.podcastid })
        // 频道严格保留 /api/channels 服务端顺序、封面与集数，而非本地聚合
        assertEquals(serverChannels, state.channels)
        // 标签从实际播客 tags 派生（按命中数降序），不含 /api/tag/list 中无命中的标签
        assertEquals(listOf(news, tech), state.tags)
    }

    @Test
    fun `channels failure soft-fails without blocking discover podcasts`() = runTest(dispatcher) {
        val repo = DiscoverFakeRepository(
            podcasts = listOf(podcast("a", plays = 100)),
            channels = Result.NetworkError
        )
        val viewModel = DiscoverViewModel(repo, FakeTokenSource("jwt-u1"))
        runCurrent()

        val state = viewModel.uiState.value
        assertNull(state.error)
        assertEquals(listOf("a"), state.podcasts.map { it.podcastid })
        assertTrue(state.channels.isEmpty())
    }

    @Test
    fun `trending truncated to limit and new shows to limit`() = runTest(dispatcher) {
        val podcasts = (1..15).map { i ->
            podcast(
                id = "p$i",
                plays = i,
                createAt = "2026-08-%02d".format(i)
            )
        }
        val viewModel = DiscoverViewModel(DiscoverFakeRepository(podcasts = podcasts), FakeTokenSource("jwt-u1"))
        runCurrent()

        assertEquals(DiscoverViewModel.TRENDING_LIMIT, viewModel.uiState.value.trending.size)
        assertEquals(DiscoverViewModel.NEW_LIMIT, viewModel.uiState.value.newPodcasts.size)
        assertEquals("p15", viewModel.uiState.value.trending.first().podcastid)
    }

    @Test
    fun `empty sections collapse without errors`() = runTest(dispatcher) {
        val viewModel = DiscoverViewModel(DiscoverFakeRepository(podcasts = emptyList()), FakeTokenSource("jwt-u1"))
        runCurrent()

        val state = viewModel.uiState.value
        assertTrue(state.trending.isEmpty())
        assertTrue(state.editorPicks.isEmpty())
        assertTrue(state.newPodcasts.isEmpty())
        assertTrue(state.channels.isEmpty())
        assertTrue(state.tags.isEmpty())
    }

    @Test
    fun `account switch reloads content instead of stale cache`() = runTest(dispatcher) {
        val repository = DiscoverFakeRepository(podcasts = listOf(podcast("a", plays = 10)))
        val tokens = FakeTokenSource("jwt-u1")
        val viewModel = DiscoverViewModel(repository, tokens)
        runCurrent()
        assertEquals(listOf("a"), viewModel.uiState.value.podcasts.map { it.podcastid })

        repository.podcasts = listOf(podcast("b", plays = 20), podcast("c", plays = 30))
        tokens.logout()
        runCurrent()
        tokens.login("jwt-u2")
        runCurrent()

        assertEquals(listOf("c", "b"), viewModel.uiState.value.trending.map { it.podcastid })
        assertEquals(listOf("b", "c"), viewModel.uiState.value.podcasts.map { it.podcastid })
    }

    @Test
    fun `selectTag filters grid content and inline search debounces and clears immediately`() = runTest(dispatcher) {
        val tag = Tag(1, "Business")
        val withTag = podcast("a", tags = listOf(tag))
        val without = podcast("b")
        val repo = DiscoverFakeRepository(
            podcasts = listOf(withTag, without),
            searchResults = listOf(withTag)
        )
        val viewModel = DiscoverViewModel(repo, FakeTokenSource("jwt-u1"))
        runCurrent()

        viewModel.selectTag(tag)
        assertEquals(tag, viewModel.uiState.value.selectedTag)
        viewModel.selectTag(null)
        assertNull(viewModel.uiState.value.selectedTag)

        viewModel.onQueryChange("biz")
        advanceTimeBy(450L)
        runCurrent()
        assertEquals(listOf(withTag), viewModel.uiState.value.searchResults)

        viewModel.onQueryChange("")
        assertNull(viewModel.uiState.value.searchResults)
    }
}

private class DiscoverFakeRepository(
    var podcasts: List<Podcast> = emptyList(),
    var channels: Result<List<ChannelSummary>> = Result.Success(emptyList()),
    var globalTags: List<Tag> = emptyList(),
    var searchResults: List<Podcast> = emptyList()
) : FakeContentRepository() {
    override suspend fun getPodcasts(): Result<List<Podcast>> = Result.Success(podcasts)
    override suspend fun getChannels(): Result<List<ChannelSummary>> = channels
    override suspend fun getTags(query: String?): Result<List<Tag>> = Result.Success(globalTags)
    override suspend fun searchPodcasts(query: String, limit: Int): Result<List<Podcast>> =
        Result.Success(searchResults)
}
