package com.wxkzd.yuanlu.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wxkzd.yuanlu.core.analytics.AnalyticsTracker
import com.wxkzd.yuanlu.core.auth.TokenStore
import com.wxkzd.yuanlu.core.datastore.SettingsStore
import com.wxkzd.yuanlu.core.update.AppUpdateManager
import com.wxkzd.yuanlu.core.update.AppUpdateUiState
import com.wxkzd.yuanlu.feature.notifications.NotificationsCenter
import com.wxkzd.yuanlu.theme.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 应用级状态：登录态 + 全局登录弹层 + 主题偏好 + 通知未读红点前台轮询 + 访问/转化埋点入口。
 */
@HiltViewModel
class AppViewModel @Inject constructor(
    tokenStore: TokenStore,
    private val settingsStore: SettingsStore,
    private val notificationsCenter: NotificationsCenter,
    private val analyticsTracker: AnalyticsTracker,
    private val appUpdateManager: AppUpdateManager
) : ViewModel() {

    /** null = DataStore 尚未发出首个值（冷启动），避免误闪游客视图 */
    val isLoggedIn: StateFlow<Boolean?> = tokenStore.tokenFlow
        .map { !it.isNullOrBlank() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _showLoginSheet = MutableStateFlow(false)
    val showLoginSheet: StateFlow<Boolean> = _showLoginSheet.asStateFlow()

    val themeMode: StateFlow<ThemeMode> = settingsStore.themeModeFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.SYSTEM)

    val unreadNotificationCount: StateFlow<Int> = notificationsCenter.unreadCount

    val updateState: StateFlow<AppUpdateUiState> = appUpdateManager.state

    private var lastLoggedIn: Boolean? = null
    private var isInForeground: Boolean = true
    private var unreadPollJob: Job? = null

    init {
        // 登录成功自动收起弹层并同步未读红点；登出清零并停止轮询
        viewModelScope.launch {
            isLoggedIn.collect { loggedIn ->
                if (loggedIn == true && lastLoggedIn != true) {
                    _showLoginSheet.value = false
                    if (isInForeground) startUnreadPolling()
                } else if (loggedIn == false) {
                    stopUnreadPolling()
                    notificationsCenter.clear()
                }
                lastLoggedIn = loggedIn
            }
        }
    }

    fun onForeground() {
        isInForeground = true
        if (isLoggedIn.value == true) {
            startUnreadPolling()
        }
    }

    fun onBackground() {
        isInForeground = false
        stopUnreadPolling()
    }

    fun trackVisit(path: String) {
        analyticsTracker.trackVisit(path)
    }

    fun trackConversion(
        eventType: String,
        source: String = "unknown",
        metadata: Map<String, String>? = null
    ) {
        analyticsTracker.trackConversion(eventType, source, metadata)
    }

    private fun startUnreadPolling() {
        if (unreadPollJob?.isActive == true) {
            viewModelScope.launch { notificationsCenter.syncUnread() }
            return
        }
        unreadPollJob = viewModelScope.launch {
            while (true) {
                notificationsCenter.syncUnread()
                delay(UNREAD_POLL_INTERVAL_MS)
            }
        }
    }

    private fun stopUnreadPolling() {
        unreadPollJob?.cancel()
        unreadPollJob = null
    }

    fun showLogin() {
        _showLoginSheet.value = true
    }

    fun hideLogin() {
        _showLoginSheet.value = false
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            settingsStore.setThemeMode(mode)
        }
    }

    fun checkUpdateOnLaunch() {
        appUpdateManager.checkOnLaunch()
    }

    fun checkUpdateManually() {
        appUpdateManager.checkManually()
    }

    fun startUpdateDownload() {
        appUpdateManager.startDownload()
    }

    fun cancelUpdateDownload() {
        appUpdateManager.cancelDownload()
    }

    fun ignoreUpdateVersion() {
        appUpdateManager.ignoreCurrentVersion()
    }

    fun dismissUpdateDialog() {
        appUpdateManager.dismissDialog()
    }

    fun consumeUpdateSnackbar() {
        appUpdateManager.consumeSnackbarMessage()
    }

    override fun onCleared() {
        super.onCleared()
        unreadPollJob?.cancel()
    }

    companion object {
        private const val UNREAD_POLL_INTERVAL_MS = 60_000L
    }
}
