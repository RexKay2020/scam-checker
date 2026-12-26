package gh.scamcheck.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import java.util.Locale

class MainActivity : ComponentActivity() {
    /** What another app shared in. The screen picks it up, checks it, then clears it. */
    private var shared by mutableStateOf<Shared?>(null)
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) shared = sharedFrom(intent)
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.UK
                ttsReady = true
            }
        }
        setContent {
            ScamCheckerApp(
                engine = Engine.get(this),
                shared = shared,
                onSharedUsed = { shared = null },
                speak = ::speak,
                stopSpeaking = { tts?.stop() },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        sharedFrom(intent)?.let { shared = it }
    }

    override fun onDestroy() {
        tts?.shutdown()
        super.onDestroy()
    }

    private fun speak(text: String): Boolean {
        if (!ttsReady) return false
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "result")
        return true
    }

    private fun sharedFrom(intent: Intent?): Shared? {
        if (intent?.action != Intent.ACTION_SEND) return null
        val type = intent.type ?: return null
        return when {
            type.startsWith("text/") -> intent.getStringExtra(Intent.EXTRA_TEXT)?.let { Shared.Text(it) }
            type.startsWith("image/") ->
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let { Shared.Image(it) }
            else -> null
        }
    }
}

sealed interface Shared {
    data class Text(val text: String) : Shared
    data class Image(val uri: Uri) : Shared
}
