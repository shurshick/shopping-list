package com.shoppinglist.mobile.data.local

const val TEST_SERVER_URL = "https://rust.bghitech.ru"

data class ServerSettings(
    val useTestServer: Boolean,
    val customServerUrl: String
) {
    val effectiveServerUrl: String
        get() = if (useTestServer) TEST_SERVER_URL else normalizeServerUrl(customServerUrl)
}

fun effectiveServerUrl(useTestServer: Boolean, customServerUrl: String): String {
    return ServerSettings(useTestServer = useTestServer, customServerUrl = customServerUrl).effectiveServerUrl
}

fun normalizeCustomServerInput(serverUrl: String): String {
    val compact = serverUrl
        .trim()
        .filterNot { it.isWhitespace() || it == '\u200B' || it == '\uFEFF' }
        .trimEnd('/')
    val repeatedSchemes = Regex("^(?:(?:https?)://)+", RegexOption.IGNORE_CASE).find(compact)
        ?: return compact
    val scheme = if (repeatedSchemes.value.contains("https://", ignoreCase = true)) "https" else "http"
    return "$scheme://${compact.substring(repeatedSchemes.range.last + 1)}"
}

fun normalizeServerUrl(serverUrl: String): String {
    val trimmed = normalizeCustomServerInput(serverUrl)
    if (trimmed.isBlank()) return ""
    return if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
        trimmed
    } else {
        "https://$trimmed"
    }
}

fun migrateSavedCustomServerUrl(
    useTestServer: Boolean,
    customServerUrl: String,
    legacyServerUrl: String
): String {
    return normalizeCustomServerInput(customServerUrl).ifBlank {
        if (useTestServer) "" else normalizeCustomServerInput(legacyServerUrl)
    }
}

