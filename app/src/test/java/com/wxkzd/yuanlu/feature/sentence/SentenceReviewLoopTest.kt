package com.wxkzd.yuanlu.feature.sentence

import com.wxkzd.yuanlu.FakeContentRepository
import com.wxkzd.yuanlu.FakeTokenSource
import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.data.remote.ContentApi
import com.wxkzd.yuanlu.data.repository.ContentRepositoryImpl
import com.wxkzd.yuanlu.domain.model.AchievementItem
import com.wxkzd.yuanlu.domain.model.ProfileStats
import com.wxkzd.yuanlu.domain.model.SavedSentence
import com.wxkzd.yuanlu.domain.model.SentenceKeysResult
import com.wxkzd.yuanlu.domain.model.SentenceReviewOutcome
import com.wxkzd.yuanlu.domain.model.SentenceToggleResult
import com.wxkzd.yuanlu.domain.model.Subtitle
import com.wxkzd.yuanlu.domain.model.SubtitleWord
import com.wxkzd.yuanlu.domain.model.UserProfile
import com.wxkzd.yuanlu.domain.model.VocabularyItem
import com.wxkzd.yuanlu.domain.model.WeeklyActivityItem
import com.wxkzd.yuanlu.domain.repository.AuthRepository
import com.wxkzd.yuanlu.domain.repository.SmsSendStatus
import com.wxkzd.yuanlu.domain.repository.SubscriptionStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

