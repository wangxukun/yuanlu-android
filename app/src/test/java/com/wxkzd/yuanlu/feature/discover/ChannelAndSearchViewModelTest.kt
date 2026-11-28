package com.wxkzd.yuanlu.feature.discover

import com.wxkzd.yuanlu.FakeContentRepository
import com.wxkzd.yuanlu.core.network.NetworkModule
import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.data.remote.ContentApi
import com.wxkzd.yuanlu.domain.model.ChannelData
import com.wxkzd.yuanlu.domain.model.ChannelSummary
import com.wxkzd.yuanlu.domain.model.Podcast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

@OptIn(ExperimentalCoroutinesApi::class)
class ChannelAndSearchViewModelTest {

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
    fun `channel retry re-requests same channel name after first failure`() = runTest(dispatcher) {
        var calls = 0
        var nextResult: Result<ChannelData> = Result.NetworkError
        val repo = object : FakeContentRepository() {
            override suspend fun getChannel(name: String): Result<ChannelData> {
                calls++
                return nextResult
            }
        }

        val viewModel = ChannelViewModel(repo)
        viewModel.load("Apple Podcasts")
        runCurrent()
        assertEquals(1, calls)
        assertEquals("网络连接失败", viewModel.uiState.value.error)

        val recovered = ChannelData("Apple Podcasts", podcastCount = 5, topShows = emptyList(), topEpisodes = emptyList())
        nextResult = Result.Success(recovered)
        viewModel.retry()
        runCurrent()

        assertEquals(2, calls)
        assertNull(viewModel.uiState.value.error)
        assertEquals(recovered, viewModel.uiState.value.channel)

        // 成功后同频道名重复 load 保持幂等
        viewModel.load("Apple Podcasts")
        runCurrent()
        assertEquals(2, calls)
    }

    @Test
    fun `channel list loads server channels and recovers on retry`() = runTest(dispatcher) {
        var result: Result<List<ChannelSummary>> = Result.Error(500, "服务端错误")
        val repo = object : FakeContentRepository() {
            override suspend fun getChannels(): Result<List<ChannelSummary>> = result
        }

        val viewModel = ChannelListViewModel(repo)
        runCurrent()
        assertEquals("服务端错误", viewModel.uiState.value.error)

        val expected = listOf(
            ChannelSummary("NPR", "https://cdn.example.com/npr.png", podcastCount = 4, episodeCount = 1200, totalPlays = 9999)
        )
        result = Result.Success(expected)
        viewModel.load()
        runCurrent()
        assertNull(viewModel.uiState.value.error)
        assertEquals(expected, viewModel.uiState.value.channels)
    }

    @Test
    fun `search viewModel carries initialQuery submits clears and retries with limit 40`() = runTest(dispatcher) {
        val requests = mutableListOf<Pair<String, Int>>()
        var nextResult: Result<List<Podcast>> = Result.Success(
            listOf(Podcast(podcastid = "p1", title = "Daily News", episodeCount = 12))
        )
        val repo = object : FakeContentRepository() {
            override suspend fun searchPodcasts(query: String, limit: Int): Result<List<Podcast>> {
                requests += query to limit
                return nextResult
            }
        }

        val viewModel = SearchViewModel(repo)
        viewModel.initQuery("  news  ")
        runCurrent()

        assertEquals(listOf("news" to SearchViewModel.SEARCH_LIMIT), requests)
        assertEquals("news", viewModel.uiState.value.searched)
        assertEquals(1, viewModel.uiState.value.results.size)

        // 重复调用 initQuery（从详情返回时 LaunchedEffect 幂等）不重置搜索态
        viewModel.initQuery("news")
        runCurrent()
        assertEquals(1, requests.size)

        // 清空回到初始空态
        viewModel.clear()
        assertEquals("", viewModel.uiState.value.query)
        assertNull(viewModel.uiState.value.searched)
        assertTrue(viewModel.uiState.value.results.isEmpty())

        // 防抖输入与失败重试
        nextResult = Result.NetworkError
        viewModel.onQueryChange("tech")
        advanceTimeBy(450L)
        runCurrent()
        assertEquals("网络连接失败", viewModel.uiState.value.error)

        nextResult = Result.Success(emptyList())
        viewModel.retry()
        runCurrent()
        assertNull(viewModel.uiState.value.error)
        assertEquals("tech", viewModel.uiState.value.searched)
        assertEquals(
            listOf("news" to 40, "tech" to 40, "tech" to 40),
            requests
        )
    }

    @Test
    fun `contentApi single-encodes channel name path and parses channels envelope`() = runTest {
        val capturedPaths = mutableListOf<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                capturedPaths += req.url.encodedPath
                val body = when (req.url.encodedPath) {
                    "/api/channels" ->
                        """{"success":true,"data":[{"name":"Apple Podcasts","coverUrl":"https://cdn.example.com/a.jpg","podcastCount":4,"episodeCount":15200,"totalPlays":900}]}"""
                    else ->
                        """{"success":true,"data":{"platformName":"Apple Podcasts","podcastCount":4,"topShows":[],"topEpisodes":[]}}"""
                }
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val api = Retrofit.Builder()
            .baseUrl("https://www.wxkzd.com/")
            .client(client)
            .addConverterFactory(NetworkModule.provideJson().asConverterFactory("application/json".toMediaType()))
            .build()
            .create(ContentApi::class.java)

        val channels = api.channels().data.orEmpty().map { it.toDomain() }
        assertEquals(1, channels.size)
        assertEquals("Apple Podcasts", channels.first().name)
        assertEquals(15200, channels.first().episodeCount)

        api.channel("Apple Podcasts")
        assertEquals("/api/channel/Apple%20Podcasts", capturedPaths.last())
    }

    @Test
    fun `channel card formatting helpers match weapp conventions`() {
        assertEquals("999", formatChannelEpisodeCount(999))
        assertEquals("1万", formatChannelEpisodeCount(10_000))
        assertEquals("1.5万", formatChannelEpisodeCount(15_200))
        assertEquals("AP", channelInitials("Apple Podcasts"))
        assertEquals("B", channelInitials("BBC"))
    }
}
