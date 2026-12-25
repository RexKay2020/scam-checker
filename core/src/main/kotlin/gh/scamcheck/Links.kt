package gh.scamcheck

import java.util.Locale

internal object Links {
    /** Web endings recognised for links written without http://, such as "bit.ly/abc" or "mtn-verify.com". */
    val BARE_TLDS = listOf(
        "com", "net", "org", "gh", "io", "co", "info", "ly", "me", "app", "site", "online", "link", "live",
        "shop", "store", "biz", "ng", "uk", "cc", "to", "xyz", "top", "click", "icu", "buzz", "cfd", "sbs",
        "rest", "monster", "cyou", "quest", "bond", "lol", "id", "gd", "de",
    )

    private val withScheme = Regex("(?i)https?://[^\\s<>\"']+")
    private val bare = Regex(
        "(?i)(?<![@\\w.-])(?:[a-z0-9-]+\\.)+(?:" + BARE_TLDS.joinToString("|") + ")(?![a-z0-9])(?:/[^\\s<>\"']*)?"
    )
    private val ipHost = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")
    private val secondLevels = setOf("com", "gov", "edu", "org", "co", "net", "mil", "ac")

    fun extract(text: String): List<FoundLink> {
        val found = LinkedHashMap<String, FoundLink>()
        val schemeSpans = mutableListOf<IntRange>()
        for (m in withScheme.findAll(text)) {
            schemeSpans += m.range
            toLink(m.value)?.let { found.putIfAbsent(it.raw, it) }
        }
        for (m in bare.findAll(text)) {
            if (schemeSpans.any { m.range.first in it }) continue
            toLink(m.value)?.let { found.putIfAbsent(it.raw, it) }
        }
        return found.values.toList()
    }

    private fun toLink(raw0: String): FoundLink? {
        val raw = raw0.trimEnd('.', ',', ')', ']', '!', '?', ';', ':')
        var host = raw.lowercase(Locale.ROOT).substringAfter("://")
        host = host.substringBefore('/').substringBefore('?').substringBefore('#')
        host = host.substringAfterLast('@').substringBefore(':').removePrefix("www.")
        if (host.isEmpty() || !host.contains('.')) return null
        return FoundLink(raw, host, registrable(host))
    }

    fun registrable(host: String): String {
        if (ipHost.matches(host)) return host
        val parts = host.split('.')
        if (parts.size >= 3 && parts.last().length == 2 && parts[parts.size - 2] in secondLevels) {
            return parts.takeLast(3).joinToString(".")
        }
        return parts.takeLast(2).joinToString(".")
    }

    fun isIp(host: String) = ipHost.matches(host)

    /** Undoes common look-alike swaps, so "rntn" reads as "mtn" and "te1ecel" as "telecel". */
    fun unconfuse(label: String): String =
        label.replace("rn", "m").replace("vv", "w").replace('0', 'o').replace('1', 'l').replace('3', 'e').replace('5', 's')
}

internal class LinkChecker(private val k: LinkKnowledge, private val reputation: LinkReputation?) {

    fun check(links: List<FoundLink>): List<Signal> {
        val out = mutableListOf<Signal>()
        for (l in links) {
            when {
                Links.isIp(l.host) -> out += Signal("link_raw_ip", 3, "phishing_link", l.raw)
                l.host.split('.').any { it.startsWith("xn--") } -> out += Signal("link_disguised_letters", 3, "phishing_link", l.raw)
            }
            if (l.host in k.shorteners || l.registrableDomain in k.shorteners) {
                out += Signal("link_hidden_address", 1, "phishing_link", l.raw)
            }
            if (!Links.isIp(l.host) && l.host.substringAfterLast('.') in k.riskyEndings) {
                out += Signal("link_risky_ending", 1, "phishing_link", l.raw)
            }
            brandLookalike(l)?.let { out += Signal("link_brand_lookalike", 3, "phishing_link", "${l.raw} (not ${it.name}'s website)") }
            if (l.raw.substringBefore('?').lowercase().endsWith(".apk")) out += Signal("link_app_file", 3, "remote_access", l.raw)
            if (reputation?.isKnownBad(l) == true) out += Signal("link_known_bad", 3, "phishing_link", l.raw)
        }
        return out
    }

    private fun brandLookalike(l: FoundLink): Brand? {
        if (Links.isIp(l.host)) return null
        // Look only at the part of the address the owner chose, not at the ending (".com.gh").
        val ownerPart = l.host.removeSuffix(l.registrableDomain.substringAfter('.')).trimEnd('.')
        val pieces = ownerPart.split('.', '-', '_').filter { it.isNotEmpty() }.map { Links.unconfuse(it) }
        for (b in k.brands) {
            if (b.officialDomains.isEmpty()) continue // can't tell real from fake yet
            val official = b.officialDomains.any { l.host == it || l.host.endsWith(".$it") }
            if (official) continue
            val hit = b.tokens.any { t -> pieces.any { p -> nameMatches(p, t) } }
            if (hit) return b
        }
        return null
    }

    /**
     * Short names like "mtn" or "gra" must stand alone or sit next to a word scammers add ("mtngh", "mymtn"),
     * so "grace" or "bogus" don't match. Longer names like "telecel" match anywhere in the piece.
     */
    private fun nameMatches(piece: String, token: String): Boolean = when {
        piece == token -> true
        token.length >= 5 && piece.contains(token) -> true
        token.length == 4 && piece.startsWith(token) -> true
        piece.startsWith(token) && piece.removePrefix(token) in ADDED_WORDS -> true
        piece.endsWith(token) && piece.removeSuffix(token) in ADDED_WORDS -> true
        else -> false
    }

    private companion object {
        val ADDED_WORDS = setOf(
            "gh", "ghana", "momo", "cash", "online", "verify", "promo", "bonus", "secure", "my", "help", "support",
            "care", "portal", "login", "update", "pay", "app", "gov", "official",
        )
    }
}
