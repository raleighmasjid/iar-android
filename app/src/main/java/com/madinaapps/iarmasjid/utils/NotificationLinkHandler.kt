package com.madinaapps.iarmasjid.utils

import android.content.Intent
import com.madinaapps.iarmasjid.navigation.AppDestination
import java.net.URI
import java.net.URLDecoder

/**
 * Reads the links in push notifications, which have a "url" and an optional "title" data key, and in
 * in-app messages, which look like iarmasjid://raleighmasjid.org/events?title=Events
 */
object NotificationLinkHandler {
    const val URL_KEY = "url"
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
        return parseLink(intent.dataString ?: intent.getStringExtra(URL_KEY), intent.getStringExtra(TITLE_KEY))
    }

    fun parseLink(link: String?, title: String?): AppDestination.Web? {
        val uri = parseUri(link.orEmpty().trim()) ?: return null
        // Without a real domain, such as iarmasjid://open, the link only opens the app
        val host = uri.host?.takeIf { "." in it } ?: return null
        val screenTitle = title?.trim().orEmpty().ifEmpty { DEFAULT_WEB_TITLE }

        return when (uri.scheme?.lowercase()) {
            "http", "https" -> AppDestination.Web(uri.toString(), screenTitle)
            CUSTOM_SCHEME -> {
                val (titles, otherParameters) = uri.rawQuery.orEmpty().split("&").partition { it.startsWith("$TITLE_KEY=") }
                val query = otherParameters.joinToString("&").let { if (it.isEmpty()) "" else "?$it" }
                val fragment = uri.rawFragment?.let { "#$it" }.orEmpty()
                val linkTitle = titles.firstOrNull()?.let { URLDecoder.decode(it.substringAfter("="), "UTF-8") }
                AppDestination.Web("https://$host${uri.rawPath}$query$fragment", linkTitle ?: screenTitle)
            }
            else -> null
        }
    }

    /** Escapes characters that browsers accept but [URI] rejects, such as spaces. */
    private fun parseUri(value: String): URI? {
        val escaped = invalidUriCharacters.replace(value) { "%%%02X".format(it.value[0].code) }
        return runCatching { URI(escaped) }.getOrNull()
    }
}
