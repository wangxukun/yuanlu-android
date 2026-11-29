package com.wxkzd.yuanlu.feature.subscription

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wxkzd.yuanlu.core.auth.TokenSource
import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.domain.model.SubscriptionOrder
import com.wxkzd.yuanlu.domain.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class OrdersUiState(
    val isLoggedIn: Boolean = false,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val orders: List<SubscriptionOrder> = emptyList()
)

@HiltViewModel
class OrdersViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val tokenSource: TokenSource
) : ViewModel() {

    private val _uiState = MutableStateFlow(OrdersUiState())
    val uiState: StateFlow<OrdersUiState> = _uiState.asStateFlow()

    private var sessionToken: String? = null

    init {
        viewModelScope.launch {
            tokenSource.tokenFlow.collect { token ->
                val next = token?.takeIf { it.isNotBlank() }
                if (sessionToken == next && !_uiState.value.isLoading) return@collect
                sessionToken = next
                if (next == null) {
                    _uiState.value = OrdersUiState(isLoggedIn = false, isLoading = false)
                } else {
                    _uiState.update { it.copy(isLoggedIn = true, isLoading = true, error = null) }
                    load(silent = false)
                }
            }
        }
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

    fun refreshOnResume() {
        if (sessionToken == null || _uiState.value.isLoading) return
        load(silent = _uiState.value.orders.isNotEmpty())
    }

    private fun load(silent: Boolean) {
        viewModelScope.launch {
            when (val res = authRepository.getSubscriptionOrders()) {
                is Result.Success -> _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = null,
                        orders = res.data
                    )
                }
                is Result.Error -> {
                    if (res.code == 401) {
                        _uiState.value = OrdersUiState(isLoggedIn = false, isLoading = false)
                    } else if (silent) {
                        _uiState.update { it.copy(isRefreshing = false) }
                    } else {
                        _uiState.update {
                            it.copy(isLoading = false, isRefreshing = false, error = res.message)
                        }
                    }
                }
                Result.NetworkError -> {
                    if (silent) {
                        _uiState.update { it.copy(isRefreshing = false) }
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
