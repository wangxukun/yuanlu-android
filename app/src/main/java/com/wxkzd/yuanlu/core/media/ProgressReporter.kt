package com.wxkzd.yuanlu.core.media

import android.util.Log
import androidx.media3.common.Player
import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.domain.repository.ContentRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.abs

/**
 * 收听进度上报器（对齐 Web lib/hooks/useSaveProgress.ts 与小程序 progress-reporter.js）：
 * - 播放中：每 3s 节流落本地进度表（断网/重启可续播），每 15s 位置差上报远端 PATCH；
 * - 暂停/停止/拖动后暂停：立即落本地并上报远端（距结尾 <= 5s 视为已听完）；
 * - 播完（STATE_ENDED 或队列自动连播距尾 <= 5s 切集）：上报 isFinished=true，且不重复覆盖；
 * - 切集/关闭播放器：冲刷上一集最终进度（串行发送，避免旧请求覆盖新位置）；
 * - 游客（无 Token）跳过远端 PATCH，但仍可在 guest 命名空间保存本地进度；切号重置会话去重。
 */
class ProgressReporter(
    private val playerState: StateFlow<PlayerState>,
    private val tokenFlow: Flow<String?>,
    private val repository: ContentRepository,
    private val scope: CoroutineScope,
    private val intervalMs: Long = DEFAULT_INTERVAL_MS,
    private val localCache: ProgressLocalCache = ProgressLocalCache.NoOp,
    private val localIntervalMs: Long = DEFAULT_LOCAL_INTERVAL_MS,
    private val nowProvider: () -> Long = System::currentTimeMillis
) {
    private var currentToken: String? = null
    private val loggedIn: Boolean get() = !currentToken.isNullOrBlank()
    private var accountKey: String = PlaybackResumePolicy.GUEST_ACCOUNT_KEY
    private var started = false

    // 当前追踪的剧集、位置与时长（切集/自动连播冲刷用）
    private var trackedEpisodeId: String? = null
    private var trackedPositionMs = 0L
    private var trackedDurationMs = 0L

    // 去重：上次上报远端的位置/完成态，与上次落本地的位置
    private var lastSavedPositionMs = 0L
    private var lastSaveWasFinished = false
    private var lastLocalSavedPositionMs = -1L

    // 串行化远端 PATCH 与本地写入，避免切集或快进时旧请求反超覆盖新位置
    private val uploadMutex = Mutex()

    fun start() {
        if (started) return
        started = true
        scope.launch {
            tokenFlow.collect { token ->
                val normalized = token?.takeIf { it.isNotBlank() }
                if (normalized != currentToken) {
                    currentToken = normalized
                    accountKey = PlaybackResumePolicy.accountKeyFromToken(normalized)
                    // 切换账号或登出时重置远端去重基线，避免新会话跳过上报
                    lastSavedPositionMs = 0L
                    lastSaveWasFinished = false
                    lastLocalSavedPositionMs = -1L
                }
            }
        }
        scope.launch {
            playerState.collect { state -> onState(state) }
        }
    }

    private fun onState(state: PlayerState) {
        val episodeId = state.currentEpisode?.episodeid
        val currentAccount = accountKey
        val canUpload = loggedIn

        // 1. 切集 / 清空音轨：先冲刷上一集最终进度（自动连播距尾 <=5s 亦计为 finished）
        if (episodeId != trackedEpisodeId) {
            val previous = trackedEpisodeId
            if (previous != null && !lastSaveWasFinished && trackedPositionMs > 0L) {
                val finished = trackedDurationMs > 0L &&
                    trackedPositionMs >= trackedDurationMs - NEAR_END_MS
                if (trackedPositionMs != lastSavedPositionMs || finished) {
                    persistAndUpload(
                        account = currentAccount,
                        episodeId = previous,
                        positionMs = trackedPositionMs,
                        durationMs = trackedDurationMs,
                        isFinished = finished,
                        uploadRemote = canUpload
                    )
                }
            }
            trackedEpisodeId = episodeId
            trackedPositionMs = 0L
            trackedDurationMs = 0L
            lastSavedPositionMs = 0L
            lastSaveWasFinished = false
            lastLocalSavedPositionMs = -1L
        }

        if (episodeId == null) return
        val position = state.currentPosition
        val duration = state.duration.takeIf { it > 0L }
            ?: (state.currentEpisode.duration.coerceAtLeast(0) * 1000L)
        trackedPositionMs = position
        if (duration > 0L) trackedDurationMs = duration

        // 2. 播完：标记 finished，只报一次
        if (state.playbackState == Player.STATE_ENDED) {
            if (!lastSaveWasFinished) {
                persistAndUpload(
                    account = currentAccount,
                    episodeId = episodeId,
                    positionMs = position,
                    durationMs = trackedDurationMs,
                    isFinished = true,
                    uploadRemote = canUpload
                )
                lastSaveWasFinished = true
                lastSavedPositionMs = position
                lastLocalSavedPositionMs = position
            }
            return
        }

        // 已标记完成：后续（如单曲循环重播、再次暂停）不再覆盖进度，直到切集
        if (lastSaveWasFinished) return

        // 3. 暂停/停止：位置有效且未报过 → 立即落本地并上报远端（结尾 5s 内视为听完）
        if (!state.isPlaying) {
            if (position > 0L && position != lastSavedPositionMs) {
                val finished = trackedDurationMs > 0L && position >= trackedDurationMs - NEAR_END_MS
                persistAndUpload(
                    account = currentAccount,
                    episodeId = episodeId,
                    positionMs = position,
                    durationMs = trackedDurationMs,
                    isFinished = finished,
                    uploadRemote = canUpload
                )
                lastSaveWasFinished = finished
                lastSavedPositionMs = position
                lastLocalSavedPositionMs = position
            }
            return
        }

        // 4. 播放中：本地 3s 节流缓存（离线/强杀重启后可续播），远端 15s 周期上报
        if (position > 0L && (lastLocalSavedPositionMs < 0L ||
                abs(position - lastLocalSavedPositionMs) >= localIntervalMs)
        ) {
            lastLocalSavedPositionMs = position
            saveLocalOnly(
                account = currentAccount,
                episodeId = episodeId,
                positionMs = position,
                durationMs = trackedDurationMs,
                isFinished = false,
                pendingRemoteSync = true
            )
        }

        if (canUpload && position > 0L && abs(position - lastSavedPositionMs) >= intervalMs) {
            lastSavedPositionMs = position
            lastLocalSavedPositionMs = position
            persistAndUpload(
                account = currentAccount,
                episodeId = episodeId,
                positionMs = position,
                durationMs = trackedDurationMs,
                isFinished = false,
                uploadRemote = true
            )
        }
    }

    private fun saveLocalOnly(
        account: String,
        episodeId: String,
        positionMs: Long,
        durationMs: Long,
        isFinished: Boolean,
        pendingRemoteSync: Boolean
    ) {
        scope.launch {
            uploadMutex.withLock {
                localCache.save(
                    accountKey = account,
                    episodeId = episodeId,
                    record = LocalEpisodeProgress(
                        positionMs = positionMs,
                        durationMs = durationMs,
                        isFinished = isFinished,
                        pendingRemoteSync = pendingRemoteSync,
                        updatedAtMs = nowProvider()
                    )
                )
            }
        }
    }

    private fun persistAndUpload(
        account: String,
        episodeId: String,
        positionMs: Long,
        durationMs: Long,
        isFinished: Boolean,
        uploadRemote: Boolean
    ) {
        scope.launch {
            uploadMutex.withLock {
                val now = nowProvider()
                localCache.save(
                    accountKey = account,
                    episodeId = episodeId,
                    record = LocalEpisodeProgress(
                        positionMs = positionMs,
                        durationMs = durationMs,
                        isFinished = isFinished,
                        pendingRemoteSync = uploadRemote,
                        updatedAtMs = now
                    )
                )
                if (!uploadRemote) return@withLock
                val synced = try {
                    repository.updateEpisodeProgress(
                        episodeid = episodeId,
                        progressSeconds = positionMs / 1000f,
                        isFinished = isFinished
                    ) is Result.Success
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.d(TAG, "progress upload failed for $episodeId: ${e.message}")
                    false
                }
                if (synced) {
                    localCache.save(
                        accountKey = account,
                        episodeId = episodeId,
                        record = LocalEpisodeProgress(
                            positionMs = positionMs,
                            durationMs = durationMs,
                            isFinished = isFinished,
                            pendingRemoteSync = false,
                            updatedAtMs = nowProvider()
                        )
                    )
                }
            }
        }
    }

    companion object {
        private const val TAG = "ProgressReporter"
        private const val DEFAULT_INTERVAL_MS = 15_000L
        private const val DEFAULT_LOCAL_INTERVAL_MS = 3_000L
        private const val NEAR_END_MS = 5_000L
    }
}
