package com.wxkzd.yuanlu.feature.sentence

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.SystemClock
import android.util.Log
import com.wxkzd.yuanlu.core.media.EpisodeDownloadManager
import com.wxkzd.yuanlu.core.media.PlayerController
import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.domain.model.SavedSentence
import com.wxkzd.yuanlu.domain.model.Subtitle
import com.wxkzd.yuanlu.domain.repository.ContentRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 句子本与刷句卡共用的跨集原声微播放器（严格对齐微信小程序 utils/audio-clip.js 与 sentence-micro-player）：
 * - 音源优先级与小程序一致：
 *   1. 本机离线剧集音频（已下载且通过会员校验）按 [startMs, endMs] 截取播放；
 *   2. 剧集字幕接口 `/api/episode/subtitles` 签发的完整剧集 OSS 直链（15 分钟缓存，失效自动清缓存重签）按 [startMs, endMs] 截取播放；
 *   3. 剧集详情接口 `/api/episode/detail` 签发的完整剧集 OSS 直链兜底按 [startMs, endMs] 截取播放；
 *   4. 仅当上述剧集音源均不可用时，才尝试 `clipAudioUrl` 物理短切片（从切片自身 0ms 播到自然结束，绝不用剧集时间轴的 clipOffset 作为切片内 seek 起点）；
 * - 针对 Android MediaPlayer 远程 HTTP Range 异步 seek 特性：
 *   使用标准 `seekTo(startMs)` + `OnSeekCompleteListener` 护航，在 HTTP seek 缓冲期间绝不因瞬时 `!isPlaying` 误杀播放器；
 * - 支持单句循环（loopingKey，播放中切换不打断，到窗口终点带 600ms 静默窗回 seek 句首续播）。
 */
