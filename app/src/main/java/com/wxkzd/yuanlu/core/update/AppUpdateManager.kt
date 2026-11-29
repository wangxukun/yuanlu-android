package com.wxkzd.yuanlu.core.update

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

interface UpdatePreferences {
    suspend fun getIgnoredVersionCode(): Int
    suspend fun setIgnoredVersionCode(versionCode: Int)
}

interface UpdateVersionFetcher {
    suspend fun fetchLatest(currentVersionCode: Int): AppVersionRelease?
}

/**
 * 全局应用更新协调器：
 * - 冷启动静默检查（仅首次执行一次，网络异常完全静默不打扰）；
 * - 手动检查（忽略已跳过记录，最新版本或失败均给出明确提示）；
 * - 应用内进度条下载 OSS APK + SHA-256 完整性校验 + 缓存命中复用；
 * - 支持强制更新（不可取消/跳过）与忽略此版本持久化。
 */
class AppUpdateManager(
    private val currentVersionCode: Int,
    private val currentVersionName: String,
    private val updatesDir: File,
    private val versionFetcher: UpdateVersionFetcher,
    private val downloader: ApkBinaryDownloader,
    private val preferences: UpdatePreferences,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val _state = MutableStateFlow(AppUpdateUiState())
    val state: StateFlow<AppUpdateUiState> = _state.asStateFlow()

    private val autoCheckStarted = AtomicBoolean(false)
    private val installTriggerSeq = AtomicLong(1L)
    private var checkJob: Job? = null
    private var downloadJob: Job? = null

    fun checkOnLaunch() {
        if (!autoCheckStarted.compareAndSet(false, true)) return
        checkForUpdate(isManual = false)
    }

    fun checkManually() {
        checkForUpdate(isManual = true)
    }

    fun checkForUpdate(isManual: Boolean) {
        if (_state.value.isChecking) return
        // 下载或安装就绪阶段不打断弹窗，手动检查时直接提示
        val currentDialog = _state.value.dialogState
        if (currentDialog is UpdateDialogState.Downloading || currentDialog is UpdateDialogState.Verifying) {
            return
        }

        checkJob = scope.launch {
            _state.update { it.copy(isChecking = true) }
            try {
                val timeoutMs = if (isManual) 10_000L else 6_000L
                val release = withTimeout(timeoutMs) {
                    versionFetcher.fetchLatest(currentVersionCode)
                }
                val ignoredCode = preferences.getIgnoredVersionCode()
                when (
                    val decision = AppUpdateCore.evaluateUpdate(
                        currentVersionCode = currentVersionCode,
                        release = release,
                        ignoredVersionCode = ignoredCode,
                        isManualCheck = isManual
                    )
                ) {
                    UpdateDecision.NoUpdate -> {
                        _state.update {
                            it.copy(
                                isChecking = false,
                                snackbarMessage = if (isManual) {
                                    "当前已是最新版本 (v$currentVersionName)"
                                } else {
                                    it.snackbarMessage
                                }
                            )
                        }
                    }

                    is UpdateDecision.OptionalUpdate -> {
                        _state.update {
                            it.copy(
                                isChecking = false,
                                dialogState = UpdateDialogState.Available(
                                    release = decision.release,
                                    isForce = false
                                )
                            )
                        }
                    }

                    is UpdateDecision.ForceUpdate -> {
                        _state.update {
                            it.copy(
                                isChecking = false,
                                dialogState = UpdateDialogState.Available(
                                    release = decision.release,
                                    isForce = true
                                )
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                _state.update { it.copy(isChecking = false) }
                throw ce
            } catch (_: Throwable) {
                _state.update {
                    it.copy(
                        isChecking = false,
                        snackbarMessage = if (isManual) {
                            "检查更新失败，请检查网络后重试"
                        } else {
                            it.snackbarMessage
                        }
                    )
                }
            }
        }
    }

    fun startDownload() {
        val current = _state.value.dialogState ?: return
        if (current is UpdateDialogState.Downloading || current is UpdateDialogState.Verifying) return

        val release = current.release
        val isForce = current.isForce

        if (AppUpdateCore.normalizeSha256(release.sha256).isEmpty()) {
            _state.update {
                it.copy(
                    dialogState = UpdateDialogState.Error(
                        release = release,
                        isForce = isForce,
                        message = "服务端缺少安装包 SHA-256 校验信息，已中止安装以保障安全"
                    )
                )
            }
            return
        }

        downloadJob?.cancel()
        downloadJob = scope.launch {
            val targetName = AppUpdateCore.targetApkFileName(
                versionName = release.latestVersionName,
                versionCode = release.latestVersionCode
            )
            val targetFile = File(updatesDir, targetName)
            val partFile = File(updatesDir, "$targetName.part")

            // 缓存命中：本地已下载且 SHA-256 校验通过，直接进入安装
            val cachedValid = withContext(ioDispatcher) {
                AppUpdateCore.verifyApkIntegrity(targetFile, release.sha256)
            }
            if (cachedValid) {
                _state.update {
                    it.copy(
                        dialogState = UpdateDialogState.ReadyToInstall(
                            release = release,
                            isForce = isForce,
                            apkFilePath = targetFile.absolutePath,
                            installTriggerId = installTriggerSeq.incrementAndGet()
                        )
                    )
                }
                return@launch
            }

            _state.update {
                it.copy(
                    dialogState = UpdateDialogState.Downloading(
                        release = release,
                        isForce = isForce,
                        progressPercent = 0,
                        downloadedBytes = 0L,
                        totalBytes = release.fileSizeBytes
                    )
                )
            }

            try {
                withContext(ioDispatcher) {
                    updatesDir.mkdirs()
                    cleanupOldApks(keepFileName = targetName)
                }

                downloader.download(
                    url = release.apkUrl,
                    targetPartFile = partFile,
                    expectedTotalBytes = release.fileSizeBytes
                ) { downloadedBytes, totalBytes, percent ->
                    _state.update { state ->
                        if (state.dialogState is UpdateDialogState.Downloading) {
                            state.copy(
                                dialogState = UpdateDialogState.Downloading(
                                    release = release,
                                    isForce = isForce,
                                    progressPercent = percent,
                                    downloadedBytes = downloadedBytes,
                                    totalBytes = totalBytes
                                )
                            )
                        } else {
                            state
                        }
                    }
                }

                _state.update {
                    it.copy(
                        dialogState = UpdateDialogState.Verifying(
                            release = release,
                            isForce = isForce
                        )
                    )
                }

                val verified = withContext(ioDispatcher) {
                    val ok = AppUpdateCore.verifyApkIntegrity(partFile, release.sha256)
                    if (!ok) {
                        partFile.delete()
                        false
                    } else {
                        if (targetFile.exists()) targetFile.delete()
                        if (!partFile.renameTo(targetFile)) {
                            partFile.copyTo(targetFile, overwrite = true)
                            partFile.delete()
                        }
                        true
                    }
                }

                if (!verified) {
                    _state.update {
                        it.copy(
                            dialogState = UpdateDialogState.Error(
                                release = release,
                                isForce = isForce,
                                message = "安装包 SHA-256 校验未通过，文件可能已损坏，请重试下载"
                            )
                        )
                    }
                    return@launch
                }

                _state.update {
                    it.copy(
                        dialogState = UpdateDialogState.ReadyToInstall(
                            release = release,
                            isForce = isForce,
                            apkFilePath = targetFile.absolutePath,
                            installTriggerId = installTriggerSeq.incrementAndGet()
                        )
                    )
                }
            } catch (ce: CancellationException) {
                withContext(ioDispatcher) { partFile.delete() }
                _state.update { state ->
                    val dialog = state.dialogState
                    if (dialog != null && dialog.isForce) {
                        state.copy(
                            dialogState = UpdateDialogState.Available(
                                release = release,
                                isForce = true
                            )
                        )
                    } else {
                        state.copy(dialogState = null)
                    }
                }
                throw ce
            } catch (e: Throwable) {
                withContext(ioDispatcher) { partFile.delete() }
                _state.update {
                    it.copy(
                        dialogState = UpdateDialogState.Error(
                            release = release,
                            isForce = isForce,
                            message = e.message?.takeIf { msg -> msg.isNotBlank() }
                                ?: "下载安装包失败，请稍后重试"
                        )
                    )
                }
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
    }

    fun ignoreCurrentVersion() {
        val current = _state.value.dialogState ?: return
        if (current.isForce) return
        val versionCode = current.release.latestVersionCode
        scope.launch {
            preferences.setIgnoredVersionCode(versionCode)
        }
        _state.update { it.copy(dialogState = null) }
    }

    fun dismissDialog() {
        val current = _state.value.dialogState ?: return
        if (current.isForce) return
        if (current is UpdateDialogState.Downloading) {
            cancelDownload()
        }
        _state.update { it.copy(dialogState = null) }
    }

    fun consumeSnackbarMessage() {
        _state.update { it.copy(snackbarMessage = null) }
    }

    private fun cleanupOldApks(keepFileName: String) {
        val files = updatesDir.listFiles() ?: return
        for (file in files) {
            if (file.name != keepFileName && file.name != "$keepFileName.part") {
                file.delete()
            }
        }
    }
}
