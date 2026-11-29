package com.wxkzd.yuanlu.feature.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import coil3.compose.AsyncImage
import com.wxkzd.yuanlu.core.media.EpisodeDownloadManager
import com.wxkzd.yuanlu.domain.model.UserProfile
import com.wxkzd.yuanlu.theme.ThemeMode
import com.wxkzd.yuanlu.ui.components.ShimmerBox
import kotlinx.coroutines.launch

/**
 * 「我的」页，对齐 Web /auth/mine：用户卡（头像/昵称/角色badge/email）+
 * 「学习与记录」「账户与系统设置」两组菜单 + 退出登录；未登录显示引导卡。
 */
@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel,
    isLoggedIn: Boolean,
    onLogin: () -> Unit,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    // 个人中心 VM（Activity 作用域）：编辑资料保存后借 profileRevision 刷新本页用户卡
    userProfileViewModel: UserProfileViewModel,
    onOpenPersonalCenter: () -> Unit,
    onOpenFavorites: () -> Unit = {},
    onOpenListeningHistory: () -> Unit = {},
    onOpenLearningPaths: () -> Unit = {},
    onOpenOfficialAccount: () -> Unit = {},
    onOpenSubscription: () -> Unit = {},
    onOpenNotifications: () -> Unit = {},
    unreadNotificationCount: Int = 0
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val userCenterState by userProfileViewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showThemeDialog by remember { mutableStateOf(false) }
    var showClearCacheDialog by remember { mutableStateOf(false) }

    fun comingSoon(label: String) {
        scope.launch { snackbarHostState.showSnackbar("$label 即将上线") }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshSubscription()
        viewModel.refreshStats()
    }

    // 个人中心保存资料后（revision 自增）刷新本页用户卡（对齐 Web updateSession 后 fetchProfile）
    LaunchedEffect(userCenterState.profileRevision) {
        if (userCenterState.profileRevision > 0 && isLoggedIn) viewModel.load()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = { if (isLoggedIn) viewModel.refresh() },
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Spacer(modifier = Modifier.height(8.dp))

                // ---- 头部用户卡 ----
                if (!isLoggedIn) {
                    GuestCard(onClick = onLogin)
                } else {
                    UserCard(
                        uiState = uiState,
                        onClick = onOpenPersonalCenter,
                        onRetry = viewModel::retry
                    )
                    MineStatsDashboard(stats = uiState.stats)
                }

                // ---- 学习与记录（仅登录） ----
                if (isLoggedIn) {
                    MenuCard(title = "学习与记录") {
                        MenuRow("学习路径", Icons.Filled.School, MaterialTheme.colorScheme.primary) { onOpenLearningPaths() }
                        MenuRow("收听历史", Icons.Filled.History, MaterialTheme.colorScheme.secondary) { onOpenListeningHistory() }
                        MenuRow("我的收藏", Icons.Filled.Bookmark, Color(0xFFB96F0F)) { onOpenFavorites() }
                    }
                }

                // ---- 账户与系统设置 ----
                MenuCard(title = "账户与系统设置") {
                    if (isLoggedIn) {
                        MenuRow("我的订阅", Icons.Filled.CreditCard, MaterialTheme.colorScheme.secondary) { onOpenSubscription() }
                        if (uiState.subscription?.role == "ADMIN") {
                            MenuRow("控制台", Icons.Filled.Computer, MaterialTheme.colorScheme.error) { comingSoon("控制台") }
                        }
                    }
                    MenuRow(
                        "外观设置",
                        Icons.Filled.Contrast,
                        MaterialTheme.colorScheme.tertiary,
                        trailing = {
                            Text(
                                text = when (themeMode) {
                                    ThemeMode.SYSTEM -> "跟随系统"
                                    ThemeMode.LIGHT -> "浅色"
                                    ThemeMode.DARK -> "深色"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    ) { showThemeDialog = true }
                    if (isLoggedIn) {
                        val unreadBadge = com.wxkzd.yuanlu.feature.notifications.NotificationCore
                            .formatUnreadBadge(unreadNotificationCount)
                        MenuRow(
                            label = "消息通知",
                            icon = Icons.Filled.Notifications,
                            iconTint = MaterialTheme.colorScheme.primary,
                            trailing = if (unreadBadge != null) {
                                {
                                    Text(
                                        text = unreadBadge,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.error)
                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            } else null
                        ) { onOpenNotifications() }
                    }
                    val cacheUsage = uiState.offlineCacheUsage
                    val cacheLabel = EpisodeDownloadManager.formatCacheSize(cacheUsage.bytes, cacheUsage.count)
                    MenuRow(
                        label = "离线缓存",
                        icon = Icons.Filled.Download,
                        iconTint = MaterialTheme.colorScheme.primary,
                        trailing = {
                            Text(
                                text = cacheLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    ) {
                        if (cacheUsage.count <= 0) {
                            scope.launch { snackbarHostState.showSnackbar("暂无离线缓存") }
                        } else {
                            showClearCacheDialog = true
                        }
                    }
                    MenuRow("关注公众号", Icons.Filled.Campaign, MaterialTheme.colorScheme.primary) { onOpenOfficialAccount() }
                }

                // ---- 退出登录（仅登录） ----
                if (isLoggedIn) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "退出登录",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier
                                .clickable { viewModel.logout() }
                                .padding(vertical = 16.dp)
                        )
                    }
                }
                IcpFilingFooter()
                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    if (showThemeDialog) {
        ThemeModeDialog(
            current = themeMode,
            onSelect = {
                onThemeModeChange(it)
                showThemeDialog = false
            },
            onDismiss = { showThemeDialog = false }
        )
    }

    if (showClearCacheDialog) {
        val usage = uiState.offlineCacheUsage
        val sizeText = EpisodeDownloadManager.formatCacheSize(usage.bytes, usage.count)
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showClearCacheDialog = false },
            title = { Text("清空离线缓存") },
            text = { Text("将删除 ${usage.count} 集离线音频（约 $sizeText），删除后可重新下载。") },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        viewModel.clearOfflineCache()
                        showClearCacheDialog = false
                        scope.launch { snackbarHostState.showSnackbar("已清空离线缓存") }
                    }
                ) {
                    Text("清空", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { showClearCacheDialog = false }) {
                    Text("取消")
                }
            }
        )
    }
}

