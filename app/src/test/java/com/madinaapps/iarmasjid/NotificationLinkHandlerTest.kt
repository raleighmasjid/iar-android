package com.madinaapps.iarmasjid

import com.madinaapps.iarmasjid.navigation.AppDestination
import com.madinaapps.iarmasjid.utils.NotificationLinkHandler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationLinkHandlerTest {

    private fun parse(link: String?, title: String? = null) = NotificationLinkHandler.parseLink(link, title)

    @Test
    fun parseLink_usesTheGivenTitleOrTheDefault() {
        val url = "https://raleighmasjid.org/ramadan"
        assertEquals(AppDestination.Web(url, "Ramadan Schedule"), parse(" $url ", "Ramadan Schedule"))
        assertEquals(AppDestination.Web(url, NotificationLinkHandler.DEFAULT_WEB_TITLE), parse(url))
        assertEquals(AppDestination.Web(url, NotificationLinkHandler.DEFAULT_WEB_TITLE), parse(url, " "))
    }

    @Test
    fun parseLink_turnsCustomSchemeIntoWebLink() {
        assertEquals(
            AppDestination.Web("https://raleighmasjid.org/events?category=youth&page=2#map", "Youth Event"),
            parse("iarmasjid://raleighmasjid.org/events?category=youth&title=Youth%20Event&page=2#map")
        )
        assertEquals(
            AppDestination.Web("https://raleighmasjid.org/events", "Events"),
            parse("iarmasjid://raleighmasjid.org/events?title=Events")
        )
        assertEquals(AppDestination.Web("https://raleighmasjid.org", "Home"), parse("iarmasjid://raleighmasjid.org", "Home"))
    }

    @Test
    fun parseLink_opensTheAddressInAnOpenLink() {
        assertEquals(
            AppDestination.Web("https://raleighmasjid.org/donate?source=fcm&page=2#form", "Donate Now"),
            parse("iarmasjid://open?url=https%3A%2F%2Fraleighmasjid.org%2Fdonate%3Fsource%3Dfcm%26page%3D2%23form&title=Donate%20Now")
        )
        assertEquals(
            AppDestination.Web("https://raleighmasjid.org/news", "News"),
            parse("iarmasjid://open?link=https%3A%2F%2Fraleighmasjid.org%2Fnews", "News")
        )
        assertEquals("https://raleighmasjid.org/news", parse("iarmasjid://open?url=https://raleighmasjid.org/news")?.url)
    }

    @Test
    fun chooseLink_prefersUrlThenLinkThenFirebaseLink() {
        assertEquals("url", NotificationLinkHandler.chooseLink("url", "link", "firebase"))
        assertEquals("link", NotificationLinkHandler.chooseLink(" ", "link", "firebase"))
        assertEquals("firebase", NotificationLinkHandler.chooseLink(null, "", "firebase"))
        assertNull(NotificationLinkHandler.chooseLink(null, null, null))
    }

    @Test
    fun parseLink_rejectsAnythingElse() {
        listOf(
            null, "", "   ", "javascript:alert(1)", "file:///etc/passwd", "https://", "iarmasjid://open", "iarmasjid://",
            "iarmasjid://open?url=", "iarmasjid://open?url=javascript:alert(1)", "iarmasjid://open?url=iarmasjid://raleighmasjid.org"
        ).forEach {
            assertNull(it, parse(it))
        }
    }

    @Test
    fun parseLink_escapesCharactersBrowsersAccept() {
        assertEquals(
            "https://raleighmasjid.org/a%20b?tags=x%7Cy&off=50%25",
            parse("https://raleighmasjid.org/a b?tags=x|y&off=50%")?.url
        )
        assertEquals(
            AppDestination.Web("https://raleighmasjid.org/a%20b", "50% off"),
            parse("iarmasjid://raleighmasjid.org/a b?title=50% off")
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
