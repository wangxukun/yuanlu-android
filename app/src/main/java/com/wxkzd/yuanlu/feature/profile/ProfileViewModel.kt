package com.wxkzd.yuanlu.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wxkzd.yuanlu.core.auth.Permissions
import com.wxkzd.yuanlu.core.auth.TokenSource
import com.wxkzd.yuanlu.core.media.CacheUsage
import com.wxkzd.yuanlu.core.media.EpisodeDownloadManager
import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.domain.model.ProfileStats
import com.wxkzd.yuanlu.domain.model.UserProfile
import com.wxkzd.yuanlu.domain.repository.AuthRepository
import com.wxkzd.yuanlu.domain.repository.SubscriptionStatus
import com.wxkzd.yuanlu.feature.favorites.FavoriteCenter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ProfileUiState(
    val isLoading: Boolean = false,
    /** 下拉刷新中（静默重载，保留现有用户卡，仅顶部转圈） */
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val profile: UserProfile? = null,
    val subscription: SubscriptionStatus? = null,
    /** 「我的」1×4 核心统计（收听分钟/掌握生词/收藏句子/连续打卡），未登录为 null */
    val stats: ProfileStats? = null,
    /** 设备本地离线音频缓存用量（未登录亦可见可清理，对齐小程序 pages/mine/index） */
    val offlineCacheUsage: CacheUsage = CacheUsage()
)

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val favoriteCenter: FavoriteCenter,
    tokenSource: TokenSource,
    private val downloadManager: EpisodeDownloadManager?
) : ViewModel() {

    /** 兼容既有单测的无下载管理器构造 */
    internal constructor(
        authRepository: AuthRepository,
        favoriteCenter: FavoriteCenter,
        tokenSource: TokenSource
    ) : this(authRepository, favoriteCenter, tokenSource, null)

    private val _uiState = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    private var sessionToken: String? = null
    private var profileJob: Job? = null
    private var subscriptionJob: Job? = null
    private var statsJob: Job? = null

    init {
        downloadManager?.let { manager ->
            viewModelScope.launch {
                manager.usage.collect { usage ->
                    _uiState.update { it.copy(offlineCacheUsage = usage) }
                }
            }
        }
        viewModelScope.launch {
            tokenSource.tokenFlow.collect { token ->
                val nextToken = token?.takeIf { it.isNotBlank() }
                if (sessionToken == nextToken) return@collect
                sessionToken = nextToken
                profileJob?.cancel()
                subscriptionJob?.cancel()
                statsJob?.cancel()
                val currentUsage = _uiState.value.offlineCacheUsage
                _uiState.value = ProfileUiState(offlineCacheUsage = currentUsage)
                if (nextToken != null) {
                    load()
                    refreshSubscription()
                    refreshStats()
                }
            }
        }
    }

    /** 静默刷新「我的」1×4 核心统计，失败保留旧值不打断浏览 */
    fun refreshStats() {
        val requestToken = sessionToken ?: return
        if (statsJob?.isActive == true) return
        statsJob = viewModelScope.launch {
            val result = authRepository.getStatsOverview()
            ensureActive()
            if (sessionToken != requestToken) return@launch
            if (result is Result.Success) {
                _uiState.update { it.copy(stats = result.data) }
            }
        }
    }

    /** 清空全部本地离线音频缓存 */
    fun clearOfflineCache() {
        downloadManager?.clearAll()
    }

    fun refreshSubscription() {
        val requestToken = sessionToken ?: return
        if (subscriptionJob?.isActive == true) return
        subscriptionJob = viewModelScope.launch {
            val result = authRepository.getSubscriptionStatus()
            ensureActive()
            if (sessionToken != requestToken) return@launch
            when (result) {
                is Result.Success -> {
                    _uiState.update { it.copy(subscription = result.data) }
                    downloadManager?.onEntitlementEvaluated(Permissions.isMember(result.data.role))
                }
                is Result.Error -> {
                    if (result.code == 401 || result.code == 403 || result.code == 404) {
                        _uiState.update { it.copy(subscription = null) }
                        if (result.code == 401 || result.code == 403) {
                            downloadManager?.onEntitlementEvaluated(false)
                        }
                    }
                }
                Result.NetworkError -> Unit
            }
        }
    }

    /** 错误态点击重试：同时重拉资料与订阅状态，避免首次断网恢复后缺角色标识 */
    fun retry() {
        load()
        refreshSubscription()
        refreshStats()
    }

    fun load() {
        if (sessionToken == null) return
        profileJob?.cancel()
        _uiState.update { it.copy(isLoading = true, isRefreshing = false, error = null) }
        profileJob = viewModelScope.launch {
            val result = authRepository.getProfile()
            ensureActive()
            when (result) {
                is Result.Success -> _uiState.update {
                    it.copy(isLoading = false, profile = result.data)
                }
                is Result.Error -> _uiState.update {
                    it.copy(isLoading = false, error = result.message)
                }
                Result.NetworkError -> _uiState.update {
                    it.copy(isLoading = false, error = "网络连接失败")
                }
            }
        }
    }

    /** 下拉刷新：绕过"已有资料即跳过"的守卫强制重拉（静默，不打断现有用户卡） */
    fun refresh() {
        if (sessionToken == null || profileJob?.isActive == true) return
        refreshSubscription()
        refreshStats()
        _uiState.update { it.copy(isRefreshing = true) }
        profileJob = viewModelScope.launch {
            val result = authRepository.getProfile()
            ensureActive()
            when (result) {
                is Result.Success -> _uiState.update {
                    it.copy(isRefreshing = false, error = null, profile = result.data)
                }
                is Result.Error -> _uiState.update {
                    it.copy(isRefreshing = false, error = result.message)
                }
                Result.NetworkError -> _uiState.update {
                    it.copy(isRefreshing = false, error = "网络连接失败")
                }
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
            authRepository.logout()
            // 清空全局收藏态与本地离线音频（B5-2 方案 C）
            favoriteCenter.clear()
            downloadManager?.syncSession(null)
        }
    }
}
