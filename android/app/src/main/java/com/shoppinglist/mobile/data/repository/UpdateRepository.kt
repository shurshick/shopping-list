package com.shoppinglist.mobile.data.repository

import android.content.Context
import com.shoppinglist.mobile.BuildConfig
import com.shoppinglist.mobile.data.local.UpdatePreferences
import com.shoppinglist.mobile.data.remote.UpdateApi
import com.shoppinglist.mobile.data.remote.GitHubReleaseDto
import com.shoppinglist.mobile.domain.model.AppUpdateInfo
import com.shoppinglist.mobile.domain.model.VersionComparator
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import kotlinx.coroutines.CancellationException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class UpdateRepository(
    context: Context,
    private val preferences: UpdatePreferences = UpdatePreferences(context.applicationContext),
    private val api: UpdateApi = createApi()
) {
    suspend fun checkForUpdate(
        currentVersion: String = BuildConfig.VERSION_NAME,
        manual: Boolean = false
    ): AppUpdateInfo? {
        return try {
            availableUpdate(api.latestRelease(), currentVersion, manual, preferences::isDismissed)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }
    }

    fun dismissUpdate(version: String) {
        preferences.dismissVersion(version)
    }

    companion object {
        private fun createApi(): UpdateApi {
            val client = OkHttpClient.Builder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(5, TimeUnit.SECONDS)
                .writeTimeout(5, TimeUnit.SECONDS)
                .addInterceptor { chain ->
                    chain.proceed(
                        chain.request().newBuilder()
                            .header("Accept", "application/vnd.github+json")
                            .header("User-Agent", "shopping-list-android/${BuildConfig.VERSION_NAME}")
                            .build()
                    )
                }
                .build()

            return Retrofit.Builder()
                .baseUrl("https://api.github.com/")
                .client(client)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(UpdateApi::class.java)
        }
    }
}

internal fun availableUpdate(
    release: GitHubReleaseDto,
    currentVersion: String,
    manual: Boolean,
    isDismissed: (String) -> Boolean
): AppUpdateInfo? {
    val version = release.tag_name?.takeIf { it.isNotBlank() } ?: return null
    if (!VersionComparator.isNewer(version, currentVersion)) return null
    if (!manual && isDismissed(version)) return null

    val name = "shopping-list-android-$version.apk"
    val asset = release.assets.orEmpty().firstOrNull { it.name == name } ?: return null
    val url = asset.browser_download_url?.toHttpUrlOrNull() ?: return null
    if (!url.isHttps || url.host != "github.com" || url.port != 443 ||
        url.pathSegments != listOf("shurshick", "shopping-list", "releases", "download", version, name) ||
        url.username.isNotEmpty() || url.password.isNotEmpty()
    ) return null
    return AppUpdateInfo(version, currentVersion, url.toString(), asset.size, asset.digest)
}
