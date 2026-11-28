package com.wxkzd.yuanlu.core.media

import com.wxkzd.yuanlu.core.network.Result
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

@Serializable
data class DownloadedAudioEntry(
    val episodeid: String,
    val title: String = "",
    val filePath: String,
    val sizeBytes: Long = 0L,
    val savedAtMs: Long = 0L,
    val lastPlayedAtMs: Long = 0L
)

data class CacheUsage(
    val bytes: Long = 0L,
    val count: Int = 0
)

sealed interface EpisodeDownloadState {
    data object NotDownloaded : EpisodeDownloadState
    data class Downloading(val progress: Int = 0, val isRetrying: Boolean = false) : EpisodeDownloadState
    data class Downloaded(val filePath: String, val sizeBytes: Long) : EpisodeDownloadState
    data class Failed(val message: String, val canRetry: Boolean = true) : EpisodeDownloadState
}

sealed interface DownloadOutcome {
    data class Success(val filePath: String, val sizeBytes: Long) : DownloadOutcome
    data class Failure(val code: Int, val message: String) : DownloadOutcome
}

class BinaryDownloadException(
    val httpCode: Int? = null,
    val isInsufficientStorage: Boolean = false,
    override val message: String
) : IOException(message)

fun interface EpisodeBinaryDownloader {
    suspend fun download(
        url: String,
        targetFile: File,
        checkStorageSpace: (Long) -> Boolean,
        onProgress: (Int) -> Unit
    ): Long
}

/**
 * 纯净 OkHttp 二进制下载器：不附带 AuthInterceptor / Authorization 头，
 * 严格遵守跨域 OSS 签名直链不转发账号凭证的红线。
 */
class OkHttpEpisodeBinaryDownloader(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.MINUTES)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()
) : EpisodeBinaryDownloader {
    override suspend fun download(
        url: String,
        targetFile: File,
        checkStorageSpace: (Long) -> Boolean,
        onProgress: (Int) -> Unit
    ): Long = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw BinaryDownloadException(
                    httpCode = response.code,
                    message = "下载失败（HTTP ${response.code}）"
                )
            }
            val body = response.body ?: throw BinaryDownloadException(message = "下载响应为空")
            val totalBytes = body.contentLength()
            if (totalBytes > 0L && !checkStorageSpace(totalBytes)) {
                throw BinaryDownloadException(
                    isInsufficientStorage = true,
                    message = EpisodeDownloadManager.MSG_INSUFFICIENT_SPACE
                )
            }
            targetFile.parentFile?.mkdirs()
            var downloaded = 0L
            var lastReported = -1
            try {
                body.byteStream().use { input ->
                    FileOutputStream(targetFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0L) {
                                val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                if (pct != lastReported) {
                                    lastReported = pct
                                    onProgress(pct)
                                }
                            }
                        }
                        output.flush()
                    }
                }
            } catch (e: IOException) {
                targetFile.delete()
                if (isNoSpaceError(e)) {
                    throw BinaryDownloadException(
                        isInsufficientStorage = true,
                        message = EpisodeDownloadManager.MSG_INSUFFICIENT_SPACE
                    )
                }
                throw BinaryDownloadException(message = e.message ?: "下载中断，请重试")
            }
            if (lastReported < 100) onProgress(100)
            downloaded
        }
    }

    private fun isNoSpaceError(e: Throwable): Boolean {
        val text = generateSequence(e) { it.cause }
            .mapNotNull { it.message }
            .joinToString(" ")
        return text.contains("ENOSPC", ignoreCase = true) ||
            text.contains("No space left", ignoreCase = true) ||
            text.contains("storage", ignoreCase = true)
    }
}

/**
 * 音频离线缓存管理器（对齐小程序 utils/download-manager.js 与 Android 私有文件方案）：
 * - 两步下载：同源认证拿 1h 签名直链 → 异源无凭证下载到私有目录；
 * - 支持进度流、同集并发去重、失败自动重试 1 次、签名过期（HTTP 401/403/410）自动重签 1 次、
 *   磁盘空间预检与写盘不足拦截、180MB LRU 驱逐、离线命中自愈与「我的」容量展示/清空。
 */
