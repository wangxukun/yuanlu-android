package com.wxkzd.yuanlu.core.update

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class AppUpdateTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class FakePreferences(var ignored: Int = 0) : UpdatePreferences {
        override suspend fun getIgnoredVersionCode(): Int = ignored
        override suspend fun setIgnoredVersionCode(versionCode: Int) {
            ignored = versionCode
        }
    }

    private fun sampleRelease(
        versionCode: Int = 2,
        versionName: String = "1.1.0",
        minSupported: Int = 1,
        force: Boolean = false,
        sha256: String = ""
    ) = AppVersionRelease(
        latestVersionCode = versionCode,
        latestVersionName = versionName,
        minSupportedVersionCode = minSupported,
        forceUpdate = force,
        releaseNotes = "1. 新增应用内检查更新",
        apkUrl = "https://bucket.oss-cn-hangzhou.aliyuncs.com/yuanlu/releases/android/yuanlu-v1.1.0-release.apk?Signature=abc",
        sha256 = sha256,
        fileSizeBytes = 1024L
    )

    @Test
    fun evaluateUpdate_handlesVersionForceAndIgnoreRules() {
        val rel = sampleRelease(versionCode = 2)

        assertEquals(
            UpdateDecision.NoUpdate,
            AppUpdateCore.evaluateUpdate(2, rel, ignoredVersionCode = 0, isManualCheck = false)
        )
        assertEquals(
            UpdateDecision.NoUpdate,
            AppUpdateCore.evaluateUpdate(3, rel, ignoredVersionCode = 0, isManualCheck = true)
        )
        assertTrue(
            AppUpdateCore.evaluateUpdate(1, rel, ignoredVersionCode = 0, isManualCheck = false)
                is UpdateDecision.OptionalUpdate
        )
        // 自动检查尊重忽略记录
        assertEquals(
            UpdateDecision.NoUpdate,
            AppUpdateCore.evaluateUpdate(1, rel, ignoredVersionCode = 2, isManualCheck = false)
        )
        // 手动检查无视忽略记录
        assertTrue(
            AppUpdateCore.evaluateUpdate(1, rel, ignoredVersionCode = 2, isManualCheck = true)
                is UpdateDecision.OptionalUpdate
        )
        // 更高版本自动突破旧忽略记录
        assertTrue(
            AppUpdateCore.evaluateUpdate(1, sampleRelease(versionCode = 3), ignoredVersionCode = 2, isManualCheck = false)
                is UpdateDecision.OptionalUpdate
        )
        // forceUpdate=true 无视忽略记录
        assertTrue(
            AppUpdateCore.evaluateUpdate(1, sampleRelease(versionCode = 2, force = true), ignoredVersionCode = 2, isManualCheck = false)
                is UpdateDecision.ForceUpdate
        )
        // currentVersionCode < minSupportedVersionCode 触发强制更新
        assertTrue(
            AppUpdateCore.evaluateUpdate(1, sampleRelease(versionCode = 3, minSupported = 2, force = false), ignoredVersionCode = 3, isManualCheck = false)
                is UpdateDecision.ForceUpdate
        )
    }

    @Test
    fun verifyApkIntegrity_validatesSha256Strictly() {
        val file = tempFolder.newFile("sample.apk")
        file.writeBytes("yuanlu-apk-binary-payload".toByteArray())
        val expectedSha = AppUpdateCore.sha256Hex(file)

        assertTrue(AppUpdateCore.verifyApkIntegrity(file, expectedSha))
        assertTrue(AppUpdateCore.verifyApkIntegrity(file, expectedSha.uppercase()))
        assertFalse(AppUpdateCore.verifyApkIntegrity(file, "0".repeat(64)))
        assertFalse(AppUpdateCore.verifyApkIntegrity(file, ""))
        assertFalse(AppUpdateCore.verifyApkIntegrity(file, "invalid-hash"))
    }

    @Test
    fun manager_silentLaunchErrorDoesNotShowSnackbar_manualShowsFeedback() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val scope = TestScope(dispatcher)
        var fetchCalls = 0
        val manager = AppUpdateManager(
            currentVersionCode = 1,
            currentVersionName = "1.0",
            updatesDir = tempFolder.newFolder("updates"),
            versionFetcher = object : UpdateVersionFetcher {
                override suspend fun fetchLatest(currentVersionCode: Int): AppVersionRelease? {
                    fetchCalls++
                    throw RuntimeException("timeout")
                }
            },
            downloader = ApkBinaryDownloader { _, _, _, _ -> 0L },
            preferences = FakePreferences(),
            scope = scope,
            ioDispatcher = dispatcher
        )

        manager.checkOnLaunch()
        manager.checkOnLaunch() // deduplicated
        scope.advanceUntilIdle()

        assertEquals(1, fetchCalls)
        assertNull(manager.state.value.dialogState)
        assertNull(manager.state.value.snackbarMessage)

        manager.checkManually()
        scope.advanceUntilIdle()
        assertEquals(2, fetchCalls)
        assertTrue(manager.state.value.snackbarMessage?.contains("失败") == true)
    }

    @Test
    fun manager_downloadVerifiesSha256AndSupportsCacheHit() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val scope = TestScope(dispatcher)
        val updatesDir = tempFolder.newFolder("updates-dl")
        val payload = "signed-yuanlu-release-v1.1.0-bytes".toByteArray()
        val tempRef = tempFolder.newFile("ref.apk").apply { writeBytes(payload) }
        val expectedSha = AppUpdateCore.sha256Hex(tempRef)

        var downloadCalls = 0
        val manager = AppUpdateManager(
            currentVersionCode = 1,
            currentVersionName = "1.0",
            updatesDir = updatesDir,
            versionFetcher = object : UpdateVersionFetcher {
                override suspend fun fetchLatest(currentVersionCode: Int): AppVersionRelease {
                    return sampleRelease(versionCode = 2, versionName = "1.1.0", sha256 = expectedSha)
                }
            },
            downloader = ApkBinaryDownloader { _, partFile, _, onProgress ->
                downloadCalls++
                partFile.parentFile?.mkdirs()
                partFile.writeBytes(payload)
                onProgress(payload.size.toLong(), payload.size.toLong(), 100)
                payload.size.toLong()
            },
            preferences = FakePreferences(),
            scope = scope,
            ioDispatcher = dispatcher
        )

        manager.checkManually()
        scope.advanceUntilIdle()
        assertTrue(manager.state.value.dialogState is UpdateDialogState.Available)

        manager.startDownload()
        scope.advanceUntilIdle()
        val ready = manager.state.value.dialogState as UpdateDialogState.ReadyToInstall
        assertEquals(1, downloadCalls)
        assertTrue(File(ready.apkFilePath).exists())

        // 关闭后再手动检查并点击更新：命中已校验的本地缓存，不再重复下载
        manager.dismissDialog()
        manager.checkManually()
        scope.advanceUntilIdle()
        manager.startDownload()
        scope.advanceUntilIdle()

        assertTrue(manager.state.value.dialogState is UpdateDialogState.ReadyToInstall)
        assertEquals(1, downloadCalls)
    }

    @Test
    fun manager_corruptedDownloadFailsSha256AndCleansPartFile() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val scope = TestScope(dispatcher)
        val updatesDir = tempFolder.newFolder("updates-bad")
        val wrongSha = "f".repeat(64)

        val manager = AppUpdateManager(
            currentVersionCode = 1,
            currentVersionName = "1.0",
            updatesDir = updatesDir,
            versionFetcher = object : UpdateVersionFetcher {
                override suspend fun fetchLatest(currentVersionCode: Int): AppVersionRelease {
                    return sampleRelease(versionCode = 2, versionName = "1.1.0", sha256 = wrongSha)
                }
            },
            downloader = ApkBinaryDownloader { _, partFile, _, onProgress ->
                partFile.parentFile?.mkdirs()
                partFile.writeBytes("tampered-bytes".toByteArray())
                onProgress(14L, 14L, 100)
                14L
            },
            preferences = FakePreferences(),
            scope = scope,
            ioDispatcher = dispatcher
        )

        manager.checkManually()
        scope.advanceUntilIdle()
        manager.startDownload()
        scope.advanceUntilIdle()

        val errorState = manager.state.value.dialogState as UpdateDialogState.Error
        assertTrue(errorState.message.contains("SHA-256"))
        assertTrue(updatesDir.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun manager_forceUpdateCannotBeIgnoredOrDismissed() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val scope = TestScope(dispatcher)
        val prefs = FakePreferences()

        val manager = AppUpdateManager(
            currentVersionCode = 1,
            currentVersionName = "1.0",
            updatesDir = tempFolder.newFolder("updates-force"),
            versionFetcher = object : UpdateVersionFetcher {
                override suspend fun fetchLatest(currentVersionCode: Int): AppVersionRelease {
                    return sampleRelease(versionCode = 2, force = true, sha256 = "a".repeat(64))
                }
            },
            downloader = ApkBinaryDownloader { _, _, _, _ -> 0L },
            preferences = prefs,
            scope = scope,
            ioDispatcher = dispatcher
        )

        manager.checkOnLaunch()
        scope.advanceUntilIdle()
        assertTrue(manager.state.value.dialogState?.isForce == true)

        manager.ignoreCurrentVersion()
        manager.dismissDialog()
        scope.advanceUntilIdle()

        assertEquals(0, prefs.ignored)
        assertTrue(manager.state.value.dialogState is UpdateDialogState.Available)
    }

    @Test
    fun toFriendlyDownloadError_hidesLowLevelSslPointersAndMapsChineseMessages() {
        val sslMsg = AppUpdateCore.toFriendlyDownloadError(
            javax.net.ssl.SSLHandshakeException(
                "SSL handshake aborted: ssl=0x76c4b70c88: I/O error during system call, Connection reset by peer"
            )
        )
        assertFalse(sslMsg.contains("ssl=0x"))
        assertTrue(sslMsg.contains("安全连接"))

        val httpMsg = AppUpdateCore.toFriendlyDownloadError(ApkDownloadHttpException(502))
        assertTrue(httpMsg.contains("HTTP 502"))

        val timeoutMsg = AppUpdateCore.toFriendlyDownloadError(java.net.SocketTimeoutException("read timed out"))
        assertTrue(timeoutMsg.contains("超时"))
    }
}
