package gh.scamcheck

/**
 * The offline checker. It runs the scam rules, the link checks and the number checks, and combines them
 * into one verdict. The on-device AI model will plug in as one more source of signals (see [extraSignals]).
 */
class ScamChecker(
    private val knowledge: Knowledge,
    private val reports: ReportSource? = null,
    linkReputation: LinkReputation? = null,
    /** Later: the AI model's signals, for example Signal("ai_scam_likely", 2, "...", "score 0.91"). */
    private val extraSignals: ((CheckInput) -> List<Signal>)? = null,
) {
    private val linkChecker = LinkChecker(knowledge.links, linkReputation)

    fun check(input: CheckInput): CheckResult {
        val links = Links.extract(input.text)
        val numbers = Numbers.extract(input.text)
        val norm = Text.normalise(input.text)
        val sentences = Text.sentences(norm)

        val signals = mutableListOf<Signal>()
        for (rule in knowledge.rules) matchRule(rule, norm, sentences, links.isNotEmpty())?.let { signals += it }
        signals += linkChecker.check(links)
        signals += numberSignals(input, numbers, signals)
        extraSignals?.invoke(input)?.let { signals += it }

        val grouped = signals.groupBy { it.id }.map { (_, same) -> same.maxBy { it.weight } }
        val unique = (if (grouped.all { it.booster }) emptyList() else grouped).ifEmpty { notesWhenClean(input, links, numbers) }
        val score = unique.sumOf { it.weight }
        val verdict = when {
            unique.any { it.weight >= 3 } || score >= 3 -> Verdict.RED
            score >= 1 -> Verdict.AMBER
            else -> Verdict.GREEN
        }
        return CheckResult(verdict, score, unique.sortedByDescending { it.weight }, links, numbers)
    }

    /**
     * When nothing is wrong and the person only typed a number or a link, say what "green" means for it,
     * so a clean result isn't read as "this number is safe". These notes weigh nothing.
     */
    private fun notesWhenClean(input: CheckInput, links: List<FoundLink>, numbers: List<String>): List<Signal> {
        val words = input.text.trim().split(Regex("\\s+")).size
        return when {
            words <= 4 && numbers.isNotEmpty() -> listOf(Signal("number_not_reported", 0, "none", numbers.first()))
            words <= 4 && links.isNotEmpty() -> listOf(Signal("link_no_warning", 0, "none", links.first().raw))
            else -> emptyList()
        }
    }

    /** Check a single number typed or pasted by the person. */
    fun checkNumber(number: String): CheckResult = check(CheckInput(number))

    private fun matchRule(rule: Rule, norm: String, sentences: List<String>, hasLink: Boolean): Signal? {
        if (rule.requiresLink && !hasLink) return null
        if (rule.anyOf.isNotEmpty()) {
            for (s in sentences) {
                for (p in rule.anyOf) {
                    val m = p.matcher(s)
                    if (m.find() && rule.unless.none { it.matcher(s).find() }) {
                        return Signal(rule.id, rule.weight, rule.scamType, m.group(), rule.boosterOnly)
                    }
                }
            }
        }
        if (rule.allOf.isNotEmpty()) {
            if (rule.unless.any { it.matcher(norm).find() }) return null
            val bits = rule.allOf.map { group ->
                group.firstNotNullOfOrNull { p -> p.matcher(norm).let { m -> if (m.find()) m.group() else null } } ?: return null
            }
            return Signal(rule.id, rule.weight, rule.scamType, bits.joinToString(" … "), rule.boosterOnly)
        }
        return null
    }

    private fun numberSignals(input: CheckInput, numbers: List<String>, soFar: List<Signal>): List<Signal> {
        val out = mutableListOf<Signal>()
        val senderIsPerson = Numbers.isPersonalNumber(input.sender)

        if (senderIsPerson && Numbers.looksLikeMoneyAlert(input.text)) {
            out += Signal("money_alert_from_person", 3, "wrong_transfer", "alert from ${input.sender}")
        }
        val claimsOfficial = soFar.any { it.id == "claims_staff" || it.id == "account_threat" || it.id == "prize_claim" }
        val personalNumberInText = numbers.any { it !in knowledge.officialNumbers }
        if (claimsOfficial && (senderIsPerson || personalNumberInText)) {
            out += Signal("personal_number_official", 1, "impersonation", input.sender ?: numbers.first())
        }

        val toLookUp = (numbers + listOfNotNull(input.sender?.takeIf { senderIsPerson }?.let { Numbers.normalise(it) }))
            .distinct().filter { it !in knowledge.officialNumbers }
        for (n in toLookUp) {
            val r = reports?.reportsFor(n) ?: continue
            when {
                r.count >= 10 -> out += Signal("number_reported_many", 3, r.topScamType ?: "reported", "$n: ${r.count} reports")
                r.count >= 3 -> out += Signal("number_reported", 2, r.topScamType ?: "reported", "$n: ${r.count} reports")
            }
        }
        return out
    }
}
