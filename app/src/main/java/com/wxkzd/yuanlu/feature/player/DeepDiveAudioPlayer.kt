package com.wxkzd.yuanlu.feature.player

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

/** AI 精讲音频播放态（对齐 Web useDeepDiveAudio.active） */
data class DeepDiveAudioState(
    val key: String,
    val loading: Boolean
)

/**
 * AI 精讲独立音频播放控制器（1:1 复刻 Web useDeepDiveAudio.ts）：
 * - 难点词汇英/美发音：优先播放有道词典语音（type=1 英音 / type=2 美音），失败兜底系统 TextToSpeech；
 * - 长难句/跟读句原声朗读：定位剧集原声 [startTime, endTime] 片段（优先本地离线文件），播毕自动停止；
 * - 再次点击同一 key 立即停止；起播前回调 [onBeforePlay] 暂停全局主播放器；
 * - 切过滤标签 / 折叠 / 点词 / 主播放器恢复播放 / 离页时调用 [stop]，页面销毁调用 [release]。
 */
class DeepDiveAudioPlayer(
    private val appContext: Context,
    private val scope: CoroutineScope,
    private val onBeforePlay: () -> Unit,
    private val onError: (String) -> Unit
) {
    private val _active = MutableStateFlow<DeepDiveAudioState?>(null)
    val active: StateFlow<DeepDiveAudioState?> = _active.asStateFlow()

    private val sessionSeq = AtomicLong(0L)
    private var mediaPlayer: MediaPlayer? = null
    private var clipWatchJob: Job? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    fun pronounce(key: String, word: String, accent: String) {
        if (_active.value?.key == key) {
            stop()
            return
        }
        stop()
        onBeforePlay()
        val token = sessionSeq.incrementAndGet()
        _active.value = DeepDiveAudioState(key = key, loading = true)

        val url = pronunciationUrl(word, accent)
        startMediaPlayer(
            token = token,
            key = key,
            dataSource = url,
            startMs = null,
            endMs = null,
            onMediaFailure = {
                if (sessionSeq.get() != token) return@startMediaPlayer
                fallbackToTts(token, key, word, accent)
            }
        )
    }

    fun playOriginalClip(
        key: String,
        audioSource: String,
        startTimeSec: Double,
        endTimeSec: Double
    ) {
        if (_active.value?.key == key) {
            stop()
            return
        }
        stop()
        onBeforePlay()
        val token = sessionSeq.incrementAndGet()
        _active.value = DeepDiveAudioState(key = key, loading = true)

        val startMs = (startTimeSec * 1000.0).toInt().coerceAtLeast(0)
        val endMs = (endTimeSec * 1000.0).toInt().coerceAtLeast(startMs + 200)
        startMediaPlayer(
            token = token,
            key = key,
            dataSource = audioSource,
            startMs = startMs,
            endMs = endMs,
            onMediaFailure = {
                if (sessionSeq.get() != token) return@startMediaPlayer
                onError("原声播放失败，请重试")
                stop()
            }
        )
    }

    fun stop() {
        sessionSeq.incrementAndGet()
        clipWatchJob?.cancel()
        clipWatchJob = null
        releaseCurrentMediaPlayer()
        runCatching { tts?.stop() }
        _active.value = null
    }

    fun release() {
        stop()
        runCatching { tts?.shutdown() }
        tts = null
        ttsReady = false
    }

    private fun startMediaPlayer(
        token: Long,
        key: String,
        dataSource: String,
        startMs: Int?,
        endMs: Int?,
        onMediaFailure: () -> Unit
    ) {
        val player = MediaPlayer()
        mediaPlayer = player
        try {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            player.setDataSource(dataSource)
            player.setOnPreparedListener { mp ->
                if (sessionSeq.get() != token) {
                    runCatching { mp.release() }
                    return@setOnPreparedListener
                }
                if (startMs != null && startMs > 0) {
                    mp.setOnSeekCompleteListener { seeked ->
                        if (sessionSeq.get() != token) return@setOnSeekCompleteListener
                        _active.value = DeepDiveAudioState(key = key, loading = false)
                        runCatching { seeked.start() }.onFailure { onMediaFailure() }
                        if (endMs != null) launchClipWatcher(token, seeked, endMs)
                    }
                    runCatching { mp.seekTo(startMs) }.onFailure { onMediaFailure() }
                } else {
                    _active.value = DeepDiveAudioState(key = key, loading = false)
                    runCatching { mp.start() }.onFailure { onMediaFailure() }
                    if (endMs != null) launchClipWatcher(token, mp, endMs)
                }
            }
            player.setOnCompletionListener {
                if (sessionSeq.get() == token) stop()
            }
            player.setOnErrorListener { _, _, _ ->
                if (sessionSeq.get() == token) onMediaFailure()
                true
            }
            player.prepareAsync()
        } catch (_: Throwable) {
            releaseCurrentMediaPlayer()
            onMediaFailure()
        }
    }

    private fun launchClipWatcher(token: Long, player: MediaPlayer, endMs: Int) {
        clipWatchJob?.cancel()
        clipWatchJob = scope.launch(Dispatchers.Main.immediate) {
            while (isActive && sessionSeq.get() == token) {
                val pos = runCatching { if (player.isPlaying) player.currentPosition else -1 }.getOrDefault(-1)
                if (pos >= endMs) {
                    stop()
                    break
                }
                delay(40L)
            }
        }
    }

    private fun fallbackToTts(token: Long, key: String, word: String, accent: String) {
        releaseCurrentMediaPlayer()
        val locale = if (accent.equals("UK", ignoreCase = true)) Locale.UK else Locale.US
        val utteranceId = "dd-$token"

        fun speakNow(engine: TextToSpeech) {
            if (sessionSeq.get() != token) return
            engine.language = locale
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) = Unit
                override fun onDone(id: String?) {
                    if (id == utteranceId && sessionSeq.get() == token) {
                        scope.launch(Dispatchers.Main.immediate) {
                            if (sessionSeq.get() == token) stop()
                        }
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) {
                    if (id == utteranceId && sessionSeq.get() == token) {
                        scope.launch(Dispatchers.Main.immediate) {
                            if (sessionSeq.get() == token) {
                                onError("暂时无法播放该发音")
                                stop()
                            }
                        }
                    }
                }
            })
            _active.value = DeepDiveAudioState(key = key, loading = false)
            val result = engine.speak(word, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
            if (result != TextToSpeech.SUCCESS) {
                onError("暂时无法播放该发音")
                stop()
            }
        }

        val existing = tts
        if (existing != null && ttsReady) {
            speakNow(existing)
            return
        }

        var created: TextToSpeech? = null
        created = TextToSpeech(appContext) { status ->
            scope.launch(Dispatchers.Main.immediate) {
                if (status == TextToSpeech.SUCCESS && created != null) {
                    tts = created
                    ttsReady = true
                    if (sessionSeq.get() == token) speakNow(created!!)
                } else {
                    if (sessionSeq.get() == token) {
                        onError("暂时无法播放该发音")
                        stop()
                    }
                }
            }
        }
    }

    private fun releaseCurrentMediaPlayer() {
        val current = mediaPlayer
        mediaPlayer = null
        if (current != null) {
            runCatching {
                if (current.isPlaying) current.stop()
            }
            runCatching { current.reset() }
            runCatching { current.release() }
        }
    }

    companion object {
        fun pronunciationUrl(word: String, accent: String): String {
            val type = if (accent.equals("UK", ignoreCase = true)) 1 else 2
            val encoded = runCatching { URLEncoder.encode(word.trim(), "UTF-8") }.getOrDefault(word.trim())
            return "https://dict.youdao.com/dictvoice?audio=$encoded&type=$type"
        }
    }
}
