package gh.scamcheck

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertFalse

class ScamCheckerTest {
    private val knowledgeDir = File("../knowledge").takeIf { it.isDirectory } ?: File("knowledge")
    private val knowledge = loadKnowledge(knowledgeDir)
    private val checker = ScamChecker(knowledge)

    private fun verdict(text: String, sender: String? = null) = checker.check(CheckInput(text, sender))
    private fun ids(text: String, sender: String? = null) = verdict(text, sender).signals.map { it.id }

    @Test fun `asking for a code is red`() {
        assertEquals(Verdict.RED, verdict("Please send me the code we just sent to your phone").verdict)
    }

    @Test fun `a genuine one-time code message is not flagged for asking`() {
        val r = verdict("Your one-time code is 482913. Do not share this code with anyone.")
        assertFalse("asks_secret" in r.signals.map { it.id })
        assertEquals(Verdict.GREEN, r.verdict)
    }

    @Test fun `wrong transfer refund request is red`() {
        assertEquals(Verdict.RED, verdict("I sent 450.00 cedis to your number by mistake, please send it back").verdict)
    }

    @Test fun `money alert from a personal number is red`() {
        val r = verdict("You have received GHS 450.00 from KWAME. Your new balance is GHS 470.50.", "0209876543")
        assertTrue("money_alert_from_person" in r.signals.map { it.id })
        assertEquals(Verdict.RED, r.verdict)
    }

    @Test fun `the same alert from the network's sender name is fine`() {
        assertEquals(Verdict.GREEN, verdict("You have received GHS 450.00 from KWAME. Your new balance is GHS 470.50.", "MobileMoney").verdict)
    }

    @Test fun `look-alike company links are caught and the real site is not`() {
        assertTrue("link_brand_lookalike" in ids("Verify at https://mtn-momo-verify.com/update"))
        assertTrue("link_brand_lookalike" in ids("Go to telecel-cash-gh.icu now"))
        assertTrue("link_brand_lookalike" in ids("Login at http://rntn-gh.com"))
        assertFalse("link_brand_lookalike" in ids("Check offers on https://mtn.com.gh/offers"))
        assertFalse("link_brand_lookalike" in ids("See https://help-center.mtn.com.gh/hc"))
        assertFalse("link_brand_lookalike" in ids("Visit https://grace-church.org and https://bogus.com"))
    }

    @Test fun `short links, bare addresses and disguised letters`() {
        assertTrue("link_hidden_address" in ids("See bit.ly/abc123"))
        assertTrue("link_raw_ip" in ids("Open http://185.22.14.9/gh/parcel"))
        assertTrue("link_disguised_letters" in ids("Open https://xn--mtn-gh-9ya.com"))
    }

    @Test fun `numbers are normalised the same way`() {
        assertEquals("0244123456", Numbers.normalise("+233 24 412 3456"))
        assertEquals("0244123456", Numbers.normalise("024-412-3456"))
        assertEquals(listOf("0244123456"), Numbers.extract("Call 0244123456 or +233244123456"))
    }

    @Test fun `reported numbers raise the verdict and official lines never do`() {
        val withReports = ScamChecker(knowledge, reports = { n ->
            when (n) { "0551234567" -> ReportInfo(12, "fake_seller"); "292" -> ReportInfo(50, null); else -> null }
        })
        assertEquals(Verdict.RED, withReports.checkNumber("0551234567").verdict)
        assertEquals(Verdict.GREEN, withReports.checkNumber("0244000000").verdict)
        assertEquals(Verdict.GREEN, withReports.check(CheckInput("Call 292 before sending money")).verdict)
    }

    @Test fun `a link marked bad online is red`() {
        val c = ScamChecker(knowledge, linkReputation = { it.registrableDomain == "evil-site.com" })
        assertEquals(Verdict.RED, c.check(CheckInput("see https://evil-site.com/x")).verdict)
    }

    @Test fun `every rule has explanation text`() {
        val ex = Explainer(File(knowledgeDir, "explanations.json").readText())
        val missing = knowledge.rules.map { it.id }.filterNot(ex::hasExplanation)
        assertTrue(missing.isEmpty(), "No explanation for $missing")
    }

