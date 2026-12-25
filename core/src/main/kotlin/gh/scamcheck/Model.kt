package gh.scamcheck

/** What the person sees: red "Don't send", amber "Check first", green "No warning signs found". */
enum class Verdict { RED, AMBER, GREEN }

/** What the person shares into the app. [sender] is optional: a number or sender name if they know it. */
data class CheckInput(val text: String, val sender: String? = null)

/** One warning sign. [id] keys into explanations.json. A weight of 3 or more is enough for red on its own. */
data class Signal(
    val id: String,
    val weight: Int,
    val scamType: String,
    val evidence: String,
    /** A sign like "urgent" that only counts when another warning sign is present. */
    val booster: Boolean = false,
)

data class FoundLink(val raw: String, val host: String, val registrableDomain: String)

data class CheckResult(
    val verdict: Verdict,
    val score: Int,
    val signals: List<Signal>,
    val links: List<FoundLink>,
    val numbers: List<String>,
) {
    /** The scam type of the strongest sign, for the "report" button and the scam card to show. */
    val mainScamType: String? get() = signals.maxByOrNull { it.weight }?.scamType
}

/** Reports of a number, link or seller handle from the shared list (on the phone or from the server). */
data class ReportInfo(val count: Int, val topScamType: String?)

fun interface ReportSource {
    fun reportsFor(normalisedNumber: String): ReportInfo?
}

/** Online known-bad link list (Google Web Risk through the app's server). Returns true when the link is listed. */
fun interface LinkReputation {
    fun isKnownBad(link: FoundLink): Boolean
}
