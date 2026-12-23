package su.linka.linkapaperboard

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import java.util.Locale

class TtsManager(context: Context, onLanguageUnavailable: () -> Unit) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var notifyUnavailable: (() -> Unit)? = onLanguageUnavailable
    private var tts: TextToSpeech? = null

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            // The constructor can report initialization before it returns.
            if (status == TextToSpeech.SUCCESS) {
                mainHandler.post { configureLanguage() }
            }
        }
    }

    private fun configureLanguage() {
        val engine = tts ?: return
        // A voice for the language can work even without the exact region.
        when (engine.setLanguage(Locale.getDefault())) {
            TextToSpeech.LANG_MISSING_DATA, TextToSpeech.LANG_NOT_SUPPORTED ->
                notifyUnavailable?.invoke()
        }
    }

    fun speak(text: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "utteranceId")
        } else {
            @Suppress("DEPRECATION")
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null)
        }
    }

    fun shutdown() {
        notifyUnavailable = null
        mainHandler.removeCallbacksAndMessages(null)
        tts?.shutdown()
        tts = null
    }
}
