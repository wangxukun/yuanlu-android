package com.wxkzd.yuanlu.core.media

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.wxkzd.yuanlu.domain.model.Episode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

private val Context.progressDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "playback_progress_prefs"
)

/** 单集本地播放进度快照（对齐小程序 progress-reporter.js 的本地表，用于重启/断网续播） */
@Serializable
data class LocalEpisodeProgress(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isFinished: Boolean = false,
    /** 上次远端 PATCH 失败/断网时置 true：下次起播优先于陈旧远端进度 */
    val pendingRemoteSync: Boolean = false,
    val updatedAtMs: Long = 0L
)

interface ProgressLocalCache {
    suspend fun read(accountKey: String, episodeId: String): LocalEpisodeProgress?
    suspend fun save(accountKey: String, episodeId: String, record: LocalEpisodeProgress)
    suspend fun clear(accountKey: String, episodeId: String)

    object NoOp : ProgressLocalCache {
        override suspend fun read(accountKey: String, episodeId: String): LocalEpisodeProgress? = null
        override suspend fun save(accountKey: String, episodeId: String, record: LocalEpisodeProgress) = Unit
        override suspend fun clear(accountKey: String, episodeId: String) = Unit
    }
}

/**
 * 断点续播与本地进度裁剪规则（纯 Kotlin，供单集/精听/路径/队列切换与单测共用）：
 * - 距开头 <= 30s 或距结尾 <= 15s 或已完播 → 从 0 起播；
 * - 有未同步本地进度（断网产生）或远端无进度时优先读本地缓存，否则优先读远端进度。
 */
object PlaybackResumePolicy {
    const val RESUME_MIN_MS = 30_000L
    const val RESUME_NEAR_END_MS = 15_000L
    const val MAX_LOCAL_ENTRIES = 50
    const val GUEST_ACCOUNT_KEY = "guest"

    fun resolveResumePositionMs(
        episode: Episode,
        local: LocalEpisodeProgress? = null
    ): Long = resolveResumePositionMs(
        remoteProgressSeconds = episode.progressSeconds,
        remoteDurationSeconds = episode.duration,
        remoteIsFinished = episode.isFinished,
        local = local
    )

    fun resolveResumePositionMs(
        remoteProgressSeconds: Int,
        remoteDurationSeconds: Int,
        remoteIsFinished: Boolean,
        local: LocalEpisodeProgress? = null
    ): Long {
        val useLocal = local != null && (local.pendingRemoteSync || remoteProgressSeconds <= 0)
        if (useLocal && local != null) {
            if (local.isFinished) return 0L
            val durationMs = local.durationMs.takeIf { it > 0L }
                ?: (remoteDurationSeconds.coerceAtLeast(0) * 1000L)
            return applyWindow(local.positionMs, durationMs)
        }
        if (remoteIsFinished) return 0L
        val positionMs = remoteProgressSeconds.coerceAtLeast(0) * 1000L
        val durationMs = remoteDurationSeconds.coerceAtLeast(0) * 1000L
        return applyWindow(positionMs, durationMs)
    }

    private fun applyWindow(positionMs: Long, durationMs: Long): Long {
        if (positionMs <= RESUME_MIN_MS) return 0L
        if (durationMs > 0L && positionMs >= durationMs - RESUME_NEAR_END_MS) return 0L
        return positionMs
    }

    /** 按 updatedAtMs 保留最近 [maxEntries] 条，超上限按 LRU 淘汰最旧记录 */
    fun trimLru(
        entries: Map<String, LocalEpisodeProgress>,
        maxEntries: Int = MAX_LOCAL_ENTRIES
    ): Map<String, LocalEpisodeProgress> {
        if (entries.size <= maxEntries) return entries
        return entries.entries
            .sortedByDescending { it.value.updatedAtMs }
            .take(maxEntries)
            .associate { it.key to it.value }
    }

    /** 从 JWT 提取 userid 作为账号隔离键；非标准 token 回退稳定前缀，游客归 "guest" */
    fun accountKeyFromToken(token: String?): String {
        val trimmed = token?.trim().orEmpty()
        if (trimmed.isEmpty()) return GUEST_ACCOUNT_KEY
        val payload = trimmed.split(".").getOrNull(1)
        if (!payload.isNullOrBlank()) {
            runCatching {
                val decoded = String(Base64.getUrlDecoder().decode(payload), Charsets.UTF_8)
                val element = Json.parseToJsonElement(decoded).jsonObject["userid"]
                val userid = (element as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content
                if (!userid.isNullOrBlank()) return "u:$userid"
            }
        }
        return "t:${trimmed.hashCode()}"
    }
}

@Singleton
class LocalProgressStore @Inject constructor(
    @ApplicationContext private val context: Context
) : ProgressLocalCache {

    private val json = Json { ignoreUnknownKeys = true }

    private fun keyFor(accountKey: String) = stringPreferencesKey("progress_map_$accountKey")

    override suspend fun read(accountKey: String, episodeId: String): LocalEpisodeProgress? {
        if (episodeId.isBlank()) return null
        val raw = context.progressDataStore.data.first()[keyFor(accountKey)] ?: return null
        val map = decodeMap(raw)
        return map[episodeId]
    }

    override suspend fun save(accountKey: String, episodeId: String, record: LocalEpisodeProgress) {
        if (episodeId.isBlank()) return
        context.progressDataStore.edit { prefs ->
            val key = keyFor(accountKey)
            val current = decodeMap(prefs[key]).toMutableMap()
            current[episodeId] = record
            val trimmed = PlaybackResumePolicy.trimLru(current)
            prefs[key] = json.encodeToString(trimmed)
        }
    }

    override suspend fun clear(accountKey: String, episodeId: String) {
        if (episodeId.isBlank()) return
        context.progressDataStore.edit { prefs ->
            val key = keyFor(accountKey)
            val current = decodeMap(prefs[key]).toMutableMap()
            if (current.remove(episodeId) != null) {
                prefs[key] = json.encodeToString(current)
            }
        }
    }

    private fun decodeMap(raw: String?): Map<String, LocalEpisodeProgress> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            json.decodeFromString<Map<String, LocalEpisodeProgress>>(raw)
        }.getOrDefault(emptyMap())
    }
}
