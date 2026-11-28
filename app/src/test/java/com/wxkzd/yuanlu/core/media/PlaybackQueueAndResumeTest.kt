package com.wxkzd.yuanlu.core.media

import com.wxkzd.yuanlu.domain.model.Episode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class PlaybackQueueAndResumeTest {

    private fun ep(
        id: String,
        audioUrl: String? = "https://cdn.example.com/$id.mp3",
        duration: Int = 600,
        progressSeconds: Int = 0,
        isFinished: Boolean = false
    ) = Episode(
        episodeid = id,
        title = "Title-$id",
        audioUrl = audioUrl,
        duration = duration,
        progressSeconds = progressSeconds,
        isFinished = isFinished
    )

    @Test
    fun `buildQueue deduplicates preserves primary and drops items without audioUrl`() {
        val primary = ep("e1")
        val candidates = listOf(
            ep("e1", audioUrl = null),
            ep("e2"),
            ep("e3", audioUrl = ""),
            ep("e2"),
            ep("e4")
        )

        val (queue, index) = PlaybackQueueLogic.buildQueue(primary, candidates)

        assertEquals(listOf("e1", "e2", "e4"), queue.map { it.episodeid })
        assertEquals("https://cdn.example.com/e1.mp3", queue.first().audioUrl)
        assertEquals(0, index)
    }

    @Test
    fun `appendTail appends only new playable episodes`() {
        val current = listOf(ep("e1"), ep("e2"))
        val additions = PlaybackQueueLogic.appendTail(
            current,
            listOf(ep("e2"), ep("e3", audioUrl = null), ep("e4"), ep("e4"))
        )
        assertEquals(listOf("e4"), additions.map { it.episodeid })
    }

    @Test
    fun `nextIndex and previousIndex respect boundaries and LoopMode ALL`() {
        assertEquals(1, PlaybackQueueLogic.nextIndex(3, 0, LoopMode.NONE))
        assertNull(PlaybackQueueLogic.nextIndex(3, 2, LoopMode.NONE))
        assertEquals(0, PlaybackQueueLogic.nextIndex(3, 2, LoopMode.ALL))
        assertNull(PlaybackQueueLogic.nextIndex(1, 0, LoopMode.ALL))

        assertEquals(1, PlaybackQueueLogic.previousIndex(3, 2, LoopMode.NONE))
        assertNull(PlaybackQueueLogic.previousIndex(3, 0, LoopMode.NONE))
        assertEquals(2, PlaybackQueueLogic.previousIndex(3, 0, LoopMode.ALL))
        assertNull(PlaybackQueueLogic.previousIndex(1, 0, LoopMode.ALL))
    }

    @Test
    fun `sleep timer settlement pauses on EpisodeEnd and final episode count`() {
        val (afterEnd, pauseOnEnd) = PlaybackQueueLogic.settleSleepOnEpisodeEnded(
            SleepTimer(SleepConfig.EpisodeEnd, SleepConfig.EpisodeEnd.describe())
        )
        assertNull(afterEnd)
        assertTrue(pauseOnEnd)

        val (afterTwo, pauseOnTwo) = PlaybackQueueLogic.settleSleepOnEpisodeEnded(
            SleepTimer(SleepConfig.Episodes(2), SleepConfig.Episodes(2).describe())
        )
        assertEquals(SleepConfig.Episodes(1), afterTwo?.config)
        assertFalse(pauseOnTwo)

        val (afterOne, pauseOnOne) = PlaybackQueueLogic.settleSleepOnEpisodeEnded(afterTwo)
        assertNull(afterOne)
        assertTrue(pauseOnOne)

        val minutesTimer = SleepTimer(SleepConfig.Minutes(15), "15分钟后关闭", endsAtElapsedMs = 1000L)
        val (afterMinutes, pauseOnMinutes) = PlaybackQueueLogic.settleSleepOnEpisodeEnded(minutesTimer)
        assertEquals(minutesTimer, afterMinutes)
        assertFalse(pauseOnMinutes)
    }

    @Test
    fun `resume policy handles intro near-end finished remote and offline local priority`() {
        assertEquals(0L, PlaybackResumePolicy.resolveResumePositionMs(ep("e1", progressSeconds = 30)))
        assertEquals(45_000L, PlaybackResumePolicy.resolveResumePositionMs(ep("e1", progressSeconds = 45)))
        assertEquals(0L, PlaybackResumePolicy.resolveResumePositionMs(ep("e1", progressSeconds = 585)))
        assertEquals(0L, PlaybackResumePolicy.resolveResumePositionMs(ep("e1", progressSeconds = 120, isFinished = true)))

        // 远端无进度时使用本地缓存（重启/断网续播）
        val local = LocalEpisodeProgress(positionMs = 95_000L, durationMs = 600_000L, pendingRemoteSync = false)
        assertEquals(95_000L, PlaybackResumePolicy.resolveResumePositionMs(ep("e1", progressSeconds = 0), local))

        // 断网产生未同步本地进度时优先于陈旧远端值
        val unsyncedLocal = LocalEpisodeProgress(positionMs = 240_000L, durationMs = 600_000L, pendingRemoteSync = true)
        assertEquals(240_000L, PlaybackResumePolicy.resolveResumePositionMs(ep("e1", progressSeconds = 60), unsyncedLocal))

        // 本地已完播且未同步 → 从头播
        val finishedLocal = LocalEpisodeProgress(positionMs = 598_000L, durationMs = 600_000L, isFinished = true, pendingRemoteSync = true)
        assertEquals(0L, PlaybackResumePolicy.resolveResumePositionMs(ep("e1", progressSeconds = 120), finishedLocal))
    }

    @Test
    fun `trimLru keeps newest maxEntries and accountKeyFromToken isolates users`() {
        val entries = (1..60).associate { i ->
            "ep-$i" to LocalEpisodeProgress(positionMs = i * 1000L, updatedAtMs = i.toLong())
        }
        val trimmed = PlaybackResumePolicy.trimLru(entries, maxEntries = 50)
        assertEquals(50, trimmed.size)
        assertFalse("ep-1" in trimmed)
        assertTrue("ep-60" in trimmed)

        val payload = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"userid":"user-42"}""".toByteArray())
        assertEquals("u:user-42", PlaybackResumePolicy.accountKeyFromToken("hdr.$payload.sig"))
        assertEquals("guest", PlaybackResumePolicy.accountKeyFromToken(null))
        assertEquals("guest", PlaybackResumePolicy.accountKeyFromToken("   "))
    }

    @Test
    fun `PlayerState exposes hasPrevious and hasNext accurately`() {
        val queue = listOf(ep("e1"), ep("e2"), ep("e3"))
        val atStart = PlayerState(currentEpisode = queue[0], queue = queue, currentQueueIndex = 0)
        assertFalse(atStart.hasPrevious)
        assertTrue(atStart.hasNext)

        val atEndLoopAll = atStart.copy(currentEpisode = queue[2], currentQueueIndex = 2, loopMode = LoopMode.ALL)
        assertTrue(atEndLoopAll.hasPrevious)
        assertTrue(atEndLoopAll.hasNext)
    }
}
