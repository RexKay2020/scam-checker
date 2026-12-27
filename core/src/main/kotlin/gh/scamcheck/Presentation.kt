package gh.scamcheck

/** Everything the result screen shows, as plain text, so the Android screen only lays it out. */
data class ResultScreen(
    val verdict: Verdict,
    val headline: String,
    val reasons: List<Reason>,
    /** Shown only on red: what to do if money or a code has already gone. */
    val ifAlreadySent: String?,
    /** Everything above in one block, for reading aloud. */
    val speech: String,
) {
    data class Reason(val why: String, val next: String)
}

fun Explainer.screenFor(r: CheckResult, lang: String = "en", max: Int = 2): ResultScreen {
    val reasons = reasons(r, lang, max).map { (why, next) -> ResultScreen.Reason(why, next) }
    val after = if (r.verdict == Verdict.RED) afterRed(lang) else null
    val headline = headline(r.verdict, lang)
    val speech = buildString {
        append(headline)
        reasons.forEach { append(' ').append(it.why).append(' ').append(it.next) }
        after?.let { append(' ').append(it) }
    }
    return ResultScreen(r.verdict, headline, reasons, after, speech)
}

/** One "learn the common tricks" card, read from scam_cards.md. */
data class ScamCard(val title: String, val lines: List<Pair<String, String>>)

object ScamCards {
    private val link = Regex("\\[([^\\]]+)]\\([^)]+\\)")

    /** Reads "## N. Title" headings and "- **Label:** text" lines. Links keep their words and lose the address. */
    fun parse(markdown: String): List<ScamCard> {
        val cards = mutableListOf<ScamCard>()
        var title: String? = null
        var lines = mutableListOf<Pair<String, String>>()
        fun flush() { title?.let { cards += ScamCard(it, lines) }; lines = mutableListOf() }
        for (raw in markdown.lines()) {
            val line = raw.trim()
            when {
                line.startsWith("## ") -> { flush(); title = line.removePrefix("## ").replace(Regex("^\\d+\\.\\s*"), "") }
                line.startsWith("- **") && title != null -> {
                    val label = line.substringAfter("- **").substringBefore(":**").trim()
                    val text = link.replace(line.substringAfter(":**").trim(), "$1")
                    lines += label to text
                }
            }
        }
        flush()
        return cards
    }
}