@OptIn(ExperimentalCoroutinesApi::class)
class SentenceReviewLoopTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun sampleSentence(
        id: Int,
        episodeid: String = "ep-1",
        episodeTitle: String = "Episode One",
        subtitleId: Int? = id * 10,
        enText: String = "Stay resilient and keep moving forward.",
        zhText: String? = "保持韧性，继续前进。",
        note: String? = null,
        tags: List<String> = listOf("地道表达"),
        proficiency: Int = 0,
        nextReviewAt: String? = null
    ) = SavedSentence(
        id = id,
        episodeid = episodeid,
        episodeTitle = episodeTitle,
        subtitleId = subtitleId,
        startTime = 10.0,
        endTime = 15.0,
        enText = enText,
        zhText = zhText,
        note = note,
        tags = tags,
        proficiency = proficiency,
        nextReviewAt = nextReviewAt
    )

    @Test
    fun `SentenceCore SRS intervals due deck linked vocab and 4-way filter match mini-program rules`() {
        val now = 1_700_000_000_000L
        assertEquals(0, SentenceCore.calculateNextReview(3, SentenceCore.ReviewQuality.FORGOT, now).proficiency)
        assertEquals("今天", SentenceCore.getIntervalLabel(3, SentenceCore.ReviewQuality.FORGOT))

        assertEquals(2, SentenceCore.calculateNextReview(3, SentenceCore.ReviewQuality.HARD, now).proficiency)
        assertEquals("1天", SentenceCore.getIntervalLabel(3, SentenceCore.ReviewQuality.HARD))

        assertEquals(1, SentenceCore.calculateNextReview(0, SentenceCore.ReviewQuality.GOOD, now).daysAdded)
        assertEquals(3, SentenceCore.calculateNextReview(1, SentenceCore.ReviewQuality.GOOD, now).daysAdded)
        assertEquals(90, SentenceCore.calculateNextReview(9, SentenceCore.ReviewQuality.EASY, now).daysAdded)
        assertEquals("7天", SentenceCore.getIntervalLabel(2, SentenceCore.ReviewQuality.GOOD))

        val s1 = sampleSentence(1, enText = "He is resilient and bold.", tags = listOf("地道表达", "职场"), note = "高频词", nextReviewAt = "2020-01-01T00:00:00.000Z")
        val s2 = sampleSentence(2, episodeid = "ep-2", episodeTitle = "Ep Two", enText = "Another sentence.", tags = listOf("写作素材"), nextReviewAt = "2099-01-01T00:00:00.000Z")
        val s3 = sampleSentence(3, enText = "Fresh sentence.", nextReviewAt = null)

        // Due deck includes null and past, ordered by nextReviewAt ascending ("" < "2020...")
        val due = SentenceCore.buildDueDeck(listOf(s1, s2, s3), nowMs = now)
        assertEquals(listOf(3, 1), due.map { it.id })

        // Linked vocab uses word boundaries + dedup
        val vocab = listOf(
            VocabularyItem(vocabularyid = 1, word = "resilient", definition = "有韧性的"),
            VocabularyItem(vocabularyid = 2, word = "RESILIENT", definition = "dup"),
            VocabularyItem(vocabularyid = 3, word = "sil", definition = "substring should not match")
        )
        val linked = SentenceCore.filterLinkedVocabWords(vocab, listOf(s1, s2))
        assertEquals(listOf("resilient"), linked.map { it.word })

        val segments = SentenceCore.buildHighlightSegments(s1.enText, linked)
        assertTrue(segments.any { it.isHit && it.text == "resilient" && it.definition == "有韧性的" })

        // 4-way search matches enText, zhText, note, tags + episode/tag filters
        assertEquals(listOf(1), SentenceCore.filterSentences(listOf(s1, s2), query = "高频词").map { it.id })
        assertEquals(listOf(1), SentenceCore.filterSentences(listOf(s1, s2), query = "职场").map { it.id })
        assertEquals(listOf(2), SentenceCore.filterSentences(listOf(s1, s2), episodeId = "ep-2").map { it.id })
        assertEquals(listOf(2), SentenceCore.filterSentences(listOf(s1, s2), tag = "写作素材").map { it.id })

        assertEquals("PRO 无限收藏 · 已收 5 句", SentenceCore.quotaSummaryText(5, isMember = true))
        assertEquals("5/30 · 还能收藏 25 句", SentenceCore.quotaSummaryText(5, isMember = false))
        assertEquals("30/30 · 已满（删除腾位或升级无限）", SentenceCore.quotaSummaryText(30, isMember = false))
    }

    @Test
    fun `SentenceCenter keeps intensive and speech-eval bookmark state consistent and rolls back failures`() = runTest(dispatcher) {
        val fakeRepo = FakeSentenceContentRepo()
        val center = SentenceCenter(fakeRepo, CoroutineScope(SupervisorJob() + dispatcher))

        // Load initial episode keys (subtitle 10 already saved)
        fakeRepo.keysByEpisode["ep-1"] = SentenceKeysResult(subtitleIds = setOf(10), allTags = listOf("地道表达"))
        center.loadEpisodeKeys("ep-1")
        assertTrue(center.isSaved("ep-1", 10))
        assertFalse(center.isSaved("ep-1", 20))

        // Toggle save from Intensive -> immediately visible to SpeechEval and SentenceCenter list
        val newSentence = sampleSentence(id = 101, episodeid = "ep-1", subtitleId = 20)
        fakeRepo.nextToggleResult = Result.Success(SentenceToggleResult(saved = true, sentence = newSentence))
        val toggleRes = center.toggleSave("ep-1", 20, 10.0, 15.0, newSentence.enText, newSentence.zhText)
        assertEquals(Result.Success(true), toggleRes)
        assertTrue(center.isSaved("ep-1", 20))
        assertEquals(101, center.findSentence("ep-1", 20)?.id)

        // Toggle failure (403 quota exceeded) rolls back optimistic state cleanly
        fakeRepo.nextToggleResult = Result.Error(403, "句子本免费容量已满（30/30）")
        val failToggle = center.toggleSave("ep-1", 30, 20.0, 25.0, "Quota hit", null)
        assertTrue(failToggle is Result.Error)
        assertFalse(center.isSaved("ep-1", 30))

        // Update meta updates tags & note
        fakeRepo.nextMetaResult = Result.Success(newSentence.copy(tags = listOf("面试金句"), note = "多跟读"))
        center.updateMeta(101, listOf("面试金句"), "多跟读")
        assertEquals(listOf("面试金句"), center.sentences.value.first().tags)
        assertEquals("多跟读", center.sentences.value.first().note)

        // Delete failure rolls back both list and episode bookmark set
        fakeRepo.nextDeleteResult = Result.NetworkError
        center.deleteSentence(101)
        assertTrue(center.isSaved("ep-1", 20))
        assertEquals(1, center.sentences.value.size)

        // Delete success removes from list and bookmark set
        fakeRepo.nextDeleteResult = Result.Success(Unit)
        center.deleteSentence(101)
        assertFalse(center.isSaved("ep-1", 20))
        assertTrue(center.sentences.value.isEmpty())
    }

    @Test
    fun `SentenceNotebookViewModel filters edits and deletes through SentenceCenter`() = runTest(dispatcher) {
        val s1 = sampleSentence(1, episodeid = "ep-1", episodeTitle = "Ep 1", tags = listOf("地道表达"), note = "笔记A")
        val s2 = sampleSentence(2, episodeid = "ep-2", episodeTitle = "Ep 2", enText = "Different line", tags = listOf("长难句"))
        val fakeRepo = FakeSentenceContentRepo(initialList = listOf(s1, s2))
        val center = SentenceCenter(fakeRepo, CoroutineScope(SupervisorJob() + dispatcher))
        val tokens = FakeTokenSource()
        val vm = SentenceNotebookViewModel(center, fakeRepo, FakeSentenceAuthRepo("PREMIUM"), tokens)

        tokens.login("tok")
        runCurrent()

        assertEquals(2, vm.uiState.value.allSentences.size)
        assertTrue(vm.uiState.value.isMember)

        vm.setFilterTag("长难句")
        assertEquals(listOf(2), vm.uiState.value.filteredSentences.map { it.id })

        vm.clearFilters()
        assertEquals(2, vm.uiState.value.filteredSentences.size)

        vm.requestDelete(s1)
        vm.confirmDelete()
        runCurrent()
        assertEquals(listOf(2), vm.uiState.value.allSentences.map { it.id })

        tokens.logout()
        runCurrent()
        assertTrue(vm.uiState.value.allSentences.isEmpty())
    }

    @Test
    fun `SentenceDeckViewModel enforces mode gating runs 4-level SRS and retries forgotten subset`() = runTest(dispatcher) {
        val s1 = sampleSentence(1, enText = "Card One", tags = listOf("A"), nextReviewAt = "2020-01-01T00:00:00.000Z")
        val s2 = sampleSentence(2, enText = "Card Two", tags = listOf("B"), nextReviewAt = "2020-01-02T00:00:00.000Z")
        val fakeRepo = FakeSentenceContentRepo(initialList = listOf(s1, s2))
        val center = SentenceCenter(fakeRepo, CoroutineScope(SupervisorJob() + dispatcher))

        // 1. Free user stays in SEQUENTIAL and is blocked from TAG/SRS
        val freeVm = SentenceDeckViewModel(center, fakeRepo, FakeSentenceAuthRepo("USER"))
        freeVm.load()
        runCurrent()
        assertEquals(SentenceDeckMode.SEQUENTIAL, freeVm.uiState.value.mode)
        freeVm.selectMode(SentenceDeckMode.SRS)
        assertEquals(SentenceDeckMode.SEQUENTIAL, freeVm.uiState.value.mode)
        assertNotNull(freeVm.toast.value)

        // 2. Member auto-enters SRS, rates Card 1 FORGOT (0) and Card 2 GOOD (2) -> summary + retryForgotten
        val proVm = SentenceDeckViewModel(center, fakeRepo, FakeSentenceAuthRepo("PREMIUM"))
        proVm.load()
        runCurrent()
        assertEquals(SentenceDeckMode.SRS, proVm.uiState.value.mode)
        assertEquals(2, proVm.uiState.value.deck.size)

        proVm.toggleFlip()
        assertTrue(proVm.uiState.value.isFlipped)
        proVm.submitRating(SentenceCore.ReviewQuality.FORGOT)
        runCurrent()
        assertEquals(1, proVm.uiState.value.currentIndex)

        proVm.toggleFlip()
        proVm.submitRating(SentenceCore.ReviewQuality.GOOD)
        runCurrent()
        assertTrue(proVm.uiState.value.sessionDone)
        val summary = proVm.uiState.value.summary
        assertNotNull(summary)
        assertEquals(1, summary!!.forgot)
        assertEquals(1, summary.good)
        assertEquals(0, summary.skipped)

        // Retry forgotten rebuilds deck with only Card 1
        proVm.retryForgotten()
        assertFalse(proVm.uiState.value.sessionDone)
        assertEquals(listOf(1), proVm.uiState.value.deck.map { it.id })
    }

    @Test
    fun `ContentRepositoryImpl parses all 6 sentences endpoints and preserves 403 quota error`() = runBlocking {
        var lastPath = ""
        var lastBody = ""
        var quotaWall = false
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                lastPath = req.url.encodedPath
                lastBody = req.body?.let { b -> Buffer().also { b.writeTo(it) }.readUtf8() }.orEmpty()
                val (code, jsonBody) = when (lastPath) {
                    "/api/sentences/keys" -> 200 to """{"success":true,"data":{"subtitleIds":[5,8],"allTags":["地道表达"]}}"""
                    "/api/sentences/toggle" -> if (quotaWall) {
                        403 to """{"success":false,"code":"SENTENCE_QUOTA_EXCEEDED","message":"句子本免费容量已满（30/30）"}"""
                    } else {
                        200 to """{"success":true,"data":{"saved":true,"sentence":{"id":7,"episodeid":"ep-1","enText":"Hi","tags":["地道表达"]}}}"""
                    }
                    "/api/sentences/list" -> 200 to """{"success":true,"data":[{"id":7,"episodeid":"ep-1","episodeTitle":"Ep 1","subtitleId":5,"startTime":1.5,"endTime":4.2,"enText":"Hi","clipAudioUrl":"https://oss.test/clip.mp3"}]}"""
                    "/api/sentences/meta" -> 200 to """{"success":true,"data":{"id":7,"episodeid":"ep-1","enText":"Hi","tags":["职场"],"note":"好句"}}"""
                    "/api/sentences/review" -> 200 to """{"success":true,"data":{"id":7,"proficiency":2,"nextReviewAt":"2026-12-01T00:00:00.000Z","daysAdded":3}}"""
                    "/api/sentences/delete" -> 200 to """{"success":true,"message":"已删除"}"""
                    else -> 404 to """{"success":false}"""
                }
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("HTTP $code")
                    .body(jsonBody.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()
        val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
        val api = Retrofit.Builder()
            .baseUrl("https://www.wxkzd.com/")
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(ContentApi::class.java)
        val repo = ContentRepositoryImpl(api) { "u1" }

        val keys = repo.getSentenceKeys("ep-1") as Result.Success
        assertEquals(setOf(5, 8), keys.data.subtitleIds)

        val toggleOk = repo.toggleSentenceSave("ep-1", 5, 1.5, 4.2, "Hi", "嗨") as Result.Success
        assertTrue(toggleOk.data.saved)
        assertEquals(7, toggleOk.data.sentence?.id)

        quotaWall = true
        val toggleBlocked = repo.toggleSentenceSave("ep-1", 9, 1.0, 2.0, "Full", null) as Result.Error
        assertEquals(403, toggleBlocked.code)
        assertEquals("句子本免费容量已满（30/30）", toggleBlocked.message)

        val list = repo.getSavedSentences() as Result.Success
        assertEquals("https://oss.test/clip.mp3", list.data.first().clipAudioUrl)

        val meta = repo.updateSentenceMeta(7, listOf("职场"), "好句") as Result.Success
        assertEquals(listOf("职场"), meta.data.tags)
        assertEquals("好句", meta.data.note)

        val rev = repo.submitSentenceReview(7, 2) as Result.Success
        assertEquals(2, rev.data.proficiency)
        assertEquals(3, rev.data.daysAdded)

        val del = repo.deleteSentence(7)
        assertTrue(del is Result.Success)
        assertTrue(lastBody.contains("\"id\":7"))
    }

    @Test
    fun `SentenceClipPlayer resolves missing endTime from subtitle words or text match`() {
        val subs = listOf(
            Subtitle(
                id = 10,
                start = 210.0,
                end = 218.0,
                textEn = "Softer soil that is sold in bags at garden stores is the right kind of soil to use.",
                textCn = null,
                words = listOf(
                    SubtitleWord("Softer", 210.2, 210.6),
                    SubtitleWord("use.", 217.4, 217.9)
                )
            ),
            Subtitle(
                id = 11,
                start = 87.0,
                end = 94.5,
                textEn = "I said I'd done the work, but I hadn't, and if they check, I haven't got a leg to stand on.",
                textCn = null
            )
        )

        // 1. Explicit valid start/end preserved directly
        val explicit = sampleSentence(1, subtitleId = 10).copy(startTime = 12.5, endTime = 18.2)
        assertEquals(12500 to 18200, SentenceClipPlayer.resolveSentenceWindow(explicit, subs))

        // 2. Missing endTime resolved via subtitleId word-level bounds
        val missingEndById = sampleSentence(2, subtitleId = 10).copy(startTime = 210.0, endTime = 0.0)
        assertEquals(210200 to 217900, SentenceClipPlayer.resolveSentenceWindow(missingEndById, subs))

        // 3. Missing subtitleId & endTime resolved via normalized text match
        val missingByText = sampleSentence(
            3,
            subtitleId = null,
            enText = "I said I'd done the work, but I hadn't, and if they check, I haven't got a leg to stand on."
        ).copy(startTime = 0.0, endTime = 0.0)
        assertEquals(87000 to 94500, SentenceClipPlayer.resolveSentenceWindow(missingByText, subs))

        // 4. Missing subtitleId & different text resolved via startTime timestamp fallback
        val missingByTimestamp = sampleSentence(
            4,
            subtitleId = null,
            enText = "Unmatched text"
        ).copy(startTime = 87.2, endTime = 87.2)
        assertEquals(87000 to 94500, SentenceClipPlayer.resolveSentenceWindow(missingByTimestamp, subs))
    }

    private class FakeSentenceContentRepo(
        initialList: List<SavedSentence> = emptyList()
    ) : FakeContentRepository() {
        var list = initialList.toMutableList()
        val keysByEpisode = HashMap<String, SentenceKeysResult>()
        var nextToggleResult: Result<SentenceToggleResult>? = null
        var nextMetaResult: Result<SavedSentence>? = null
        var nextDeleteResult: Result<Unit> = Result.Success(Unit)

        override suspend fun getAllVocabulary(): Result<List<VocabularyItem>> = Result.Success(emptyList())
        override suspend fun getSentenceKeys(episodeid: String): Result<SentenceKeysResult> =
            Result.Success(keysByEpisode[episodeid] ?: SentenceKeysResult())

        override suspend fun toggleSentenceSave(
            episodeid: String,
            subtitleId: Int?,
            startTime: Double,
            endTime: Double,
            enText: String,
            zhText: String?,
            matchByRange: Boolean
        ): Result<SentenceToggleResult> = nextToggleResult ?: Result.Success(SentenceToggleResult(saved = true))

        override suspend fun getSavedSentences(): Result<List<SavedSentence>> = Result.Success(list.toList())

        override suspend fun updateSentenceMeta(id: Int, tags: List<String>, note: String?): Result<SavedSentence> =
            nextMetaResult ?: Result.Success(list.first { it.id == id }.copy(tags = tags, note = note))

        override suspend fun submitSentenceReview(id: Int, quality: Int): Result<SentenceReviewOutcome> {
            val current = list.firstOrNull { it.id == id }
            val next = SentenceCore.calculateNextReview(current?.proficiency ?: 0, quality)
            return Result.Success(SentenceReviewOutcome(id = id, proficiency = next.proficiency, nextReviewAt = next.nextReviewAtIso, daysAdded = next.daysAdded))
        }

        override suspend fun deleteSentence(id: Int): Result<Unit> {
            if (nextDeleteResult is Result.Success) {
                list.removeAll { it.id == id }
            }
            return nextDeleteResult
        }
    }

    private class FakeSentenceAuthRepo(private val role: String) : AuthRepository {
        override suspend fun getSubscriptionStatus(): Result<SubscriptionStatus> =
            Result.Success(SubscriptionStatus(role, null, null))
        override suspend fun loginWithPassword(email: String, password: String): Result<Unit> = Result.Success(Unit)
        override suspend fun loginWithSms(phone: String, code: String): Result<Unit> = Result.Success(Unit)
        override suspend fun sendSmsCode(phone: String): Result<SmsSendStatus> = Result.Success(SmsSendStatus())
        override suspend fun sendEmailVerificationCode(email: String): Result<Unit> = Result.Success(Unit)
        override suspend fun signUp(email: String, code: String, password: String): Result<Unit> = Result.Success(Unit)
        override suspend fun logout() = Unit
        override suspend fun getProfile(): Result<UserProfile> = Result.Success(UserProfile(userid = "u1"))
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