class EpisodeDownloadManager(
    private val audioDir: File,
    private val fetchDownloadUrl: suspend (String) -> Result<String>,
    private val binaryDownloader: EpisodeBinaryDownloader = OkHttpEpisodeBinaryDownloader(),
    private val usableSpaceProvider: (File) -> Long = { dir ->
        dir.mkdirs()
        dir.usableSpace
    },
    private val nowProvider: () -> Long = System::currentTimeMillis,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    usageLimitBytes: Long = DEFAULT_USAGE_LIMIT_BYTES,
    private val minDiskBufferBytes: Long = DEFAULT_MIN_DISK_BUFFER_BYTES
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val indexFile = File(audioDir, "index.json")
    private val ownerFile = File(audioDir, "owner.txt")
    private val indexMutex = Mutex()
    private val inFlightMutex = Mutex()

    @Volatile
    private var usageLimit: Long = usageLimitBytes

    /** B5-2 方案 C：离线音频按账号归属隔离，随退出/换号/会员到期严格失效 */
    @Volatile
    private var ownerUserId: String? = null

    @Volatile
    private var entitlementRevoked: Boolean = false

    private val entries = LinkedHashMap<String, DownloadedAudioEntry>()
    private val inFlight = LinkedHashMap<String, Deferred<DownloadOutcome>>()

    private val _states = MutableStateFlow<Map<String, EpisodeDownloadState>>(emptyMap())
    val states: StateFlow<Map<String, EpisodeDownloadState>> = _states.asStateFlow()

    private val _usage = MutableStateFlow(CacheUsage())
    val usage: StateFlow<CacheUsage> = _usage.asStateFlow()

    init {
        ownerUserId = runCatching { ownerFile.takeIf { it.isFile }?.readText()?.trim()?.takeIf { it.isNotBlank() } }.getOrNull()
        loadIndexFromDisk()
    }

    /**
     * B5-2 方案 C：同步当前登录账号。
     * - 退出登录 / 游客（userid 为空）：立即清空本地离线音频并禁用离线命中；
     * - 切换账号（userid 与已持久化归属不一致）：清空原账号离线音频，防止跨号残留；
     * - 同账号冷启恢复：保留已下载文件，支持飞行模式离线播放。
     */
    fun syncSession(userid: String?) {
        val cleanId = userid?.trim()?.takeIf { it.isNotBlank() }
        if (cleanId == null) {
            entitlementRevoked = true
            ownerUserId = null
            runCatching { ownerFile.delete() }
            clearAll()
            return
        }
        val previous = ownerUserId
        if (previous != null && previous != cleanId) {
            clearAll()
        }
        ownerUserId = cleanId
        entitlementRevoked = false
        runCatching {
            audioDir.mkdirs()
            ownerFile.writeText(cleanId)
        }
    }

    /**
     * B5-2 方案 C：根据服务端权威订阅状态执行权益门禁。
     * 仅在服务端明确返回非会员（如自然到期转为 USER 或下载接口 403）时清理并禁用；
     * 断网（NetworkError）不调用本方法，保障有效会员在飞行模式下的离线播放。
     */
    fun onEntitlementEvaluated(isMember: Boolean) {
        if (!isMember) {
            entitlementRevoked = true
            clearAll()
        } else {
            entitlementRevoked = false
        }
    }

    fun stateOf(episodeid: String): EpisodeDownloadState {
        if (entitlementRevoked) return EpisodeDownloadState.NotDownloaded
        return _states.value[episodeid] ?: EpisodeDownloadState.NotDownloaded
    }

    /**
     * 查询离线缓存命中（播放器本地优先入口）：
     * 权益有效且文件真实存在时刷新 LRU 时钟并返回绝对路径；若文件被外部删除则自愈清理索引。
     */
    fun getCachedFilePath(episodeid: String): String? {
        if (episodeid.isBlank() || entitlementRevoked) return null
        val entry = synchronized(entries) { entries[episodeid] } ?: return null
        val file = File(entry.filePath)
        if (file.isFile && file.length() > 0L) {
            touch(episodeid)
            return file.absolutePath
        }
        // 索引脏（文件已丢失）：自愈剔除
        synchronized(entries) {
            entries.remove(episodeid)
            writeIndexUnlocked()
        }
        publishSnapshot()
        return null
    }

    fun touch(episodeid: String) {
        synchronized(entries) {
            val current = entries[episodeid] ?: return
            entries[episodeid] = current.copy(lastPlayedAtMs = nowProvider())
            writeIndexUnlocked()
        }
    }

    /**
     * 下载单集音频（命中缓存直接返回；同集在途并发去重共享同一任务）。
     */
    suspend fun download(episodeid: String, title: String = ""): DownloadOutcome {
        if (episodeid.isBlank()) {
            return DownloadOutcome.Failure(400, "缺少剧集标识")
        }
        getCachedFilePath(episodeid)?.let { cachedPath ->
            val size = File(cachedPath).length()
            return DownloadOutcome.Success(cachedPath, size)
        }

        val deferred = inFlightMutex.withLock {
            inFlight[episodeid]?.let { return@withLock it }
            val created = scope.async {
                try {
                    performDownload(episodeid, title)
                } finally {
                    inFlightMutex.withLock { inFlight.remove(episodeid) }
                }
            }
            inFlight[episodeid] = created
            created
        }
        return deferred.await()
    }

    private suspend fun performDownload(episodeid: String, title: String): DownloadOutcome {
        setEpisodeState(episodeid, EpisodeDownloadState.Downloading(progress = 0, isRetrying = false))

        // 0. 预检腾位 + 磁盘余量基础检查
        evictLru(keepId = episodeid)
        if (!hasEnoughSpace(0L)) {
            setEpisodeState(episodeid, EpisodeDownloadState.Failed(MSG_INSUFFICIENT_SPACE))
            return DownloadOutcome.Failure(507, MSG_INSUFFICIENT_SPACE)
        }

        // 1. 首次从后端换取 1h 签名直链（requirePremium）
        var currentUrl = when (val urlRes = fetchDownloadUrl(episodeid)) {
            is Result.Success -> urlRes.data
            is Result.Error -> {
                if (urlRes.code == 403) {
                    onEntitlementEvaluated(false)
                }
                val msg = if (urlRes.code == 403) "音频离线下载仅对会员开放" else urlRes.message
                setEpisodeState(episodeid, EpisodeDownloadState.Failed(msg))
                return DownloadOutcome.Failure(urlRes.code, msg)
            }
            Result.NetworkError -> {
                val msg = "网络连接失败，无法获取下载链接"
                setEpisodeState(episodeid, EpisodeDownloadState.Failed(msg))
                return DownloadOutcome.Failure(0, msg)
            }
        }

        val partFile = File(audioDir, "$episodeid.part")
        var resignedForExpiredUrl = false
        var retryAttempt = 0

        while (true) {
            try {
                partFile.delete()
                val bytes = binaryDownloader.download(
                    url = currentUrl,
                    targetFile = partFile,
                    checkStorageSpace = { required -> hasEnoughSpace(required) },
                    onProgress = { pct ->
                        setEpisodeState(
                            episodeid,
                            EpisodeDownloadState.Downloading(progress = pct, isRetrying = retryAttempt > 0)
                        )
                    }
                )
                val ext = extensionFromUrl(currentUrl)
                val finalFile = File(audioDir, "$episodeid.$ext")
                audioDir.mkdirs()
                if (finalFile.exists()) finalFile.delete()
                val moved = partFile.renameTo(finalFile)
                if (!moved) {
                    partFile.copyTo(finalFile, overwrite = true)
                    partFile.delete()
                }
                val finalSize = finalFile.length().takeIf { it > 0L } ?: bytes
                indexMutex.withLock {
                    synchronized(entries) {
                        entries[episodeid] = DownloadedAudioEntry(
                            episodeid = episodeid,
                            title = title,
                            filePath = finalFile.absolutePath,
                            sizeBytes = finalSize,
                            savedAtMs = nowProvider(),
                            lastPlayedAtMs = 0L
                        )
                        writeIndexUnlocked()
                    }
                }
                evictLru(keepId = episodeid)
                publishSnapshot()
                return DownloadOutcome.Success(finalFile.absolutePath, finalSize)
            } catch (e: CancellationException) {
                partFile.delete()
                throw e
            } catch (e: BinaryDownloadException) {
                partFile.delete()
                // 磁盘空间不足：直接失败，不无意义重试
                if (e.isInsufficientStorage) {
                    setEpisodeState(episodeid, EpisodeDownloadState.Failed(MSG_INSUFFICIENT_SPACE))
                    return DownloadOutcome.Failure(507, MSG_INSUFFICIENT_SPACE)
                }
                // 签名过期（OSS 返回 401/403/410）：自动重新向业务接口换签 1 次再下
                if (e.httpCode in EXPIRED_URL_HTTP_CODES && !resignedForExpiredUrl) {
                    resignedForExpiredUrl = true
                    retryAttempt++
                    setEpisodeState(episodeid, EpisodeDownloadState.Downloading(progress = 0, isRetrying = true))
                    when (val fresh = fetchDownloadUrl(episodeid)) {
                        is Result.Success -> {
                            currentUrl = fresh.data
                            continue
                        }
                        is Result.Error -> {
                            val msg = if (fresh.code == 403) "会员权限已失效，请续费后重试"
                            else "下载链接已过期，重签失败：${fresh.message}"
                            setEpisodeState(episodeid, EpisodeDownloadState.Failed(msg))
                            return DownloadOutcome.Failure(fresh.code, msg)
                        }
                        Result.NetworkError -> {
                            val msg = "下载链接已过期，网络异常无法刷新"
                            setEpisodeState(episodeid, EpisodeDownloadState.Failed(msg))
                            return DownloadOutcome.Failure(0, msg)
                        }
                    }
                }
                // 普通网络/5xx 失败：自动重试 1 次
                if (retryAttempt < MAX_AUTO_RETRY && e.httpCode !in EXPIRED_URL_HTTP_CODES) {
                    retryAttempt++
                    setEpisodeState(episodeid, EpisodeDownloadState.Downloading(progress = 0, isRetrying = true))
                    continue
                }
                val message = if (e.httpCode in EXPIRED_URL_HTTP_CODES) {
                    "下载链接已过期，请稍后重试"
                } else {
                    e.message.ifBlank { "下载失败，请稍后重试" }
                }
                setEpisodeState(episodeid, EpisodeDownloadState.Failed(message))
                return DownloadOutcome.Failure(e.httpCode ?: 0, message)
            } catch (e: Exception) {
                partFile.delete()
                val msg = e.message ?: "保存离线文件失败"
                setEpisodeState(episodeid, EpisodeDownloadState.Failed(msg))
                return DownloadOutcome.Failure(500, msg)
            }
        }
    }

    /** 删除单集离线音频 */
    fun remove(episodeid: String): Boolean {
        val removed = synchronized(entries) {
            val entry = entries.remove(episodeid) ?: return false
            File(entry.filePath).delete()
            writeIndexUnlocked()
            true
        }
        if (removed) publishSnapshot()
        return removed
    }

    /** 清空全部离线音频缓存 */
    fun clearAll() {
        synchronized(entries) {
            entries.values.forEach { File(it.filePath).delete() }
            entries.clear()
            writeIndexUnlocked()
        }
        publishSnapshot()
    }

    fun setUsageLimitBytes(bytes: Long) {
        usageLimit = bytes.coerceAtLeast(0L)
    }

    /** LRU 驱逐（对齐小程序 download-manager.js：已播按 lastPlayedAt，未播按 savedAt，永不驱逐 keepId） */
    fun evictLru(keepId: String? = null): List<String> {
        val evicted = mutableListOf<String>()
        synchronized(entries) {
            var total = entries.values.sumOf { it.sizeBytes }
            if (total <= usageLimit) return emptyList()
            val candidates = entries.values
                .filter { it.episodeid != keepId }
                .sortedBy { if (it.lastPlayedAtMs > 0L) it.lastPlayedAtMs else it.savedAtMs }
            for (candidate in candidates) {
                if (total <= usageLimit) break
                total -= candidate.sizeBytes
                File(candidate.filePath).delete()
                entries.remove(candidate.episodeid)
                evicted += candidate.episodeid
            }
            if (evicted.isNotEmpty()) writeIndexUnlocked()
        }
        if (evicted.isNotEmpty()) publishSnapshot()
        return evicted
    }

    private fun hasEnoughSpace(requiredBytes: Long): Boolean {
        val usable = runCatching { usableSpaceProvider(audioDir) }.getOrDefault(Long.MAX_VALUE)
        return usable >= requiredBytes.coerceAtLeast(0L) + minDiskBufferBytes
    }

    private fun setEpisodeState(episodeid: String, state: EpisodeDownloadState) {
        _states.update { current -> current + (episodeid to state) }
    }

    private fun loadIndexFromDisk() {
        if (!indexFile.isFile) {
            publishSnapshot()
            return
        }
        val parsed = runCatching {
            json.decodeFromString<Map<String, DownloadedAudioEntry>>(indexFile.readText())
        }.getOrDefault(emptyMap())
        synchronized(entries) {
            entries.clear()
            var dirty = false
            for ((id, entry) in parsed) {
                val file = File(entry.filePath)
                if (file.isFile && file.length() > 0L) {
                    entries[id] = entry.copy(sizeBytes = file.length())
                } else {
                    dirty = true
                }
            }
            if (dirty) writeIndexUnlocked()
        }
        publishSnapshot()
    }

    private fun writeIndexUnlocked() {
        runCatching {
            audioDir.mkdirs()
            indexFile.writeText(json.encodeToString(entries.toMap()))
        }
    }

    private fun publishSnapshot() {
        val snapshot = synchronized(entries) { entries.toMap() }
        var totalBytes = 0L
        val nextStates = _states.value.toMutableMap()
        // 移除已删除条目的 Downloaded 状态，保留仍在 Downloading/Failed 的状态
        val toRemove = nextStates.filter { (id, st) ->
            st is EpisodeDownloadState.Downloaded && id !in snapshot
        }.keys
        toRemove.forEach { nextStates.remove(it) }
        for ((id, entry) in snapshot) {
            totalBytes += entry.sizeBytes
            nextStates[id] = EpisodeDownloadState.Downloaded(entry.filePath, entry.sizeBytes)
        }
        _states.value = nextStates
        _usage.value = CacheUsage(bytes = totalBytes, count = snapshot.size)
    }

    companion object {
        const val DEFAULT_USAGE_LIMIT_BYTES = 180L * 1024L * 1024L
        const val DEFAULT_MIN_DISK_BUFFER_BYTES = 20L * 1024L * 1024L
        const val MAX_AUTO_RETRY = 1
        const val MSG_INSUFFICIENT_SPACE = "设备存储空间不足，请清理后重试"
        private val EXPIRED_URL_HTTP_CODES = setOf(401, 403, 410)

        fun extensionFromUrl(url: String): String {
            val clean = url.substringBefore('?')
            val match = Regex("\\.([A-Za-z0-9]{1,5})$").find(clean)
            return match?.groupValues?.getOrNull(1)?.lowercase() ?: "m4a"
        }

        /** 格式化缓存容量（对齐小程序 pages/mine/index.js formatCacheSize） */
        fun formatCacheSize(bytes: Long, count: Int = if (bytes > 0L) 1 else 0): String {
            if (count <= 0) return "空"
            val b = bytes.coerceAtLeast(0L).toDouble()
            return when {
                b >= 1024.0 * 1024 * 1024 -> "%.1f GB".format(b / (1024.0 * 1024 * 1024))
                b >= 1024.0 * 1024 -> "%.1f MB".format(b / (1024.0 * 1024))
                b >= 1024.0 -> "%.1f KB".format(b / 1024.0)
                else -> "${bytes.coerceAtLeast(0L)} B"
            }
        }
    }
}