@Singleton
class SentenceClipPlayer @Inject constructor(
    private val contentRepository: ContentRepository,
    private val downloadManager: EpisodeDownloadManager,
    private val playerController: PlayerController
) {
    private data class CachedEpisodeAudio(
        val audioUrl: String?,
        val subtitles: List<Subtitle>,
        val cachedAtMs: Long
    )

    internal data class PlaybackCandidate(
        val source: String,
        val startMs: Int,
        val endMs: Int,
        val fromEpisodeCache: Boolean = false
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val episodeCache = ConcurrentHashMap<String, CachedEpisodeAudio>()

    private val _playingKey = MutableStateFlow<String?>(null)
    val playingKey: StateFlow<String?> = _playingKey.asStateFlow()

    private val _loadingKey = MutableStateFlow<String?>(null)
    val loadingKey: StateFlow<String?> = _loadingKey.asStateFlow()

    /** 当前开启单句循环的播放 key（句子本卡片/简洁清单微播放器使用） */
    private val _loopingKeys = MutableStateFlow<Set<String>>(emptySet())
    val loopingKeys: StateFlow<Set<String>> = _loopingKeys.asStateFlow()

    private var mediaPlayer: MediaPlayer? = null
    private var playJob: Job? = null

    fun toggleLoop(key: String) {
        val current = _loopingKeys.value
        _loopingKeys.value = if (key in current) current - key else current + key
    }

    fun isLooping(key: String): Boolean = key in _loopingKeys.value

    fun togglePlay(
        key: String,
        sentence: SavedSentence,
        onError: (String) -> Unit = {}
    ) {
        if (_playingKey.value == key || _loadingKey.value == key) {
            stop()
            return
        }
        stop()
        _loadingKey.value = key

        // 互斥：暂停主播放器，避免跨集原声与主音频重叠
        if (playerController.playerState.value.isPlaying) {
            playerController.togglePlayPause()
        }

        playJob = scope.launch {
            try {
                val prepared = prepareFirstPlayable(sentence)
                if (prepared == null) {
                    _loadingKey.value = null
                    onError("暂无法获取该句原声，请检查网络或登录状态")
                    return@launch
                }
                val (player, candidate) = prepared

                if (!isActive) {
                    runCatching { player.release() }
                    return@launch
                }

                mediaPlayer = player
                _loadingKey.value = null
                _playingKey.value = key

                val startMs = candidate.startMs.coerceAtLeast(0)
                val endMs = candidate.endMs
                var seekCompleted = startMs <= 0

                player.setOnSeekCompleteListener { mp ->
                    seekCompleted = true
                    if (mediaPlayer === mp && _playingKey.value == key) {
                        if (!runCatching { mp.isPlaying }.getOrDefault(false)) {
                            runCatching { mp.start() }
                        }
                    }
                }
                player.setOnCompletionListener { mp ->
                    if (mediaPlayer === mp && _playingKey.value == key) {
                        if (key in _loopingKeys.value) {
                            runCatching {
                                if (startMs > 0) {
                                    seekCompleted = false
                                    mp.seekTo(startMs)
                                } else {
                                    mp.seekTo(0)
                                }
                                mp.start()
                            }.onFailure { stop() }
                        } else {
                            stop()
                        }
                    }
                }
                player.setOnErrorListener { mp, what, extra ->
                    Log.w(TAG, "MediaPlayer runtime error what=$what extra=$extra key=$key")
                    if (mediaPlayer === mp) {
                        stop()
                    }
                    true
                }

                if (startMs > 0) {
                    runCatching { player.seekTo(startMs) }
                }
                player.start()

                if (endMs > startMs) {
                    val startedAt = SystemClock.elapsedRealtime()
                    var lastActiveAt = startedAt
                    var loopGuardUntil = startedAt + 350L

                    while (isActive && mediaPlayer === player) {
                        delay(60)
                        val now = SystemClock.elapsedRealtime()
                        val playing = runCatching { player.isPlaying }.getOrDefault(false)
                        if (playing || (!seekCompleted && now - startedAt < SEEK_WAIT_GRACE_MS)) {
                            lastActiveAt = now
                        } else if (now - lastActiveAt > STALL_TIMEOUT_MS) {
                            Log.w(TAG, "Playback stalled > ${STALL_TIMEOUT_MS}ms for key=$key")
                            break
                        }

                        if (!playing) continue
                        val pos = runCatching { player.currentPosition }.getOrDefault(startMs)
                        val seekReady = seekCompleted || now - startedAt >= 1200L
                        if (seekReady && now >= loopGuardUntil && pos >= endMs) {
                            if (key in _loopingKeys.value) {
                                loopGuardUntil = now + LOOP_GUARD_MS
                                lastActiveAt = now
                                seekCompleted = startMs <= 0
                                runCatching {
                                    player.seekTo(startMs)
                                    if (!player.isPlaying) player.start()
                                }
                            } else {
                                break
                            }
                        }
                    }
                    if (mediaPlayer === player) stop()
                }
            } catch (e: Exception) {
                Log.w(TAG, "togglePlay failed for key=$key: ${e.message}")
                if (_loadingKey.value == key || _playingKey.value == key) {
                    stop()
                    onError("原声播放失败，请稍后重试")
                }
            }
        }
    }

    fun stop() {
        playJob?.cancel()
        playJob = null
        _loadingKey.value = null
        _playingKey.value = null
        val current = mediaPlayer
        mediaPlayer = null
        if (current != null) {
            runCatching {
                current.setOnCompletionListener(null)
                current.setOnErrorListener(null)
                current.setOnSeekCompleteListener(null)
            }
            runCatching {
                if (current.isPlaying) current.stop()
            }
            runCatching { current.release() }
        }
    }

    fun clearUrlCache() {
        episodeCache.clear()
    }

    /**
     * 按优先级依次尝试可用音源，任意音源加载/解码失败或时长越界自动降级到下一候选。
     */
    private suspend fun prepareFirstPlayable(
        sentence: SavedSentence
    ): Pair<MediaPlayer, PlaybackCandidate>? {
        val candidates = buildCandidates(sentence, forceFreshEpisode = false)
        for (candidate in candidates) {
            val player = tryPrepare(candidate)
            if (player != null) return player to candidate
            // 若命中了 15 分钟缓存里的过期签名链接，清缓存再重签一次剧集音频
            if (candidate.fromEpisodeCache) {
                episodeCache.remove(sentence.episodeid)
                val freshCandidates = buildCandidates(sentence, forceFreshEpisode = true)
                    .filter { it.source != candidate.source }
                for (fresh in freshCandidates) {
                    val freshPlayer = tryPrepare(fresh)
                    if (freshPlayer != null) return freshPlayer to fresh
                }
            }
        }
        return null
    }

    private suspend fun tryPrepare(candidate: PlaybackCandidate): MediaPlayer? = withContext(Dispatchers.IO) {
        val player = MediaPlayer()
        try {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            player.setDataSource(candidate.source)
            player.prepare()
            val duration = runCatching { player.duration }.getOrDefault(0)
            // 防御：若音源总时长小于目标起点（例如误把整集时间戳传给短切片），拒绝该候选并顺延下一音源
            if (candidate.startMs > 0 && duration > 0 && candidate.startMs >= duration - 200) {
                Log.w(TAG, "Candidate duration=${duration}ms < startMs=${candidate.startMs}ms, skipping")
                runCatching { player.release() }
                return@withContext null
            }
            player
        } catch (e: Exception) {
            Log.w(TAG, "tryPrepare failed for source=${candidate.source.take(64)}: ${e.message}")
            runCatching { player.release() }
            null
        }
    }

    internal suspend fun buildCandidates(
        sentence: SavedSentence,
        forceFreshEpisode: Boolean
    ): List<PlaybackCandidate> {
        val list = mutableListOf<PlaybackCandidate>()

        val explicitValid = sentence.startTime >= 0.0 && sentence.endTime - sentence.startTime >= 0.4
        var windowStartMs = (sentence.startTime * 1000).toInt().coerceAtLeast(0)
        var windowEndMs = if (explicitValid) (sentence.endTime * 1000).toInt() else windowStartMs + 5000

        // 先拉取/读取剧集字幕与签名音频（同时为离线音频和在线剧集音频提供精确 [startMs, endMs] 窗口）
        val episodeSource = if (sentence.episodeid.isNotBlank()) {
            fetchEpisodeSource(sentence.episodeid, forceFreshEpisode)
        } else {
            null
        }
        if (episodeSource != null) {
            val (resolvedStart, resolvedEnd) = resolveSentenceWindow(sentence, episodeSource.subtitles)
            windowStartMs = resolvedStart
            windowEndMs = resolvedEnd
        }

        // 1. 本机离线剧集音频优先（受 B5-2 门禁约束）
        if (sentence.episodeid.isNotBlank()) {
            downloadManager.getCachedFilePath(sentence.episodeid)?.let { localPath ->
                list += PlaybackCandidate(
                    source = localPath,
                    startMs = windowStartMs,
                    endMs = windowEndMs,
                    fromEpisodeCache = false
                )
            }
        }

        // 2. 剧集完整签名音频（对齐微信小程序 utils/audio-clip.js：/api/episode/subtitles 优先）
        episodeSource?.audioUrl?.takeIf { it.isNotBlank() }?.let { url ->
            list += PlaybackCandidate(
                source = url,
                startMs = windowStartMs,
                endMs = windowEndMs,
                fromEpisodeCache = !forceFreshEpisode
            )
        }

        // 3. 剧集详情音频兜底（若 /api/episode/subtitles 未返回 audioUrl，从 /api/episode/detail 获取签名直链）
        if (sentence.episodeid.isNotBlank() && episodeSource?.audioUrl.isNullOrBlank()) {
            val detailUrl = when (val epRes = contentRepository.getEpisode(sentence.episodeid)) {
                is Result.Success -> epRes.data.audioUrl?.takeIf { it.isNotBlank() }
                else -> null
            }
            if (detailUrl != null) {
                list += PlaybackCandidate(
                    source = detailUrl,
                    startMs = windowStartMs,
                    endMs = windowEndMs,
                    fromEpisodeCache = false
                )
            }
        }

        // 4. 物理语料短切片直链兜底（clipAudioUrl 本身已是单句裁剪文件，内部必须从 0ms 播到自然结束，绝不用剧集时间轴的 clipOffset seek）
        val clipUrl = sentence.clipAudioUrl?.trim()?.takeIf {
            it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
        }
        if (clipUrl != null) {
            val clipEndMs = sentence.clipDuration?.takeIf { it > 0.3 }?.let { (it * 1000).toInt() } ?: 0
            list += PlaybackCandidate(
                source = clipUrl,
                startMs = 0,
                endMs = clipEndMs,
                fromEpisodeCache = false
            )
        }

        return list.distinctBy { "${it.source}|${it.startMs}|${it.endMs}" }
    }

    private suspend fun fetchEpisodeSource(
        episodeid: String,
        forceFresh: Boolean
    ): CachedEpisodeAudio? {
        val now = SystemClock.elapsedRealtime()
        if (!forceFresh) {
            val cached = episodeCache[episodeid]
            if (cached != null && now - cached.cachedAtMs < AUDIO_URL_TTL_MS && !cached.audioUrl.isNullOrBlank()) {
                return cached
            }
        }
        return when (val res = contentRepository.getSubtitles(episodeid)) {
            is Result.Success -> {
                val entry = CachedEpisodeAudio(
                    audioUrl = res.data.audioUrl?.takeIf { it.isNotBlank() },
                    subtitles = res.data.subtitles,
                    cachedAtMs = now
                )
                if (!entry.audioUrl.isNullOrBlank()) {
                    episodeCache[episodeid] = entry
                }
                entry
            }
            else -> null
        }
    }

    companion object {
        private const val TAG = "SentenceClipPlayer"
        private const val AUDIO_URL_TTL_MS = 15L * 60L * 1000L
        private const val LOOP_GUARD_MS = 600L
        private const val SEEK_WAIT_GRACE_MS = 3500L
        private const val STALL_TIMEOUT_MS = 6000L

        /**
         * 计算精确播放窗口（毫秒），对齐小程序 utils/audio-clip.js：
         * 1. 若收藏句自身 startTime >= 0 且 endTime - startTime >= 0.4s，直接使用收藏句窗口；
         * 2. 若 endTime 缺失或 <= startTime，则按 subtitleId → 归一化英文文本 → startTime 时间戳落点在剧集字幕中定位词级或句级起止时间。
         */
        internal fun resolveSentenceWindow(
            sentence: SavedSentence,
            subtitles: List<Subtitle>
        ): Pair<Int, Int> {
            if (sentence.startTime >= 0.0 && sentence.endTime - sentence.startTime >= 0.4) {
                return (sentence.startTime * 1000).toInt() to (sentence.endTime * 1000).toInt()
            }
            val matched = sentence.subtitleId?.let { sid -> subtitles.firstOrNull { it.id == sid } }
                ?: locateByText(subtitles, sentence.enText)
                ?: locateByTimestamp(subtitles, sentence.startTime)
            if (matched != null) {
                val words = matched.words.orEmpty()
                val s = if (words.isNotEmpty()) words.first().start else matched.start
                val e = when {
                    words.isNotEmpty() -> words.last().end
                    matched.end > matched.start -> matched.end
                    else -> s + 3.5
                }
                val startMs = (s * 1000).toInt().coerceAtLeast(0)
                val endMs = (e * 1000).toInt().coerceAtLeast(startMs + 600)
                return startMs to endMs
            }
            val fallbackStart = (sentence.startTime * 1000).toInt().coerceAtLeast(0)
            return fallbackStart to (fallbackStart + 5000)
        }

        private fun locateByText(subtitles: List<Subtitle>, text: String): Subtitle? {
            val norm = normalizeText(text)
            if (norm.isBlank()) return null
            return subtitles.firstOrNull { sub ->
                val subNorm = normalizeText(sub.textEn)
                subNorm.isNotBlank() && (norm.contains(subNorm) || subNorm.contains(norm))
            }
        }

        private fun locateByTimestamp(subtitles: List<Subtitle>, timestampSec: Double): Subtitle? {
            if (timestampSec <= 0.0) return null
            return subtitles.firstOrNull { sub ->
                timestampSec >= sub.start - 0.5 && (sub.end <= sub.start || timestampSec <= sub.end + 0.5)
            }
        }

        private fun normalizeText(s: String): String = s
            .lowercase(Locale.ROOT)
            .replace(Regex("[.,!?;:\"'’“”()\\-—]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
