package com.shoppinglist.mobile.domain.model

data class AppUpdateInfo(
    val latestVersion: String,
    val currentVersion: String,
    val apkDownloadUrl: String,
    val apkSize: Long?,
    val apkDigest: String?
)
