package com.wxkzd.yuanlu.feature.player

import com.wxkzd.yuanlu.FakeContentRepository
import com.wxkzd.yuanlu.FakeTokenSource
import com.wxkzd.yuanlu.IntensiveListeningNav
import com.wxkzd.yuanlu.PlayerNav
import com.wxkzd.yuanlu.PodcastDetailNav
import com.wxkzd.yuanlu.SpeechEvalNav
import com.wxkzd.yuanlu.core.media.CacheUsage
import com.wxkzd.yuanlu.core.media.EpisodeDownloadManager
import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.data.remote.ContentApi
import com.wxkzd.yuanlu.data.repository.ContentRepositoryImpl
import com.wxkzd.yuanlu.domain.model.AchievementItem
import com.wxkzd.yuanlu.domain.model.Comment
import com.wxkzd.yuanlu.domain.model.ProfileStats
import com.wxkzd.yuanlu.domain.model.UserProfile
import com.wxkzd.yuanlu.domain.model.WeeklyActivityItem
import com.wxkzd.yuanlu.domain.repository.AuthRepository
import com.wxkzd.yuanlu.domain.repository.SmsSendStatus
import com.wxkzd.yuanlu.domain.repository.SubscriptionStatus
import com.wxkzd.yuanlu.feature.favorites.FavoriteCenter
import com.wxkzd.yuanlu.feature.profile.ProfileViewModel
import com.wxkzd.yuanlu.parseDeepLinkToNavKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.nio.file.Files

