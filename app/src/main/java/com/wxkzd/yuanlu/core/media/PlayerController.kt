package com.wxkzd.yuanlu.core.media

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.wxkzd.yuanlu.domain.model.Episode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Singleton

/**
 * 播放队列纯函数逻辑（无 Android/ExoPlayer 依赖，供 PlayerController 与 JVM 单测共用）。
 */
internal object PlaybackQueueLogic {
    /**
     * 组装去重后的可播队列：保留 [primary]（即便外部传参未包含在 [candidates] 中），
     * 过滤缺少可用音频地址的候选集，并返回 (队列, primary 下标)。
     */
    fun buildQueue(primary: Episode, candidates: List<Episode>): Pair<List<Episode>, Int> {
        val seen = LinkedHashSet<String>()
        val result = mutableListOf<Episode>()
        val source = if (candidates.any { it.episodeid == primary.episodeid }) {
            candidates.map { if (it.episodeid == primary.episodeid) primary else it }
        } else {
            listOf(primary) + candidates
        }
        for (ep in source) {
            if (ep.episodeid.isBlank() || !seen.add(ep.episodeid)) continue
            if (ep.episodeid == primary.episodeid || !ep.audioUrl.isNullOrBlank()) {
                result += ep
            }
        }
        val index = result.indexOfFirst { it.episodeid == primary.episodeid }.coerceAtLeast(0)
        return result to index
    }

    /** 追尾合并（单集详情页后到相关剧集）：仅追加尚未在队列中且带音频地址的剧集 */
    fun appendTail(current: List<Episode>, tail: List<Episode>): List<Episode> {
        val existingIds = current.mapTo(HashSet()) { it.episodeid }
        val additions = mutableListOf<Episode>()
        for (ep in tail) {
            if (ep.episodeid.isBlank() || ep.audioUrl.isNullOrBlank()) continue
            if (existingIds.add(ep.episodeid)) {
                additions += ep
            }
        }
        return additions
    }

    /** 计算下一集下标；返回 null 表示已到队列末尾且未开启列表循环 */
    fun nextIndex(queueSize: Int, currentIndex: Int, loopMode: LoopMode): Int? {
        if (queueSize <= 1 || currentIndex !in 0 until queueSize) return null
        return when {
            currentIndex < queueSize - 1 -> currentIndex + 1
            loopMode == LoopMode.ALL -> 0
            else -> null
        }
    }

    /** 计算上一集下标；返回 null 表示位于队列首位且未开启列表循环（调用方应 seekTo(0)） */
    fun previousIndex(queueSize: Int, currentIndex: Int, loopMode: LoopMode): Int? {
        if (queueSize <= 1 || currentIndex !in 0 until queueSize) return null
        return when {
            currentIndex > 0 -> currentIndex - 1
            loopMode == LoopMode.ALL -> queueSize - 1
            else -> null
        }
    }

    /** 播完一集后结算定时关闭，返回 (新定时状态, 是否应立即暂停阻止自动连播) */
    fun settleSleepOnEpisodeEnded(currentTimer: SleepTimer?): Pair<SleepTimer?, Boolean> {
        val timer = currentTimer ?: return null to false
        return when (val config = timer.config) {
            is SleepConfig.Episodes -> {
                val remaining = config.count - 1
                if (remaining <= 0) {
                    null to true
                } else {
                    val next = SleepConfig.Episodes(remaining)
                    SleepTimer(next, next.describe()) to false
                }
            }
            SleepConfig.EpisodeEnd -> null to true
            is SleepConfig.Minutes -> timer to false
        }
    }
}

