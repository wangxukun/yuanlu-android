package com.wxkzd.yuanlu.feature.notifications

import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.domain.repository.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 全局消息未读数共享中心：
 * 供底栏「我的」Tab 红点、「我的 → 消息通知」角标（99+）与消息通知页即时双向同步。
 */
@Singleton
class NotificationsCenter @Inject constructor(
    private val authRepository: AuthRepository
) {
    private val _unreadCount = MutableStateFlow(0)
    val unreadCount: StateFlow<Int> = _unreadCount.asStateFlow()

    /** 静默同步未读数；网络/服务失败保留旧值不弹 Toast */
    suspend fun syncUnread() {
        when (val res = authRepository.getNotifications()) {
            is Result.Success -> _unreadCount.value = res.data.unreadCount.coerceAtLeast(0)
            is Result.Error -> if (res.code == 401) _unreadCount.value = 0
            Result.NetworkError -> Unit
        }
    }

    /** 通知页内已读/全读/删除后即时推送本地未读数 */
    fun setUnreadCount(count: Int) {
        _unreadCount.value = count.coerceAtLeast(0)
    }

    /** 登出或换号时清零 */
    fun clear() {
        _unreadCount.value = 0
    }
}
