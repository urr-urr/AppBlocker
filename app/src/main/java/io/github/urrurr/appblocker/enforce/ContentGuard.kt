package io.github.urrurr.appblocker.enforce

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import io.github.urrurr.appblocker.Graph
import io.github.urrurr.appblocker.core.Format
import io.github.urrurr.appblocker.core.Time
import io.github.urrurr.appblocker.data.ShortsPlatform

/** Blocks websites in browsers and short-video feeds inside apps by inspecting the UI tree. */
class ContentGuard(private val graph: Graph) {
    private val main = Handler(Looper.getMainLooper())
    private val lastCheck = HashMap<String, Long>()
    private val pendingCheck = HashSet<String>()
    private var lastShortsSeen = 0L
    private var lastBlockAt = 0L

    fun isInteresting(pkg: String): Boolean {
        val s = graph.settings.value
        if (pkg in Browsers.PACKAGES) return s.blockedWebsites.isNotEmpty() || s.blockAdultSites
        return Shorts.platformsFor(pkg).any { it.name in s.blockedShorts }
    }

    /** Called for content/scroll/state events of [pkg]; throttled to one check per 400 ms. */
    fun onContentChanged(service: AccessibilityService, pkg: String) {
        if (!isInteresting(pkg)) return
        val now = System.currentTimeMillis()
        val last = lastCheck[pkg] ?: 0L
        if (now - last < THROTTLE_MS) {
            if (pendingCheck.add(pkg)) {
                main.postDelayed({ pendingCheck.remove(pkg); onContentChanged(service, pkg) }, THROTTLE_MS)
            }
            return
        }
        lastCheck[pkg] = now
        if (graph.emergency.isActive(now)) return
        val root = runCatching { service.rootInActiveWindow }.getOrNull() ?: return
        if (root.packageName?.toString() != pkg) return
        if (pkg in Browsers.PACKAGES) checkBrowser(service, root, pkg, now) else checkShorts(service, root, pkg, now)
    }

    private fun checkBrowser(service: AccessibilityService, root: AccessibilityNodeInfo, pkg: String, now: Long) {
        val url = Browsers.extractUrl(root, pkg) ?: return
        val host = Browsers.hostOf(url) ?: return
        val s = graph.settings.value
        val blocked = Browsers.matches(host, s.blockedWebsites) ||
            (s.blockAdultSites && (Browsers.matches(host, AdultDomains.LIST) || AdultDomains.looksAdult(host)))
        if (!blocked || now - lastBlockAt < 1_500) return
        lastBlockAt = now
        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        graph.enforcer.block(pkg, BlockReason.WEBSITE, host)
    }

    private fun checkShorts(service: AccessibilityService, root: AccessibilityNodeInfo, pkg: String, now: Long) {
        val s = graph.settings.value
        val platform = Shorts.platformsFor(pkg).filter { it.name in s.blockedShorts }
            .firstOrNull { Shorts.isOpen(root, pkg, it) } ?: return

        val runtime = graph.runtime
        val today = Time.dayOf(now)
        if (runtime.shortsDay != today) {
            runtime.shortsDay = today
            runtime.shortsUsedMs = 0
        }
        val allowance = s.shortsAllowanceMin * Time.MINUTE_MS
        if (allowance > 0 && runtime.shortsUsedMs < allowance) {
            val delta = now - lastShortsSeen
            if (delta in 1..SHORTS_GAP_MS) runtime.shortsUsedMs = runtime.shortsUsedMs + delta
            lastShortsSeen = now
            if (runtime.shortsUsedMs < allowance) return
        }
        if (now - lastBlockAt < 1_000) return
        lastBlockAt = now
        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        val msg = if (allowance > 0) "${platform.label}: Tageskontingent von ${Format.duration(allowance)} aufgebraucht"
        else "${platform.label} ist blockiert"
        Toast.makeText(service, msg, Toast.LENGTH_SHORT).show()
    }

    /** Remaining shorts allowance today, for the UI. */
    fun shortsUsedToday(): Long =
        if (graph.runtime.shortsDay == Time.today()) graph.runtime.shortsUsedMs else 0L

    companion object {
        private const val THROTTLE_MS = 400L
        private const val SHORTS_GAP_MS = 5_000L
    }
}

