package app.viva

import app.viva.api.ApiHttp
import app.viva.api.ClassReviewApiClient
import app.viva.api.ClassReviewRepository
import app.viva.api.TeacherApiClient
import app.viva.api.TeacherRepository
import app.viva.api.VivaApiClient
import app.viva.api.VivaRepository
import app.viva.api.createHttpClientEngine
import app.viva.data.RecordingFiles
import app.viva.data.StudentSession
import app.viva.data.TeacherSession
import app.viva.data.loadDemoTopics
import app.viva.demo.DemoRepository
import app.viva.platform.AppDirs
import app.viva.platform.AudioPlayer
import app.viva.platform.AudioRecorder
import app.viva.platform.MicPermission
import app.viva.platform.TextSpeaker
import app.viva.platform.createAppDirs
import app.viva.platform.createAudioPlayer
import app.viva.platform.createAudioRecorder
import app.viva.platform.createMicPermission
import app.viva.platform.createTextSpeaker
import app.viva.student.DEFAULT_SERVER_URL
import com.russhwolf.settings.Settings
import io.ktor.client.engine.HttpClientEngine

/** The implementations each platform provides (SPEC 3.2). */
class PlatformServices(
    val audioRecorder: AudioRecorder,
    val audioPlayer: AudioPlayer,
    val textSpeaker: TextSpeaker,
    val micPermission: MicPermission,
    val appDirs: AppDirs,
    /** The server address that works on this platform before the user sets one (SPEC 3.5). */
    val defaultServerUrl: String,
)

/** Builds every long-lived object once and hands them to view models (no DI framework, SPEC 3.1). */
class AppContainer(settings: Settings, engine: HttpClientEngine, platform: PlatformServices) {
    val audioRecorder: AudioRecorder = platform.audioRecorder
    val audioPlayer: AudioPlayer = platform.audioPlayer
    val textSpeaker: TextSpeaker = platform.textSpeaker
    val micPermission: MicPermission = platform.micPermission

    val session = StudentSession(settings, platform.defaultServerUrl)
    val teacherSession = TeacherSession(settings)

    // Two HTTP layers on one engine: student calls never carry the teacher key.
    private val apiClient = VivaApiClient(ApiHttp(engine, serverUrl = { session.serverUrl }, teacherToken = { null }))
    private val demoRepository = DemoRepository(loadTopics = ::loadDemoTopics)

    /** Always the server, even in demo mode; used to test the connection in Settings. */
    val serverRepository: VivaRepository get() = apiClient

    /** The demo repository in demo mode, else the server. Screens never know which one they use. */
    val repository: VivaRepository get() = if (session.isDemo) demoRepository else apiClient

    private val teacherHttp =
        ApiHttp(engine, serverUrl = { session.serverUrl }, teacherToken = { teacherSession.token })
    val teacherRepository: TeacherRepository = TeacherApiClient(teacherHttp)
    val reviewRepository: ClassReviewRepository = ClassReviewApiClient(teacherHttp)

    val recordingFiles = RecordingFiles(platform.appDirs)
}

/** The container with this platform's implementations. Each platform entry point calls it once. */
fun createAppContainer(defaultServerUrl: String = DEFAULT_SERVER_URL): AppContainer = AppContainer(
    settings = Settings(),
    engine = createHttpClientEngine(),
    platform = PlatformServices(
        audioRecorder = createAudioRecorder(),
        audioPlayer = createAudioPlayer(),
        textSpeaker = createTextSpeaker(),
        micPermission = createMicPermission(),
        appDirs = createAppDirs(),
        defaultServerUrl = defaultServerUrl,
    ),
)
