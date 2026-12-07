package app.viva.platform

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/** The system `TextToSpeech` engine. Text asked for before the engine is ready is read once it is. */
class AndroidTextSpeaker(context: Context) : TextSpeaker {
    private val speaking = MutableStateFlow(false)
    override val isSpeaking: StateFlow<Boolean> = speaking.asStateFlow()
    override val isAvailable: Boolean = true

    private var ready = false
    private var pending: String? = null

    private val engine: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        ready = status == TextToSpeech.SUCCESS
        if (ready) {
            configure()
            pending?.let(::speak)
        } else {
            speaking.value = false
        }
        pending = null
    }

    private fun configure() {
        engine.language = Locale.US
        engine.setOnUtteranceProgressListener(
            object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    speaking.value = true
                }

                override fun onDone(utteranceId: String?) {
                    speaking.value = false
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    speaking.value = false
                }

                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                    speaking.value = false
                }
            },
        )
    }

    override fun speak(text: String) {
        speaking.value = true
        if (!ready) {
            pending = text
            return
        }
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, UTTERANCE_ID)
    }

    override fun stop() {
        pending = null
        if (ready) engine.stop()
        speaking.value = false
    }

    private companion object {
        const val UTTERANCE_ID = "viva-question"
    }
}