    @Test fun `false alarms stay under 2 in 100 on the genuine seed messages`() {
        val rows = Csv.read(File(knowledgeDir.parentFile ?: File("."), "testdata/seed_messages.csv").let {
            if (it.exists()) it else File("testdata/seed_messages.csv")
        })
        val genuine = rows.filter { it["label"] == "genuine" }
        val falseRed = genuine.filter { checker.check(CheckInput(it["text"]!!, it["sender"]?.ifBlank { null })).verdict == Verdict.RED }
        assertTrue(falseRed.size * 100 < genuine.size * 2 + 1, "False reds: ${falseRed.map { it["id"] }}")
    }
}

class PresentationTest {
    private val dir = File("../knowledge").takeIf { it.isDirectory } ?: File("knowledge")
    private val checker = ScamChecker(loadKnowledge(dir))
    private val explainer = Explainer(File(dir, "explanations.json").readText())

    @Test fun `red screen has a reason, a next step and the report line`() {
        val s = explainer.screenFor(checker.check(CheckInput("Send me the code we just sent to your phone")))
        assertEquals(Verdict.RED, s.verdict)
        assertTrue(s.reasons.isNotEmpty() && s.reasons.all { it.next.isNotBlank() })
        assertTrue(s.ifAlreadySent!!.contains("292"))
        assertTrue(s.speech.startsWith(s.headline))
    }

    @Test fun `green screen has no report line`() {
        val s = explainer.screenFor(checker.check(CheckInput("Happy birthday my brother!")))
        assertEquals(Verdict.GREEN, s.verdict)
        assertEquals(null, s.ifAlreadySent)
    }

    @Test fun `scam cards parse into ten cards without link addresses`() {
        val cards = ScamCards.parse(File(dir, "scam_cards.md").readText())
        assertEquals(10, cards.size)
        assertTrue(cards.all { c -> c.lines.isNotEmpty() && c.lines.none { it.second.contains("https://") } })
        assertEquals("Do this", cards.first().lines.first { it.first == "Do this" }.first)
    }
}

class SellerAndNotesTest {
    private val dir = File("../knowledge").takeIf { it.isDirectory } ?: File("knowledge")
    private val knowledge = loadKnowledge(dir)
    private val checker = ScamChecker(knowledge)
    private val explainer = Explainer(File(dir, "explanations.json").readText())

    @Test fun `a seller who only wants payment first is amber, not red`() {
        val r = SellerCheck.check(checker, null, mapOf("seller_pay_first" to true))
        assertEquals(Verdict.AMBER, r.verdict)
    }

    @Test fun `a seller with most warning signs is red`() {
        val yes = SellerCheck.questions.associate { it.id to true }
        assertEquals(Verdict.RED, SellerCheck.check(checker, null, yes).verdict)
    }

    @Test fun `a reported seller number is red even with clean answers`() {
        val c = ScamChecker(knowledge, reports = { if (it == "0551234567") ReportInfo(15, "fake_seller") else null })
        val r = SellerCheck.check(c, "+233 55 123 4567", emptyMap())
        assertEquals(Verdict.RED, r.verdict)
        assertEquals("number_reported_many", r.signals.first().id)
    }

    @Test fun `a lone number or link says what green means`() {
        assertEquals("number_not_reported", checker.check(CheckInput("0244123456")).signals.single().id)
        assertEquals("link_no_warning", checker.check(CheckInput("https://example.com/shop")).signals.single().id)
        assertEquals(Verdict.GREEN, checker.check(CheckInput("0244123456")).verdict)
        assertTrue(checker.check(CheckInput("Happy birthday my brother!")).signals.isEmpty())
    }

    @Test fun `every seller question and note has explanation text`() {
        val ids = SellerCheck.questions.map { it.id } + listOf("number_not_reported", "link_no_warning")
        assertTrue(ids.all(explainer::hasExplanation), "Missing: ${ids.filterNot(explainer::hasExplanation)}")
    }
}
