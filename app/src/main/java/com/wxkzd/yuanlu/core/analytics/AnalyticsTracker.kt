package com.wxkzd.yuanlu.core.analytics

import com.wxkzd.yuanlu.domain.repository.AuthRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Android 端访问统计与转化事件上报器：
 * - 页面访问：POST /api/track-visit（platform="android"，服务端落库 android/ 前缀，5 秒同路径防重）；
 * - 转化事件：POST /api/track（白名单事件，fire-and-forget 204，不弹错不触发登出）。
 */
@Singleton
class AnalyticsTracker @Inject constructor(
    private val authRepository: AuthRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var lastPath: String? = null

    @Volatile
    private var lastReportedAtMs: Long = 0L

    /** 页面访问上报（5 秒同路径去重，最长 240 字符） */
    fun trackVisit(rawPath: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val normalized = normalizePath(rawPath) ?: return false
        if (normalized == lastPath && (nowMs - lastReportedAtMs) < DEDUP_WINDOW_MS) {
            return false
        }
        lastPath = normalized
        lastReportedAtMs = nowMs
        scope.launch {
            authRepository.trackVisit(normalized)
        }
        return true
    }

    /** 转化事件上报（仅白名单事件放行） */
    fun trackConversion(
        eventType: String,
        source: String = "unknown",
        metadata: Map<String, String>? = null
    ): Boolean {
        if (eventType !in CONVERSION_EVENT_TYPES) return false
        val safeSource = source.trim().ifEmpty { "unknown" }.take(100)
        scope.launch {
            authRepository.trackConversion(eventType, safeSource, metadata)
        }
        return true
    }

    companion object {
        const val DEDUP_WINDOW_MS = 5_000L
        const val MAX_PATH_LENGTH = 240

        val CONVERSION_EVENT_TYPES = setOf(
            "PREMIUM_MODAL_OPEN",
            "QUOTA_BLOCKED",
            "TRIAL_REACHED",
            "SUBSCRIPTION_RECOVERED",
            "TRANSCRIPT_PDF_DOWNLOAD",
            "SUBSCRIBE_PAGE_VIEW",
            "ORDER_CREATE",
            "PAY_SUCCESS"
        )

        fun normalizePath(raw: String): String? {
            val cleaned = raw.trim().trimStart('/')
            if (cleaned.isEmpty()) return null
            return cleaned.take(MAX_PATH_LENGTH)
        }
    }
}
