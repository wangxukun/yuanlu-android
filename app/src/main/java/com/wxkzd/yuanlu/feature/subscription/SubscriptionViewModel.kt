package com.wxkzd.yuanlu.feature.subscription

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wxkzd.yuanlu.core.auth.Permissions
import com.wxkzd.yuanlu.core.auth.TokenSource
import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.domain.model.UserProfile
import com.wxkzd.yuanlu.domain.repository.AuthRepository
import com.wxkzd.yuanlu.domain.repository.SubscriptionStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SubscriptionUiState(
    val isLoggedIn: Boolean = false,
    val isLoading: Boolean = true,
    val profile: UserProfile? = null,
    val subscription: SubscriptionStatus? = null,
    val isLaunchingPayment: Boolean = false,
    val isPolling: Boolean = false,
    val pollTimedOut: Boolean = false,
    val isManualChecking: Boolean = false,
    val activationSuccessMessage: String? = null,
    // 自助找回区块
    val isRecoverExpanded: Boolean = false,
    val recoverOrderNo: String = "",
    val recoverAmount: String = "",
    val recoverNeedAmount: Boolean = false,
    val isRecovering: Boolean = false,
    val recoverError: String? = null
) {
    val isPremium: Boolean
        get() = Permissions.isMember(subscription?.role)

    val userid: String?
        get() = profile?.userid?.takeIf { it.isNotBlank() }

    val displayEmail: String?
        get() = profile?.email?.takeIf { it.isNotBlank() && !it.contains("placeholder", ignoreCase = true) }
}

