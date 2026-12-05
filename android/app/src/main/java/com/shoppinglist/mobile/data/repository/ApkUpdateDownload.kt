package com.shoppinglist.mobile.data.repository

import android.content.Context
import androidx.core.content.pm.PackageInfoCompat
import com.shoppinglist.mobile.BuildConfig
import com.shoppinglist.mobile.domain.model.AppUpdateInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

internal class ApkUpdateDownload(private val context: Context) {
    val directory: File get() = File(context.cacheDir, "updates")

    suspend fun download(update: AppUpdateInfo): File = withContext(Dispatchers.IO) {
        directory.mkdirs()
        directory.listFiles()?.filter { it.lastModified() < System.currentTimeMillis() - 86_400_000L }
            ?.forEach { it.delete() }
        val apk = File.createTempFile("update-", ".apk", directory)
        try {
            val request = Request.Builder().url(update.apkDownloadUrl).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("Не удалось скачать APK (HTTP ${response.code})")
                val body = response.body ?: throw IOException("GitHub вернул пустой файл")
                val digest = MessageDigest.getInstance("SHA-256")
                val size = body.byteStream().use { input ->
                    apk.outputStream().use { output ->
                        var total = 0L
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        while (true) {
                            ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            total += read
                            if (total > MAX_APK_BYTES || (update.apkSize != null && total > update.apkSize)) {
                                throw IOException("Размер APK не соответствует релизу")
                            }
                            digest.update(buffer, 0, read)
                            output.write(buffer, 0, read)
                        }
                        total
                    }
                }
                if (!validApkDownload(size, digest.digest(), update.apkSize, update.apkDigest)) {
                    throw IOException("APK скачан не полностью или повреждён")
                }
            }
            @Suppress("DEPRECATION")
            val archive = context.packageManager.getPackageArchiveInfo(apk.absolutePath, 0)
            if (archive == null || archive.packageName != context.packageName ||
                PackageInfoCompat.getLongVersionCode(archive) <= BuildConfig.VERSION_CODE
            ) {
                throw IOException("APK не подходит для обновления приложения")
            }
            apk
        } catch (error: Exception) {
            apk.delete()
            throw error
        }
    }

    private companion object {
        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .callTimeout(3, TimeUnit.MINUTES)
            .followSslRedirects(false)
            .build()
    }
}

private const val MAX_APK_BYTES = 100L * 1024 * 1024

internal fun validApkDownload(size: Long, hash: ByteArray, expectedSize: Long?, expectedDigest: String?): Boolean {
    if (size !in 1..MAX_APK_BYTES || (expectedSize != null && size != expectedSize)) return false
    if (expectedDigest.isNullOrBlank()) return true
    val actualDigest = "sha256:" + hash.joinToString("") { "%02x".format(it) }
    return actualDigest.equals(expectedDigest, ignoreCase = true)
}
