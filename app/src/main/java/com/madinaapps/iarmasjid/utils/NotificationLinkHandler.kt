package com.madinaapps.iarmasjid.utils

import android.content.Intent
import com.madinaapps.iarmasjid.navigation.AppDestination
import java.net.URI
import java.net.URLDecoder

/**
 * Reads the links in push notifications and in-app messages. The README lists the supported formats,
 * which should match the iOS app's so that one message works on both.
 */
object NotificationLinkHandler {
    const val URL_KEY = "url"
    const val LINK_KEY = "link"
    const val TITLE_KEY = "title"
    const val DEFAULT_WEB_TITLE = "IAR"
    private const val CUSTOM_SCHEME = "iarmasjid"
    private const val TRUSTED_DOMAIN = "raleighmasjid.org"

    private val invalidUriCharacters = Regex("""[ "<>^`{|}]|%(?![0-9A-Fa-f]{2})""")

    /**
     * Any app or web page can send us a link, and the in-app web screen doesn't show the address,
     * so only our own site opens there, over https. Everything else should open in the browser.
     */
    fun opensInApp(url: String): Boolean {
        val uri = parseUri(url) ?: return false
        val host = uri.host?.lowercase() ?: return false
        val isTrusted = host == TRUSTED_DOMAIN || host.endsWith(".$TRUSTED_DOMAIN")
        return uri.scheme.equals("https", ignoreCase = true) && isTrusted && uri.rawUserInfo == null && !isPdfUrl(url)
    }

    fun extractLink(intent: Intent): AppDestination.Web? {
        // Reopening the app from the recents screen repeats the intent it was started with
        if ((intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return null
        val link = chooseLink(intent.getStringExtra(URL_KEY), intent.getStringExtra(LINK_KEY), intent.dataString)
        return parseLink(link, intent.getStringExtra(TITLE_KEY))
    }

    /** A message can have its link in several places. The iOS app checks them in the same order. */
    fun chooseLink(url: String?, link: String?, firebaseLink: String?): String? {
        return listOf(url, link, firebaseLink).firstOrNull { !it.isNullOrBlank() }
    }

    fun parseLink(link: String?, title: String?): AppDestination.Web? {
        val uri = parseUri(link.orEmpty().trim()) ?: return null
        val screenTitle = title?.trim().orEmpty().ifEmpty { DEFAULT_WEB_TITLE }

        return when (uri.scheme?.lowercase()) {
            "http", "https" -> if (hasDomain(uri)) AppDestination.Web(uri.toString(), screenTitle) else null
            CUSTOM_SCHEME -> parseCustomLink(uri, screenTitle)
            else -> null
        }
    }

    private fun parseCustomLink(uri: URI, screenTitle: String): AppDestination.Web? {
        val parameters = uri.rawQuery.orEmpty().split("&")
        val title = parameterValue(parameters, TITLE_KEY) ?: screenTitle

        // iarmasjid://raleighmasjid.org/events
        if (hasDomain(uri)) {
            val query = parameters.filterNot { it.startsWith("$TITLE_KEY=") }.joinToString("&")
                .let { if (it.isEmpty()) "" else "?$it" }
            val fragment = uri.rawFragment?.let { "#$it" }.orEmpty()
            return AppDestination.Web("https://${uri.host}${uri.rawPath}$query$fragment", title)
        }

        // iarmasjid://open?url=https%3A%2F%2Fraleighmasjid.org%2Fevents
        val address = parameterValue(parameters, URL_KEY) ?: parameterValue(parameters, LINK_KEY) ?: return null
        return if (address.startsWith("http", ignoreCase = true)) parseLink(address, title) else null
    }

    private fun parameterValue(parameters: List<String>, name: String): String? {
        val value = parameters.firstOrNull { it.startsWith("$name=") }?.substringAfter("=") ?: return null
        return URLDecoder.decode(value, "UTF-8").trim().ifEmpty { null }
    }

    private fun hasDomain(uri: URI) = "." in uri.host.orEmpty()

    /** Escapes characters that browsers accept but [URI] rejects, such as spaces. */
    private fun parseUri(value: String): URI? {
        val escaped = invalidUriCharacters.replace(value) { "%%%02X".format(it.value[0].code) }
        return runCatching { URI(escaped) }.getOrNull()
    }
}
