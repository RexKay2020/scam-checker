package gh.scamcheck

internal object Numbers {
    private val ghanaMobile = Regex("(?<![\\d+])(?:\\+?233|0)[\\s-]?(\\d{2})[\\s-]?(\\d{3})[\\s-]?(\\d{4})(?!\\d)")
    private val moneyAlert = Regex(
        "(?i)\\b(you have received|payment received|received (ghs|gh)|cash in|credited (with|to your))\\b[\\s\\S]{0,120}\\b(balance|transaction id|trans(action)? ref)",
    )

    /** "+233 24 412 3456", "0244123456" and "024-412-3456" all become "0244123456". Short codes stay as written. */
    fun normalise(n: String): String {
        val m = ghanaMobile.find(n.trim())
        return if (m != null) "0" + m.groupValues[1] + m.groupValues[2] + m.groupValues[3] else n.trim().lowercase()
    }

    fun extract(text: String): List<String> = ghanaMobile.findAll(text).map { normalise(it.value) }.distinct().toList()

    /** True when the sender is an ordinary Ghana mobile number, not a sender name like "MobileMoney" or a short code. */
    fun isPersonalNumber(sender: String?): Boolean {
        if (sender == null) return false
        val compact = sender.replace(Regex("[\\s-]"), "")
        return ghanaMobile.matches(compact)
    }

    fun looksLikeMoneyAlert(text: String) = moneyAlert.containsMatchIn(text)
}
