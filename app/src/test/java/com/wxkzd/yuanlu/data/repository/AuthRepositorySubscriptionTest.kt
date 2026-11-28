package com.wxkzd.yuanlu.data.repository

import com.wxkzd.yuanlu.core.network.NetworkModule
import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.data.remote.AuthApi
import com.wxkzd.yuanlu.domain.repository.SubscriptionStatus
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.IOException

class AuthRepositorySubscriptionTest {

    private fun authApiReturning(handler: () -> Response): AuthApi {
        val client = OkHttpClient.Builder()
            .addInterceptor { handler() }
            .build()
        return Retrofit.Builder()
            .baseUrl("https://www.wxkzd.com/")
            .client(client)
            .addConverterFactory(NetworkModule.provideJson().asConverterFactory("application/json".toMediaType()))
            .build()
            .create(AuthApi::class.java)
    }

    private fun jsonResponse(code: Int, body: String): Response {
        val request = okhttp3.Request.Builder()
            .url("https://www.wxkzd.com/api/user/subscription/status")
            .build()
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("HTTP $code")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()
    }

    @Test
    fun `parses active premium payload with expiry fields and ignores unknown keys`() = runTest {
        val api = authApiReturning {
            jsonResponse(
                200,
                """{"role":"PREMIUM","expiryDate":"2027年1月1日","expiryAt":"2027-01-01T00:00:00.000Z","extra":"ignored"}"""
            )
        }

        val result = fetchSubscriptionStatus(api)
        assertEquals(
            Result.Success(SubscriptionStatus("PREMIUM", "2027年1月1日", "2027-01-01T00:00:00.000Z")),
            result
        )
    }

    @Test
    fun `parses admin and expired user payloads with nullable or omitted expiry fields`() = runTest {
        val adminApi = authApiReturning {
            jsonResponse(200, """{"role":"ADMIN","expiryDate":null,"expiryAt":null}""")
        }
        assertEquals(
            Result.Success(SubscriptionStatus("ADMIN", null, null)),
            fetchSubscriptionStatus(adminApi)
        )

        val expiredApi = authApiReturning {
            jsonResponse(200, """{"role":"USER"}""")
        }
        assertEquals(
            Result.Success(SubscriptionStatus("USER", null, null)),
            fetchSubscriptionStatus(expiredApi)
        )
    }

    @Test
    fun `maps http 401 403 404 500 to Result Error with server message`() = runTest {
        val cases = listOf(
            401 to """{"error":"Unauthorized"}""" to "Unauthorized",
            403 to """{"error":"权限不足"}""" to "权限不足",
            404 to """{"error":"User not found"}""" to "User not found",
            500 to """{"error":"Internal Server Error"}""" to "Internal Server Error"
        )
        for ((codeAndBody, expectedMessage) in cases) {
            val (code, body) = codeAndBody
            val api = authApiReturning { jsonResponse(code, body) }
            val result = fetchSubscriptionStatus(api)
            assertEquals(Result.Error(code, expectedMessage), result)
        }
    }

    @Test
    fun `maps io exception to NetworkError and invalid json to format Error`() = runTest {
        val offlineApi = authApiReturning { throw IOException("offline") }
        assertEquals(Result.NetworkError, fetchSubscriptionStatus(offlineApi))

        val malformedApi = authApiReturning { jsonResponse(200, """{"unexpected":true}""") }
        val result = fetchSubscriptionStatus(malformedApi)
        assertTrue(result is Result.Error)
        assertEquals(0, (result as Result.Error).code)
        assertEquals("订阅状态格式无效", result.message)
    }
}
