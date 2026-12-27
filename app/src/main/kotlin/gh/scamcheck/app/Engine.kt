package gh.scamcheck.app

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import gh.scamcheck.CheckInput
import gh.scamcheck.Explainer
import gh.scamcheck.Knowledge
import gh.scamcheck.ResultScreen
import gh.scamcheck.ScamCard
import gh.scamcheck.ScamCards
import gh.scamcheck.ScamChecker
import gh.scamcheck.SellerCheck
import gh.scamcheck.screenFor
import java.io.IOException

/** Loads the checker once from the app's built-in knowledge files. Nothing here uses the internet. */
class Engine private constructor(
    private val checker: ScamChecker,
    private val explainer: Explainer,
    val cards: List<ScamCard>,
) {
    fun check(text: String, sender: String?): ResultScreen =
        explainer.screenFor(checker.check(CheckInput(text.trim(), sender?.trim()?.ifBlank { null })))

    fun checkSeller(number: String, answers: Map<String, Boolean>): ResultScreen =
        explainer.screenFor(SellerCheck.check(checker, number.trim().ifBlank { null }, answers), max = 3)

    companion object {
        @Volatile private var instance: Engine? = null

        fun get(context: Context): Engine = instance ?: synchronized(this) {
            instance ?: load(context.applicationContext).also { instance = it }
        }

        private fun load(ctx: Context): Engine {
            fun read(name: String) = ctx.assets.open(name).bufferedReader().use { it.readText() }
            val knowledge = Knowledge.fromJson(read("rules.json"), read("links.json"), read("contacts.json"))
            return Engine(ScamChecker(knowledge), Explainer(read("explanations.json")), ScamCards.parse(read("scam_cards.md")))
        }
    }
}

/** Reads the words in a screenshot on the phone. Calls [onDone] with the text, or null if it couldn't read any. */
fun readScreenshot(context: Context, uri: Uri, onDone: (String?) -> Unit) {
    val image = try {
        InputImage.fromFilePath(context, uri)
    } catch (e: IOException) {
        onDone(null); return
    }
    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    recognizer.process(image)
        .addOnSuccessListener { onDone(it.text.takeIf { t -> t.isNotBlank() }) }
        .addOnFailureListener { onDone(null) }
        .addOnCompleteListener { recognizer.close() }
}
