package gh.scamcheck

import java.io.File

/**
 * Measures the checker on a CSV of labelled messages.
 *
 *   gradle -q :core:run --args="testdata/seed_messages.csv"
 *   gradle -q :core:run --args="path/to/other.csv --verbose"
 *
 * The CSV needs a header with a "text" column and a "label" column. Labels scam, spam, smishing, phishing or 1
 * count as scam; genuine, ham, legit or 0 count as genuine. An optional "sender" column is used when present.
 *
 * To check one message and see what the person would read (note the single quotes inside):
 *   gradle -q :core:run --args="'--text=Please send me the code we just sent you' --sender=0244123456"
 */
fun main(args: Array<String>) {
    args.firstOrNull { it.startsWith("--text=") }?.let { return checkOne(args, it.substringAfter("=")) }
    val csvPath = args.firstOrNull { !it.startsWith("--") } ?: "testdata/seed_messages.csv"
    val verbose = "--verbose" in args
    val knowledgeDir = File(args.firstOrNull { it.startsWith("--knowledge=") }?.substringAfter("=") ?: "knowledge")

    val checker = ScamChecker(loadKnowledge(knowledgeDir))
    val explainer = Explainer(File(knowledgeDir, "explanations.json").readText())
    val rows = Csv.read(File(csvPath))

    val counts = mutableMapOf<Pair<Boolean, Verdict>, Int>()
    val misses = mutableListOf<String>()
    for (row in rows) {
        val text = row["text"] ?: continue
        val isScam = when (row["label"]?.trim()?.lowercase()) {
            "scam", "spam", "smishing", "phishing", "1" -> true
            "genuine", "ham", "legit", "legitimate", "0" -> false
            else -> continue
        }
        val r = checker.check(CheckInput(text, row["sender"]?.takeIf { it.isNotBlank() }))
        counts.merge(isScam to r.verdict, 1, Int::plus)
        val wrong = (isScam && r.verdict == Verdict.GREEN) || (!isScam && r.verdict == Verdict.RED)
        if (wrong || verbose) {
            val tag = when { !wrong -> "    "; isScam -> "MISS"; else -> "FALSE RED" }
            misses += "$tag [${row["id"] ?: "-"}] ${r.verdict} score=${r.score} ${r.signals.joinToString { it.id }}\n      ${text.take(110)}"
        }
    }

    fun c(scam: Boolean, v: Verdict) = counts[scam to v] ?: 0
    val scams = Verdict.entries.sumOf { c(true, it) }
    val genuine = Verdict.entries.sumOf { c(false, it) }
    println("Messages: ${scams + genuine} ($scams scam, $genuine genuine) from $csvPath")
    println()
    println("              red   amber   green")
    println("Scam        %5d   %5d   %5d".format(c(true, Verdict.RED), c(true, Verdict.AMBER), c(true, Verdict.GREEN)))
    println("Genuine     %5d   %5d   %5d".format(c(false, Verdict.RED), c(false, Verdict.AMBER), c(false, Verdict.GREEN)))
    println()
    if (scams > 0) println("Scams caught (red or amber): %.1f%%   red only: %.1f%%".format(
        100.0 * (c(true, Verdict.RED) + c(true, Verdict.AMBER)) / scams, 100.0 * c(true, Verdict.RED) / scams))
    if (genuine > 0) println("Genuine shown red (false alarm): %.1f%%   shown amber: %.1f%%".format(
        100.0 * c(false, Verdict.RED) / genuine, 100.0 * c(false, Verdict.AMBER) / genuine))
    if (misses.isNotEmpty()) { println(); misses.forEach(::println) }

    val noText = checker.let { knowledgeRuleIds(knowledgeDir) }.filterNot(explainer::hasExplanation)
    if (noText.isNotEmpty()) println("\nRules with no explanation text: $noText")
}

private fun checkOne(args: Array<String>, text: String) {
    val dir = File(args.firstOrNull { it.startsWith("--knowledge=") }?.substringAfter("=") ?: "knowledge")
    val sender = args.firstOrNull { it.startsWith("--sender=") }?.substringAfter("=")
    val r = ScamChecker(loadKnowledge(dir)).check(CheckInput(text, sender))
    val ex = Explainer(File(dir, "explanations.json").readText())
    println("${r.verdict}: ${ex.headline(r.verdict)}")
    ex.reasons(r).forEach { (why, next) -> println("- $why\n  $next") }
    if (r.verdict == Verdict.RED) println(ex.afterRed())
    println("(signs: ${r.signals.joinToString { "${it.id}=${it.weight}" }})")
}

fun loadKnowledge(dir: File): Knowledge = Knowledge.fromJson(
    File(dir, "rules.json").readText(), File(dir, "links.json").readText(), File(dir, "contacts.json").readText(),
)

private fun knowledgeRuleIds(dir: File): List<String> = loadKnowledge(dir).rules.map { it.id }

/** A small CSV reader: quoted fields, doubled quotes inside them, commas and new lines inside quotes. */
internal object Csv {
    fun read(f: File): List<Map<String, String>> {
        val records = parse(f.readText())
        if (records.isEmpty()) return emptyList()
        val header = records.first().map { it.trim().lowercase() }
        return records.drop(1).filter { it.any(String::isNotBlank) }.map { rec -> header.zip(rec).toMap() }
    }

    fun parse(s: String): List<List<String>> {
        val out = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            when {
                quoted && ch == '"' && i + 1 < s.length && s[i + 1] == '"' -> { field.append('"'); i++ }
                ch == '"' -> quoted = !quoted
                !quoted && ch == ',' -> { row += field.toString(); field.clear() }
                !quoted && (ch == '\n' || ch == '\r') -> {
                    if (ch == '\r' && i + 1 < s.length && s[i + 1] == '\n') i++
                    row += field.toString(); field.clear(); out += row; row = mutableListOf()
                }
                else -> field.append(ch)
            }
            i++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) { row += field.toString(); out += row }
        return out
    }
}
