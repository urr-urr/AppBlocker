package io.github.urrurr.appblocker.enforce

/** A small built-in list of adult websites plus a keyword heuristic for host names. */
object AdultDomains {
    val LIST: Set<String> = setOf(
        "pornhub.com", "xvideos.com", "xnxx.com", "xhamster.com", "xhamster.desi", "redtube.com",
        "youporn.com", "tube8.com", "spankbang.com", "eporner.com", "beeg.com", "tnaflix.com",
        "porntrex.com", "hqporner.com", "txxx.com", "upornia.com", "vporn.com", "motherless.com",
        "rule34.xxx", "e-hentai.org", "nhentai.net", "hentaihaven.xxx", "onlyfans.com", "fansly.com",
        "chaturbate.com", "stripchat.com", "bongacams.com", "cam4.com", "livejasmin.com", "myfreecams.com",
        "brazzers.com", "bangbros.com", "realitykings.com", "naughtyamerica.com", "youjizz.com",
        "porn.com", "pornone.com", "sunporno.com", "4tube.com", "fuq.com", "porn300.com", "drtuber.com",
        "nuvid.com", "iceporn.com", "ixxx.com", "thumbzilla.com", "efukt.com", "literotica.com",
        "f95zone.to", "javhd.com", "missav.com", "erome.com", "imagefap.com", "sxyprn.com",
        "porndig.com", "perfectgirls.net", "slutload.com", "hclips.com", "faphouse.com", "porngo.com",
    )

    private val KEYWORDS = listOf("porn", "xxx", "hentai", "xvideo", "nsfw", "camgirl", "milf", "fetish")

    fun looksAdult(host: String): Boolean = KEYWORDS.any { host.contains(it) }
}
