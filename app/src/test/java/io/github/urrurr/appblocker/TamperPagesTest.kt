package io.github.urrurr.appblocker

import io.github.urrurr.appblocker.enforce.TamperPages
import io.github.urrurr.appblocker.enforce.TamperPages.Page
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TamperPagesTest {
    private val markers = TamperPages.Markers(
        label = "AppBlocker",
        appInfo = listOf("Beenden erzwingen", "Speicherinhalt löschen", "Force stop"),
        accessibility = listOf("„AppBlocker“ verwenden", "Use AppBlocker"),
        usageAccess = listOf("Zugriff auf Nutzungsdaten gewähren"),
    )

    @Test
    fun appInfoOfAppBlocker() {
        val texts = listOf("App-Info", "AppBlocker", "Version 1.4.0", "Öffnen", "Deinstallieren", "Beenden erzwingen")
        assertEquals(Page.APP_INFO, TamperPages.classify(texts, markers))
    }

    @Test
    fun composeMergesHeaderAndButtonTexts() {
        val texts = listOf("AppBlocker, Version 1.4.0", "FORCE STOP")
        assertEquals(Page.APP_INFO, TamperPages.classify(texts, markers))
    }

    @Test
    fun appInfoOfOtherAppsStaysUsable() {
        val texts = listOf("App-Info", "Chrome", "Öffnen", "Deinstallieren", "Beenden erzwingen")
        assertNull(TamperPages.classify(texts, markers))
    }

    @Test
    fun appListStaysUsable() {
        val texts = listOf("Alle Apps", "AppBlocker", "12 MB", "Chrome", "Signal")
        assertNull(TamperPages.classify(texts, markers))
    }

    @Test
    fun accessibilityPageQuotesAreIgnored() {
        assertEquals(Page.ACCESSIBILITY, TamperPages.classify(listOf("AppBlocker verwenden"), markers))
        assertEquals(Page.ACCESSIBILITY, TamperPages.classify(listOf("Use AppBlocker"), markers))
        // The accessibility overview only lists the service.
        assertNull(TamperPages.classify(listOf("Bedienungshilfen", "AppBlocker", "An", "TalkBack"), markers))
    }

    @Test
    fun usageAccessPage() {
        val texts = listOf("Nutzungsdatenzugriff", "AppBlocker", "Zugriff auf Nutzungsdaten gewähren")
        assertEquals(Page.USAGE_ACCESS, TamperPages.classify(texts, markers))
        assertNull(TamperPages.classify(listOf("Nutzungsdatenzugriff", "Chrome", "Zugriff auf Nutzungsdaten gewähren"), markers))
    }

    @Test
    fun nonBreakingSpacesAndCase() {
        assertEquals(Page.APP_INFO, TamperPages.classify(listOf("appblocker", "Beenden erzwingen"), markers))
    }
}
