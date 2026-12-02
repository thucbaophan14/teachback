package app.viva.ui

import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import app.viva.AppContainer
import app.viva.model.TopicStatus
import app.viva.ui.teacher.AttemptDetailScreen
import app.viva.ui.teacher.AttemptDetailViewModel
import app.viva.ui.teacher.AttemptRef
import app.viva.ui.teacher.DashboardScreen
import app.viva.ui.teacher.DashboardViewModel
import app.viva.ui.teacher.TeacherStartScreen
import app.viva.ui.teacher.TeacherStartViewModel
import app.viva.ui.teacher.TeacherTopicsScreen
import app.viva.ui.teacher.TeacherTopicsViewModel
import app.viva.ui.teacher.TopicEditorScreen
import app.viva.ui.teacher.TopicEditorViewModel

/** Teacher destinations: class, topics, editor, dashboard, attempt detail (SPEC 6.3). */
fun NavGraphBuilder.teacherGraph(container: AppContainer, navController: NavHostController) {
    classGraph(container, navController)
    reviewGraph(container, navController)
}

/** Opening a class and writing topics. */
private fun NavGraphBuilder.classGraph(container: AppContainer, navController: NavHostController) {
    composable<TeacherStartRoute> {
        TeacherStartScreen(
            viewModel = viewModel {
                TeacherStartViewModel(container.teacherRepository, container.teacherSession, container.session)
            },
            onOpened = { navController.navigate(TeacherTopicsRoute) { popUpTo<WelcomeRoute> { inclusive = true } } },
            onBack = navController::popBackStack,
        )
    }
    composable<TeacherTopicsRoute> {
        TeacherTopicsScreen(
            viewModel = viewModel {
                TeacherTopicsViewModel(
                    container.teacherRepository,
                    container.reviewRepository,
                    container.teacherSession,
                )
            },
            onNewTopic = { navController.navigate(TopicEditorRoute()) },
            onTopic = { topic ->
                navController.navigate(
                    if (topic.status == TopicStatus.PUBLISHED) DashboardRoute(topic.id) else TopicEditorRoute(topic.id),
                )
            },
            onClosed = { navController.navigate(WelcomeRoute) { popUpTo<TeacherTopicsRoute> { inclusive = true } } },
        )
    }
    composable<TopicEditorRoute> { entry ->
        val topicId = entry.toRoute<TopicEditorRoute>().topicId.ifEmpty { null }
        TopicEditorScreen(
            viewModel = viewModel {
                TopicEditorViewModel(container.teacherRepository, container.teacherSession, topicId)
            },
            onBack = navController::popBackStack,
            onDone = { navController.popBackStack<TeacherTopicsRoute>(inclusive = false) },
        )
    }
}

/** Class results and single attempts. */
private fun NavGraphBuilder.reviewGraph(container: AppContainer, navController: NavHostController) {
    composable<DashboardRoute> { entry ->
        val topicId = entry.toRoute<DashboardRoute>().topicId
        DashboardScreen(
            viewModel = viewModel {
                DashboardViewModel(
                    container.teacherRepository,
                    container.reviewRepository,
                    container.teacherSession,
                    topicId,
                )
            },
            onBack = navController::popBackStack,
            onEdit = { navController.navigate(TopicEditorRoute(topicId)) },
            onAttempt = { row -> navController.navigate(AttemptDetailRoute(row.attemptId, topicId, row.displayName)) },
        )
    }
    composable<AttemptDetailRoute> { entry ->
        val route = entry.toRoute<AttemptDetailRoute>()
        AttemptDetailScreen(
            viewModel = viewModel {
                AttemptDetailViewModel(
                    ref = AttemptRef(route.attemptId, route.topicId, route.studentName),
                    topics = container.teacherRepository,
                    review = container.reviewRepository,
                    session = container.teacherSession,
                    player = container.audioPlayer,
                    files = container.recordingFiles,
                )
            },
            onBack = navController::popBackStack,
        )
    }
}
