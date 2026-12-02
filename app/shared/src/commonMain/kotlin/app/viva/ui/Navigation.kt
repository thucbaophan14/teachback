package app.viva.ui

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import app.viva.AppContainer
import app.viva.model.TopicForStudent
import app.viva.ui.intro.IntroScreen
import app.viva.ui.intro.IntroViewModel
import app.viva.ui.join.JoinScreen
import app.viva.ui.join.JoinViewModel
import app.viva.ui.processing.ProcessingScreen
import app.viva.ui.processing.ProcessingViewModel
import app.viva.ui.record.RecordScreen
import app.viva.ui.record.RecordViewModel
import app.viva.ui.record.RecordingTopic
import app.viva.ui.result.ResultScreen
import app.viva.ui.result.ResultViewModel
import app.viva.ui.topics.TopicsScreen
import app.viva.ui.topics.TopicsViewModel
import app.viva.ui.welcome.WelcomeScreen
import app.viva.ui.welcome.WelcomeViewModel
import kotlinx.serialization.Serializable

// Type-safe navigation routes of the student flow (SPEC 6.2).

@Serializable
object WelcomeRoute

@Serializable
object JoinRoute

@Serializable
object TopicsRoute

@Serializable
data class IntroRoute(val topicId: String, val title: String, val timeLimitSec: Int, val warnAtSec: Int) {
    fun topic() = RecordingTopic(topicId, title, timeLimitSec, warnAtSec)
}

@Serializable
data class RecordRoute(val topicId: String, val title: String, val timeLimitSec: Int, val warnAtSec: Int) {
    fun topic() = RecordingTopic(topicId, title, timeLimitSec, warnAtSec)
}

@Serializable
data class ProcessingRoute(val attemptId: String)

@Serializable
data class ResultRoute(val attemptId: String)

// Teacher flow (SPEC 6.3).

@Serializable
object TeacherStartRoute

@Serializable
object TeacherTopicsRoute

/** An empty [topicId] opens the editor for a new topic. */
@Serializable
data class TopicEditorRoute(val topicId: String = "")

@Serializable
data class DashboardRoute(val topicId: String)

@Serializable
data class AttemptDetailRoute(val attemptId: String, val topicId: String, val studentName: String)

private fun TopicForStudent.introRoute() = IntroRoute(id, title, timeLimitSec, warnAtSec)

private fun RecordingTopic.recordRoute() = RecordRoute(id, title, timeLimitSec, warnAtSec)

@Composable
fun VivaNavHost(container: AppContainer, navController: NavHostController = rememberNavController()) {
    val start: Any = when {
        container.teacherSession.classroom != null -> TeacherTopicsRoute
        container.session.student != null -> TopicsRoute
        else -> WelcomeRoute
    }
    NavHost(navController, startDestination = start) {
        composable<WelcomeRoute> {
            WelcomeScreen(
                viewModel = viewModel { WelcomeViewModel(container.session) },
                onTeacher = { navController.navigate(TeacherStartRoute) },
                onStudent = { navController.navigate(JoinRoute) },
                onDemoStarted = { navController.navigate(TopicsRoute) { popUpTo<WelcomeRoute> { inclusive = true } } },
            )
        }
        composable<JoinRoute> {
            JoinScreen(
                viewModel = viewModel { JoinViewModel(container.repository, container.session) },
                onJoined = { navController.navigate(TopicsRoute) { popUpTo<WelcomeRoute> { inclusive = true } } },
                onBack = navController::popBackStack,
            )
        }
        composable<TopicsRoute> {
            TopicsScreen(
                viewModel = viewModel { TopicsViewModel(container.repository, container.session) },
                onTopic = { navController.navigate(it.introRoute()) },
                onLeft = { navController.navigate(WelcomeRoute) { popUpTo<TopicsRoute> { inclusive = true } } },
            )
        }
        composable<IntroRoute> { entry ->
            val topic = entry.toRoute<IntroRoute>().topic()
            IntroScreen(
                topic = topic,
                viewModel = viewModel { IntroViewModel(container.micPermission) },
                onBack = navController::popBackStack,
                onReady = { navController.navigate(topic.recordRoute()) },
            )
        }
        composable<RecordRoute> { entry ->
            val topic = entry.toRoute<RecordRoute>().topic()
            RecordScreen(
                viewModel = viewModel {
                    RecordViewModel(
                        topic = topic,
                        recorder = container.audioRecorder,
                        files = container.recordingFiles,
                        repository = container.repository,
                        session = container.session,
                    )
                },
                onUploaded = { attemptId ->
                    navController.navigate(ProcessingRoute(attemptId)) { popUpTo<IntroRoute>() }
                },
                onCancelled = navController::popBackStack,
            )
        }
        composable<ProcessingRoute> { entry ->
            val attemptId = entry.toRoute<ProcessingRoute>().attemptId
            ProcessingScreen(
                viewModel = viewModel { ProcessingViewModel(attemptId, container.repository) },
                onDone = { navController.navigate(ResultRoute(attemptId)) { popUpTo<TopicsRoute>() } },
                onRecordAgain = navController::popBackStack,
            )
        }
        composable<ResultRoute> { entry ->
            val attemptId = entry.toRoute<ResultRoute>().attemptId
            ResultScreen(
                viewModel = viewModel {
                    ResultViewModel(
                        attemptId = attemptId,
                        repository = container.repository,
                        player = container.audioPlayer,
                        files = container.recordingFiles,
                        isDemo = container.session.isDemo,
                    )
                },
                onBack = navController::popBackStack,
            )
        }
        teacherGraph(container, navController)
    }
}