// ---------- 私有组件 ----------

@Composable
private fun GuestCard(onClick: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(36.dp)
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column {
                Text(
                    text = "未登录",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "点击登录或注册，开启学习之旅",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
            )
        }
    }
}

@Composable
private fun UserCard(
    uiState: ProfileUiState,
    onClick: () -> Unit,
    onRetry: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when {
                uiState.isLoading -> ShimmerBox(
                    modifier = Modifier.size(64.dp),
                    cornerRadius = 32.dp
                )
                else -> {
                    val avatarUrl = uiState.profile?.avatarUrl
                    if (!avatarUrl.isNullOrBlank() && avatarUrl.startsWith("http")) {
                        AsyncImage(
                            model = avatarUrl,
                            contentDescription = "avatar",
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                        )
                    } else {
                        // 无头像占位：浅灰底 + 人形剪影（Web UserCircleIcon 于 base-200 之上）
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .background(
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AccountCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.size(44.dp)
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                when {
                    uiState.isLoading -> UserCardTextShimmer()
                    uiState.profile != null -> {
                        val profile = uiState.profile
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = profile.displayName(),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            uiState.subscription?.let { RoleBadge(it.role) }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        profile.email?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    uiState.error != null -> {
                        Text(
                            text = uiState.error,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = "点击重试",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .clickable { onRetry() }
                        )
                    }
                    // 初次组合、load() 尚未把 isLoading 置真的一帧：按加载中展示，避免错误态闪现
                    else -> UserCardTextShimmer()
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
            )
        }
    }
}

private fun UserProfile.displayName(): String {
    return nickname?.takeIf { it.isNotBlank() }
        ?: email?.substringBefore("@")
        ?: "User"
}

/** 用户卡文字区骨架（昵称行 + 邮箱行） */
@Composable
private fun UserCardTextShimmer() {
    ShimmerBox(modifier = Modifier.fillMaxWidth(0.5f).height(18.dp))
    Spacer(modifier = Modifier.height(8.dp))
    ShimmerBox(modifier = Modifier.fillMaxWidth(0.35f).height(13.dp))
}

/** 角色 badge：管理员=远青 / 高级会员=曙光橙 / 普通用户=灰（对齐 Web） */
@Composable
private fun RoleBadge(role: String?) {
    val (label, color) = when (role) {
        "ADMIN" -> "管理员" to MaterialTheme.colorScheme.primary
        "PREMIUM" -> "高级会员" to Color(0xFFB96F0F)
        else -> "普通用户" to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        modifier = Modifier
            .background(color.copy(alpha = 0.1f), RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 2.dp)
    )
}

@Composable
private fun MenuCard(
    title: String,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(vertical = 8.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
            )
            content()
        }
    }
}

@Composable
private fun MenuRow(
    label: String,
    icon: ImageVector,
    iconTint: Color,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .background(iconTint.copy(alpha = 0.12f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )
        trailing?.invoke()
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        )
    }
}

@Composable
private fun ThemeModeDialog(
    current: ThemeMode,
    onSelect: (ThemeMode) -> Unit,
    onDismiss: () -> Unit
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("外观设置") },
        text = {
            Column {
                listOf(
                    ThemeMode.SYSTEM to "跟随系统",
                    ThemeMode.LIGHT to "浅色",
                    ThemeMode.DARK to "深色"
                ).forEach { (mode, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(mode) }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f)
                        )
                        if (mode == current) {
                            Text(
                                text = "✓",
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

/**
 * 「我的」1×4 核心统计看板（对齐小程序 pages/mine/index）：
 * 收听分钟（m）/ 掌握生词 / 收藏句子 / 连续打卡（天）。
 */
@Composable
private fun MineStatsDashboard(
    stats: com.wxkzd.yuanlu.domain.model.ProfileStats?
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MineStatCell(
                value = stats?.totalListeningMinutes?.toString() ?: "--",
                unit = "m",
                label = "收听分钟",
                modifier = Modifier.weight(1f)
            )
            MineStatCell(
                value = stats?.wordsLearned?.toString() ?: "--",
                unit = "",
                label = "掌握生词",
                modifier = Modifier.weight(1f)
            )
            MineStatCell(
                value = stats?.savedSentenceCount?.toString() ?: "--",
                unit = "",
                label = "收藏句子",
                modifier = Modifier.weight(1f)
            )
            MineStatCell(
                value = stats?.streakDays?.toString() ?: "--",
                unit = "天",
                label = "连续打卡",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun MineStatCell(
    value: String,
    unit: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            if (unit.isNotEmpty() && value != "--") {
                Spacer(modifier = Modifier.width(2.dp))
                Text(
                    text = unit,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}
