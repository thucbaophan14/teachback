package app.viva.server

import app.viva.model.ApiPaths
import app.viva.model.AttemptStatus
import app.viva.model.ErrorResponse
import app.viva.model.HealthResponse
import app.viva.model.VivaJson
import app.viva.server.ai.AiServices
import app.viva.server.ai.ClaudeGrader
import app.viva.server.ai.CoolingLiveTranscriber
import app.viva.server.ai.DailyCallBudget
import app.viva.server.ai.GroqTranscriber
import app.viva.server.ai.MockAi
import app.viva.server.ai.WhisperLiveTranscriber
import app.viva.server.ai.providerHttpClient
import app.viva.server.ai.withDailyBudget
import app.viva.server.pipeline.AttemptProcessor
import app.viva.server.routes.ApiException
import app.viva.server.routes.attemptRoutes
import app.viva.server.routes.classRoutes
import app.viva.server.routes.liveRoutes
import app.viva.server.routes.reviewRoutes
import app.viva.server.routes.topicRoutes
import app.viva.server.storage.Repositories
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationStopped
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import org.slf4j.event.Level

fun main() {
    val config = ServerConfig.fromEnv()
    embeddedServer(Netty, port = config.port, host = "0.0.0.0") { module(config) }
        .start(wait = true)
}

fun Application.module(config: ServerConfig = ServerConfig.fromEnv()) {
    config.dataDir.mkdirs()
    val repos = Repositories(config.dataDir)
    if (config.seedDemoData) Seed.apply(repos)
    failInterruptedAttempts(repos)

    val ai = createAiServices(config)
    val processor = AttemptProcessor(repos, ai, scope = this)
    monitor.subscribe(ApplicationStopped) { repos.close() }

    install(ContentNegotiation) { json(VivaJson) }
    install(CallLogging) { level = Level.INFO }
    install(StatusPages) {
        exception<ApiException> { call, cause -> call.respond(cause.status, ErrorResponse(cause.message)) }
        exception<BadRequestException> { call, _ ->
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("The request is not valid."))
        }
    }

    routing {
        get("/") {
            call.respondText(
                "TeachBack server is running (AI mode: ${config.aiMode.name.lowercase()}). Use the app to connect.",
            )
        }
        route(ApiPaths.PREFIX) {
            get("/health") { call.respond(HealthResponse(status = "ok", aiMode = config.aiMode.name.lowercase())) }
            classRoutes(repos)
            attemptRoutes(repos, processor)
            topicRoutes(repos, ai.grader)
            liveRoutes(repos, ai.liveTranscriber)
            reviewRoutes(repos)
        }
    }
}

private fun createAiServices(config: ServerConfig): AiServices = when (config.aiMode) {
    AiMode.MOCK -> mockAiServices(config)

    AiMode.LIVE -> {
        val missing = config.missingLiveSettings()
        check(missing.isEmpty()) {
            "AI_MODE=live needs ${missing.joinToString()}. Set them (see .env.example) or run with AI_MODE=mock."
        }
        val client = providerHttpClient()
        val apiKey = config.groqApiKey.orEmpty()
        val live = AiServices(
            transcriber = GroqTranscriber(client, apiKey = apiKey, model = config.whisperModel),
            liveTranscriber = CoolingLiveTranscriber(
                WhisperLiveTranscriber(
                    GroqTranscriber(
                        client,
                        apiKey = apiKey,
                        model = config.whisperModel,
                        rateLimitBackoff = emptyList(),
                    ),
                ),
            ),
            grader = ClaudeGrader(
                client = ClaudeGrader.createClient(apiKey = config.anthropicApiKey.orEmpty()),
                model = config.claudeModel.orEmpty(),
            ),
        )
        val dailyLimit = config.liveDailyClaudeCalls
        if (dailyLimit == null) live else live.withDailyBudget(mockAiServices(config), DailyCallBudget(dailyLimit))
    }
}

private fun mockAiServices(config: ServerConfig): AiServices =
    MockAi(config.mockStepDelay).let { AiServices(transcriber = it, grader = it, liveTranscriber = it) }

/** Attempts that were being processed when the server stopped can never finish, so they are marked FAILED. */
private fun failInterruptedAttempts(repos: Repositories) {
    repos.attempts.all().filterNot { it.status.isFinished }.forEach { attempt ->
        repos.attempts.save(
            attempt.copy(status = AttemptStatus.FAILED, errorMessage = "The server restarted. Please record again."),
        )
    }
}
