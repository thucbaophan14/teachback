package app.viva.server

import java.io.File
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

enum class AiMode { MOCK, LIVE }

/** Server settings, read from environment variables (SPEC 3.5). */
data class ServerConfig(
    val aiMode: AiMode = AiMode.MOCK,
    val port: Int = DEFAULT_PORT,
    val dataDir: File = File("./data"),
    val groqApiKey: String? = null,
    val anthropicApiKey: String? = null,
    val claudeModel: String? = null,
    val whisperModel: String = DEFAULT_WHISPER_MODEL,
    /** Claude calls allowed per UTC day in live mode; after that the server answers with mock AI. */
    val liveDailyClaudeCalls: Int? = null,
    /** Delay per pipeline step in mock mode (SPEC 8.5). */
    val mockStepDelay: Duration = DEFAULT_MOCK_STEP_DELAY,
    val seedDemoData: Boolean = true,
) {
    /** Environment variables that live mode needs but are not set (SPEC 3.5). */
    fun missingLiveSettings(): List<String> = listOfNotNull(
        "GROQ_API_KEY".takeIf { groqApiKey.isNullOrBlank() },
        "ANTHROPIC_API_KEY".takeIf { anthropicApiKey.isNullOrBlank() },
        "CLAUDE_MODEL".takeIf { claudeModel.isNullOrBlank() },
    )

    companion object {
        const val DEFAULT_PORT = 8080
        const val DEFAULT_WHISPER_MODEL = "whisper-large-v3"
        val DEFAULT_MOCK_STEP_DELAY = 1_500.milliseconds

        fun fromEnv(env: Map<String, String> = System.getenv()): ServerConfig {
            val mode = when (env["AI_MODE"]?.lowercase()) {
                null, "", "mock" -> AiMode.MOCK
                "live" -> AiMode.LIVE
                else -> error("AI_MODE must be 'mock' or 'live', was '${env["AI_MODE"]}'")
            }
            return ServerConfig(
                aiMode = mode,
                port = env["PORT"]?.toIntOrNull() ?: DEFAULT_PORT,
                dataDir = File(env["DATA_DIR"] ?: "./data"),
                groqApiKey = env["GROQ_API_KEY"],
                anthropicApiKey = env["ANTHROPIC_API_KEY"],
                claudeModel = env["CLAUDE_MODEL"],
                whisperModel = env["WHISPER_MODEL"] ?: DEFAULT_WHISPER_MODEL,
                liveDailyClaudeCalls = env["LIVE_DAILY_CLAUDE_CALLS"]?.takeIf { it.isNotBlank() }?.let {
                    requireNotNull(it.toIntOrNull()?.takeIf { n -> n >= 0 }) {
                        "LIVE_DAILY_CLAUDE_CALLS must be a whole number, was '$it'"
                    }
                },
            )
        }
    }
}
