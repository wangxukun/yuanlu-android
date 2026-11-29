package com.wxkzd.yuanlu.core.network

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class ApiResponse<T>(
    val success: Boolean,
    val data: T? = null,
    val error: String? = null,
    val code: Int? = null,
)

sealed class Result<out T> {
    data class Success<T>(val data: T) : Result<T>()
    data class Error(
        val code: Int,
        val message: String,
        val errorCode: String? = null
    ) : Result<Nothing>()
    object NetworkError : Result<Nothing>()
}
