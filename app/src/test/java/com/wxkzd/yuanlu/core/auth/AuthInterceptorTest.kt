package com.wxkzd.yuanlu.core.auth

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AuthInterceptorTest {

    private class FakeTokenStorage(var current: String? = null) {
        val clearIfCurrentArgs = mutableListOf<String>()

        fun read(): String? = current

        fun clearIfCurrent(token: String) {
            clearIfCurrentArgs += token
            if (current == token) {
                current = null
            }
        }
    }

    private fun clientWith(
        storage: FakeTokenStorage,
        handler: (Request) -> Response
    ): OkHttpClient {
        val authInterceptor = AuthInterceptor(
            readToken = { storage.read() },
            clearTokenIfCurrent = { storage.clearIfCurrent(it) }
        )
        return OkHttpClient.Builder()
            .addInterceptor(authInterceptor)
            .addInterceptor { chain -> handler(chain.request()) }
            .build()
    }

    private fun jsonResponse(request: Request, code: Int, body: String = "{}"): Response {
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("HTTP $code")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()
    }

    @Test
    fun `attaches bearer and client header when logged in and omits bearer for guest`() {
        val storage = FakeTokenStorage("jwt-alpha")
        var capturedAuth: String? = null
        var capturedClient: String? = null
        val client = clientWith(storage) { req ->
            capturedAuth = req.header("Authorization")
            capturedClient = req.header("X-Client")
            jsonResponse(req, 200)
        }

        client.newCall(Request.Builder().url("https://www.wxkzd.com/api/user/subscription/status").build())
            .execute().close()
        assertEquals("Bearer jwt-alpha", capturedAuth)
        assertEquals("android", capturedClient)

        storage.current = null
        client.newCall(Request.Builder().url("https://www.wxkzd.com/api/podcast/list").build())
            .execute().close()
        assertNull(capturedAuth)
        assertEquals("android", capturedClient)
    }

    @Test
    fun `401 on non-auth endpoint clears matching active token`() {
        val storage = FakeTokenStorage("jwt-expired")
        val client = clientWith(storage) { req ->
            jsonResponse(req, 401, """{"error":"Unauthorized"}""")
        }

        client.newCall(Request.Builder().url("https://www.wxkzd.com/api/user/subscription/status").build())
            .execute().close()

        assertNull(storage.current)
        assertEquals(listOf("jwt-expired"), storage.clearIfCurrentArgs)
    }

    @Test
    fun `delayed 401 from previous session does not clear newly logged in token`() {
        val storage = FakeTokenStorage("jwt-old")
        val client = clientWith(storage) { req ->
            // 模拟请求发出后用户切换账号，旧请求随后才返回 401
            storage.current = "jwt-new"
            jsonResponse(req, 401, """{"error":"Unauthorized"}""")
        }

        client.newCall(Request.Builder().url("https://www.wxkzd.com/api/user/subscription/status").build())
            .execute().close()

        assertEquals("jwt-new", storage.current)
        assertEquals(listOf("jwt-old"), storage.clearIfCurrentArgs)
    }

    @Test
    fun `business 403 does not clear active token`() {
        val storage = FakeTokenStorage("jwt-free-user")
        val client = clientWith(storage) { req ->
            jsonResponse(req, 403, """{"error":"PREMIUM_REQUIRED"}""")
        }

        client.newCall(Request.Builder().url("https://www.wxkzd.com/api/episode/download").build())
            .execute().close()

        assertEquals("jwt-free-user", storage.current)
        assertEquals(emptyList<String>(), storage.clearIfCurrentArgs)
    }

    @Test
    fun `401 on auth endpoint does not clear active token`() {
        val storage = FakeTokenStorage("jwt-valid")
        val client = clientWith(storage) { req ->
            jsonResponse(req, 401, """{"success":false,"error":"邮箱或密码错误"}""")
        }

        client.newCall(Request.Builder().url("https://www.wxkzd.com/api/auth/mobile/token").build())
            .execute().close()

        assertEquals("jwt-valid", storage.current)
        assertEquals(emptyList<String>(), storage.clearIfCurrentArgs)
    }

    @Test
    fun `401 on unauthenticated request does not clear token saved later`() {
        val storage = FakeTokenStorage(null)
        val client = clientWith(storage) { req ->
            storage.current = "jwt-just-logged-in"
            jsonResponse(req, 401, """{"error":"Unauthorized"}""")
        }

        client.newCall(Request.Builder().url("https://www.wxkzd.com/api/user/subscription/status").build())
            .execute().close()

        assertEquals("jwt-just-logged-in", storage.current)
        assertEquals(emptyList<String>(), storage.clearIfCurrentArgs)
    }
}