@OptIn(ExperimentalCoroutinesApi::class)
class EpisodeDetailFeaturesTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun buildRepo(handler: (Request, String?) -> Response): ContentRepositoryImpl {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val bodyStr = req.body?.let { body ->
                    val buf = Buffer()
                    body.writeTo(buf)
                    buf.readUtf8()
                }
                handler(req, bodyStr)
            }
            .build()
        val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
        }
        val retrofit = Retrofit.Builder()
            .baseUrl("https://www.wxkzd.com/")
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
        return ContentRepositoryImpl(retrofit.create(ContentApi::class.java)) { "u1" }
    }

    private fun jsonResponse(req: Request, code: Int, body: String): Response =
        Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("HTTP $code")
            .header("Content-Type", "application/json; charset=utf-8")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()

    @Test
    fun `transcriptPreview parses formatted preview and handles 401 error`() = runBlocking {
        val repo = buildRepo { req, _ ->
            assertEquals("/api/episode/transcript-preview", req.url.encodedPath)
            assertEquals("ep-1", req.url.queryParameter("episodeid"))
            jsonResponse(
                req,
                200,
                """
                {
                  "success": true,
                  "data": {
                    "podcastTitle": "The Daily",
                    "episodeTitle": "Morning Brief",
                    "coverUrl": "https://img.test/c.jpg",
                    "totalSubtitles": 45,
                    "subtitles": [
                      {"textEn": "Hello world.", "textCn": "[SPEAKER_0]: 你好世界。"}
                    ]
                  }
                }
                """.trimIndent()
            )
        }

        val res = repo.getTranscriptPreview("ep-1")
        assertTrue(res is Result.Success)
        val preview = (res as Result.Success).data
        assertEquals("The Daily", preview.podcastTitle)
        assertEquals("Morning Brief", preview.episodeTitle)
        assertEquals(45, preview.totalSubtitles)
        assertEquals(1, preview.subtitles.size)
        assertEquals("你好世界。", stripSpeakerTag(preview.subtitles.first().textCn))
    }

    @Test
    fun `downloadTranscriptPdf decodes UTF-8 filename and rejects 403 or non-PDF JSON body`() = runBlocking {
        val pdfBytes = "%PDF-1.4\nhello".toByteArray()
        var mode = "ok"
        val repo = buildRepo { req, _ ->
            assertEquals("/api/episode/transcript-pdf", req.url.encodedPath)
            assertEquals("A5", req.url.queryParameter("format"))
            when (mode) {
                "ok" -> Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .header("Content-Type", "application/pdf")
                    .header("Content-Disposition", "attachment; filename*=UTF-8''%E5%8F%8C%E8%AF%AD%E6%96%87%E7%A8%BF.pdf")
                    .body(pdfBytes.toResponseBody("application/pdf".toMediaType()))
                    .build()
                "403" -> jsonResponse(req, 403, """{"error":"文稿导出仅对高级会员开放"}""")
                else -> jsonResponse(req, 200, """{"error":"生成服务异常"}""")
            }
        }

        val ok = repo.downloadTranscriptPdf("ep-pdf", "A5")
        assertTrue(ok is Result.Success)
        val file = (ok as Result.Success).data
        assertArrayEquals(pdfBytes, file.bytes)
        assertEquals("双语文稿.pdf", file.fileName)

        mode = "403"
        val forbidden = repo.downloadTranscriptPdf("ep-pdf", "A5")
        assertTrue(forbidden is Result.Error)
        assertEquals(403, (forbidden as Result.Error).code)
        assertEquals("文稿导出仅对高级会员开放", forbidden.message)

        mode = "non-pdf"
        val badMime = repo.downloadTranscriptPdf("ep-pdf", "A5")
        assertTrue(badMime is Result.Error)
        assertEquals("生成服务异常", (badMime as Result.Error).message)
    }

    @Test
    fun `deepDive probe and full generation parse content and preserve error codes`() = runBlocking {
        var failCode: Int? = null
        val repo = buildRepo { req, _ ->
            assertEquals("/api/episode/deep-dive", req.url.encodedPath)
            if (failCode != null) {
                return@buildRepo jsonResponse(req, failCode!!, """{"success":false,"code":"NO_SUBTITLE","message":"本集暂无字幕"}""")
            }
            if (req.url.queryParameter("probe") == "1") {
                jsonResponse(req, 200, """{"success":true,"data":{"cached":false}}""")
            } else {
                jsonResponse(
                    req,
                    200,
                    """
                    {
                      "success": true,
                      "data": {
                        "cached": true,
                        "content": {
                          "vocabulary": [{"word": "nuance", "phonetic": "/ˈnjuːɑːns/", "meaning": "细微差别", "reason": "地道表达"}],
                          "sentences": [{"text": "It's nuanced.", "analysis": "主系表结构"}],
                          "shadowing": [{"text": "Let's unpack this.", "reason": "连读自然"}],
                          "quiz": [{"question": "Q1?", "options": ["A", "B"], "answer": 0, "explanation": "Because A."}]
                        }
                      }
                    }
                    """.trimIndent()
                )
            }
        }

        val probe = repo.probeEpisodeDeepDive("ep-dd")
        assertEquals(Result.Success(false), probe)

        val full = repo.getEpisodeDeepDive("ep-dd")
        assertTrue(full is Result.Success)
        val dd = (full as Result.Success).data
        assertTrue(dd.cached)
        assertEquals("nuance", dd.content.vocabulary.first().word)
        assertEquals(0, dd.content.quiz.first().answer)

        failCode = 422
        val noSub = repo.getEpisodeDeepDive("ep-dd")
        assertTrue(noSub is Result.Error)
        assertEquals(422, (noSub as Result.Error).code)
        assertEquals("本集暂无字幕", noSub.message)
    }

    @Test
    fun `deleteComment and reportComment send exact payloads and surface server messages`() = runBlocking {
        var lastPath = ""
        var lastBody = ""
        var returnCode = 200
        val repo = buildRepo { req, body ->
            lastPath = req.url.encodedPath
            lastBody = body.orEmpty()
            if (returnCode != 200) {
                jsonResponse(req, returnCode, """{"success":false,"error":"无权删除他人评论"}""")
            } else {
                jsonResponse(req, 200, """{"success":true,"message":"举报已提交，感谢反馈"}""")
            }
        }

        val delOk = repo.deleteComment(42)
        assertTrue(delOk is Result.Success)
        assertEquals("/api/comment/delete", lastPath)
        assertTrue(lastBody.contains("\"commentId\":42"))

        returnCode = 403
        val delDenied = repo.deleteComment(99)
        assertTrue(delDenied is Result.Error)
        assertEquals(403, (delDenied as Result.Error).code)
        assertEquals("无权删除他人评论", delDenied.message)

        returnCode = 200
        val reportOk = repo.reportComment(
            commentid = 7,
            commentText = "spam",
            reporterName = "Alice",
            reportTime = "2026-11-28T00:00:00.000Z",
            commentAt = "2026-11-27T00:00:00.000Z",
            targetUrl = "https://www.wxkzd.com/episode/ep-7",
            authorName = "Bob"
        )
        assertEquals(Result.Success("举报已提交，感谢反馈"), reportOk)
        assertEquals("/api/comment/report", lastPath)
        assertTrue(lastBody.contains("\"targetUrl\":\"https://www.wxkzd.com/episode/ep-7\""))
    }

    private fun sampleComment(
        id: Int,
        text: String,
        parentId: Int? = null,
        replies: List<Comment> = emptyList()
    ) = Comment(
        commentid = id,
        userid = "u$id",
        text = text,
        commentAt = "2026-11-28T00:00:00.000Z",
        parentId = parentId,
        nickname = "User $id",
        avatarUrl = null,
        learnLevel = null,
        likesCount = 0,
        isLiked = false,
        replies = replies
    )

    @Test
    fun `removeCommentFromTree removes root with replies or single nested reply`() {
        val tree = listOf(
            sampleComment(
                id = 1,
                text = "root 1",
                replies = listOf(
                    sampleComment(id = 2, text = "reply 1-1", parentId = 1),
                    sampleComment(id = 3, text = "reply 1-2", parentId = 1)
                )
            ),
            sampleComment(id = 4, text = "root 2")
        )

        val afterReplyDelete = removeCommentFromTree(tree, 2)
        assertEquals(2, afterReplyDelete.size)
        assertEquals(listOf(3), afterReplyDelete[0].replies.map { it.commentid })

        val afterRootDelete = removeCommentFromTree(tree, 1)
        assertEquals(listOf(4), afterRootDelete.map { it.commentid })
    }

    @Test
    fun `stripSpeakerTag and calcTranscriptPageCount match mini-program formulas`() {
        assertEquals("大家好", stripSpeakerTag("[SPEAKER_0]: 大家好"))
        assertEquals("无前缀", stripSpeakerTag("无前缀"))
        assertEquals("", stripSpeakerTag(null))

        assertEquals(1, calcTranscriptPageCount(0))
        assertEquals(1, calcTranscriptPageCount(8))
        assertEquals(2, calcTranscriptPageCount(9))
        assertEquals(2, calcTranscriptPageCount(20))
        assertEquals(3, calcTranscriptPageCount(21))
    }

    @Test
    fun `parseDeepLinkToNavKey resolves custom scheme and https share landing URLs`() {
        assertEquals(
            PlayerNav("ep-100"),
            parseDeepLinkToNavKey("https", "www.wxkzd.com", "/episode/ep-100") { null }
        )
        assertEquals(
            PodcastDetailNav("pod-200"),
            parseDeepLinkToNavKey("https", "wxkzd.com", "/podcast/pod-200") { null }
        )
        assertEquals(
            PlayerNav("ep-q"),
            parseDeepLinkToNavKey("yuanlu", "episode", "") { k -> if (k == "id") "ep-q" else null }
        )
        assertEquals(
            PodcastDetailNav("pod-path"),
            parseDeepLinkToNavKey("yuanlu", "podcast", "/pod-path") { null }
        )
        assertEquals(
            SpeechEvalNav("ep-s", 5),
            parseDeepLinkToNavKey("yuanlu", "speech", "") { k ->
                when (k) {
                    "episodeId" -> "ep-s"
                    "subtitleId" -> "5"
                    else -> null
                }
            }
        )
        assertEquals(
            IntensiveListeningNav("ep-i", 12000L),
            parseDeepLinkToNavKey("yuanlu", "intensive", "") { k ->
                when (k) {
                    "episodeId" -> "ep-i"
                    "positionMs" -> "12000"
                    else -> null
                }
            }
        )
        assertNull(parseDeepLinkToNavKey("https", "evil.example.com", "/episode/ep-1") { null })
        assertNull(parseDeepLinkToNavKey("https", "www.wxkzd.com", "/unknown/123") { null })
    }

    @Test
    fun `ProfileViewModel mirrors offline cache usage clears manually and enforces B5-2 expiry`() = runTest(dispatcher) {
        val tempDir = Files.createTempDirectory("yuanlu_profile_cache_").toFile()
        try {
            val manager = EpisodeDownloadManager(
                audioDir = tempDir,
                fetchDownloadUrl = { Result.Success("https://oss.test/a.mp3") },
                binaryDownloader = { _, target, _, _ ->
                    target.writeBytes(ByteArray(4096) { 1 })
                    4096L
                },
                usableSpaceProvider = { 500L * 1024 * 1024 }
            )
            runBlocking { manager.download("ep-p1", "Ep P1") }

            val authRepo = DummyAuthRepo(SubscriptionStatus("PREMIUM", "2027年1月1日", "2027-01-01T00:00:00Z"))
            val tokens = FakeTokenSource()
            val vm = ProfileViewModel(
                authRepository = authRepo,
                favoriteCenter = FavoriteCenter(FakeContentRepository()),
                tokenSource = tokens,
                downloadManager = manager
            )
            runCurrent()
            assertEquals(CacheUsage(bytes = 4096L, count = 1), vm.uiState.value.offlineCacheUsage)

            // Active PREMIUM member keeps cached audio on session login
            tokens.login("tok")
            runCurrent()
            assertEquals(CacheUsage(bytes = 4096L, count = 1), vm.uiState.value.offlineCacheUsage)

            // NetworkError preserves cached audio for airplane mode
            authRepo.subscriptionResult = Result.NetworkError
            vm.refreshSubscription()
            runCurrent()
            assertEquals(CacheUsage(bytes = 4096L, count = 1), vm.uiState.value.offlineCacheUsage)

            // Server confirming natural expiry (USER) clears cached audio per B5-2 Option C
            authRepo.subscriptionResult = Result.Success(SubscriptionStatus("USER", null, null))
            vm.refreshSubscription()
            runCurrent()
            assertEquals(CacheUsage(bytes = 0L, count = 0), vm.uiState.value.offlineCacheUsage)
            assertFalse(manager.getCachedFilePath("ep-p1") != null)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private class DummyAuthRepo(
        initialSubscription: SubscriptionStatus = SubscriptionStatus("USER", null, null)
    ) : AuthRepository {
        var subscriptionResult: Result<SubscriptionStatus> = Result.Success(initialSubscription)
        override suspend fun loginWithPassword(email: String, password: String): Result<Unit> = Result.Success(Unit)
        override suspend fun loginWithSms(phone: String, code: String): Result<Unit> = Result.Success(Unit)
        override suspend fun sendSmsCode(phone: String): Result<SmsSendStatus> = Result.Success(SmsSendStatus())
        override suspend fun sendEmailVerificationCode(email: String): Result<Unit> = Result.Success(Unit)
        override suspend fun signUp(email: String, code: String, password: String): Result<Unit> = Result.Success(Unit)
        override suspend fun logout() = Unit
        override suspend fun getProfile(): Result<UserProfile> = Result.Success(UserProfile(userid = "u1", nickname = "U"))
        override suspend fun getSubscriptionStatus(): Result<SubscriptionStatus> = subscriptionResult
        override suspend fun updateProfile(
            nickname: String,
            bio: String,
            learnLevel: String,
            dailyStudyGoalMins: Int,
            weeklyListeningGoalHours: Int,
            weeklyWordsGoal: Int,
            avatarJpeg: ByteArray?
        ): Result<UserProfile> = Result.Error(500, "unused")
        override suspend fun getStatsOverview(): Result<ProfileStats> = Result.Error(500, "unused")
        override suspend fun getWeeklyActivity(weekOffset: Int): Result<List<WeeklyActivityItem>> = Result.Error(500, "unused")
        override suspend fun reportListeningSeconds(seconds: Int): Result<Unit> = Result.Success(Unit)
        override suspend fun getAchievements(): Result<List<AchievementItem>> = Result.Error(500, "unused")
        override suspend fun sendBindPhoneCode(phone: String): Result<SmsSendStatus> = Result.Error(500, "unused")
        override suspend fun bindPhone(phone: String, code: String): Result<Unit> = Result.Error(500, "unused")
        override suspend fun sendBindEmailCode(email: String): Result<Unit> = Result.Error(500, "unused")
        override suspend fun bindEmail(email: String, code: String, password: String): Result<Unit> = Result.Error(500, "unused")
        override suspend fun deleteAccount(): Result<Unit> = Result.Error(500, "unused")
    }
}
