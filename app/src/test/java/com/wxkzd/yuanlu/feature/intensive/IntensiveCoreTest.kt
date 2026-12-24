package com.wxkzd.yuanlu.feature.intensive

import com.wxkzd.yuanlu.domain.model.SubtitleWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IntensiveCoreTest {

    @Test
    fun stripSpeaker_removesSpeakerPrefixAndTrims() {
        assertEquals("现在是时候测试一下了。", IntensiveCore.stripSpeaker("[SPEAKER_2]: 现在是时候测试一下了。"))
        assertEquals("访问官网", IntensiveCore.stripSpeaker("[SPEAKER_10]:访问官网  "))
        assertEquals("普通中文译文", IntensiveCore.stripSpeaker("  普通中文译文 "))
        assertEquals("", IntensiveCore.stripSpeaker(null))
    }

    @Test
    fun formatStartTime_zeroPadsMinutesAndSeconds() {
        assertEquals("00:00", IntensiveCore.formatStartTime(0.0))
        assertEquals("00:00", IntensiveCore.formatStartTime(-3.5))
        assertEquals("00:09", IntensiveCore.formatStartTime(9.8))
        assertEquals("06:08", IntensiveCore.formatStartTime(368.4))
        assertEquals("61:01", IntensiveCore.formatStartTime(3661.0))
    }

    @Test
    fun computeWordSweep_andVisualState_matchWeAppThreeStateSemantics() {
        val words = listOf(
            SubtitleWord("And", 10.0, 10.4),
            SubtitleWord("it's", 10.6, 11.0),
            SubtitleWord("time", 11.2, 11.8)
        )

        // 句首前：全部未读
        val before = IntensiveCore.computeWordSweep(words, 9.9, 10.0, 12.0)
        assertEquals(WordSweepState(-1, false), before)
        assertEquals(WordVisualState.UNREAD, IntensiveCore.wordVisualState(true, true, 0, before))

        // 命中词 1：0=PAST，1=CURRENT，2=UNREAD
        val mid = IntensiveCore.computeWordSweep(words, 10.8, 10.0, 12.0)
        assertEquals(WordSweepState(1, true), mid)
        assertEquals(WordVisualState.PAST, IntensiveCore.wordVisualState(true, true, 0, mid))
        assertEquals(WordVisualState.CURRENT, IntensiveCore.wordVisualState(true, true, 1, mid))
        assertEquals(WordVisualState.UNREAD, IntensiveCore.wordVisualState(true, true, 2, mid))

        // 词间间隙 [10.4, 10.6]：前半程保留前词，后半程过渡至下一词
        assertEquals(WordSweepState(0, true), IntensiveCore.computeWordSweep(words, 10.45, 10.0, 12.0))
        assertEquals(WordSweepState(1, true), IntensiveCore.computeWordSweep(words, 10.55, 10.0, 12.0))

        // 读毕（>= end）：全部 PAST 且无光斑
        val after = IntensiveCore.computeWordSweep(words, 12.0, 10.0, 12.0)
        assertEquals(WordSweepState(3, false), after)
        assertEquals(WordVisualState.PAST, IntensiveCore.wordVisualState(true, true, 2, after))

        // 关闭逐词或暂停时：统一回落 UNREAD（不扫词色/光斑）
        assertEquals(WordVisualState.UNREAD, IntensiveCore.wordVisualState(true, false, 1, mid))
        assertEquals(WordVisualState.UNREAD, IntensiveCore.wordVisualState(false, true, 0, mid))
    }

    @Test
    fun isItemFullyVisibleInViewport_respectsMiniBarOcclusionAndTolerance() {
        val effectiveBottom = 1600f // 视口 1800px 扣除 200px 底部迷你条
        val tol = 12f

        // 完全可见 -> 不滚动
        assertTrue(IntensiveCore.isItemFullyVisibleInViewport(100f, 420f, 0f, effectiveBottom, tol))
        // 误差容差内贴边 -> 不滚动
        assertTrue(IntensiveCore.isItemFullyVisibleInViewport(-8f, 1608f, 0f, effectiveBottom, tol))
        // 底缘被底部迷你条遮挡 -> 触发滚动
        assertFalse(IntensiveCore.isItemFullyVisibleInViewport(1350f, 1650f, 0f, effectiveBottom, tol))
        // 顶缘滚出上边界 -> 触发滚动
        assertFalse(IntensiveCore.isItemFullyVisibleInViewport(-50f, 250f, 0f, effectiveBottom, tol))
    }
}
