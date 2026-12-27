package gh.scamcheck.app

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import gh.scamcheck.ResultScreen
import gh.scamcheck.ScamCard
import gh.scamcheck.SellerCheck
import gh.scamcheck.Verdict

private sealed interface Page {
    data object Input : Page
    data class Result(val screen: ResultScreen, val checked: String) : Page
    data object Cards : Page
    data object Seller : Page
}

@Composable
fun ScamCheckerApp(
    engine: Engine,
    shared: Shared?,
    onSharedUsed: () -> Unit,
    speak: (String) -> Boolean,
    stopSpeaking: () -> Unit,
) {
    var page by remember { mutableStateOf<Page>(Page.Input) }
    var text by remember { mutableStateOf("") }
    var sender by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current

    fun runCheck() {
        if (text.isBlank()) return
        stopSpeaking()
        page = Page.Result(engine.check(text, sender), text)
    }

    fun useImage(uri: Uri) {
        status = "Reading the words in the picture…"
        readScreenshot(context, uri) { found ->
            if (found == null) {
                status = "I couldn't read any words in that picture. Try pasting the message instead."
                page = Page.Input
            } else {
                status = null
                text = found
                runCheck()
            }
        }
    }

    // Something was shared in from another app: check it straight away.
    LaunchedEffect(shared) {
        when (shared) {
            is Shared.Text -> { text = shared.text; sender = ""; runCheck() }
            is Shared.Image -> { sender = ""; useImage(shared.uri) }
            null -> Unit
        }
        if (shared != null) onSharedUsed()
    }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) useImage(uri)
    }

    BackHandler(enabled = page != Page.Input) { stopSpeaking(); page = Page.Input }

    MaterialTheme {
        Scaffold { inner ->
            Column(Modifier.padding(inner).fillMaxSize()) {
                when (val p = page) {
                    Page.Input -> InputPage(
                        text = text, onText = { text = it },
                        sender = sender, onSender = { sender = it },
                        status = status,
                        onCheck = ::runCheck,
                        onPickImage = { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        onCards = { page = Page.Cards },
                        onSeller = { page = Page.Seller },
                    )
                    is Page.Result -> ResultPage(
                        screen = p.screen,
                        checked = p.checked,
                        onWrong = {
                            val report = "Scam Checker said \"${p.screen.headline}\" for this, and I think that's wrong:\n\n${p.checked}"
                            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report)
                            context.startActivity(Intent.createChooser(send, "Tell the app maker"))
                        },
                        onSpeak = { if (!speak(p.screen.speech)) status = "Reading aloud isn't ready yet on this phone." },
                        onAgain = { stopSpeaking(); text = ""; sender = ""; page = Page.Input },
                        onCards = { stopSpeaking(); page = Page.Cards },
                    )
                    Page.Cards -> CardsPage(engine.cards) { page = Page.Input }
                    Page.Seller -> SellerPage(
                        onCheck = { number, answers ->
                            val summary = "Seller check" + (if (number.isNotBlank()) " for $number" else "") + ": " +
                                SellerCheck.questions.joinToString("; ") { q -> "${q.text} ${if (answers[q.id] == true) "Yes" else "No"}" }
                            page = Page.Result(engine.checkSeller(number, answers), summary)
                        },
                        onBack = { page = Page.Input },
                    )
                }
            }
        }
    }
}

@Composable
private fun InputPage(
    text: String, onText: (String) -> Unit,
    sender: String, onSender: (String) -> Unit,
    status: String?,
    onCheck: () -> Unit,
    onPickImage: () -> Unit,
    onCards: () -> Unit,
    onSeller: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Is this a scam?", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(
            "Paste or share a message, phone number or link before you pay. The check happens on your phone; nothing is sent anywhere.",
            style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedTextField(
            value = text, onValueChange = onText,
            label = { Text("Message, number or link") },
            minLines = 5, modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = sender, onValueChange = onSender,
            label = { Text("Who sent it? Number or name (optional)") },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { clipboard.getText()?.text?.let(onText) }) { Text("Paste") }
            OutlinedButton(onClick = onPickImage) { Text("Check a screenshot") }
        }
        status?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        Button(onClick = onCheck, enabled = text.isNotBlank(), modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text("Check", style = MaterialTheme.typography.titleMedium)
        }
        OutlinedButton(onClick = onSeller, modifier = Modifier.fillMaxWidth()) { Text("Buying online? Check a seller") }
        TextButton(onClick = onCards) { Text("Learn the common tricks") }
        Spacer(Modifier.height(8.dp))
        Text(
            "Independent app. Not from any network, bank or the Cyber Security Authority. Test version: it can miss new scams.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

private fun colours(v: Verdict): Pair<Color, Color> = when (v) {
    Verdict.RED -> Color(0xFFB3261E) to Color.White
    Verdict.AMBER -> Color(0xFFF6B100) to Color(0xFF1C1B1F)
    Verdict.GREEN -> Color(0xFF1E7B34) to Color.White
}

@Composable
private fun ResultPage(
    screen: ResultScreen,
    checked: String,
    onWrong: () -> Unit,
    onSpeak: () -> Unit,
    onAgain: () -> Unit,
    onCards: () -> Unit,
) {
    val (bg, fg) = colours(screen.verdict)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Card(colors = CardDefaults.cardColors(containerColor = bg, contentColor = fg), modifier = Modifier.fillMaxWidth()) {
            Text(screen.headline, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(20.dp))
        }
        screen.reasons.forEach { r ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(r.why, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Text(r.next, style = MaterialTheme.typography.bodyLarge)
            }
        }
        screen.ifAlreadySent?.let {
            Card(modifier = Modifier.fillMaxWidth()) { Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(16.dp)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onSpeak) { Text("Read aloud") }
            OutlinedButton(onClick = onAgain) { Text("Check another") }
        }
        TextButton(onClick = onCards) { Text("Learn the common tricks") }
        TextButton(onClick = onWrong) { Text("Was this wrong? Tell the app maker") }
        Text("What was checked", style = MaterialTheme.typography.labelLarge)
        Text(checked.take(600), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun CardsPage(cards: List<ScamCard>, onBack: () -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                TextButton(onClick = onBack) { Text("Back") }
            }
            Text("Common tricks", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        items(cards) { card ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(card.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    card.lines.filter { it.first != "Source" }.forEach { (label, line) ->
                        Text("$label: $line", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun SellerPage(onCheck: (String, Map<String, Boolean>) -> Unit, onBack: () -> Unit) {
    var number by remember { mutableStateOf("") }
    var answers by remember { mutableStateOf(mapOf<String, Boolean>()) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = onBack) { Text("Back") }
        Text("Check a seller", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Answer what you know about the TikTok, Instagram or WhatsApp seller before you pay.", style = MaterialTheme.typography.bodyMedium)
        OutlinedTextField(
            value = number, onValueChange = { number = it },
            label = { Text("Seller's mobile money number (optional)") },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        SellerCheck.questions.forEach { q ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(q.text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(end = 12.dp))
                Switch(checked = answers[q.id] == true, onCheckedChange = { yes -> answers = answers + (q.id to yes) })
            }
        }
        Button(onClick = { onCheck(number, answers) }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text("Check this seller", style = MaterialTheme.typography.titleMedium)
        }
    }
}
