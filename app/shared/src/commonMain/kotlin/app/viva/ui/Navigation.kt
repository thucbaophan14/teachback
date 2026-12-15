package app.viva.ui

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import app.viva.AppContainer
import app.viva.model.FeedbackRating
import app.viva.model.FeedbackSubject
import app.viva.model.TopicForStudent
import app.viva.ui.ask.AskScreen
import app.viva.ui.ask.AskTarget
import app.viva.ui.ask.AskViewModel
import app.viva.ui.feedback.FeedbackScreen
import app.viva.ui.feedback.FeedbackTarget
import app.viva.ui.feedback.FeedbackViewModel
import app.viva.ui.history.HistoryScreen
import app.viva.ui.history.HistoryViewModel
import app.viva.ui.intro.IntroScreen
import app.viva.ui.intro.IntroViewModel
import app.viva.ui.join.JoinScreen
import app.viva.ui.join.JoinViewModel
import app.viva.ui.processing.ProcessingScreen
import app.viva.ui.processing.ProcessingViewModel
import app.viva.ui.record.ExplanationSender
import app.viva.ui.record.FollowUpSender
import app.viva.ui.record.OutlineFollower
import app.viva.ui.record.RecordScreen
import app.viva.ui.record.RecordViewModel
import app.viva.ui.record.RecordingTopic
import app.viva.ui.record.TopicOutlineSource
import app.viva.ui.result.ResultOptions
import app.viva.ui.result.ResultScreen
import app.viva.ui.result.ResultViewModel
import app.viva.ui.settings.SettingsScreen
import app.viva.ui.settings.SettingsViewModel
import app.viva.ui.topics.TopicsScreen
import app.viva.ui.topics.TopicsViewModel
import app.viva.ui.welcome.WelcomeDestination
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

/** [focusFollowUp] opens the result scrolled to the follow-up question, after the student answered it. */
@Serializable
data class ResultRoute(val attemptId: String, val focusFollowUp: Boolean = false)

@Serializable
object HistoryRoute

@Serializable
object SettingsRoute

/** Chat with the AI tutor about [attemptId]; an empty [keyPointId] means the whole result. */
@Serializable
data class AskRoute(
    val attemptId: String,
    val studentId: String,
    val keyPointId: String = "",
    val pointNumber: Int = 0,
) {
    fun target() = AskTarget(attemptId, studentId, keyPointId.ifEmpty { null }, pointNumber.takeIf { it > 0 })
}

/** Feedback on [subject] of [attemptId]; [rating] is the answer already tapped, empty for none. */
@Serializable
data class FeedbackRoute(val attemptId: String, val studentId: String, val subject: String, val rating: String = "") {
    fun target() = FeedbackTarget(
        attemptId,
        studentId,
        FeedbackSubject.valueOf(subject),
        FeedbackRating.entries.firstOrNull { it.name == rating },
    )
}

