package com.wxkzd.yuanlu.feature.learningpath

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.domain.model.LearningPathSummary
import com.wxkzd.yuanlu.domain.repository.AuthRepository
import com.wxkzd.yuanlu.domain.repository.ContentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** 列表页双 Tab（对齐 Web LearningPathsClient 的 my-paths / official） */
enum class LearningPathsTab(val label: String) {
    MINE("我的集合"),
    DISCOVER("发现")
}

data class LearningPathsUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val activeTab: LearningPathsTab = LearningPathsTab.MINE,
    val searchQuery: String = "",
    val myPaths: List<LearningPathSummary> = emptyList(),
    val publicPaths: List<LearningPathSummary> = emptyList(),
    /** 动态订阅态（对齐 GET /api/user/subscription/status） */
    val isPremium: Boolean = false,
    /** 创建路径提交在途（弹窗按钮转圈/防重复提交） */
    val isSubmitting: Boolean = false,
    /** 手动创建路径弹窗开关与预填名称（AI 生成失败回退时自动预填） */
    val isCreateDialogOpen: Boolean = false,
    val prefilledCreateName: String = "",
    /** AI 生成路径弹窗开关与在途状态 */
    val isAiDialogOpen: Boolean = false,
    val isAiGenerating: Boolean = false,
    /** PRO 会员权益提示弹窗（配额超限 / AI 生成） */
    val proPromptSource: String? = null,
    val proPromptTitle: String? = null,
    val proPromptMessage: String? = null
) {
    val activePaths: List<LearningPathSummary>
        get() = if (activeTab == LearningPathsTab.DISCOVER) publicPaths else myPaths

    /** 本地搜索（对齐 Web：按路径名忽略大小写包含匹配） */
    val filteredPaths: List<LearningPathSummary>
        get() = activePaths.filter {
            it.pathName.lowercase().contains(searchQuery.trim().lowercase())
        }
}

/**
 * 「学习路径」列表页（复刻 Web /library/learning-paths 与小程序 pages/library/paths）：
 * 我的集合/发现双 Tab + 本地搜索 + 免费 1 条路径配额校验 + PRO AI 生成路径（失败回退手动创建）+ 创建路径弹窗；
 * 我的集合、发现与订阅态并行拉取，LearningPathCenter 驱动跨页静默刷新。
 */
