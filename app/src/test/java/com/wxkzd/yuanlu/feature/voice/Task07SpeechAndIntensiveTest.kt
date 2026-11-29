package com.wxkzd.yuanlu.feature.voice

import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.data.remote.SpeechApi
import com.wxkzd.yuanlu.data.repository.SpeechRepositoryImpl
import com.wxkzd.yuanlu.domain.repository.SpeechQuotaInfo
import com.wxkzd.yuanlu.feature.pronunciation.getPhonemeTip
import com.wxkzd.yuanlu.feature.review.QuotaLevel
import com.wxkzd.yuanlu.feature.review.computeQuotaLevel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class Task07SpeechAndIntensiveTest {

    @Test
    fun `SpeechQuotaInfo caps displayUsed at limit and distinguishes buffer from exhausted`() {
        // Free user at used=5 with server +1 buffer: exhausted=false -> still submittable, display capped at 5
        val bufferQuota = SpeechQuotaInfo(used = 5, limit = 5, remaining = 0, exhausted = false, isPremium = false)
        assertEquals(5, bufferQuota.displayUsed)
        assertFalse(bufferQuota.exhausted)

        // Over-buffer used=6 -> displayUsed still capped at 5
        val overQuota = SpeechQuotaInfo(used = 6, limit = 5, remaining = 0, exhausted = true, isPremium = false)
        assertEquals(5, overQuota.displayUsed)
        assertTrue(overQuota.exhausted)

        // Member: remaining=null, isPremium=true, exhausted=false
        val memberQuota = SpeechQuotaInfo(used = 12, limit = 5, remaining = null, exhausted = false, isPremium = true)
        assertNull(memberQuota.remaining)
        assertTrue(memberQuota.isPremium)
        assertFalse(memberQuota.exhausted)
    }

    @Test
    fun `QuotaStatusCard computeQuotaLevel matches 80 percent warning and 100 percent full thresholds`() {
        assertEquals(QuotaLevel.SAFE, computeQuotaLevel(0, 50))
        assertEquals(QuotaLevel.SAFE, computeQuotaLevel(39, 50))
        assertEquals(QuotaLevel.WARNING, computeQuotaLevel(40, 50))
        assertEquals(QuotaLevel.WARNING, computeQuotaLevel(47, 50))
        assertEquals(QuotaLevel.FULL, computeQuotaLevel(50, 50))
        assertEquals(QuotaLevel.WARNING, computeQuotaLevel(4, 5))
        assertEquals(QuotaLevel.FULL, computeQuotaLevel(5, 5))
    }

    @Test
    fun `DiagnosticReportCard getPhonemeTip normalizes slashes and falls back for unknown IPA`() {
        val thTip = getPhonemeTip("/θ/")
        assertTrue(thTip.tip.contains("舌尖"))
        assertTrue(thTip.contrast.contains("think"))

        val unknownTip = getPhonemeTip("/xyz/")
        assertTrue(unknownTip.tip.contains("放慢原声"))
    }

    @Test
    fun `SpeechRepositoryImpl sends scenario on quota and evaluate and handles diagnostic 403`() = runBlocking {
        var lastPath = ""
        var lastQuery = ""
        var lastBody = ""
        var diagnosticForbidden = false

        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                lastPath = req.url.encodedPath
                lastQuery = req.url.query.orEmpty()
                lastBody = req.body?.let { b -> Buffer().also { b.writeTo(it) }.readUtf8() }.orEmpty()
                val (code, jsonBody) = when (lastPath) {
                    "/api/speech/quota" -> 200 to """{"success":true,"data":{"scenario":"learn","used":5,"limit":5,"remaining":0,"exhausted":false,"isPremium":false}}"""
                    "/api/speech/evaluate" -> 200 to """{"success":true,"data":{"score":88.5,"recognitionId":42}}"""
                    "/api/speech/diagnostic" -> if (diagnosticForbidden) {
                        403 to """{"success":false,"message":"PRO 会员专属"}"""
                    } else {
                        200 to """{"success":true,"data":{"trend":[{"month":"2026-10","avgScore":74.6,"count":8},{"month":"2026-09","avgScore":68.2,"count":5}]}}"""
                    }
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
            .create(SpeechApi::class.java)
        val repo = SpeechRepositoryImpl(api)

        val quota = repo.getSpeechQuota("learn") as Result.Success
        assertEquals("scenario=learn", lastQuery)
        assertEquals(5, quota.data.used)
        assertFalse(quota.data.exhausted)

        val eval = repo.evaluateWithScenario("ep-1", 10, "Hello world", ByteArray(8), scenario = "review") as Result.Success
        assertTrue(lastBody.contains("\"scenario\":\"review\""))
        assertEquals(88, eval.data.overallScore)

        val trend = repo.getDiagnosticTrend() as Result.Success
        assertEquals(listOf("2026-09", "2026-10"), trend.data.map { it.month })
        assertEquals(listOf(68, 75), trend.data.map { it.avgScore })

        diagnosticForbidden = true
        val forbidden = repo.getDiagnosticTrend() as Result.Error
        assertEquals(403, forbidden.code)
    }

    @Test
    fun `guest preview trims subtitles at 180s and rewinds to last visible subtitle start`() {
        val subs = listOf(
            com.wxkzd.yuanlu.domain.model.Subtitle(id = 1, start = 167.0, end = 172.0, textEn = "Line A", textCn = "句 A"),
            com.wxkzd.yuanlu.domain.model.Subtitle(id = 2, start = 176.0, end = 181.0, textEn = "Line B", textCn = "句 B"),
            com.wxkzd.yuanlu.domain.model.Subtitle(id = 3, start = 180.0, end = 186.0, textEn = "Line C", textCn = "句 C"),
            com.wxkzd.yuanlu.domain.model.Subtitle(id = 4, start = 195.0, end = 202.0, textEn = "Line D", textCn = "句 D")
        )
        val guestVisible = com.wxkzd.yuanlu.feature.intensive.IntensiveListeningViewModel.filterGuestPreviewSubtitles(
            subtitles = subs,
            isGuest = true
        )
        assertEquals(listOf(1, 2), guestVisible.map { it.id })

        val memberVisible = com.wxkzd.yuanlu.feature.intensive.IntensiveListeningViewModel.filterGuestPreviewSubtitles(
            subtitles = subs,
            isGuest = false
        )
        assertEquals(4, memberVisible.size)

        assertEquals(
            176_000L,
            com.wxkzd.yuanlu.feature.intensive.IntensiveListeningViewModel.computeGuestRewindMs(guestVisible)
        )
        assertEquals(
            179_000L,
            com.wxkzd.yuanlu.feature.intensive.IntensiveListeningViewModel.computeGuestRewindMs(emptyList())
        )
    }
}
