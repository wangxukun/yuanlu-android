package com.wxkzd.yuanlu.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wxkzd.yuanlu.core.auth.TokenSource
import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.domain.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ContactSupportUiState(
    val email: String = "",
    val subject: String = "",
    val message: String = "",
    val emailError: String? = null,
    val subjectError: String? = null,
    val messageError: String? = null,
    val emailTouched: Boolean = false,
    val subjectTouched: Boolean = false,
    val messageTouched: Boolean = false,
    val isSubmitting: Boolean = false,
    val submitted: Boolean = false
) {
    val isFormValid: Boolean
        get() = ContactFormValidator.isFormValid(email, subject, message)

    val anyTouched: Boolean
        get() = emailTouched || subjectTouched || messageTouched
}

/** 表单校验纯逻辑（与小程序 pages/contact/index.js & Web contactSchema 逐项一致） */
object ContactFormValidator {
    private val EMAIL_REGEX = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")

    fun validateEmail(value: String): String? = when {
        value.isEmpty() -> "邮箱不能为空"
        !EMAIL_REGEX.matches(value) -> "请输入有效的邮箱地址"
        else -> null
    }

    fun validateSubject(value: String): String? = when {
        value.isEmpty() -> "主题不能为空"
        value.length > 50 -> "主题不能超过50个字符"
        else -> null
    }

    fun validateMessage(value: String): String? = when {
        value.length < 10 -> "留言内容至少需要10个字符"
        value.length > 1000 -> "留言内容不能超过1000个字符"
        else -> null
    }

    fun isFormValid(email: String, subject: String, message: String): Boolean =
        validateEmail(email) == null &&
            validateSubject(subject) == null &&
            validateMessage(message) == null
}

@HiltViewModel
class ContactSupportViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val tokenSource: TokenSource
) : ViewModel() {

    private val _uiState = MutableStateFlow(ContactSupportUiState())
    val uiState: StateFlow<ContactSupportUiState> = _uiState.asStateFlow()

    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()

    init {
        // 已登录用户自动预填邮箱（对齐小程序 pages/contact onLoad，仍可编辑）
        viewModelScope.launch {
            val token = tokenSource.tokenFlow.firstOrNull()
            if (!token.isNullOrBlank()) {
                val res = authRepository.getProfile()
                val email = (res as? Result.Success)?.data?.email
                if (!email.isNullOrBlank() && _uiState.value.email.isEmpty()) {
                    _uiState.update { it.copy(email = email) }
                }
            }
        }
    }

    fun updateEmail(value: String) {
        _uiState.update { s ->
            val err = if (s.emailTouched || s.emailError != null) {
                ContactFormValidator.validateEmail(value)
            } else null
            s.copy(email = value, emailError = err)
        }
    }

    fun blurEmail() {
        _uiState.update { s ->
            s.copy(emailTouched = true, emailError = ContactFormValidator.validateEmail(s.email))
        }
    }

    fun updateSubject(value: String) {
        val clipped = value.take(50)
        _uiState.update { s ->
            val err = if (s.subjectTouched || s.subjectError != null) {
                ContactFormValidator.validateSubject(clipped)
            } else null
            s.copy(subject = clipped, subjectError = err)
        }
    }

    fun blurSubject() {
        _uiState.update { s ->
            s.copy(subjectTouched = true, subjectError = ContactFormValidator.validateSubject(s.subject))
        }
    }

    fun updateMessage(value: String) {
        val clipped = value.take(1000)
        _uiState.update { s ->
            val err = if (s.messageTouched || s.messageError != null) {
                ContactFormValidator.validateMessage(clipped)
            } else null
            s.copy(message = clipped, messageError = err)
        }
    }

    fun blurMessage() {
        _uiState.update { s ->
            s.copy(messageTouched = true, messageError = ContactFormValidator.validateMessage(s.message))
        }
    }

    fun submit() {
        val s = _uiState.value
        if (s.isSubmitting) return
        val eErr = ContactFormValidator.validateEmail(s.email)
        val sErr = ContactFormValidator.validateSubject(s.subject)
        val mErr = ContactFormValidator.validateMessage(s.message)
        if (eErr != null || sErr != null || mErr != null) {
            _uiState.update {
                it.copy(
                    emailTouched = true,
                    subjectTouched = true,
                    messageTouched = true,
                    emailError = eErr,
                    subjectError = sErr,
                    messageError = mErr
                )
            }
            _toast.value = "请修正表单中的错误"
            return
        }
        _uiState.update { it.copy(isSubmitting = true) }
        viewModelScope.launch {
            when (val res = authRepository.submitContact(s.email.trim(), s.subject.trim(), s.message.trim())) {
                is Result.Success -> {
                    _uiState.update { it.copy(isSubmitting = false, submitted = true) }
                    _toast.value = "留言已发送！我们会尽快回复您。"
                }
                is Result.Error -> {
                    _uiState.update { it.copy(isSubmitting = false) }
                    _toast.value = res.message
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
}
