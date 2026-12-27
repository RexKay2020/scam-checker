package gh.scamcheck

/**
 * "Check a seller": a few yes/no questions about an online seller, plus the shared reports on their number.
 * The questions alone never make it red unless most of them are yes, because plenty of honest sellers ask for
 * payment first. Reports on the number can make it red, as in the message check.
 */
object SellerCheck {
    data class Question(val id: String, val text: String, val weight: Int)

    val questions = listOf(
        Question("seller_pay_first", "Do they want full payment before delivery?", 2),
        Question("seller_no_pod", "Did they refuse payment on delivery, or meeting in person?", 1),
        Question("seller_too_cheap", "Is the price much lower than in shops?", 1),
        Question("seller_rush", "Are they rushing you, for example \"only 2 left\" or \"pay today\"?", 1),
        Question("seller_new_account", "Is their page new, or does it have few posts or real reviews?", 1),
        Question("seller_name_mismatch", "Does the mobile money name differ from the shop's name?", 1),
    )

    /** [answers] maps question ids to yes (true) or no (false). Unanswered questions count as no. */
    fun check(checker: ScamChecker, sellerNumber: String?, answers: Map<String, Boolean>): CheckResult {
        val fromQuestions = questions.filter { answers[it.id] == true }
            .map { Signal(it.id, it.weight, "fake_seller", it.text) }
        val questionScore = fromQuestions.sumOf { it.weight }

        val numberResult = sellerNumber?.takeIf { it.isNotBlank() }?.let { checker.checkNumber(it) }
        val numberSignals = numberResult?.signals.orEmpty().filter { it.weight > 0 }

        val fromQuestionsVerdict = when {
            questionScore >= 5 -> Verdict.RED
            questionScore >= 1 -> Verdict.AMBER
            else -> Verdict.GREEN
        }
        val verdict = listOfNotNull(fromQuestionsVerdict, numberResult?.verdict).minBy { it.ordinal } // RED < AMBER < GREEN
        val signals = (numberSignals + fromQuestions.sortedByDescending { it.weight }).ifEmpty {
            numberResult?.signals.orEmpty() // keeps the "no reports yet" note when nothing is wrong
        }
        return CheckResult(verdict, questionScore + numberSignals.sumOf { it.weight }, signals, emptyList(), numberResult?.numbers.orEmpty())
    }
}