/** Records an answer to the follow-up question of [attemptId]. */
@Serializable
data class FollowUpRoute(val attemptId: String, val question: String)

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
                viewModel = viewModel { WelcomeViewModel(container.session, container.teacherSession) },
                onTeacher = { navController.navigate(TeacherStartRoute) },
                onStudent = { navController.navigate(JoinRoute) },
                onOpened = { destination ->
                    val route: Any = when (destination) {
                        WelcomeDestination.STUDENT_TOPICS -> TopicsRoute
                        WelcomeDestination.TEACHER_TOPICS -> TeacherTopicsRoute
                    }
                    navController.navigate(route) { popUpTo<WelcomeRoute> { inclusive = true } }
                },
                onSettings = { navController.navigate(SettingsRoute) },
            )
        }
        composable<SettingsRoute> {
            SettingsScreen(
                viewModel = viewModel {
                    SettingsViewModel(
                        container.serverRepository,
                        container.session,
                        container.teacherSession,
                        container.recordingFiles,
                    )
                },
                onBack = navController::popBackStack,
                onReset = {
                    navController.navigate(WelcomeRoute) { popUpTo(navController.graph.id) { inclusive = true } }
                },
            )
        }
        composable<HistoryRoute> {
            HistoryScreen(
                viewModel = viewModel { HistoryViewModel(container.repository, container.session) },
                onBack = navController::popBackStack,
                onOpen = { navController.navigate(ResultRoute(it)) },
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
                onHistory = { navController.navigate(HistoryRoute) },
                onLeft = { navController.navigate(WelcomeRoute) { popUpTo<TopicsRoute> { inclusive = true } } },
            )
        }
        composable<IntroRoute> { entry ->
            val topic = entry.toRoute<IntroRoute>().topic()
            IntroScreen(
                topic = topic,
                viewModel = viewModel {
                    IntroViewModel(
                        container.micPermission,
                        TopicOutlineSource(topic.id, container.repository, container.session),
                    )
                },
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
                        sender = ExplanationSender(
                            topic.id,
                            container.repository,
                            container.session,
                            container.recordingFiles,
                        ),
                        outline = OutlineFollower(
                            TopicOutlineSource(topic.id, container.repository, container.session),
                            container.recordingFiles,
                        ),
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
                viewModel = viewModel { ProcessingViewModel(attemptId, container.repository, container.session) },
                onDone = { navController.navigate(ResultRoute(attemptId)) { popUpTo<TopicsRoute>() } },
                onRecordAgain = navController::popBackStack,
            )
        }
        composable<ResultRoute> { entry ->
            val route = entry.toRoute<ResultRoute>()
            ResultScreen(
                viewModel = viewModel {
                    ResultViewModel(
                        attemptId = route.attemptId,
                        repository = container.repository,
                        player = container.audioPlayer,
                        files = container.recordingFiles,
                        speaker = container.textSpeaker,
                        options = ResultOptions(
                            isDemo = container.session.isDemo,
                            estimate = container.session.estimate(route.attemptId),
                            focusFollowUp = route.focusFollowUp,
                        ),
                    )
                },
                onBack = navController::popBackStack,
                onAnswerFollowUp = { question ->
                    navController.navigate(FollowUpRoute(route.attemptId, question))
                },
                onFeedback = { studentId, rating ->
                    navController.navigate(
                        FeedbackRoute(route.attemptId, studentId, FeedbackSubject.GRADING.name, rating.name),
                    )
                },
                onAsk = { studentId, point ->
                    navController.navigate(
                        AskRoute(
                            route.attemptId,
                            studentId,
                            keyPointId = point?.result?.keyPointId.orEmpty(),
                            pointNumber = point?.number ?: 0,
                        ),
                    )
                },
            )
        }
        composable<AskRoute> { entry ->
            val target = entry.toRoute<AskRoute>().target()
            AskScreen(
                viewModel = viewModel { AskViewModel(target, container.repository) },
                onBack = navController::popBackStack,
                onFeedback = {
                    navController.navigate(
                        FeedbackRoute(target.attemptId, target.studentId, FeedbackSubject.TUTOR.name),
                    )
                },
            )
        }
        composable<FeedbackRoute> { entry ->
            val target = entry.toRoute<FeedbackRoute>().target()
            FeedbackScreen(
                viewModel = viewModel {
                    FeedbackViewModel(
                        target,
                        container.repository,
                        container.audioRecorder,
                        container.micPermission,
                        container.recordingFiles,
                    )
                },
                onDone = navController::popBackStack,
            )
        }
        composable<FollowUpRoute> { entry ->
            val route = entry.toRoute<FollowUpRoute>()
            val topic = RecordingTopic.followUp(route.attemptId, route.question)
            RecordScreen(
                viewModel = viewModel {
                    RecordViewModel(
                        topic = topic,
                        recorder = container.audioRecorder,
                        files = container.recordingFiles,
                        sender = FollowUpSender(route.attemptId, container.repository, container.recordingFiles),
                    )
                },
                // A fresh result screen loads the graded answer.
                onUploaded = { attemptId ->
                    navController.navigate(ResultRoute(attemptId, focusFollowUp = true)) {
                        popUpTo<ResultRoute> { inclusive = true }
                    }
                },
                onCancelled = navController::popBackStack,
            )
        }
        teacherGraph(container, navController)
    }
}
