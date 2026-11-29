package com.wxkzd.yuanlu.ui.components

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wxkzd.yuanlu.core.update.ApkInstaller
import com.wxkzd.yuanlu.core.update.AppUpdateCore
import com.wxkzd.yuanlu.core.update.UpdateDialogState
import java.io.File

/**
 * 全局应用更新弹窗：
 * - 支持普通更新（立即更新 / 稍后再说 / 忽略此版本）与强制更新（不可关闭、无忽略按钮）；
 * - 实时展示应用内下载进度、SHA-256 校验状态；
 * - Android 8.0+ 自动检测并引导开启“安装未知应用”权限，返回后直接拉起系统安装器。
 */
@Composable
fun AppUpdateDialog(
    state: UpdateDialogState,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onIgnoreVersion: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val release = state.release
    val isForce = state.isForce
    var needsInstallPermission by remember(state) { mutableStateOf(false) }

    fun triggerInstall(apkPath: String) {
        if (!ApkInstaller.canInstallPackages(context)) {
            needsInstallPermission = true
            return
        }
        needsInstallPermission = false
        ApkInstaller.launchSystemInstaller(context, File(apkPath)).onFailure { err ->
            Toast.makeText(
                context,
                err.message ?: "无法拉起系统安装器",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val unknownSourcesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        val ready = state as? UpdateDialogState.ReadyToInstall ?: return@rememberLauncherForActivityResult
        if (ApkInstaller.canInstallPackages(context)) {
            needsInstallPermission = false
            triggerInstall(ready.apkFilePath)
        } else {
            needsInstallPermission = true
            Toast.makeText(context, "未授予安装权限，无法自动安装", Toast.LENGTH_SHORT).show()
        }
    }

    // 校验通过进入 ReadyToInstall 时自动尝试拉起系统安装器
    if (state is UpdateDialogState.ReadyToInstall) {
        LaunchedEffect(state.installTriggerId) {
            triggerInstall(state.apkFilePath)
        }
    }

    val canDismissByGesture = !isForce &&
        state !is UpdateDialogState.Downloading &&
        state !is UpdateDialogState.Verifying

    Dialog(
        onDismissRequest = { if (canDismissByGesture) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isForce,
            dismissOnClickOutside = canDismissByGesture,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // 顶部图标徽章
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (state is UpdateDialogState.ReadyToInstall) {
                            Icons.Filled.VerifiedUser
                        } else {
                            Icons.Filled.SystemUpdate
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = if (isForce) "重要版本更新" else "发现新版本",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(8.dp))

                // 版本号与体积标签
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "v${release.latestVersionName}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .background(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                                RoundedCornerShape(999.dp)
                            )
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                    if (release.fileSizeBytes > 0L) {
                        Text(
                            text = AppUpdateCore.formatBytes(release.fileSizeBytes),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // 更新日志容器
                val notes = release.releaseNotes.ifBlank { "优化产品体验，修复已知问题。" }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp, max = 160.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            RoundedCornerShape(14.dp)
                        )
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = notes,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                        lineHeight = 22.sp
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                // 状态驱动底部操作区
                when (state) {
                    is UpdateDialogState.Available -> {
                        Button(
                            onClick = onStartDownload,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(
                                text = "立即更新",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (isForce) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "当前版本过旧，请更新后继续使用",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center
                            )
                        } else {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(onClick = onIgnoreVersion) {
                                    Text(
                                        text = "忽略此版本",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(onClick = onDismiss) {
                                    Text(
                                        text = "稍后再说",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    is UpdateDialogState.Downloading -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (state.totalBytes > 0L) {
                                LinearProgressIndicator(
                                    progress = { (state.progressPercent / 100f).coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            val sizeDetail = if (state.totalBytes > 0L) {
                                "${AppUpdateCore.formatBytes(state.downloadedBytes)} / ${AppUpdateCore.formatBytes(state.totalBytes)}"
                            } else {
                                AppUpdateCore.formatBytes(state.downloadedBytes)
                            }
                            Text(
                                text = "正在下载安装包 ${state.progressPercent}% · $sizeDetail",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!isForce) {
                                Spacer(modifier = Modifier.height(10.dp))
                                TextButton(onClick = onCancelDownload) {
                                    Text(
                                        text = "取消下载",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    is UpdateDialogState.Verifying -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(999.dp))
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "正在进行 SHA-256 完整性校验…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    is UpdateDialogState.ReadyToInstall -> {
                        if (needsInstallPermission) {
                            Text(
                                text = "校验通过！请在系统设置中允许「远路」安装未知应用，返回后将自动继续安装。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    unknownSourcesLauncher.launch(
                                        ApkInstaller.createUnknownSourcesSettingsIntent(context)
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("前往授权并安装", fontWeight = FontWeight.SemiBold)
                            }
                        } else {
                            Text(
                                text = "安装包已通过 SHA-256 校验，可立即安装。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = { triggerInstall(state.apkFilePath) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("立即安装", fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (!isForce) {
                            Spacer(modifier = Modifier.height(6.dp))
                            TextButton(onClick = onDismiss) {
                                Text(
                                    text = "稍后安装",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    is UpdateDialogState.Error -> {
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (!isForce) {
                                OutlinedButton(
                                    onClick = onDismiss,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text("关闭")
                                }
                            }
                            Button(
                                onClick = onStartDownload,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors()
                            ) {
                                Text("重新下载", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}
