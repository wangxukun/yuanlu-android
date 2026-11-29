package com.wxkzd.yuanlu.feature.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wxkzd.yuanlu.core.auth.TokenSource
import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.domain.model.NotificationItem
import com.wxkzd.yuanlu.domain.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class NotificationsUiState(
    val isLoggedIn: Boolean = false,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val activeTab: NotificationFilterTab = NotificationFilterTab.ALL,
    val allNotifications: List<NotificationItem> = emptyList(),
    val unreadCount: Int = 0,
    val visibleLimit: Int = NotificationCore.PAGE_SIZE,
    val isMarkingAll: Boolean = false,
    val pendingDeleteItem: NotificationItem? = null
) {
    val filteredNotifications: List<NotificationItem>
        get() = NotificationCore.filterByTab(allNotifications, activeTab)

    val displayedNotifications: List<NotificationItem>
        get() = filteredNotifications.take(visibleLimit)

    val hasMore: Boolean
        get() = filteredNotifications.size > visibleLimit
}

@HiltViewModel
class NotificationsViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val notificationsCenter: NotificationsCenter,
    private val tokenSource: TokenSource
) : ViewModel() {

    private val _uiState = MutableStateFlow(NotificationsUiState())
    val uiState: StateFlow<NotificationsUiState> = _uiState.asStateFlow()

    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()

    private var sessionToken: String? = null

    init {
        viewModelScope.launch {
            tokenSource.tokenFlow.collect { token ->
                val next = token?.takeIf { it.isNotBlank() }
                if (sessionToken == next && !_uiState.value.isLoading) return@collect
                sessionToken = next
                if (next == null) {
                    notificationsCenter.clear()
                    _uiState.value = NotificationsUiState(isLoggedIn = false, isLoading = false)
                } else {
                    _uiState.update { it.copy(isLoggedIn = true, isLoading = true, error = null) }
                    load(silent = false)
                }
            }
        }
    }

    fun consumeToast() {
        _toast.value = null
    }

    fun selectTab(tab: NotificationFilterTab) {
        if (_uiState.value.activeTab == tab) return
        _uiState.update { it.copy(activeTab = tab, visibleLimit = NotificationCore.PAGE_SIZE) }
    }

    fun loadMore() {
        _uiState.update { it.copy(visibleLimit = it.visibleLimit + NotificationCore.PAGE_SIZE) }
    }

    fun retry() {
        if (sessionToken == null) return
        _uiState.update { it.copy(isLoading = true, error = null) }
        load(silent = false)
    }

    fun refresh() {
        if (sessionToken == null || _uiState.value.isRefreshing) return
        _uiState.update { it.copy(isRefreshing = true) }
        load(silent = true)
    }

    /** 点击通知：若未读则乐观标已读并同步红点（静默发送，失败不回滚）；返回解析后的跳转目标 */
    fun onClickNotification(item: NotificationItem): NotificationTarget {
        if (!item.isRead) {
            val updated = _uiState.value.allNotifications.map {
                if (it.notificationId == item.notificationId) it.copy(isRead = true) else it
            }
            val nextUnread = (_uiState.value.unreadCount - 1).coerceAtLeast(0)
            _uiState.update { it.copy(allNotifications = updated, unreadCount = nextUnread) }
            notificationsCenter.setUnreadCount(nextUnread)
            viewModelScope.launch {
                authRepository.markNotificationRead(item.notificationId)
            }
        }
        return NotificationCore.resolveTarget(item.targetUrl)
    }

    /** 全部已读 */
    fun markAllRead() {
        val s = _uiState.value
        if (s.isMarkingAll || s.unreadCount <= 0) return
        _uiState.update { it.copy(isMarkingAll = true) }
        viewModelScope.launch {
            when (authRepository.markAllNotificationsRead()) {
                is Result.Success -> {
                    val updated = _uiState.value.allNotifications.map { it.copy(isRead = true) }
                    _uiState.update {
                        it.copy(isMarkingAll = false, allNotifications = updated, unreadCount = 0)
                    }
                    notificationsCenter.setUnreadCount(0)
                }
                is Result.Error, Result.NetworkError -> {
                    _uiState.update { it.copy(isMarkingAll = false) }
                    _toast.value = "操作失败，请重试"
                }
            }
        }
    }

    fun requestDelete(item: NotificationItem) {
        _uiState.update { it.copy(pendingDeleteItem = item) }
    }

    fun dismissDelete() {
        _uiState.update { it.copy(pendingDeleteItem = null) }
    }

    fun confirmDelete() {
        val target = _uiState.value.pendingDeleteItem ?: return
        _uiState.update { it.copy(pendingDeleteItem = null) }
        viewModelScope.launch {
            when (authRepository.deleteNotification(target.notificationId)) {
                is Result.Success -> {
                    val remaining = _uiState.value.allNotifications.filterNot {
                        it.notificationId == target.notificationId
                    }
                    val nextUnread = remaining.count { !it.isRead }
                    _uiState.update {
                        it.copy(allNotifications = remaining, unreadCount = nextUnread)
                    }
                    notificationsCenter.setUnreadCount(nextUnread)
                }
                is Result.Error, Result.NetworkError -> {
                    _toast.value = "删除失败，请重试"
                }
            }
        }
    }

    private fun load(silent: Boolean) {
        viewModelScope.launch {
            when (val res = authRepository.getNotifications()) {
                is Result.Success -> {
                    notificationsCenter.setUnreadCount(res.data.unreadCount)
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            error = null,
                            allNotifications = res.data.notifications,
                            unreadCount = res.data.unreadCount
                        )
                    }
                }
                is Result.Error -> {
                    if (res.code == 401) {
                        notificationsCenter.clear()
                        _uiState.value = NotificationsUiState(isLoggedIn = false, isLoading = false)
                    } else if (silent) {
                        _uiState.update { it.copy(isRefreshing = false) }
                        _toast.value = res.message
                    } else {
                        _uiState.update {
                            it.copy(isLoading = false, isRefreshing = false, error = res.message)
                        }
                    }
                }
                Result.NetworkError -> {
                    if (silent) {
                        _uiState.update { it.copy(isRefreshing = false) }
                        _toast.value = "网络连接失败"
                    } else {
                        _uiState.update {
                            it.copy(isLoading = false, isRefreshing = false, error = "网络连接失败，请稍后重试")
                        }
                    }
                }
            }
        }
    }
}
