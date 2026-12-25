package gh.scamcheck

import org.json.JSONObject

/** Turns a result into the words the person sees, from explanations.json. Falls back to English while Twi is missing. */
class Explainer(explanationsJson: String) {
    private val root = JSONObject(explanationsJson)

    fun headline(v: Verdict, lang: String = "en"): String =
        pick(root.getJSONObject("verdicts").getJSONObject(v.name.lowercase()), lang)

    /** Up to [max] reasons, strongest first, each with its safe next step. */
    fun reasons(r: CheckResult, lang: String = "en", max: Int = 2): List<Pair<String, String>> =
        r.signals.take(max).mapNotNull { s ->
            val o = root.getJSONObject("reasons").optJSONObject(s.id) ?: return@mapNotNull null
            pick(o, lang) to o.optString("next")
        }

    fun afterRed(lang: String = "en"): String = pick(root.getJSONObject("afterRed"), lang)

    fun hasExplanation(id: String) = root.getJSONObject("reasons").has(id)

    private fun pick(o: JSONObject, lang: String): String =
        if (lang != "en" && !o.isNull(lang)) o.getString(lang) else o.getString("en")
}
