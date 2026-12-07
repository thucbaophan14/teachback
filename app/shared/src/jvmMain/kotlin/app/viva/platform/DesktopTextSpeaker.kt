package app.viva.platform

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException

/**
 * Reads text with the voice the operating system ships: `say` on macOS, `System.Speech` through PowerShell
 * on Windows, and `espeak` on Linux. The JVM has no speech engine of its own.
 */
class DesktopTextSpeaker(private val command: (String) -> List<String>? = systemVoiceCommand()) : TextSpeaker {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val speaking = MutableStateFlow(false)
    override val isSpeaking: StateFlow<Boolean> = speaking.asStateFlow()
    override val isAvailable: Boolean = command("") != null

    private var process: Process? = null
    private var job: Job? = null

    // A stopped reading finishes in the background; only the latest one may reset the state.
    @Volatile
    private var reading = 0

    override fun speak(text: String) {
        stop()
        val args = command(text) ?: return
        speaking.value = true
        val current = ++reading
        job = scope.launch {
            try {
                val started = ProcessBuilder(args).redirectErrorStream(true).start()
                process = started
                started.inputStream.readAllBytes()
                started.waitFor()
            } catch (_: IOException) {
                // No voice to play; the button just returns to its idle state.
            } finally {
                if (current == reading) speaking.value = false
            }
        }
    }

    override fun stop() {
        reading++
        process?.destroy()
        process = null
        job?.cancel()
        speaking.value = false
    }
}

/** The command that reads a text aloud on this operating system, or `null` when there is none. */
private fun systemVoiceCommand(): (String) -> List<String>? {
    val os = System.getProperty("os.name").orEmpty().lowercase()
    return when {
        os.contains("mac") -> { text -> listOf("say", text) }

        os.contains("win") -> { text ->
            val escaped = text.replace("'", "''")
            listOf(
                "powershell",
                "-NoProfile",
                "-Command",
                "Add-Type -AssemblyName System.Speech; " +
                    "(New-Object System.Speech.Synthesis.SpeechSynthesizer).Speak('$escaped')",
            )
        }

        onPath("espeak") -> { text -> listOf("espeak", text) }

        else -> { _ -> null }
    }
}

private fun onPath(program: String): Boolean = System.getenv("PATH").orEmpty()
    .split(File.pathSeparator)
    .any { File(it, program).canExecute() }
