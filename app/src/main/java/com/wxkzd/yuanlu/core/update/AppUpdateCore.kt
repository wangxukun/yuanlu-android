package com.wxkzd.yuanlu.core.update

import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.MessageDigest
import java.util.Locale
import javax.net.ssl.SSLException

class ApkDownloadHttpException(
    val httpCode: Int,
    override val message: String = "安装包下载失败（HTTP $httpCode）"
) : IOException(message)

data class AppVersionRelease(
    val latestVersionCode: Int,
    val latestVersionName: String,
    val minSupportedVersionCode: Int = 1,
    val forceUpdate: Boolean = false,
    val releaseNotes: String = "",
    val apkUrl: String,
    val sha256: String = "",
    val fileSizeBytes: Long = 0L,
    val publishedAt: String? = null
)

sealed interface UpdateDecision {
    data object NoUpdate : UpdateDecision
    data class OptionalUpdate(val release: AppVersionRelease) : UpdateDecision
    data class ForceUpdate(val release: AppVersionRelease) : UpdateDecision
}

sealed interface UpdateDialogState {
    val release: AppVersionRelease
    val isForce: Boolean

    data class Available(
        override val release: AppVersionRelease,
        override val isForce: Boolean
    ) : UpdateDialogState

    data class Downloading(
        override val release: AppVersionRelease,
        override val isForce: Boolean,
        val progressPercent: Int = 0,
        val downloadedBytes: Long = 0L,
        val totalBytes: Long = 0L
    ) : UpdateDialogState

    data class Verifying(
        override val release: AppVersionRelease,
        override val isForce: Boolean
    ) : UpdateDialogState

    data class ReadyToInstall(
        override val release: AppVersionRelease,
        override val isForce: Boolean,
        val apkFilePath: String,
        val installTriggerId: Long = 0L
    ) : UpdateDialogState

    data class Error(
        override val release: AppVersionRelease,
        override val isForce: Boolean,
        val message: String
    ) : UpdateDialogState
}

data class AppUpdateUiState(
    val isChecking: Boolean = false,
    val dialogState: UpdateDialogState? = null,
    val snackbarMessage: String? = null
)

object AppUpdateCore {
    private val SHA256_REGEX = Regex("^[0-9a-f]{64}$")

    /**
     * 版本比对纯逻辑：
     * - 严格按整数 versionCode 比较；
     * - forceUpdate=true 或 currentVersionCode < minSupportedVersionCode 时为强制更新（无视忽略记录）；
     * - 冷启动静默检查遵守 ignoredVersionCode，手动检查无视忽略记录。
     */
    fun evaluateUpdate(
        currentVersionCode: Int,
        release: AppVersionRelease?,
        ignoredVersionCode: Int,
        isManualCheck: Boolean
    ): UpdateDecision {
        if (release == null) return UpdateDecision.NoUpdate
        if (release.latestVersionCode <= currentVersionCode) return UpdateDecision.NoUpdate
        if (release.apkUrl.isBlank()) return UpdateDecision.NoUpdate

        val isForce = release.forceUpdate || currentVersionCode < release.minSupportedVersionCode
        if (isForce) {
            return UpdateDecision.ForceUpdate(release)
        }
        if (!isManualCheck && ignoredVersionCode >= release.latestVersionCode) {
            return UpdateDecision.NoUpdate
        }
        return UpdateDecision.OptionalUpdate(release)
    }

    fun normalizeSha256(raw: String?): String {
        val candidate = raw?.trim()?.lowercase(Locale.US).orEmpty()
        return if (SHA256_REGEX.matches(candidate)) candidate else ""
    }

    fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString(separator = "") { b ->
            String.format(Locale.US, "%02x", b.toInt() and 0xFF)
        }
    }

    /**
     * 校验安装包完整性：
     * 要求服务端提供合法的 64 位十六进制 SHA-256 且与本地文件完全一致。
     */
    fun verifyApkIntegrity(file: File, expectedSha256: String?): Boolean {
        if (!file.exists() || !file.isFile || file.length() <= 0L) return false
        val expected = normalizeSha256(expectedSha256)
        if (expected.isEmpty()) return false
        return runCatching { sha256Hex(file) == expected }.getOrDefault(false)
    }

    fun targetApkFileName(versionName: String, versionCode: Int): String {
        val safeName = versionName.trim()
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .ifEmpty { versionCode.toString() }
        return "yuanlu-v${safeName}-${versionCode}.apk"
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = 1024.0
        val mb = kb * 1024.0
        return when {
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    /**
     * 将底层网络/TLS/HTTP 异常映射为简洁的中文用户提示，避免向界面暴露英文堆栈或内存地址。
     */
    fun toFriendlyDownloadError(error: Throwable): String {
        return when (error) {
            is ApkDownloadHttpException ->
                "安装包下载失败（HTTP ${error.httpCode}），请稍后重试"
            is UnknownHostException ->
                "网络连接不可用，请检查网络设置后重试"
            is SocketTimeoutException ->
                "下载超时，请检查网络后重试"
            is SSLException ->
                "安全连接被中断，请稍后重试或切换网络"
            is ConnectException, is SocketException ->
                "网络连接中断，请重试下载"
            is IOException ->
                "下载安装包失败，请检查网络后重试"
            else ->
                "下载安装包失败，请稍后重试"
        }
    }
}