@HiltViewModel
class LearningPathsViewModel @Inject constructor(
    private val contentRepository: ContentRepository,
    private val learningPathCenter: LearningPathCenter,
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(LearningPathsUiState())
    val uiState: StateFlow<LearningPathsUiState> = _uiState.asStateFlow()

    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()

    init {
        load()
        // 详情页（或本页）任一路径变更后静默刷新，保留当前 Tab 与搜索词
        viewModelScope.launch {
            learningPathCenter.revision.drop(1).collect {
                if (!_uiState.value.isLoading) load(silent = true)
            }
        }
    }

    fun selectTab(tab: LearningPathsTab) {
        if (_uiState.value.activeTab == tab) return
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun refresh() {
        _uiState.update { it.copy(isRefreshing = true) }
        load(silent = true)
    }

    fun retry() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        load()
    }

    /** 点击「创建新路径」：免费用户超过 1 条时前置拦截并提示升级 PRO */
    fun requestOpenCreateDialog() {
        val s = _uiState.value
        if (!s.isPremium && s.myPaths.size >= FREE_PATH_LIMIT) {
            _uiState.update {
                it.copy(
                    proPromptSource = "path_quota",
                    proPromptTitle = "免费路径配额已满",
                    proPromptMessage = "免费用户最多创建 $FREE_PATH_LIMIT 条学习路径（当前已有 ${s.myPaths.size} 条），升级 PRO 解锁无限路径。"
                )
            }
            return
        }
        _uiState.update { it.copy(isCreateDialogOpen = true, prefilledCreateName = "") }
    }

    fun dismissCreateDialog() {
        if (_uiState.value.isSubmitting) return
        _uiState.update { it.copy(isCreateDialogOpen = false, prefilledCreateName = "") }
    }

    /** 点击「AI 生成路径」：非 PRO 引导升级，PRO 打开 AI 主题输入弹窗 */
    fun requestOpenAiDialog() {
        if (!_uiState.value.isPremium) {
            _uiState.update {
                it.copy(
                    proPromptSource = "path_ai_generate",
                    proPromptTitle = "PRO 专属 · AI 生成路径",
                    proPromptMessage = "输入你想学习的主题，AI 将自动筛选匹配剧集并编排专属学习路径。升级 PRO 即可解锁。"
                )
            }
            return
        }
        _uiState.update { it.copy(isAiDialogOpen = true) }
    }

    fun dismissAiDialog() {
        if (_uiState.value.isAiGenerating) return
        _uiState.update { it.copy(isAiDialogOpen = false) }
    }

    fun dismissProPrompt() {
        _uiState.update { it.copy(proPromptSource = null, proPromptTitle = null, proPromptMessage = null) }
    }

    /**
     * AI 生成学习路径（PRO 专属）：
     * - 成功：关闭弹窗、切到「我的集合」、Toast 并静默刷新；
     * - 403：关闭弹窗并弹 PRO 升级提示；
     * - 422/429/503/断网/其他失败：Toast 原因并自动回退到手动创建弹窗（预填主题前 50 字）。
     */
    fun generateAiPath(topic: String) {
        if (_uiState.value.isAiGenerating) return
        val trimmed = topic.trim()
        if (trimmed.isEmpty()) {
            _toast.value = "请输入学习主题"
            return
        }
        _uiState.update { it.copy(isAiGenerating = true) }
        viewModelScope.launch {
            when (val result = contentRepository.generateLearningPath(trimmed)) {
                is Result.Success -> {
                    _uiState.update {
                        it.copy(
                            isAiGenerating = false,
                            isAiDialogOpen = false,
                            activeTab = LearningPathsTab.MINE
                        )
                    }
                    _toast.value = "AI 已生成「${result.data.pathName}」（${result.data.itemCount} 集）"
                    learningPathCenter.notifyChanged()
                }
                is Result.Error -> {
                    if (result.code == 403) {
                        _uiState.update {
                            it.copy(
                                isAiGenerating = false,
                                isAiDialogOpen = false,
                                proPromptSource = "path_ai_generate",
                                proPromptTitle = "PRO 专属 · AI 生成路径",
                                proPromptMessage = result.message.ifBlank {
                                    "AI 生成学习路径为 PRO 会员专属功能，升级 PRO 即可解锁。"
                                }
                            )
                        }
                    } else {
                        _toast.value = result.message
                        _uiState.update {
                            it.copy(
                                isAiGenerating = false,
                                isAiDialogOpen = false,
                                isCreateDialogOpen = true,
                                prefilledCreateName = trimmed.take(50)
                            )
                        }
                    }
                }
                Result.NetworkError -> {
                    _toast.value = "网络超时或连接失败，已为你切换到手动创建"
                    _uiState.update {
                        it.copy(
                            isAiGenerating = false,
                            isAiDialogOpen = false,
                            isCreateDialogOpen = true,
                            prefilledCreateName = trimmed.take(50)
                        )
                    }
                    // 超时不确定服务端是否已落库，顺手静默刷新避免重复创建
                    load(silent = true)
                }
            }
        }
    }

    /**
     * 创建路径（创建弹窗提交）：成功后切到「我的集合」并回调 [onCreated] 关闭弹窗，
     * 403 配额超限时关闭弹窗并弹出 PRO 升级提示。
     */
    fun createPath(
        pathName: String,
        description: String?,
        isPublic: Boolean,
        onCreated: () -> Unit = {}
    ) {
        if (_uiState.value.isSubmitting) return
        val name = pathName.trim()
        if (name.isEmpty()) {
            _toast.value = "请输入路径名称"
            return
        }
        _uiState.update { it.copy(isSubmitting = true) }
        viewModelScope.launch {
            when (val result = contentRepository.createLearningPath(name, description, isPublic)) {
                is Result.Success -> {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            isCreateDialogOpen = false,
                            prefilledCreateName = "",
                            activeTab = LearningPathsTab.MINE
                        )
                    }
                    _toast.value = "路径已创建"
                    onCreated()
                    learningPathCenter.notifyChanged()
                }
                is Result.Error -> {
                    if (result.code == 403) {
                        _uiState.update {
                            it.copy(
                                isSubmitting = false,
                                isCreateDialogOpen = false,
                                prefilledCreateName = "",
                                proPromptSource = "path_quota",
                                proPromptTitle = "免费路径配额已满",
                                proPromptMessage = result.message.ifBlank {
                                    "免费用户最多创建 $FREE_PATH_LIMIT 条学习路径，升级 PRO 解锁无限路径。"
                                }
                            )
                        }
                    } else {
                        _uiState.update { it.copy(isSubmitting = false) }
                        _toast.value = result.message
                    }
                }
                Result.NetworkError -> {
                    _uiState.update { it.copy(isSubmitting = false) }
                    _toast.value = "网络连接失败，请稍后重试"
                }
            }
        }
    }

    fun consumeToast() {
        _toast.value = null
    }

    private fun load(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) _uiState.update { it.copy(isLoading = true, error = null) }
            val (mineResult, publicResult, subResult) = coroutineScope {
                val mine = async { contentRepository.getMyLearningPaths() }
                val public = async { contentRepository.getPublicLearningPaths() }
                val sub = async { authRepository.getSubscriptionStatus() }
                Triple(mine.await(), public.await(), sub.await())
            }
            val resolvedPremium = (subResult as? Result.Success)?.data?.let {
                com.wxkzd.yuanlu.core.auth.Permissions.isMember(it.role)
            } ?: _uiState.value.isPremium
            val errorMessage = when {
                mineResult is Result.Error -> mineResult.message
                publicResult is Result.Error -> publicResult.message
                mineResult is Result.NetworkError || publicResult is Result.NetworkError -> "网络连接失败"
                else -> null
            }
            when {
                errorMessage == null -> _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = null,
                        isPremium = resolvedPremium,
                        myPaths = (mineResult as Result.Success).data,
                        publicPaths = (publicResult as Result.Success).data
                    )
                }
                // 静默刷新失败保留旧数据，仅提示（不打断浏览）
                silent -> {
                    _uiState.update { it.copy(isRefreshing = false, isPremium = resolvedPremium) }
                    _toast.value = errorMessage
                }
                else -> _uiState.update {
                    it.copy(isLoading = false, isRefreshing = false, error = errorMessage)
                }
            }
        }
    }

    companion object {
        const val FREE_PATH_LIMIT = 1
    }
}