object Shorts {
    private val YOUTUBE = setOf(
        "com.google.android.youtube", "app.revanced.android.youtube", "app.rvx.android.youtube",
        "com.vanced.android.youtube",
    )

    fun platformsFor(pkg: String): List<ShortsPlatform> = when (pkg) {
        in YOUTUBE -> listOf(ShortsPlatform.YOUTUBE_SHORTS)
        "com.instagram.android" -> listOf(ShortsPlatform.INSTAGRAM_REELS)
        "com.snapchat.android" -> listOf(ShortsPlatform.SNAPCHAT_SPOTLIGHT)
        "com.reddit.frontpage" -> listOf(ShortsPlatform.REDDIT_VIDEOS)
        else -> emptyList()
    }

    private fun ids(p: ShortsPlatform): List<String> = when (p) {
        ShortsPlatform.YOUTUBE_SHORTS -> listOf("reel_player_underlay", "reel_recycler", "reel_watch_player")
        ShortsPlatform.INSTAGRAM_REELS -> listOf("clips_video_container", "clips_viewer_view_pager")
        ShortsPlatform.SNAPCHAT_SPOTLIGHT -> listOf("spotlight_card_static_thumbnail", "spotlight_container")
        ShortsPlatform.REDDIT_VIDEOS -> listOf("feed_vertical_pager")
    }

    fun isOpen(root: AccessibilityNodeInfo, pkg: String, p: ShortsPlatform): Boolean = ids(p).any { id ->
        runCatching {
            root.findAccessibilityNodeInfosByViewId("$pkg:id/$id").any { it.isVisibleToUser } ||
                root.findAccessibilityNodeInfosByViewId(id).any { it.isVisibleToUser }
        }.getOrDefault(false)
    }
}

object Browsers {
    val PACKAGES = setOf(
        "app.vanadium.browser", "com.android.chrome", "org.chromium.chrome", "com.brave.browser",
        "com.chrome.beta", "com.chrome.dev", "org.bromite.bromite", "org.cromite.cromite",
        "com.kiwibrowser.browser", "com.vivaldi.browser", "com.microsoft.emmx", "com.opera.browser",
        "com.opera.mini.native", "com.sec.android.app.sbrowser", "com.duckduckgo.mobile.android",
        "org.mozilla.firefox", "org.mozilla.firefox_beta", "org.mozilla.fenix", "org.mozilla.focus",
        "org.mozilla.klar", "org.mozilla.fennec_fdroid", "org.ironfoxoss.ironfox", "us.spotco.fennec_dos",
        "io.github.forkmaintainers.iceraven", "com.ecosia.android", "mark.via.gp", "com.mi.globalbrowser",
    )

    private val URL_BAR_IDS = listOf(
        ":id/url_bar", ":id/mozac_browser_toolbar_url_view", ":id/url_field", ":id/omnibarTextInput",
        ":id/location_bar_edit_text", ":id/addressbarEdit", ":id/url", ":id/search",
        ":id/bro_omnibar_address_title_text",
    )

    fun extractUrl(root: AccessibilityNodeInfo, pkg: String): String? {
        // While the user types into the address bar nothing has been loaded yet.
        if (runCatching { root.findAccessibilityNodeInfosByViewId("$pkg:id/omnibox_suggestions_dropdown") }
                .getOrNull()?.isNotEmpty() == true
        ) return null
        for (id in URL_BAR_IDS) {
            val nodes = runCatching { root.findAccessibilityNodeInfosByViewId(pkg + id) }.getOrNull() ?: continue
            val node = nodes.firstOrNull { !it.text.isNullOrBlank() } ?: continue
            if (node.isFocused && node.isEditable) return null
            return node.text.toString()
        }
        return null
    }

    fun hostOf(url: String): String? {
        var s = url.trim().lowercase()
        if (s.contains(' ')) return null
        s = s.substringAfter("://")
        s = s.substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':')
        s = s.removePrefix("www.").removePrefix("m.")
        return s.takeIf { it.contains('.') }
    }

    /** Normalises user input like "https://www.Example.com/foo" to "example.com". */
    fun normalizeDomain(input: String): String? = hostOf(if (input.contains("://")) input else "https://$input")

    fun matches(host: String, domains: Collection<String>): Boolean =
        domains.any { d -> host == d || host.endsWith(".$d") }
}
