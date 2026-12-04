package com.shoppinglist.mobile.data

import com.shoppinglist.mobile.data.local.SessionTokenStore
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException

class ApiClientTest {
    @Test
    fun expiredAccessTokenIsRefreshedAndOriginalRequestIsRetried() = runBlocking {
        val tokenStore = FakeTokenStore("expired-access", "valid-refresh")
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return when (request.path) {
                    "/auth/refresh" -> {
                        assertEquals("{\"refresh_token\":\"valid-refresh\"}", request.body.readUtf8())
                        MockResponse().setResponseCode(200).setBody(
                            """{"access_token":"new-access","refresh_token":"new-refresh","token_type":"bearer"}"""
                        )
                    }
                    "/sync" -> {
                        if (request.getHeader("Authorization") == "Bearer new-access") {
                            MockResponse().setResponseCode(200).setBody("""{"lists":[]}""")
                        } else {
                            MockResponse().setResponseCode(401).setBody("""{"detail":"expired"}""")
                        }
                    }
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()

        try {
            val response = ApiClient.create(server.url("/").toString(), tokenStore)
                .sync("Bearer expired-access")

            assertEquals(emptyList<ShoppingListDto>(), response.lists)
            assertEquals("new-access", tokenStore.accessToken)
            assertEquals("new-refresh", tokenStore.refreshToken)
            assertEquals(3, server.requestCount)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun oldSessionWithoutRefreshTokenReturnsUnauthorizedWithoutLoop() = runBlocking {
        val tokenStore = FakeTokenStore("expired-access", null)
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"detail":"expired"}"""))
        server.start()

        try {
            val error = runCatching {
                ApiClient.create(server.url("/").toString(), tokenStore)
                    .sync("Bearer expired-access")
            }.exceptionOrNull()

            assertEquals(401, (error as HttpException).code())
            assertEquals(1, server.requestCount)
            assertNull(tokenStore.refreshToken)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun temporaryRefreshErrorDoesNotBecomeUnauthorizedOrClearTokens() = runBlocking {
        val tokenStore = FakeTokenStore("expired-access", "valid-refresh")
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(401))
        server.enqueue(MockResponse().setResponseCode(503))
        server.start()
        try {
            val error = runCatching {
                ApiClient.create(server.url("/").toString(), tokenStore).sync("Bearer expired-access")
            }.exceptionOrNull()
            assertTrue(error is SessionRefreshException)
            assertEquals("expired-access", tokenStore.accessToken)
            assertEquals("valid-refresh", tokenStore.refreshToken)
            assertEquals(2, server.requestCount)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun previousClientCannotUseCredentialsFromAnotherSession() = runBlocking {
        val tokenStore = FakeTokenStore("old-access", "old-refresh")
        val server = MockWebServer()
        server.start()
        try {
            val oldApi = ApiClient.create(server.url("/").toString(), tokenStore)
            tokenStore.clearToken()
            tokenStore.saveTokens("new-access", "new-refresh")
            val error = runCatching { oldApi.sync("Bearer old-access") }.exceptionOrNull()
            assertTrue(error is java.io.IOException)
            assertEquals(0, server.requestCount)
        } finally {
            server.shutdown()
        }
    }

    private class FakeTokenStore(
        var accessToken: String?,
        var refreshToken: String?
    ) : SessionTokenStore {
        override var sessionVersion: Long = 0
            private set
        override fun loadToken(): String? = accessToken

        override fun loadRefreshToken(): String? = refreshToken

        override fun saveTokens(accessToken: String, refreshToken: String?) {
            this.accessToken = accessToken
            this.refreshToken = refreshToken
        }

        override fun clearToken() {
            sessionVersion++
            accessToken = null
            refreshToken = null
        }
    }
}
