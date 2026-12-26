package com.madinaapps.iarmasjid

import com.madinaapps.iarmasjid.navigation.AppDestination
import com.madinaapps.iarmasjid.utils.NotificationLinkHandler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationLinkHandlerTest {

    @Test
    fun extractLink_usesUrlKeyAndTitleFromDataPayload() {
        val result = NotificationLinkHandler.extractLink(
            data = mapOf(
                "url" to "https://raleighmasjid.org/ramadan",
                "title" to "Ramadan Schedule"
            )
        )

        assertEquals(
            AppDestination.Web(
                url = "https://raleighmasjid.org/ramadan",
                title = "Ramadan Schedule"
            ),
            result
        )
    }

    @Test
    fun extractLink_fallsBackToLinkKeyAndDefaultTitle() {
        val result = NotificationLinkHandler.extractLink(
            data = mapOf("link" to "https://raleighmasjid.org/news/1")
        )

        assertEquals(
            AppDestination.Web(
                url = "https://raleighmasjid.org/news/1",
                title = NotificationLinkHandler.DEFAULT_WEB_TITLE
            ),
            result
        )
    }

    @Test
    fun extractLink_prefersUrlKeyOverLinkKey() {
        val result = NotificationLinkHandler.extractLink(
            data = mapOf(
                "url" to "https://raleighmasjid.org/primary",
                "link" to "https://raleighmasjid.org/secondary"
            )
        )

        assertEquals("https://raleighmasjid.org/primary", result?.url)
    }

    @Test
    fun extractLink_usesNotificationTitleWhenDataTitleMissing() {
        val result = NotificationLinkHandler.extractLink(
            data = mapOf("url" to "https://raleighmasjid.org/event"),
            notificationTitle = "Friday Khutbah"
        )

        assertEquals("Friday Khutbah", result?.title)
    }

    @Test
    fun resolveUriString_handlesCustomSchemeWithUrlParam() {
        val result = NotificationLinkHandler.resolveUriString(
            "iarmasjid://open?url=https%3A%2F%2Fraleighmasjid.org%2Fdonate&title=Support%20IAR"
        )

        assertEquals(
            AppDestination.Web(
                url = "https://raleighmasjid.org/donate",
                title = "Support IAR"
            ),
            result
        )
    }

    @Test
    fun resolveUriString_handlesCustomSchemeWithDomainHost() {
        val result = NotificationLinkHandler.resolveUriString(
            "iarmasjid://raleighmasjid.org/events?category=youth&title=Youth%20Event"
        )

        assertEquals(
            AppDestination.Web(
                url = "https://raleighmasjid.org/events?category=youth",
                title = "Youth Event"
            ),
            result
        )
    }

    @Test
    fun resolveUriString_rejectsUnsafeOrInvalidSchemes() {
        assertNull(NotificationLinkHandler.resolveUriString("javascript:alert(1)"))
        assertNull(NotificationLinkHandler.resolveUriString("file:///etc/passwd"))
        assertNull(NotificationLinkHandler.resolveUriString("iarmasjid://open?url=javascript:alert(1)"))
        assertNull(NotificationLinkHandler.resolveUriString("   "))
        assertNull(NotificationLinkHandler.resolveUriString(null))
    }

    @Test
    fun resolveUriString_escapesCharactersBrowsersAccept() {
        assertEquals(
            "https://raleighmasjid.org/a%20b?tags=x%7Cy&off=50%25",
            NotificationLinkHandler.resolveUriString("https://raleighmasjid.org/a b?tags=x|y&off=50%")?.url
        )
        assertEquals(
            "https://raleighmasjid.org/a%20b",
            NotificationLinkHandler.resolveUriString("iarmasjid://open?url=https%3A%2F%2Fraleighmasjid.org%2Fa%20b")?.url
        )
    }

    @Test
    fun opensInApp_onlyAllowsOwnDomain() {
        assertTrue(NotificationLinkHandler.opensInApp("https://raleighmasjid.org/events"))
        assertTrue(NotificationLinkHandler.opensInApp("https://www.raleighmasjid.org/"))
        assertTrue(NotificationLinkHandler.opensInApp("https://RaleighMasjid.org"))

        assertFalse(NotificationLinkHandler.opensInApp("https://example.com/"))
        assertFalse(NotificationLinkHandler.opensInApp("https://notraleighmasjid.org/"))
        assertFalse(NotificationLinkHandler.opensInApp("https://raleighmasjid.org.example.com/"))
        assertFalse(NotificationLinkHandler.opensInApp("https://example.com/?x=raleighmasjid.org"))
        assertFalse(NotificationLinkHandler.opensInApp("https://raleighmasjid.org@example.com/"))
        assertFalse(NotificationLinkHandler.opensInApp("https://example.com\\@raleighmasjid.org/"))
        assertFalse(NotificationLinkHandler.opensInApp("javascript:alert(1)"))
    }

    @Test
    fun opensInApp_sendsPdfsToBrowser() {
        assertFalse(NotificationLinkHandler.opensInApp("https://raleighmasjid.org/ramadan.pdf"))
        assertFalse(NotificationLinkHandler.opensInApp("https://raleighmasjid.org/Ramadan.PDF?v=2#page=1"))
        assertTrue(NotificationLinkHandler.opensInApp("https://raleighmasjid.org/view?file=ramadan.pdf"))
    }

    @Test
    fun opensInApp_requiresHttps() {
        assertTrue(NotificationLinkHandler.opensInApp("HTTPS://raleighmasjid.org/events"))
        assertFalse(NotificationLinkHandler.opensInApp("http://raleighmasjid.org/events"))
    }
}
