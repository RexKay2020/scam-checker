package gh.scamcheck

import org.json.JSONArray
import org.json.JSONObject
import java.util.regex.Pattern

internal const val FLAGS = Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE

data class Rule(
    val id: String,
    val scamType: String,
    val weight: Int,
    val anyOf: List<Pattern>,
    val allOf: List<List<Pattern>>,
    val unless: List<Pattern>,
    val requiresLink: Boolean,
    val boosterOnly: Boolean,
)

data class Brand(val name: String, val tokens: List<String>, val officialDomains: List<String>)

data class LinkKnowledge(val shorteners: Set<String>, val riskyEndings: Set<String>, val brands: List<Brand>)

/** Everything the checker knows. Built from the JSON files in knowledge/, which ship inside the app. */
class Knowledge(
    val rules: List<Rule>,
    val links: LinkKnowledge,
    /** Official numbers and short codes, which the app never flags. */
    val officialNumbers: Set<String>,
) {
    companion object {
        fun fromJson(rulesJson: String, linksJson: String, contactsJson: String): Knowledge =
            Knowledge(parseRules(rulesJson), parseLinks(linksJson), parseContacts(contactsJson))

        private fun patterns(a: JSONArray?): List<Pattern> =
            if (a == null) emptyList() else (0 until a.length()).map { Pattern.compile(a.getString(it), FLAGS) }

        private fun strings(a: JSONArray?): List<String> =
            if (a == null) emptyList() else (0 until a.length()).map { a.getString(it).lowercase() }

        private fun parseRules(json: String): List<Rule> {
            val arr = JSONObject(json).getJSONArray("rules")
            return (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val allOf = o.optJSONArray("allOf")
                Rule(
                    id = o.getString("id"),
                    scamType = o.getString("scamType"),
                    weight = o.getInt("weight"),
                    anyOf = patterns(o.optJSONArray("anyOf")),
                    allOf = if (allOf == null) emptyList() else (0 until allOf.length()).map { patterns(allOf.getJSONArray(it)) },
                    unless = patterns(o.optJSONArray("unless")),
                    requiresLink = o.optBoolean("requiresLink", false),
                    boosterOnly = o.optBoolean("boosterOnly", false),
                ).also {
                    require(it.anyOf.isNotEmpty() || it.allOf.isNotEmpty()) { "Rule ${it.id} has no patterns" }
                }
            }
        }

        private fun parseLinks(json: String): LinkKnowledge {
            val o = JSONObject(json)
            val brands = o.getJSONArray("brands")
            return LinkKnowledge(
                shorteners = strings(o.getJSONArray("shorteners")).toSet(),
                riskyEndings = strings(o.getJSONArray("riskyEndings")).toSet(),
                brands = (0 until brands.length()).map {
                    val b = brands.getJSONObject(it)
                    Brand(b.getString("name"), strings(b.getJSONArray("tokens")), strings(b.getJSONArray("officialDomains")))
                },
            )
        }

        private fun parseContacts(json: String): Set<String> {
            val arr = JSONObject(json).getJSONArray("contacts")
            return (0 until arr.length()).map { Numbers.normalise(arr.getJSONObject(it).getString("number")) }.toSet()
        }
    }
}
