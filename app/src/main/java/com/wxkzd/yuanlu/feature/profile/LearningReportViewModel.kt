package com.wxkzd.yuanlu.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wxkzd.yuanlu.core.auth.Permissions
import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.domain.model.LearningReportData
import com.wxkzd.yuanlu.domain.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LearningReportUiState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val isPremium: Boolean = false,
    val report: LearningReportData = LearningReportData(),
    val selectedRange: TrendRange = TrendRange.QUARTER,
    val showProPrompt: Boolean = false
) {
    val brief: BriefReportStats
        get() = LearningReportCore.computeBriefStats(report.days, report.streakDays)

    val recent7Days
        get() = report.days.takeLast(7)

    val trendDays
        get() = LearningReportCore.sliceTrendDays(report.days, selectedRange.days)

    val heatmap: HeatmapData
        get() = if (isPremium) LearningReportCore.buildHeatmapGrid(report.days) else HeatmapData()

    val suggestions: List<String>
        get() = if (isPremium) {
            LearningReportCore.generateSmartSuggestions(
                days = report.days,
                streakDays = report.streakDays,
                dailyGoalMins = report.dailyGoalMins
            )
        } else {
            emptyList()
        }
}

@HiltViewModel
class LearningReportViewModel @Inject constructor(
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(LearningReportUiState())
    val uiState: StateFlow<LearningReportUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun retry() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        load()
    }

    fun selectRange(range: TrendRange) {
        if (_uiState.value.selectedRange == range) return
        _uiState.update { it.copy(selectedRange = range) }
    }

    fun openProPrompt() {
        _uiState.update { it.copy(showProPrompt = true) }
    }

    fun dismissProPrompt() {
        _uiState.update { it.copy(showProPrompt = false) }
    }

    /** 回前台时复核订阅态：若由免费升级为 PRO，自动重拉 365 天完整报表 */
    fun refreshSubscriptionOnResume() {
        if (_uiState.value.isLoading) return
        viewModelScope.launch {
            val sub = authRepository.getSubscriptionStatus()
            val nowPremium = (sub as? Result.Success)?.data?.let {
                Permissions.isMember(it.role)
            } ?: return@launch
            val wasPremium = _uiState.value.isPremium
            if (nowPremium != wasPremium) {
                _uiState.update { it.copy(isPremium = nowPremium) }
                if (nowPremium) load()
            }
        }
    }

    private fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val (reportRes, subRes) = coroutineScope {
                val r = async { authRepository.getLearningReport() }
                val s = async { authRepository.getSubscriptionStatus() }
                r.await() to s.await()
            }
            val isPremium = (subRes as? Result.Success)?.data?.let {
                Permissions.isMember(it.role)
            } ?: _uiState.value.isPremium

            when (reportRes) {
                is Result.Success -> _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = null,
                        isPremium = isPremium,
                        report = reportRes.data
                    )
                }
                is Result.Error -> _uiState.update {
                    it.copy(isLoading = false, error = reportRes.message, isPremium = isPremium)
                }
                Result.NetworkError -> _uiState.update {
                    it.copy(isLoading = false, error = "网络连接失败，请稍后重试", isPremium = isPremium)
                }
            }
        }
    }
}