@Singleton
class PlayerController(
    val exoPlayer: ExoPlayer,
    private val appContext: Context? = null,
    private val localProgressCache: ProgressLocalCache = ProgressLocalCache.NoOp,
    private val readToken: suspend () -> String? = { null }
) {
    private val _playerState = MutableStateFlow(PlayerState())
    val playerState: StateFlow<PlayerState> = _playerState.asStateFlow()

    /** 游客试听 3 分钟拦截触发通知（满 180s 或越界拖动/续播时发射） */
    private val _guestLimitNotice = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val guestLimitNotice: SharedFlow<Unit> = _guestLimitNotice.asSharedFlow()

    @Volatile
    private var isGuestMode: Boolean = false

    fun setGuestMode(guest: Boolean) {
        isGuestMode = guest
    }

    private var progressJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    /** 当前入队的剧集快照（与 ExoPlayer timeline 索引一一对应） */
    private var queue: List<Episode> = emptyList()

    /** 与 PlaybackService 建立的 MediaController 连接，驱动前台媒体通知与锁屏控制 */
    private var serviceControllerFuture: ListenableFuture<MediaController>? = null

    init {
        exoPlayer.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _playerState.update { it.copy(isPlaying = isPlaying) }
                if (isPlaying) {
                    ensurePlaybackServiceConnected()
                    startProgressUpdate()
                } else {
                    stopProgressUpdate()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                _playerState.update {
                    it.copy(
                        playbackState = playbackState,
                        duration = exoPlayer.duration.coerceAtLeast(0L)
                    )
                }
                // 定时关闭-按集数/播完本集：末集 ENDED 结算
                if (playbackState == Player.STATE_ENDED) {
                    handleSleepOnEpisodeEnded(autoTransitioned = false)
                }
            }

            /**
             * 倍速参数变化（含系统媒体控件/蓝牙/车机等外部下发）同步进状态流。
             * 不监听会导致 UI 显示 1x 而实际快放的静默 desync——正是"没设置却变快"的根因。
             */
            override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
                _playerState.update { it.copy(playbackRate = playbackParameters.speed) }
            }

            /**
             * 队列切集（自动连播 / 手动上下集 / 锁屏媒体按钮）：同步 currentEpisode、
             * currentQueueIndex、进度与时长，迷你条、全屏播放器、精听字幕与进度上报一起切换。
             * 仅自动切换（AUTO）结算「按集数/播完本集」定时关闭，并在到期时暂停播放。
             */
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val mediaId = mediaItem?.mediaId ?: return
                val index = queue.indexOfFirst { it.episodeid == mediaId }
                if (index < 0) return
                val episode = queue[index]
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    handleSleepOnEpisodeEnded(autoTransitioned = true)
                }
                _playerState.update {
                    it.copy(
                        currentEpisode = episode,
                        currentQueueIndex = index,
                        currentPosition = exoPlayer.currentPosition.coerceAtLeast(0L),
                        duration = if (episode.duration > 0) episode.duration * 1000L
                        else exoPlayer.duration.coerceAtLeast(0L)
                    )
                }
            }
        })
    }

    /**
     * 起播一首剧集，可同时传入队列（如单集页的 [本集 + 相关剧集]）。
     * [intensive] = true 表示本次起播来自「精听」入口，在 PlayerState 置位精听标记。
     */
    fun play(
        episode: Episode,
        startPositionMs: Long = 0L,
        intensive: Boolean = false,
        queue: List<Episode> = listOf(episode)
    ) {
        val (builtQueue, startIndex) = PlaybackQueueLogic.buildQueue(episode, queue)
        if (builtQueue.isEmpty()) return
        this.queue = builtQueue
        val mediaItems = builtQueue.map { it.toMediaItem() }

        ensurePlaybackServiceConnected()
        // 起播重置为正常倍速：防止上一首/外部控件残留的快放静默延续到新播放。
        resetSpeedIfChanged()
        exoPlayer.setMediaItems(mediaItems, startIndex, startPositionMs.coerceAtLeast(0L))
        exoPlayer.prepare()
        exoPlayer.play()

        val active = builtQueue[startIndex]
        _playerState.update {
            it.copy(
                currentEpisode = active,
                queue = builtQueue,
                currentQueueIndex = startIndex,
                currentPosition = startPositionMs.coerceAtLeast(0L),
                duration = if (active.duration > 0) active.duration * 1000L else 0L,
                playbackRate = 1f,
                isIntensiveMode = intensive
            )
        }
    }

    /**
     * 单集起播后相关剧集异步到达时追加队列尾部，不中断当前播放。
     * 仅当 [currentEpisodeId] 仍是当前在播剧集且队列尚未包含这些剧集时生效。
     */
    fun updateQueueTail(currentEpisodeId: String, relatedEpisodes: List<Episode>) {
        val active = _playerState.value.currentEpisode ?: return
        if (active.episodeid != currentEpisodeId) return
        val additions = PlaybackQueueLogic.appendTail(queue, relatedEpisodes)
        if (additions.isEmpty()) return
        queue = queue + additions
        exoPlayer.addMediaItems(additions.map { it.toMediaItem() })
        _playerState.update { it.copy(queue = queue) }
    }

    /** 手动切换精听标记（例如从全屏播放器进入精听页时补标记），不改变播放行为 */
    fun setIntensiveMode(enabled: Boolean) {
        _playerState.update { it.copy(isIntensiveMode = enabled) }
    }

    /**
     * 队列播放（学习路径「播放全部/随机播放」）：一次 MediaItems 入队，
     * 播完自动续播下一集（onMediaItemTransition 同步 currentEpisode）。
     * [shuffle] = true 时打乱入队顺序（洗牌后从新的第一集起播）。
     */
    fun playAll(episodes: List<Episode>, startPositionMs: Long = 0L, shuffle: Boolean = false) {
        val playable = episodes.filter { !it.audioUrl.isNullOrBlank() }
        if (playable.isEmpty()) return
        val ordered = if (shuffle) playable.shuffled() else playable
        val mediaItems = ordered.map { it.toMediaItem() }
        queue = ordered

        ensurePlaybackServiceConnected()
        // 起播重置为正常倍速（同 [play] 的防残留快放说明）
        resetSpeedIfChanged()
        exoPlayer.setMediaItems(mediaItems, 0, startPositionMs.coerceAtLeast(0L))
        exoPlayer.prepare()
        exoPlayer.play()

        val first = ordered.first()
        _playerState.update {
            it.copy(
                currentEpisode = first,
                queue = ordered,
                currentQueueIndex = 0,
                currentPosition = startPositionMs.coerceAtLeast(0L),
                duration = if (first.duration > 0) first.duration * 1000L else 0L,
                playbackRate = 1f,
                isIntensiveMode = false
            )
        }
    }

    /** 切到队列指定下标（播放列表弹层点击条目）；若为当前集则切换播放/暂停 */
    fun playQueueIndex(index: Int) {
        if (index !in queue.indices) return
        if (index == _playerState.value.currentQueueIndex) {
            togglePlayPause()
            return
        }
        switchToQueueIndex(index)
    }

    /** 切到下一集；返回 false 表示已到队尾且未开启列表循环 */
    fun skipToNext(): Boolean {
        val state = _playerState.value
        val targetIndex = PlaybackQueueLogic.nextIndex(
            queueSize = queue.size,
            currentIndex = state.currentQueueIndex,
            loopMode = state.loopMode
        ) ?: return false
        switchToQueueIndex(targetIndex)
        return true
    }

    /** 切到上一集；若在队首且未开启列表循环则回到本集开头（0ms） */
    fun skipToPrevious(): Boolean {
        val state = _playerState.value
        val targetIndex = PlaybackQueueLogic.previousIndex(
            queueSize = queue.size,
            currentIndex = state.currentQueueIndex,
            loopMode = state.loopMode
        )
        if (targetIndex == null) {
            seekTo(0L)
            return false
        }
        switchToQueueIndex(targetIndex)
        return true
    }

    private fun switchToQueueIndex(targetIndex: Int) {
        val target = queue.getOrNull(targetIndex) ?: return
        ensurePlaybackServiceConnected()
        scope.launch {
            val accountKey = PlaybackResumePolicy.accountKeyFromToken(readToken())
            val local = localProgressCache.read(accountKey, target.episodeid)
            val startMs = PlaybackResumePolicy.resolveResumePositionMs(target, local)
            exoPlayer.seekTo(targetIndex, startMs)
            exoPlayer.prepare()
            exoPlayer.play()
            _playerState.update {
                it.copy(
                    currentEpisode = target,
                    currentQueueIndex = targetIndex,
                    currentPosition = startMs,
                    duration = if (target.duration > 0) target.duration * 1000L else 0L
                )
            }
        }
    }

    /**
     * 关闭播放器（对齐 Web closePlayer）：停止并清空当前音轨，
     * PlayerState 复位 → 迷你播放条/全屏播放器随之隐藏。倍速与循环一并复位。
     */
    fun stop() {
        sleepJob?.cancel()
        sleepJob = null
        queue = emptyList()
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        resetSpeedIfChanged()
        _playerState.value = PlayerState()
    }

    /** 设置播放倍速（Media3 setPlaybackSpeed，立即生效并同步进状态流） */
    fun setPlaybackRate(rate: Float) {
        if (exoPlayer.playbackParameters.speed != rate) {
            exoPlayer.setPlaybackSpeed(rate)
        }
        _playerState.update { it.copy(playbackRate = rate) }
    }

    /** 仅在实际速度 ≠ 1x 时才显式复位；速度已是 1x 时保持默认播放路径（不经过变速处理器） */
    private fun resetSpeedIfChanged() {
        if (exoPlayer.playbackParameters.speed != 1f) {
            exoPlayer.setPlaybackSpeed(1f)
        }
    }

    /** 倍速循环切换：1 → 1.25 → 1.5 → 2 → 0.75 → 1（对齐 Web cyclePlaybackRate） */
    fun cyclePlaybackRate() {
        val index = PLAYBACK_RATES.indexOfFirst { it == _playerState.value.playbackRate }
        val next = PLAYBACK_RATES[(index + 1).mod(PLAYBACK_RATES.size)]
        setPlaybackRate(next)
    }

    /** 循环模式切换：不循环 → 列表循环 → 单曲循环（映射 Media3 repeatMode） */
    fun toggleLoopMode() {
        val next = when (_playerState.value.loopMode) {
            LoopMode.NONE -> LoopMode.ALL
            LoopMode.ALL -> LoopMode.ONE
            LoopMode.ONE -> LoopMode.NONE
        }
        setLoopMode(next)
    }

    /** 直接设定循环模式（精听页 FAB：单集循环 REPEAT_ONE ↔ 多集顺序播放 REPEAT_OFF） */
    fun setLoopMode(mode: LoopMode) {
        exoPlayer.repeatMode = when (mode) {
            LoopMode.NONE -> Player.REPEAT_MODE_OFF
            LoopMode.ALL -> Player.REPEAT_MODE_ALL
            LoopMode.ONE -> Player.REPEAT_MODE_ONE
        }
        _playerState.update { it.copy(loopMode = mode) }
    }

    companion object {
        private const val TAG = "PlayerController"
        const val GUEST_PREVIEW_LIMIT_MS = 180_000L
        private val PLAYBACK_RATES = floatArrayOf(1f, 1.25f, 1.5f, 2f, 0.75f)
    }

    // ---------- 后台 PlaybackService（MediaSessionService）连接 ----------

    /**
     * 懒连接 PlaybackService：Media3 MediaSessionService 只有在有 MediaController 绑定或
     * 显式启动时才会托管 ExoPlayer 进入前台通知与锁屏媒体控制。
     * 连接一次即保持进程级存活，断连后下次起播自动重连。
     */
    private fun ensurePlaybackServiceConnected() {
        val context = appContext ?: return
        val existing = serviceControllerFuture
        if (existing != null) {
            if (!existing.isDone) return
            val connected = runCatching { existing.get().isConnected }.getOrDefault(false)
            if (connected) return
        }
        try {
            val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
            val future = MediaController.Builder(context, token).buildAsync()
            future.addListener(
                {
                    runCatching { future.get() }
                        .onSuccess { Log.i(TAG, "PlaybackService MediaController connected") }
                        .onFailure { err ->
                            Log.w(TAG, "PlaybackService MediaController connect failed: ${err.message}")
                            if (serviceControllerFuture === future) serviceControllerFuture = null
                        }
                },
                ContextCompat.getMainExecutor(context)
            )
            serviceControllerFuture = future
        } catch (e: Exception) {
            Log.w(TAG, "Failed to initiate PlaybackService connection: ${e.message}")
        }
    }

    private fun Episode.toMediaItem(): MediaItem {
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(podcastTitle ?: "远路播客")
            .setAlbumTitle(podcastTitle ?: "远路播客")
        val art = coverUrl?.takeIf { it.startsWith("http") }
            ?: coverFallbackUrl?.takeIf { it.startsWith("http") }
        if (art != null) {
            runCatching { Uri.parse(art) }.getOrNull()?.let { metadataBuilder.setArtworkUri(it) }
        }
        return MediaItem.Builder()
            .setUri(audioUrl.orEmpty())
            .setMediaId(episodeid)
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }

    // ---------- 定时关闭（全屏播放器「定时」弹层） ----------

    private var sleepJob: Job? = null

    /**
     * 应用定时关闭配置：按时间用协程倒计时到点暂停；按集数/播完本集在
     * STATE_ENDED 或队列自动切集时结算。同时记忆为「上次定时」供弹层 Switch 快捷重开。
     */
    fun applySleepConfig(config: SleepConfig) {
        sleepJob?.cancel()
        sleepJob = null
        when (config) {
            is SleepConfig.Minutes -> {
                val endsAt = SystemClock.elapsedRealtime() + config.minutes * 60_000L
                _playerState.update {
                    it.copy(
                        sleepTimer = SleepTimer(config, config.describe(), endsAt),
                        lastSleepConfig = config
                    )
                }
                sleepJob = scope.launch {
                    delay(config.minutes * 60_000L)
                    exoPlayer.pause()
                    clearSleepTimer()
                }
            }
            is SleepConfig.Episodes -> _playerState.update {
                it.copy(
                    sleepTimer = SleepTimer(config, config.describe()),
                    lastSleepConfig = config
                )
            }
            SleepConfig.EpisodeEnd -> _playerState.update {
                it.copy(
                    sleepTimer = SleepTimer(config, config.describe()),
                    lastSleepConfig = config
                )
            }
        }
    }

    /** 取消定时关闭 */
    fun cancelSleepTimer() {
        sleepJob?.cancel()
        sleepJob = null
        _playerState.update { it.copy(sleepTimer = null) }
    }

    private fun clearSleepTimer() {
        sleepJob?.cancel()
        sleepJob = null
        _playerState.update { it.copy(sleepTimer = null) }
    }

    /** 播完一集（STATE_ENDED 或自动切集）结算定时任务；队列自动切集到期时暂停阻止继续播放 */
    private fun handleSleepOnEpisodeEnded(autoTransitioned: Boolean) {
        val (nextTimer, shouldStopPlayback) = PlaybackQueueLogic.settleSleepOnEpisodeEnded(
            _playerState.value.sleepTimer
        )
        if (nextTimer == null) {
            clearSleepTimer()
        } else {
            _playerState.update { it.copy(sleepTimer = nextTimer) }
        }
        if (shouldStopPlayback && autoTransitioned) {
            exoPlayer.pause()
        }
    }

    fun togglePlayPause() {
        if (exoPlayer.isPlaying) {
            exoPlayer.pause()
        } else {
            if (isGuestMode && exoPlayer.currentPosition >= GUEST_PREVIEW_LIMIT_MS) {
                exoPlayer.pause()
                _guestLimitNotice.tryEmit(Unit)
                return
            }
            ensurePlaybackServiceConnected()
            exoPlayer.play()
        }
    }

    /** 仅暂停（点词查词等场景临时打断，对齐 Web wordClick pause 行为） */
    fun pause() {
        exoPlayer.pause()
    }

    /**
     * 恢复播放（听写成功后流转下一句等场景）：仅在已有媒体且非空闲态时生效，
     * 不触碰倍速、循环模式与队列——保持既有播放器控制状态不变。
     */
    fun resume() {
        if (exoPlayer.playbackState != Player.STATE_IDLE) {
            if (isGuestMode && exoPlayer.currentPosition >= GUEST_PREVIEW_LIMIT_MS) {
                exoPlayer.pause()
                _guestLimitNotice.tryEmit(Unit)
                return
            }
            ensurePlaybackServiceConnected()
            exoPlayer.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val durationCap = exoPlayer.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        val maxAllowed = if (isGuestMode) minOf(durationCap, GUEST_PREVIEW_LIMIT_MS) else durationCap
        val clamped = positionMs.coerceIn(0L, maxAllowed)
        if (isGuestMode && positionMs >= GUEST_PREVIEW_LIMIT_MS) {
            exoPlayer.pause()
            _guestLimitNotice.tryEmit(Unit)
        }
        exoPlayer.seekTo(clamped)
        _playerState.update { it.copy(currentPosition = clamped) }
    }

    fun seekBy(deltaMs: Long) {
        seekTo(exoPlayer.currentPosition + deltaMs)
    }

    private fun startProgressUpdate() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                val pos = exoPlayer.currentPosition
                if (isGuestMode && pos >= GUEST_PREVIEW_LIMIT_MS) {
                    exoPlayer.pause()
                    exoPlayer.seekTo(GUEST_PREVIEW_LIMIT_MS)
                    _playerState.update {
                        it.copy(
                            currentPosition = GUEST_PREVIEW_LIMIT_MS,
                            bufferedPosition = exoPlayer.bufferedPosition
                        )
                    }
                    _guestLimitNotice.tryEmit(Unit)
                    break
                }
                _playerState.update {
                    it.copy(
                        currentPosition = pos,
                        bufferedPosition = exoPlayer.bufferedPosition
                    )
                }
                delay(200)
            }
        }
    }

    private fun stopProgressUpdate() {
        progressJob?.cancel()
    }
}
