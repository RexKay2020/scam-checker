package gh.scamcheck

import java.util.Locale

internal object Text {
    private val urlLike = Regex(
        "(?i)\\b(?:https?://\\S+|(?:[a-z0-9-]+\\.)+(?:" + Links.BARE_TLDS.joinToString("|") + ")(?:/\\S*)?)(?![a-z0-9])"
    )
    private val decimal = Regex("(\\d)[.,](\\d)")
    private val spaces = Regex("[ \\t\\u00A0]+")

    /**
     * Lower case, plain quotes, cedi signs written as "ghs", links replaced by the word "link",
     * and decimal points removed so "GHS 450.00" doesn't split a sentence.
     */
    fun normalise(raw: String): String {
        var s = raw.lowercase(Locale.ROOT)
            .replace('\u2019', '\'').replace('\u2018', '\'')
            .replace('\u201C', '"').replace('\u201D', '"')
            .replace("gh\u20B5", "ghs ").replace("gh\u00A2", "ghs ")
            .replace("\u20B5", "ghs ").replace("\u00A2", "ghs ")
            .replace("ghc ", "ghs ")
        s = urlLike.replace(s, " link ")
        s = decimal.replace(s, "$1$2")
        s = spaces.replace(s, " ")
        return s.trim()
    }

    /** Splits on ! ? new lines, and full stops followed by a space. */
    fun sentences(normalised: String): List<String> =
        normalised.split(Regex("(?<=[!?\\n])|(?<=\\.)(?=\\s)")).map { it.trim() }.filter { it.isNotEmpty() }
}
