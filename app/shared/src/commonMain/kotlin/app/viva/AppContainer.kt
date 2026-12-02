package app.viva

import app.viva.api.ApiHttp
import app.viva.api.VivaApiClient
import app.viva.api.VivaRepository
import app.viva.api.createHttpClientEngine
import app.viva.data.RecordingFiles
import app.viva.data.StudentSession
import app.viva.data.loadDemoTopics
import app.viva.demo.DemoRepository
import app.viva.platform.AppDirs
import app.viva.platform.AudioPlayer
import app.viva.platform.AudioRecorder
import app.viva.platform.MicPermission
import app.viva.platform.createAppDirs
import app.viva.platform.createAudioPlayer
import app.viva.platform.createAudioRecorder
import app.viva.platform.createMicPermission
import com.russhwolf.settings.Settings
import io.ktor.client.engine.HttpClientEngine

/** Builds every long-lived object once and hands them to view models (no DI framework, SPEC 3.1). */
class AppContainer(
    settings: Settings,
    engine: HttpClientEngine,
    appDirs: AppDirs,
    val audioRecorder: AudioRecorder,
    val audioPlayer: AudioPlayer,
    val micPermission: MicPermission,
) {
    val session = StudentSession(settings)
    private val http = ApiHttp(engine, serverUrl = { session.serverUrl }, teacherToken = { null })
    private val apiClient = VivaApiClient(http)
    private val demoRepository = DemoRepository(loadTopics = ::loadDemoTopics)

    /** The demo repository in demo mode, else the server. Screens never know which one they use. */
    val repository: VivaRepository get() = if (session.isDemo) demoRepository else apiClient
    val recordingFiles = RecordingFiles(appDirs)
}

/** The container with this platform's implementations. Each platform entry point calls it once. */
fun createAppContainer(): AppContainer = AppContainer(
    settings = Settings(),
    engine = createHttpClientEngine(),
    appDirs = createAppDirs(),
    audioRecorder = createAudioRecorder(),
    audioPlayer = createAudioPlayer(),
    micPermission = createMicPermission(),
)