@HiltViewModel
class SubscriptionViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val tokenSource: TokenSource
) : ViewModel() {

    private val _uiState = MutableStateFlow(SubscriptionUiState())
    val uiState: StateFlow<SubscriptionUiState> = _uiState.asStateFlow()

    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()

    private var sessionToken: String? = null
    private var baseline: PaymentBaseline? = null
    private var pollingJob: Job? = null

    init {
        viewModelScope.launch {
            tokenSource.tokenFlow.collect { token ->
                val next = token?.takeIf { it.isNotBlank() }
                if (sessionToken == next && !_uiState.value.isLoading) return@collect
                sessionToken = next
                stopPolling()
                baseline = null
                if (next == null) {
                    _uiState.value = SubscriptionUiState(isLoggedIn = false, isLoading = false)
                } else {
                    _uiState.update { it.copy(isLoggedIn = true, isLoading = true) }
                    loadInitial()
                }
            }
        }
    }

    fun consumeToast() {
        _toast.value = null
    }

    fun dismissActivationBanner() {
        _uiState.update { it.copy(activationSuccessMessage = null) }
    }

    fun toggleRecoverExpanded() {
        _uiState.update { it.copy(isRecoverExpanded = !it.isRecoverExpanded, recoverError = null) }
    }

    fun updateRecoverOrderNo(value: String) {
        _uiState.update { it.copy(recoverOrderNo = value.take(64), recoverError = null) }
    }

    fun updateRecoverAmount(value: String) {
        _uiState.update { it.copy(recoverAmount = value.take(16), recoverError = null) }
    }

    /**
     * 点击「一键订阅」：
     * 1) 防连点锁；
     * 2) 先刷新一次基线 `expiryAt`，避免续费对比失真；
     * 3) 拼接网页版同款爱发电 URL 回调外部浏览器打开，并开启 3 秒轮询（5 分钟超时）。
     */
    fun startPayment(plan: AfdianPlan, onOpenUrl: (String) -> Unit) {
        val state = _uiState.value
        if (!state.isLoggedIn || state.isLaunchingPayment) return
        val uid = state.userid
        if (uid.isNullOrBlank()) {
            _toast.value = "用户信息尚未加载完成，请稍后重试"
            return
        }
        _uiState.update { it.copy(isLaunchingPayment = true, activationSuccessMessage = null) }
        viewModelScope.launch {
            val latestSub = (authRepository.getSubscriptionStatus() as? Result.Success)?.data
                ?: _uiState.value.subscription
            if (latestSub != null) {
                _uiState.update { it.copy(subscription = latestSub) }
            }
            baseline = PaymentBaseline(
                userid = uid,
                role = latestSub?.role ?: "USER",
                expiryAt = latestSub?.expiryAt,
                startedAtMs = System.currentTimeMillis()
            )
            val url = AfdianSubscriptionCore.buildAfdianOrderUrl(plan, uid)
            _uiState.update { it.copy(isLaunchingPayment = false) }
            onOpenUrl(url)
            startPolling()
        }
    }

    /** 外部浏览器返回前台时立即触发一次检测，不等下一个 3 秒周期 */
    fun onResume() {
        if (sessionToken == null) return
        if (baseline != null && (_uiState.value.isPolling || _uiState.value.pollTimedOut)) {
            viewModelScope.launch { pollOnce(isManual = false) }
        } else {
            viewModelScope.launch {
                val res = authRepository.getSubscriptionStatus()
                if (res is Result.Success) {
                    _uiState.update { it.copy(subscription = res.data) }
                }
            }
        }
    }

    /** 轮询超时后的「手动刷新支付状态」按钮 */
    fun manualRecheck() {
        if (_uiState.value.isManualChecking || sessionToken == null) return
        viewModelScope.launch {
            _uiState.update { it.copy(isManualChecking = true) }
            val activated = pollOnce(isManual = true)
            _uiState.update { it.copy(isManualChecking = false) }
            if (!activated) {
                _toast.value = "仍未检测到新支付。若您刚完成付款，请稍等片刻后再刷新；若留言 UID 被改动，请使用下方自助找回或联系客服。"
            }
        }
    }

    /** 自助找回付款（POST /api/user/subscription/recover） */
    fun submitRecover() {
        val s = _uiState.value
        if (s.isRecovering || !s.isLoggedIn) return
        val orderNo = s.recoverOrderNo.trim()
        if (orderNo.isEmpty()) {
            _uiState.update { it.copy(recoverError = "请输入爱发电商户订单号") }
            return
        }
        val amountText = s.recoverAmount.trim()
        val parsedAmount: Double? = if (amountText.isEmpty()) {
            if (s.recoverNeedAmount) {
                _uiState.update { it.copy(recoverError = "请补充该笔订单的准确支付金额（元）") }
                return
            }
            null
        } else {
            val v = amountText.toDoubleOrNull()
            if (v == null || v <= 0.0) {
                _uiState.update { it.copy(recoverError = "请输入大于 0 的有效金额") }
                return
            }
            v
        }

        _uiState.update { it.copy(isRecovering = true, recoverError = null) }
        viewModelScope.launch {
            when (val res = authRepository.recoverSubscription(orderNo, parsedAmount)) {
                is Result.Success -> {
                    val data = res.data
                    if (data.success) {
                        stopPolling()
                        baseline = null
                        val latestSub = (authRepository.getSubscriptionStatus() as? Result.Success)?.data
                        val msg = if (data.code == "ACTIVATED") {
                            val daysText = data.daysAdded?.let { "已到账 $it 天会员" } ?: "会员权益已激活"
                            "【找回成功】$daysText！"
                        } else {
                            data.message.ifBlank { "该订单的会员权益已经到账，无需找回" }
                        }
                        _uiState.update {
                            it.copy(
                                isRecovering = false,
                                recoverError = null,
                                recoverOrderNo = "",
                                recoverAmount = "",
                                recoverNeedAmount = false,
                                isRecoverExpanded = false,
                                subscription = latestSub ?: it.subscription,
                                activationSuccessMessage = if (data.code == "ACTIVATED") msg else it.activationSuccessMessage
                            )
                        }
                        _toast.value = msg
                    } else {
                        _uiState.update {
                            it.copy(
                                isRecovering = false,
                                recoverError = data.message.ifBlank { "找回失败，请检查订单号后重试" },
                                recoverNeedAmount = it.recoverNeedAmount || data.needAmount
                            )
                        }
                    }
                }
                is Result.Error -> {
                    _uiState.update { it.copy(isRecovering = false, recoverError = res.message) }
                }
                Result.NetworkError -> {
                    _uiState.update { it.copy(isRecovering = false, recoverError = "网络连接失败，请稍后重试") }
                }
            }
        }
    }

    private fun loadInitial() {
        viewModelScope.launch {
            val (profileRes, subRes) = coroutineScope {
                val p = async { authRepository.getProfile() }
                val s = async { authRepository.getSubscriptionStatus() }
                p.await() to s.await()
            }
            _uiState.update {
                it.copy(
                    isLoading = false,
                    profile = (profileRes as? Result.Success)?.data ?: it.profile,
                    subscription = (subRes as? Result.Success)?.data ?: it.subscription
                )
            }
        }
    }

    private fun startPolling() {
        stopPolling()
        _uiState.update { it.copy(isPolling = true, pollTimedOut = false) }
        pollingJob = viewModelScope.launch {
            val startMs = System.currentTimeMillis()
            while (System.currentTimeMillis() - startMs < AfdianSubscriptionCore.POLL_TIMEOUT_MS) {
                delay(AfdianSubscriptionCore.POLL_INTERVAL_MS)
                val done = pollOnce(isManual = false)
                if (done) return@launch
            }
            _uiState.update { it.copy(isPolling = false, pollTimedOut = true) }
        }
    }

    private fun stopPolling() {
        pollingJob?.cancel()
        pollingJob = null
        _uiState.update { it.copy(isPolling = false, pollTimedOut = false) }
    }

    private suspend fun pollOnce(isManual: Boolean): Boolean {
        val base = baseline ?: return false
        val res = authRepository.getSubscriptionStatus()
        val current = (res as? Result.Success)?.data ?: return false
        _uiState.update { it.copy(subscription = current) }
        return when (val detection = AfdianSubscriptionCore.detectActivation(base, current)) {
            ActivationDetection.NotYet -> false
            is ActivationDetection.FirstTimeActivated -> {
                finalizeActivation(detection.message)
                true
            }
            is ActivationDetection.Renewed -> {
                finalizeActivation(detection.message)
                true
            }
        }
    }

    private fun finalizeActivation(message: String) {
        stopPolling()
        baseline = null
        _uiState.update {
            it.copy(
                activationSuccessMessage = message,
                isPolling = false,
                pollTimedOut = false
            )
        }
        _toast.value = message
    }

    override fun onCleared() {
        super.onCleared()
        pollingJob?.cancel()
    }
}
