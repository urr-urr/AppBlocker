package io.github.urrurr.appblocker.enforce

import java.util.Locale

/**
 * Recognizes the system settings pages that could switch AppBlocker off, from the texts that
 * are on screen. Text based on purpose: since Android 14 several of these pages are written in
 * Compose and have no view ids.
 */
object TamperPages {

    enum class Page {
        /** App info or battery details of AppBlocker: "Force stop", "Clear storage". */
        APP_INFO,
        /** AppBlocker's page in the accessibility settings: "Use AppBlocker". */
        ACCESSIBILITY,
        /** AppBlocker's usage access page: "Permit usage access". */
        USAGE_ACCESS,
    }

    /**
     * Localized button and switch texts. [accessibility] already contains the app name
     * ("Use AppBlocker"), the other markers only count on a page that also shows [label].
     */
    class Markers(label: String, appInfo: Collection<String>, accessibility: Collection<String>, usageAccess: Collection<String>) {
        val label = normalize(label)
        val appInfo = clean(appInfo)
        val accessibility = clean(accessibility)
        val usageAccess = clean(usageAccess)

        private fun clean(texts: Collection<String>) = texts.map(::normalize).filter { it.isNotEmpty() }.toSet()
    }

    fun classify(texts: Collection<String>, markers: Markers): Page? {
        // Compose merges the texts of a clickable element into one node ("AppBlocker, Version 1.4").
        val parts = buildSet {
            for (text in texts) {
                val n = normalize(text)
                if (n.isEmpty()) continue
                add(n)
                n.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach(::add)
            }
        }
        if (parts.any { it in markers.accessibility }) return Page.ACCESSIBILITY
        if (markers.label.isEmpty() || parts.none { markers.label in it }) return null
        if (parts.any { it in markers.appInfo }) return Page.APP_INFO
        if (parts.any { it in markers.usageAccess }) return Page.USAGE_ACCESS
        return null
    }

    internal fun normalize(text: String): String =
        text.replace(' ', ' ').replace("„", "").replace("“", "").replace("\"", "")
            .trim().lowercase(Locale.ROOT)
}
