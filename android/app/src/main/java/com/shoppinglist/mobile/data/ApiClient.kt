package com.shoppinglist.mobile.data

import android.os.Build
import com.google.gson.Gson
import com.google.gson.JsonParseException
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
import java.io.IOException

internal class SessionRefreshException(message: String, cause: Throwable? = null) : IOException(message, cause)

object ApiClient {
    private val refreshLock = Any()
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val gson = Gson()
    private val refreshClient = OkHttpClient.Builder().followRedirects(false).build()

    fun create(baseUrl: String, tokenStore: SessionTokenStore? = null, stream: Boolean = false): ShoppingApi {
        val normalizedBaseUrl = normalizeBaseUrl(baseUrl)
        val sessionVersion = tokenStore?.sessionVersion
        val clientBuilder = OkHttpClient.Builder()
        if (stream) clientBuilder.readTimeout(35, java.util.concurrent.TimeUnit.SECONDS)
        if (tokenStore != null) {
            clientBuilder.addInterceptor { chain ->
                val request = chain.request()
                val authorization = request.header("Authorization")
                val updatedRequest = if (authorization?.startsWith("Bearer ") == true) {
                    val token = synchronized(tokenStore) {
                        tokenStore.loadToken().takeIf { tokenStore.sessionVersion == sessionVersion }
                    } ?: throw IOException("Сессия изменена")
                    request.withBearerToken(token)
                } else request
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
            clientBuilder.authenticator(SessionAuthenticator(normalizedBaseUrl, tokenStore, checkNotNull(sessionVersion)))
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
        private val tokenStore: SessionTokenStore,
        private val sessionVersion: Long
    ) : Authenticator {
        override fun authenticate(route: Route?, response: Response): Request? {
            if (responseCount(response) >= 2) return null
            val requestToken = response.request.header("Authorization")
                ?.removePrefix("Bearer ")
                ?.takeIf { it.isNotBlank() }
                ?: return null

            return synchronized(refreshLock) {
                val refreshToken = synchronized(tokenStore) {
                    if (tokenStore.sessionVersion != sessionVersion) return null
                    val currentToken = tokenStore.loadToken() ?: return null
                    if (currentToken != requestToken) return response.request.withBearerToken(currentToken)
                    tokenStore.loadRefreshToken()
                } ?: return null
                val tokens = refreshTokens(baseUrl, refreshToken) ?: return null
                synchronized(tokenStore) {
                    if (tokenStore.sessionVersion != sessionVersion) return null
                    tokenStore.saveTokens(tokens.access_token, tokens.refresh_token ?: refreshToken)
                    response.request.withBearerToken(tokens.access_token)
                }
            }
        }
    }

    private fun refreshTokens(
        baseUrl: String,
        refreshToken: String
    ): TokenResponse? {
        try {
            val request = Request.Builder()
                .url("${baseUrl}auth/refresh")
                .header("X-Client-App", "shopping-list-android")
                .header("X-Client-Version", BuildConfig.VERSION_NAME)
                .post(gson.toJson(RefreshTokenRequest(refreshToken)).toRequestBody(jsonMediaType))
                .build()
            return refreshClient.newCall(request).execute().use { response ->
                if (response.code == 401) return@use null
                if (response.code == 403 && isDisabledAccount(response.body?.string())) return@use null
                if (!response.isSuccessful) {
                    throw SessionRefreshException("Не удалось обновить вход (HTTP ${response.code}). Повторите синхронизацию.")
                }
                val tokens = response.body?.string()?.let { gson.fromJson(it, TokenResponse::class.java) }
                if (tokens?.access_token.isNullOrBlank()) {
                    throw SessionRefreshException("Сервер не вернул токен входа. Повторите синхронизацию.")
                }
                tokens
            }
        } catch (error: SessionRefreshException) {
            throw error
        } catch (error: IOException) {
            throw SessionRefreshException("Не удалось обновить вход. Повторите синхронизацию.", error)
        } catch (error: JsonParseException) {
            throw SessionRefreshException("Не удалось прочитать ответ при обновлении входа.", error)
        }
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

internal fun isDisabledAccount(body: String?): Boolean {
    val detail = runCatching {
        Gson().fromJson(body, AccountError::class.java)?.detail
    }.getOrNull()
    return detail == "Учетная запись отключена"
}

private data class AccountError(val detail: String?)
