package com.wxkzd.yuanlu.feature.subscription

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wxkzd.yuanlu.ui.components.LoadingBox

private val SubAmberBg = Color(0xFFFFFBEB)
private val SubAmberBorder = Color(0xFFFCD34D)
private val SubAmberInk = Color(0xFFB45309)
private val SubPopularBorder = Color(0xFFD97706)
private val SubSuccessBg = Color(0xFFECFDF5)
private val SubSuccessInk = Color(0xFF047857)

/**
 * 会员订阅页（B3 方案：走爱发电网页版同款渠道 + 轮询/回前台检测 + 自助找回 + 订单入口）。
 */
@Composable
fun SubscriptionRoute(
    onBack: () -> Unit,
    onLogin: () -> Unit,
    onOpenOrders: () -> Unit,
    viewModel: SubscriptionViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val toast by viewModel.toast.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onResume()
    }

    LaunchedEffect(toast) {
        toast?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            viewModel.consumeToast()
        }
    }

    SubscriptionScreen(
        state = state,
        onBack = onBack,
        onLogin = onLogin,
        onOpenOrders = onOpenOrders,
        onCopyUid = { uid ->
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("UID", uid))
            Toast.makeText(context, "专属 UID 已复制到剪贴板", Toast.LENGTH_SHORT).show()
        },
        onSelectPlan = { plan ->
            if (!state.isLoggedIn) {
                onLogin()
            } else {
                viewModel.startPayment(plan) { url ->
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    }.onFailure {
                        Toast.makeText(context, "无法打开浏览器，请检查系统浏览器设置", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        },
        onManualRecheck = viewModel::manualRecheck,
        onDismissSuccessBanner = viewModel::dismissActivationBanner,
        onToggleRecover = viewModel::toggleRecoverExpanded,
        onRecoverOrderNoChange = viewModel::updateRecoverOrderNo,
        onRecoverAmountChange = viewModel::updateRecoverAmount,
        onSubmitRecover = viewModel::submitRecover
    )
}

@Composable
fun SubscriptionScreen(
    state: SubscriptionUiState,
    onBack: () -> Unit,
    onLogin: () -> Unit,
    onOpenOrders: () -> Unit,
    onCopyUid: (String) -> Unit,
    onSelectPlan: (AfdianPlan) -> Unit,
    onManualRecheck: () -> Unit,
    onDismissSuccessBanner: () -> Unit,
    onToggleRecover: () -> Unit,
    onRecoverOrderNoChange: (String) -> Unit,
    onRecoverAmountChange: (String) -> Unit,
    onSubmitRecover: () -> Unit
) {
    var showAgreementDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        // 顶部居中标题栏 + 右侧「订单」入口
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
            }
            Text(
                text = "我的订阅",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onOpenOrders) {
                Text("订单", fontWeight = FontWeight.SemiBold)
            }
        }

        if (state.isLoading) {
            LoadingBox()
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. 当前会员状态胶囊（登录且 PRO/ADMIN 时显示）
                if (state.isLoggedIn && state.isPremium) {
                    val sub = state.subscription
                    val statusText = when {
                        sub?.role == "ADMIN" -> "您是系统管理员（永久高级权限）"
                        !sub?.expiryDate.isNullOrBlank() -> "您的高级会员有效期至：${sub?.expiryDate}"
                        else -> "您的高级会员已激活（长期有效）"
                    }
                    Surface(
                        color = SubSuccessBg,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, SubSuccessInk.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Verified,
                                contentDescription = null,
                                tint = SubSuccessInk,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = SubSuccessInk
                            )
                        }
                    }
                }

                // 2. 激活成功横幅
                if (!state.activationSuccessMessage.isNullOrBlank()) {
                    Surface(
                        color = SubSuccessBg,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, SubSuccessInk.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "权益已到账",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = SubSuccessInk
                                )
                                TextButton(onClick = onDismissSuccessBanner) {
                                    Text("知道了", color = SubSuccessInk)
                                }
                            }
                            Text(
                                text = state.activationSuccessMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = SubSuccessInk
                            )
                        }
                    }
                }

                // 3. 支付轮询 / 5 分钟超时检测横幅
                if (state.isPolling || state.pollTimedOut) {
                    PaymentDetectionBanner(
                        isPolling = state.isPolling,
                        isManualChecking = state.isManualChecking,
                        onManualRecheck = onManualRecheck
                    )
                }

                // 4. 用户身份与专属 UID 卡 / 游客登录引导卡
                if (state.isLoggedIn) {
                    UserIdentityUidCard(
                        userid = state.userid.orEmpty(),
                        email = state.displayEmail,
                        phone = state.profile?.phone,
                        onCopyUid = onCopyUid
                    )
                } else {
                    GuestSubscriptionBanner(onLogin = onLogin)
                }

                // 5. 四档套餐卡片（WEEKLY / MONTHLY / QUARTERLY / YEARLY）
                AfdianSubscriptionCore.PLANS.forEach { plan ->
                    AfdianPlanCard(
                        plan = plan,
                        isLoggedIn = state.isLoggedIn,
                        userid = state.userid,
                        isLaunching = state.isLaunchingPayment,
                        onClick = { onSelectPlan(plan) }
                    )
                }

                // 6. 自助找回付款区块（仅登录可见）
                if (state.isLoggedIn) {
                    PaymentRecoverySection(
                        expanded = state.isRecoverExpanded,
                        orderNo = state.recoverOrderNo,
                        amount = state.recoverAmount,
                        needAmount = state.recoverNeedAmount,
                        isRecovering = state.isRecovering,
                        error = state.recoverError,
                        onToggle = onToggleRecover,
                        onOrderNoChange = onRecoverOrderNoChange,
                        onAmountChange = onRecoverAmountChange,
                        onSubmit = onSubmitRecover
                    )
                }

                // 7. 订单记录入口卡
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenOrders)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ReceiptLong,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "查看订单记录",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                        )
                    }
                }

                // 8. 协议声明
                Text(
                    text = "订阅即代表您知晓并接受《会员订阅服务协议》，感谢您的善意支持。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showAgreementDialog = true }
                        .padding(vertical = 8.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showAgreementDialog) {
        AlertDialog(
            onDismissRequest = { showAgreementDialog = false },
            title = { Text("会员订阅服务协议", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AfdianSubscriptionCore.AGREEMENT_PARAGRAPHS.forEach { (title, body) ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Text(body, style = MaterialTheme.typography.bodySmall, lineHeight = 19.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAgreementDialog = false }) {
                    Text("我已知晓")
                }
            }
        )
    }
}

@Composable
private fun PaymentDetectionBanner(
    isPolling: Boolean,
    isManualChecking: Boolean,
    onManualRecheck: () -> Unit
) {
    Surface(
        color = if (isPolling) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else SubAmberBg,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            1.dp,
            if (isPolling) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f) else SubAmberBorder
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isPolling) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "正在后台检测您的支付…",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.WarningAmber,
                        contentDescription = null,
                        tint = SubAmberInk,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "自动检测超时（5 分钟）",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = SubAmberInk
                    )
                }
            }
            Text(
                text = if (isPolling) {
                    "完成支付后回到本页，系统会立即确认并自动激活，无需手动操作。"
                } else {
                    "如果您已在爱发电完成付款，可点击下方按钮立即刷新状态，或使用页面底部的自助找回功能。"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!isPolling) {
                OutlinedButton(
                    onClick = onManualRecheck,
                    enabled = !isManualChecking,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    if (isManualChecking) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("手动刷新支付状态", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun UserIdentityUidCard(
    userid: String,
    email: String?,
    phone: String?,
    onCopyUid: (String) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "当前已登录用户身份",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "账号专属 UID",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = userid.ifBlank { "加载中..." },
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (userid.isNotBlank()) {
                    TextButton(onClick = { onCopyUid(userid) }) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("复制专属 UID", fontWeight = FontWeight.Bold)
                    }
                }
            }
            val contactLine = listOfNotNull(
                phone?.takeIf { it.isNotBlank() }?.let { "手机：$it" },
                email?.takeIf { it.isNotBlank() }?.let { "邮箱：$it" }
            ).joinToString(" · ")
            if (contactLine.isNotEmpty()) {
                Text(
                    text = contactLine,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "跳转爱发电支付时已自动预填您的专属 UID 留言，请勿删改留言，付款后会员将自动激活或顺延叠加。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 17.sp
            )
        }
    }
}

@Composable
private fun GuestSubscriptionBanner(onLogin: () -> Unit) {
    Surface(
        color = SubAmberBg,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, SubAmberBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "未检测到用户登录信息",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = SubAmberInk
            )
            Text(
                text = "爱发电自动发货需要关联您的账号专属 UID，请先登录或注册账号后再订阅。",
                style = MaterialTheme.typography.bodySmall,
                color = SubAmberInk.copy(alpha = 0.85f)
            )
            Button(
                onClick = onLogin,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SubAmberInk, contentColor = Color.White)
            ) {
                Text("立即登录 / 注册账号", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun AfdianPlanCard(
    plan: AfdianPlan,
    isLoggedIn: Boolean,
    userid: String?,
    isLaunching: Boolean,
    onClick: () -> Unit
) {
    val cardBorder = if (plan.isPopular) {
        BorderStroke(1.5.dp, SubPopularBorder)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    }
    val cardBg = if (plan.isPopular) SubAmberBg.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surface

    Surface(
        color = cardBg,
        shape = RoundedCornerShape(22.dp),
        border = cardBorder,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 顶行：时长徽章 + MOST POPULAR + 价格区
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "${plan.days} 天",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (plan.isHotBadge) SubAmberInk else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (plan.isHotBadge) SubAmberBorder.copy(alpha = 0.35f)
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                    if (plan.isPopular) {
                        Text(
                            text = "MOST POPULAR",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(SubPopularBorder)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "¥${plan.priceYuan}",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (plan.isPopular) SubAmberInk else MaterialTheme.colorScheme.onSurface
                    )
                    val dailyAnchor = if (plan.isPopular && plan.savingsPercentVsWeekly > 0) {
                        "${plan.dailyPriceText} · 较周卡省 ${plan.savingsPercentVsWeekly}%"
                    } else {
                        plan.dailyPriceText
                    }
                    Text(
                        text = dailyAnchor,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (plan.isPopular) SubAmberInk else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 标题与描述
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = plan.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = plan.desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // 7 项权益列表
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                plan.features.forEach { feat ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = if (plan.isPopular) SubPopularBorder else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = feat,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // 订阅按钮
            Button(
                onClick = onClick,
                enabled = !isLaunching,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (plan.isPopular) SubPopularBorder else MaterialTheme.colorScheme.primary,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
            ) {
                Text(
                    text = if (isLoggedIn) "一键订阅" else "登录后订阅",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }

            if (isLoggedIn && !userid.isNullOrBlank()) {
                Text(
                    text = "点击跳转至爱发电完成支付，留言已预填专属 UID $userid",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun PaymentRecoverySection(
    expanded: Boolean,
    orderNo: String,
    amount: String,
    needAmount: Boolean,
    isRecovering: Boolean,
    error: String?,
    onToggle: () -> Unit,
    onOrderNoChange: (String) -> Unit,
    onAmountChange: (String) -> Unit,
    onSubmit: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "支付完成但会员未到账？自助找回付款",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            if (expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "请前往爱发电「我的 → 记录 → 订单详情」复制完整的商户订单号并粘贴到下方。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    RecoverInputField(
                        label = "爱发电商户订单号 *",
                        value = orderNo,
                        onValueChange = onOrderNoChange,
                        placeholder = "例如：20261129..."
                    )
                    RecoverInputField(
                        label = if (needAmount) "支付金额（元）· 本单必填 *" else "支付金额（元，可选）",
                        value = amount,
                        onValueChange = onAmountChange,
                        placeholder = "例如：18",
                        keyboardType = KeyboardType.Decimal,
                        highlightRequired = needAmount
                    )
                    if (!error.isNullOrBlank()) {
                        Text(
                            text = error,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Button(
                        onClick = onSubmit,
                        enabled = !isRecovering && orderNo.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                    ) {
                        if (isRecovering) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("正在核验...", fontWeight = FontWeight.Bold)
                        } else {
                            Text("找回我的会员", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecoverInputField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    highlightRequired: Boolean = false
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (highlightRequired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
        )
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                .border(
                    1.dp,
                    if (highlightRequired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant,
                    RoundedCornerShape(12.dp)
                )
                .padding(horizontal = 12.dp, vertical = 11.dp),
            decorationBox = { inner ->
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    )
                }
                inner()
            }
        )
    }
}
