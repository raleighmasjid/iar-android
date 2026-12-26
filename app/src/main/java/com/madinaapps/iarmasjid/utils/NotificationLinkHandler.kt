package com.madinaapps.iarmasjid.utils

import android.content.Intent
import android.net.Uri
import com.madinaapps.iarmasjid.navigation.AppDestination
import java.net.URI
import java.net.URLDecoder

object NotificationLinkHandler {
    const val GENERAL_CHANNEL_ID = "general_notifications"
    const val EXTRA_URL = "url"
    const val EXTRA_LINK = "link"
    const val EXTRA_TITLE = "title"
    const val CUSTOM_SCHEME = "iarmasjid"
    const val DEFAULT_WEB_TITLE = "IAR"
    private const val TRUSTED_DOMAIN = "raleighmasjid.org"

    private val invalidUriCharacters = Regex("""[ "<>^`{|}]|%(?![0-9A-Fa-f]{2})""")

    /**
     * Any app or web page can send us a link, and the in-app web screen doesn't show the address,
     * so only our own site opens there. Everything else should open in the browser.
     */
    fun opensInApp(url: String): Boolean {
        val uri = parseUri(url) ?: return false
        val scheme = uri.scheme?.lowercase()
        val host = uri.host?.lowercase() ?: return false
        val isTrusted = host == TRUSTED_DOMAIN || host.endsWith(".$TRUSTED_DOMAIN")
        return (scheme == "https" || scheme == "http") && isTrusted && uri.rawUserInfo == null && !isPdfUrl(url)
    }

    fun extractLink(intent: Intent?): AppDestination.Web? {
        if (intent == null) return null
        if ((intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) {
            return null
        }

        val intentTitle = intent.getStringExtra(EXTRA_TITLE)?.trim()?.takeIf { it.isNotEmpty() }

        if (intent.action == Intent.ACTION_VIEW) {
            val dataUri = intent.dataString
            val resolved = resolveUriString(dataUri, intentTitle)
            if (resolved != null) {
                return resolved
            }
        }

        val extraUrl = intent.getStringExtra(EXTRA_URL)?.trim()?.takeIf { it.isNotEmpty() }
            ?: intent.getStringExtra(EXTRA_LINK)?.trim()?.takeIf { it.isNotEmpty() }

        return resolveUriString(extraUrl, intentTitle)
    }

    fun extractLink(
        data: Map<String, String>,
        notificationLink: Uri? = null,
        notificationTitle: String? = null
    ): AppDestination.Web? {
        val rawUrl = data[EXTRA_URL]?.trim()?.takeIf { it.isNotEmpty() }
            ?: data[EXTRA_LINK]?.trim()?.takeIf { it.isNotEmpty() }
            ?: notificationLink?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            ?: return null

        val explicitTitle = data[EXTRA_TITLE]?.trim()?.takeIf { it.isNotEmpty() }
            ?: notificationTitle?.trim()?.takeIf { it.isNotEmpty() }

        return resolveUriString(rawUrl, explicitTitle)
    }

    internal fun resolveUriString(rawUri: String?, fallbackTitle: String? = null): AppDestination.Web? {
        val trimmed = rawUri?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val parsed = parseUri(trimmed) ?: return null
        val scheme = parsed.scheme?.lowercase() ?: return null

        return when (scheme) {
            "http", "https" -> {
                if (parsed.host.isNullOrBlank()) return null
                AppDestination.Web(
                    url = parsed.toString(),
                    title = fallbackTitle?.takeIf { it.isNotBlank() } ?: DEFAULT_WEB_TITLE
                )
            }
            CUSTOM_SCHEME -> resolveCustomSchemeUri(parsed, fallbackTitle)
            else -> null
        }
    }

    private fun resolveCustomSchemeUri(uri: URI, fallbackTitle: String?): AppDestination.Web? {
        val queryParams = parseQueryParameters(uri.rawQuery)
        val title = queryParams[EXTRA_TITLE]?.takeIf { it.isNotBlank() }
            ?: fallbackTitle?.takeIf { it.isNotBlank() }
            ?: DEFAULT_WEB_TITLE

        val targetParam = queryParams[EXTRA_URL]?.takeIf { it.isNotBlank() }
            ?: queryParams[EXTRA_LINK]?.takeIf { it.isNotBlank() }

        if (targetParam != null) {
            val targetUri = parseUri(targetParam.trim()) ?: return null
            val targetScheme = targetUri.scheme?.lowercase()
            if ((targetScheme == "http" || targetScheme == "https") && !targetUri.host.isNullOrBlank()) {
                return AppDestination.Web(url = targetUri.toString(), title = title)
            }
            return null
        }

        val host = uri.host?.takeIf { it.isNotBlank() } ?: return null
        if (host.contains(".")) {
            val path = uri.rawPath.orEmpty()
            val filteredRawQuery = uri.rawQuery
                ?.split("&")
                ?.filter { pair ->
                    pair.isNotEmpty() && decodeQueryComponent(pair.substringBefore("=")) != EXTRA_TITLE
                }
                ?.joinToString("&")
                .orEmpty()
            val querySuffix = if (filteredRawQuery.isNotEmpty()) "?$filteredRawQuery" else ""
            val fragmentSuffix = uri.rawFragment?.let { "#$it" }.orEmpty()
            return AppDestination.Web(
                url = "https://$host$path$querySuffix$fragmentSuffix",
                title = title
            )
        }

        return null
    }

    /** Escapes characters that browsers accept but [URI] rejects, such as spaces. */
    private fun parseUri(value: String): URI? {
        val escaped = invalidUriCharacters.replace(value) { "%%%02X".format(it.value[0].code) }
        return runCatching { URI(escaped) }.getOrNull()
    }

    private fun parseQueryParameters(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val result = linkedMapOf<String, String>()
        for (pair in rawQuery.split("&")) {
            if (pair.isEmpty()) continue
            val idx = pair.indexOf('=')
            val rawKey = if (idx >= 0) pair.substring(0, idx) else pair
            val rawValue = if (idx >= 0) pair.substring(idx + 1) else ""
            val key = decodeQueryComponent(rawKey)
            val value = decodeQueryComponent(rawValue)
            if (key.isNotEmpty()) {
                result[key] = value
            }
        }
        return result
    }

    private fun decodeQueryComponent(value: String): String {
        return runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
    }
}
