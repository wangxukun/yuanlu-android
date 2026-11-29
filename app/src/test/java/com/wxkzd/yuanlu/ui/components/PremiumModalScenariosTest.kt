package com.wxkzd.yuanlu.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PremiumModalScenariosTest {

    @Test
    fun all_15_weapp_scenarios_resolve_with_non_empty_fields_and_no_unfilled_placeholders() {
        val expectedKeys = setOf(
            "vocabulary_total",
            "vocabulary_daily",
            "dictionary_quota",
            "sentence_quota",
            "review_eval_quota",
            "sentence_review_advanced",
            "sentence_export",
            "pronunciation_locked",
            "diagnostic_report",
            "stats_report",
            "episode_deep_dive",
            "episode_audio_download",
            "path_quota",
            "path_ai_generate",
            "exclusive_play"
        )
        assertEquals(expectedKeys, PremiumModalScenarios.SCENARIO_KEYS)

        expectedKeys.forEach { key ->
            val scenario = PremiumModalScenarios.resolve(key)
            assertTrue("title empty for $key", scenario.title.isNotBlank())
            assertTrue("description empty for $key", scenario.description.isNotBlank())
            assertTrue("benefits empty for $key", scenario.benefits.isNotEmpty())
            assertTrue("priceAnchor empty for $key", scenario.priceAnchor.isNotBlank())
            assertTrue("cta empty for $key", scenario.cta.isNotBlank())
            assertFalse("unfilled placeholder in title for $key", scenario.title.contains('{'))
            assertFalse("unfilled placeholder in desc for $key", scenario.description.contains('{'))
        }
    }

    @Test
    fun screenshot_reference_scenarios_match_weapp_copy_verbatim() {
        val stats = PremiumModalScenarios.resolve("stats_report")
        assertEquals("学习报表是 PRO 会员专属", stats.title)
        assertEquals(listOf("月/季/年趋势报表", "全年学习热力图", "智能学习建议"), stats.benefits)
        assertEquals("PRO 低至 ¥0.46/天", stats.priceAnchor)
        assertEquals("解锁学习报表", stats.cta)

        val evalQuota = PremiumModalScenarios.resolve("review_eval_quota")
        assertEquals("今日免费跟读评测已用完", evalQuota.title)
        assertEquals(
            "今天的免费跟读评测圆满用完，明日额度自动就位。无限评测，把每个弱音磨到满分——PRO ¥0.46/天起。",
            evalQuota.description
        )
        assertEquals(listOf("跟读评测不限次", "AI 逐句评分", "历史成绩对比"), evalQuota.benefits)
        assertEquals("PRO 低至 ¥0.46/天", evalQuota.priceAnchor)
        assertEquals("无限练到满意", evalQuota.cta)

        val deepDive = PremiumModalScenarios.resolve("episode_deep_dive")
        assertEquals("AI 精讲这集播客", deepDive.title)
        assertEquals(listOf("难点词汇预扫 + 长难句拆解", "本集跟读句推荐", "理解测验即时检验"), deepDive.benefits)
        assertEquals("解锁 AI 精讲", deepDive.cta)

        val audioDownload = PremiumModalScenarios.resolve("episode_audio_download")
        assertEquals("音频与文稿下载是会员专属", audioDownload.title)
        assertEquals(listOf("音频无限下载", "文稿 PDF 下载", "离线精听"), audioDownload.benefits)
        assertEquals("¥5/7天起 · 低至 ¥0.46/天", audioDownload.priceAnchor)
        assertEquals("解锁下载", audioDownload.cta)
    }

    @Test
    fun transcript_download_intercept_matches_weapp_trimmed_variant() {
        val intercept = PremiumModalScenarios.transcriptDownloadIntercept()
        assertEquals("文稿下载是会员专属", intercept.title)
        assertEquals("", intercept.description)
        assertEquals(listOf("文稿 PDF 下载"), intercept.benefits)
        assertEquals("¥5/7天起 · 低至 ¥0.46/天", intercept.priceAnchor)
        assertEquals("解锁下载", intercept.cta)
    }

    @Test
    fun template_interpolation_fills_complete_vars_and_falls_back_when_missing() {
        val filledEval = PremiumModalScenarios.resolve(
            "review_eval_quota",
            mapOf("avgScore" to 88, "streak" to 5)
        )
        assertEquals(
            "你今天平均 88 分，连续学习 5 天。无限评测，把每个弱音磨到满分——PRO ¥0.46/天起。",
            filledEval.description
        )

        val partialEval = PremiumModalScenarios.resolve(
            "review_eval_quota",
            mapOf("avgScore" to 88)
        )
        assertEquals(
            "今天的免费跟读评测圆满用完，明日额度自动就位。无限评测，把每个弱音磨到满分——PRO ¥0.46/天起。",
            partialEval.description
        )

        val filledPron = PremiumModalScenarios.resolve(
            "pronunciation_locked",
            mapOf("totalErrors" to 7, "worstPhoneme" to "/θ/")
        )
        assertEquals("你已发现 7 个发音弱点", filledPron.title)
        assertEquals(
            "每天免费攻克 3 个。/θ/ 是当前最需攻克的音。PRO：全量弱项 + 无限闯关 + 音素专项。",
            filledPron.description
        )

        val missingPron = PremiumModalScenarios.resolve("pronunciation_locked")
        assertEquals("你的发音弱点已经就位", missingPron.title)
        assertEquals("每天免费攻克 3 个发音弱点。PRO：全量弱项 + 无限闯关 + 音素专项。", missingPron.description)
    }

    @Test
    fun unknown_or_null_source_falls_back_to_default_scenario() {
        val unknown = PremiumModalScenarios.resolve("nonexistent_key")
        val nullSource = PremiumModalScenarios.resolve(null)
        assertEquals("这里是会员专享内容", unknown.title)
        assertEquals(unknown, nullSource)
    }

    @Test
    fun quota_error_codes_map_to_expected_weapp_modal_sources() {
        assertEquals(
            "vocabulary_total",
            PremiumModalScenarios.sourceFromQuotaError(403, "VOCABULARY_QUOTA_EXCEEDED")
        )
        assertEquals(
            "vocabulary_daily",
            PremiumModalScenarios.sourceFromQuotaError(403, "VOCABULARY_DAILY_QUOTA_EXCEEDED")
        )
        assertEquals(
            "dictionary_quota",
            PremiumModalScenarios.sourceFromQuotaError(403, "DICTIONARY_QUOTA_EXCEEDED")
        )
        assertEquals(
            "sentence_quota",
            PremiumModalScenarios.sourceFromQuotaError(403, "SENTENCE_QUOTA_EXCEEDED")
        )
        assertEquals(
            "vocabulary_daily",
            PremiumModalScenarios.sourceFromQuotaError(
                httpCode = 403,
                errorCode = null,
                message = "今日免费收藏次数已用完",
                defaultOn403 = "vocabulary_total"
            )
        )
        assertEquals(
            "sentence_quota",
            PremiumModalScenarios.sourceFromQuotaError(
                httpCode = 403,
                errorCode = null,
                defaultOn403 = "sentence_quota"
            )
        )
        assertEquals(
            null,
            PremiumModalScenarios.sourceFromQuotaError(
                httpCode = 400,
                errorCode = null,
                defaultOn403 = "vocabulary_total"
            )
        )
    }
}
