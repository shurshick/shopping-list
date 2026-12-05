package com.shoppinglist.mobile.data

import com.shoppinglist.mobile.data.remote.GitHubReleaseAssetDto
import com.shoppinglist.mobile.data.remote.GitHubReleaseDto
import com.shoppinglist.mobile.data.repository.availableUpdate
import com.shoppinglist.mobile.data.repository.validApkDownload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateRepositoryTest {
    private val name = "shopping-list-android-v1.5.6.apk"
    private val url = "https://github.com/shurshick/shopping-list/releases/download/v1.5.6/$name"
    private val release = GitHubReleaseDto(
        "v1.5.6",
        listOf(GitHubReleaseAssetDto("debug.apk", "https://example.com/debug.apk"), GitHubReleaseAssetDto(name, url, 42))
    )

    @Test
    fun manualCheckFindsDismissedUpdate() {
        assertNull(availableUpdate(release, "1.5.5", manual = false) { true })
        val update = availableUpdate(release, "1.5.5", manual = true) { true }
        assertEquals(url, update?.apkDownloadUrl)
        assertEquals(42L, update?.apkSize)
    }

    @Test
    fun automaticCheckOnlyOffersNewerOfficialApk() {
        assertNotNull(availableUpdate(release, "1.5.5", manual = false) { false })
        assertNull(availableUpdate(release, "1.5.6", manual = false) { false })
        val wrongSource = release.copy(assets = listOf(GitHubReleaseAssetDto(name, "https://example.com/$name")))
        assertNull(availableUpdate(wrongSource, "1.5.5", manual = true) { false })
        val noApk = release.copy(assets = release.assets?.take(1))
        assertNull(availableUpdate(noApk, "1.5.5", manual = true) { false })
    }

    @Test
    fun rejectsTruncatedEmptyAndCorruptDownloads() {
        val hash = byteArrayOf(0x12, 0xFA.toByte())
        assertTrue(validApkDownload(12, hash, 12, "sha256:12fa"))
        assertFalse(validApkDownload(11, hash, 12, "sha256:12fa"))
        assertFalse(validApkDownload(12, hash, 12, "sha256:12fb"))
        assertFalse(validApkDownload(0, hash, null, null))
        assertFalse(validApkDownload(200_000_000, hash, null, null))
    }
}
