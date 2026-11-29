package com.wxkzd.yuanlu.core.update

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

fun interface ApkBinaryDownloader {
    suspend fun download(
        url: String,
        targetPartFile: File,
        expectedTotalBytes: Long,
        onProgress: (downloadedBytes: Long, totalBytes: Long, percent: Int) -> Unit
    ): Long
}

/**
 * 纯净 OkHttp APK 下载器：
 * 不附带 AuthInterceptor / Authorization 头，严格遵守跨域阿里云 OSS 签名地址不透传用户凭证规范。
 */
class OkHttpApkBinaryDownloader(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.MINUTES)
        .writeTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) : ApkBinaryDownloader {

    override suspend fun download(
        url: String,
        targetPartFile: File,
        expectedTotalBytes: Long,
        onProgress: (downloadedBytes: Long, totalBytes: Long, percent: Int) -> Unit
    ): Long = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).get().build()
        val call = client.newCall(request)
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("安装包下载失败（HTTP ${response.code}）")
                }
                val body = response.body ?: throw IOException("安装包响应为空")
                val headerLength = body.contentLength()
                val totalBytes = when {
                    headerLength > 0L -> headerLength
                    expectedTotalBytes > 0L -> expectedTotalBytes
                    else -> 0L
                }

                targetPartFile.parentFile?.mkdirs()
                if (targetPartFile.exists()) targetPartFile.delete()

                var downloaded = 0L
                var lastPct = -1
                var lastReportMs = 0L

                body.byteStream().use { input ->
                    FileOutputStream(targetPartFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read

                            val pct = if (totalBytes > 0L) {
                                ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            } else {
                                0
                            }
                            val now = System.currentTimeMillis()
                            if (pct != lastPct || now - lastReportMs >= 150L) {
                                lastPct = pct
                                lastReportMs = now
                                onProgress(downloaded, totalBytes, pct)
                            }
                        }
                        output.flush()
                    }
                }
                onProgress(downloaded, totalBytes.coerceAtLeast(downloaded), 100)
                downloaded
            }
        } catch (ce: CancellationException) {
            call.cancel()
            targetPartFile.delete()
            throw ce
        } catch (e: Throwable) {
            targetPartFile.delete()
            throw e
        }
    }
}
