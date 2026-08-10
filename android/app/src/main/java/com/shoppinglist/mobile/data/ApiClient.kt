package com.shoppinglist.mobile.data

import android.os.Build
import com.google.gson.Gson
import com.shoppinglist.mobile.BuildConfig
import com.shoppinglist.mobile.data.local.SessionTokenStore
import com.shoppinglist.mobile.data.local.normalizeServerUrl
import okhttp3.Authenticator
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

object ApiClient {
    private val refreshLock = Any()
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val gson = Gson()
    private val refreshClient = OkHttpClient()

    fun create(baseUrl: String, tokenStore: SessionTokenStore? = null): ShoppingApi {
        val normalizedBaseUrl = normalizeBaseUrl(baseUrl)
        val clientBuilder = OkHttpClient.Builder()
        if (tokenStore != null) {
            clientBuilder.addInterceptor { chain ->
                val request = chain.request()
                val currentToken = tokenStore.loadToken()
                val authorization = request.header("Authorization")
                val updatedRequest = if (
                    !currentToken.isNullOrBlank() &&
                    authorization?.startsWith("Bearer ") == true &&
                    authorization != "Bearer $currentToken"
                ) {
                    request.withBearerToken(currentToken)
                } else {
                    request
                }
                chain.proceed(updatedRequest)
            }
        }
        clientBuilder.addInterceptor { chain ->
            chain.proceed(
                chain.request().newBuilder()
                    .header("X-Client-App", "shopping-list-android")
                    .header("X-Client-Version", BuildConfig.VERSION_NAME)
                    .header("X-Client-Version-Code", BuildConfig.VERSION_CODE.toString())
                    .header("X-Client-Platform", "android")
                    .header("X-Client-Os-Version", Build.VERSION.RELEASE.orEmpty())
                    .build()
            )
        }
        if (tokenStore != null) {
            clientBuilder.authenticator(SessionAuthenticator(normalizedBaseUrl, tokenStore))
        }
        addDebugLogging(clientBuilder)
        val client = clientBuilder.build()

        return Retrofit.Builder()
            .baseUrl(normalizedBaseUrl)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ShoppingApi::class.java)
    }

    private fun normalizeBaseUrl(baseUrl: String): String {
        val normalized = normalizeServerUrl(baseUrl)
        require(normalized.isNotBlank()) { "Укажите адрес сервера" }
        return if (normalized.endsWith("/")) normalized else "$normalized/"
    }

    private class SessionAuthenticator(
        private val baseUrl: String,
        private val tokenStore: SessionTokenStore
    ) : Authenticator {
        override fun authenticate(route: Route?, response: Response): Request? {
            if (responseCount(response) >= 2) return null
            val requestToken = response.request.header("Authorization")
                ?.removePrefix("Bearer ")
                ?.takeIf { it.isNotBlank() }
                ?: return null

            return synchronized(refreshLock) {
                val currentToken = tokenStore.loadToken()
                if (!currentToken.isNullOrBlank() && currentToken != requestToken) {
                    return@synchronized response.request.withBearerToken(currentToken)
                }

                val refreshToken = tokenStore.loadRefreshToken() ?: return@synchronized null
                val refreshedToken = refreshTokens(baseUrl, refreshToken, tokenStore) ?: return@synchronized null
                response.request.withBearerToken(refreshedToken)
            }
        }
    }

    private fun refreshTokens(
        baseUrl: String,
        refreshToken: String,
        tokenStore: SessionTokenStore
    ): String? {
        return runCatching {
            val request = Request.Builder()
                .url("${baseUrl}auth/refresh")
                .header("X-Client-App", "shopping-list-android")
                .header("X-Client-Version", BuildConfig.VERSION_NAME)
                .post(gson.toJson(RefreshTokenRequest(refreshToken)).toRequestBody(jsonMediaType))
                .build()
            refreshClient.newCall(request).execute().use { response ->
                if (response.code == 401 || response.code == 403) {
                    tokenStore.clearToken()
                    return@use null
                }
                if (!response.isSuccessful) return@use null
                val tokens = response.body?.string()?.let { gson.fromJson(it, TokenResponse::class.java) }
                    ?: return@use null
                tokenStore.saveTokens(tokens.access_token, tokens.refresh_token)
                tokens.access_token
            }
        }.getOrNull()
    }

    private fun Request.withBearerToken(token: String): Request {
        return newBuilder().header("Authorization", "Bearer $token").build()
    }

    private fun responseCount(response: Response): Int {
        var count = 1
        var prior = response.priorResponse
        while (prior != null) {
            count++
            prior = prior.priorResponse
        }
        return count
    }
}
