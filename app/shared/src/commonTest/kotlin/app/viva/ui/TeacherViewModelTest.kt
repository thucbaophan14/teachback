package app.viva.ui

import app.viva.api.ClassReviewRepository
import app.viva.api.TeacherRepository
import app.viva.api.VivaApiException
import app.viva.data.RecordingFiles
import app.viva.data.StudentSession
import app.viva.data.TeacherSession
import app.viva.feedback.RatingCounts
import app.viva.model.Agreement
import app.viva.model.Attempt
import app.viva.model.AttemptStatus
import app.viva.model.Classroom
import app.viva.model.CreatedClassroom
import app.viva.model.FeedbackEntry
import app.viva.model.FeedbackRating
import app.viva.model.FeedbackSubject
import app.viva.model.KeyPoint
import app.viva.model.Language
import app.viva.model.MisconceptionStat
import app.viva.model.PointResult
import app.viva.model.PointStat
import app.viva.model.Review
import app.viva.model.StudentFeedback
import app.viva.model.StudentRow
import app.viva.model.Topic
import app.viva.model.TopicStatus
import app.viva.model.TopicSummary
import app.viva.model.Verdict
import app.viva.model.VerdictPair
import app.viva.platform.AudioPlayer
import app.viva.teacher.AgreementStrength
import app.viva.teacher.KeyPointLint
import app.viva.teacher.OutlineLint
import app.viva.ui.teacher.AttemptDetailViewModel
import app.viva.ui.teacher.AttemptRef
import app.viva.ui.teacher.DashboardViewModel
import app.viva.ui.teacher.TeacherStartViewModel
import app.viva.ui.teacher.TopicEdit
import app.viva.ui.teacher.TopicEditorUiState
import app.viva.ui.teacher.TopicEditorViewModel
import app.viva.ui.teacher.applying
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val Classroom1 = Classroom("c1", "Physics 9A", "PHYS26")

/** In-memory teacher backend. */
class FakeTeacherRepository :
    TeacherRepository,
    ClassReviewRepository {
    var validKey = "key"
    val topics = mutableListOf<Topic>()
    var published = mutableListOf<String>()
    var summary: TopicSummary? = null
    var attempt: Attempt? = null
    val overrides = mutableListOf<Triple<String, Verdict?, String?>>()

    override suspend fun createClass(name: String) = CreatedClassroom(Classroom1.copy(name = name), "new-key")

    override suspend fun openClass(): Classroom = Classroom1

    override suspend fun teacherTopics(classId: String) = topics.toList()

    override suspend fun extractKeyPoints(sourceText: String, language: Language) = listOf(
        KeyPoint("k1", "Resistance opposes current.", listOf("It is the same as current")),
        KeyPoint("k2", "The student clearly understands Ohm's law."),
    )

    override suspend fun createTopic(topic: Topic) = topic.copy(id = "t${topics.size + 1}").also { topics += it }

    override suspend fun updateTopic(topic: Topic) = topic.also { updated ->
        val index = topics.indexOfFirst { it.id == updated.id }
        if (index >= 0) topics[index] = updated
    }

    override suspend fun publishTopic(topicId: String): Topic {
        published += topicId
        return topics.first { it.id == topicId }.copy(status = TopicStatus.PUBLISHED)
    }

    override suspend fun topicSummary(topicId: String) = checkNotNull(summary)

    override suspend fun attempt(attemptId: String) = checkNotNull(attempt)

    override suspend fun attemptAudio(attemptId: String) = ByteArray(0)

    override suspend fun overridePoint(
        attemptId: String,
        keyPointId: String,
        verdict: Verdict?,
        note: String?,
    ): Attempt {
        overrides += Triple(keyPointId, verdict, note)
        return checkNotNull(attempt)
    }

    var feedback: Result<List<FeedbackEntry>> = Result.success(emptyList())

    override suspend fun topicFeedback(topicId: String): List<FeedbackEntry> = feedback.getOrThrow()
}

@OptIn(ExperimentalCoroutinesApi::class)
class TeacherViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeTeacherRepository()
    private val settings = MapSettings()
    private val session = TeacherSession(settings).apply { open(Classroom1, "key") }

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun creatingAClassOpensIt() = runTest(dispatcher) {
        val fresh = TeacherSession(MapSettings())
        val viewModel = TeacherStartViewModel(repository, fresh, StudentSession(MapSettings()))
        viewModel.onClassNameChange("Physics 9B")
        viewModel.onCreate()
        runCurrent()

        assertTrue(viewModel.state.value.opened)
        assertEquals("Physics 9B", fresh.classroom?.name)
        assertEquals("new-key", fresh.token)
    }

    @Test
    fun wrongKeyLeavesNoClassOpen() = runTest(dispatcher) {
        val fresh = TeacherSession(MapSettings())
        val failing = object : TeacherRepository by repository {
            override suspend fun openClass(): Classroom = throw VivaApiException("No class has this teacher key.")
        }
        val viewModel = TeacherStartViewModel(failing, fresh, StudentSession(MapSettings()))
        viewModel.onTeacherKeyChange("nope")
        viewModel.onOpen()
        runCurrent()

        assertEquals("No class has this teacher key.", viewModel.state.value.error)
        assertNull(fresh.token)
        assertNull(fresh.classroom)
    }

    @Test
    fun extractedPointsShowLintWarnings() = runTest(dispatcher) {
        val viewModel = TopicEditorViewModel(repository, session, topicId = null)
        viewModel.onEdit(TopicEdit.SourceText("Notes about resistance."))
        viewModel.onExtract()
        runCurrent()

        val points = viewModel.state.value.points
        assertEquals(2, points.size)
        assertEquals("It is the same as current", points[0].mistakes)
        assertTrue(points[0].warnings.isEmpty())
        assertEquals(listOf(KeyPointLint.VAGUE_WARNING), points[1].warnings)
        assertEquals(listOf(KeyPointLint.TOO_FEW_WARNING), viewModel.state.value.topicWarnings)
    }

    @Test
    fun pointsCanBeAddedMovedAndDeleted() = runTest(dispatcher) {
        val viewModel = TopicEditorViewModel(repository, session, topicId = null)
        viewModel.onEdit(TopicEdit.AddPoint)
        viewModel.onEdit(TopicEdit.AddPoint)
        viewModel.onEdit(TopicEdit.PointText(0, "first"))
        viewModel.onEdit(TopicEdit.PointText(1, "second"))
        viewModel.onEdit(TopicEdit.MovePoint(1, -1))
        assertEquals(listOf("second", "first"), viewModel.state.value.points.map { it.statement })
        assertEquals(listOf("k2", "k1"), viewModel.state.value.points.map { it.id })
        viewModel.onEdit(TopicEdit.MovePoint(0, -1))
        assertEquals("second", viewModel.state.value.points.first().statement)
        viewModel.onEdit(TopicEdit.DeletePoint(0))
        assertEquals(listOf("first"), viewModel.state.value.points.map { it.statement })
    }

    @Test
    fun publishSavesANewTopicWithTheChosenSettings() = runTest(dispatcher) {
        val viewModel = TopicEditorViewModel(repository, session, topicId = null)
        viewModel.onEdit(TopicEdit.Title("Ohm's law"))
        viewModel.onEdit(TopicEdit.AddPoint)
        viewModel.onEdit(TopicEdit.PointText(0, "R = V / I"))
        viewModel.onEdit(TopicEdit.PointMistakes(0, "R = V x I; R = I / V"))
        viewModel.onEdit(TopicEdit.TimeLimit(3))
        viewModel.onSave(publish = true)
        runCurrent()

        val saved = repository.topics.single()
        assertEquals(180, saved.timeLimitSec)
        assertEquals(120, saved.warnAtSec)
        assertEquals(listOf("R = V x I", "R = I / V"), saved.keyPoints.single().commonMistakes)
        assertEquals(listOf(saved.id), repository.published)
        assertTrue(viewModel.state.value.done)
    }

    @Test
    fun outlinePartsCanBeEditedAndAreSavedCleaned() = runTest(dispatcher) {
        val viewModel = TopicEditorViewModel(repository, session, topicId = null)
        viewModel.onEdit(TopicEdit.Title("Ohm's law"))
        viewModel.onEdit(TopicEdit.AddPoint)
        viewModel.onEdit(TopicEdit.PointText(0, "R = V / I"))
        viewModel.onEdit(TopicEdit.AddSection)
        viewModel.onEdit(TopicEdit.AddSection)
        viewModel.onEdit(TopicEdit.AddSection)
        viewModel.onEdit(TopicEdit.SectionHeading(0, "  Definition "))
        viewModel.onEdit(TopicEdit.SectionPrompts(0, "What is resistance?; "))
        viewModel.onEdit(TopicEdit.SectionCues(0, "resistance; oppose"))
        viewModel.onEdit(TopicEdit.SectionHeading(1, "Formula"))
        viewModel.onEdit(TopicEdit.SectionPrompts(1, "R = V / I"))
        assertEquals(listOf("o1", "o2", "o3"), viewModel.state.value.sections.map { it.id })
        assertEquals(
            listOf(emptyList(), listOf(OutlineLint.NO_CUES_WARNING, OutlineLint.GIVES_ANSWER_WARNING)),
            viewModel.state.value.sectionWarnings.take(2),
        )

        viewModel.onEdit(TopicEdit.MoveSection(1, -1))
        assertEquals(listOf("Formula", "  Definition ", ""), viewModel.state.value.sections.map { it.heading })
        viewModel.onEdit(TopicEdit.DeleteSection(0))
        viewModel.onSave(publish = false)
        runCurrent()

        val outline = repository.topics.single().outline
        assertEquals(1, outline.size)
        assertEquals("Definition", outline.single().heading)
        assertEquals(listOf("What is resistance?"), outline.single().prompts)
        assertEquals(listOf("resistance", "oppose"), outline.single().cues)
    }

    @Test
    fun dashboardNumbersTheMostMissedPoints() = runTest(dispatcher) {
        repository.topics += Topic(
            "t1",
            "c1",
            "Resistance",
            Language.EN,
            "",
            listOf(KeyPoint("k1", "First"), KeyPoint("k2", "Second")),
            status = TopicStatus.PUBLISHED,
        )
        repository.summary = TopicSummary(
            topicId = "t1",
            attemptCount = 3,
            pointStats = listOf(PointStat("k1", 3, 0, 0, 0), PointStat("k2", 1, 0, 2, 0)),
            misconceptions = listOf(MisconceptionStat("Current is used up.", 2, "a1")),
            matrix = listOf(StudentRow("s1", "An", "a1", mapOf("k1" to Verdict.COVERED))),
            averageScore = 67,
            agreement = Agreement(
                checked = 5,
                agreed = 4,
                kappa = 0.7123,
                disagreements = List(4) { VerdictPair(Verdict.PARTIAL, Verdict.COVERED, 1) },
            ),
        )
        val viewModel = DashboardViewModel(repository, repository, session, "t1")
        viewModel.load()
        runCurrent()

        val missed = viewModel.state.value.mostMissed.single()
        assertEquals(2, missed.number)
        assertEquals("Second", missed.statement)
        assertEquals(2, missed.missed)
        assertEquals(3, missed.counted)
        assertEquals(67, viewModel.state.value.averageScore)
        val agreement = assertNotNull(viewModel.state.value.agreement)
        assertEquals(80, agreement.percent)
        assertEquals("0.71", agreement.kappa)
        assertEquals(AgreementStrength.SUBSTANTIAL, agreement.strength)
        assertEquals(3, agreement.disagreements.size)
    }

    @Test
    fun dashboardCountsStudentFeedbackAndStillLoadsWithoutIt() = runTest(dispatcher) {
        repository.topics +=
            Topic("t1", "c1", "Resistance", Language.EN, "", emptyList(), status = TopicStatus.PUBLISHED)
        repository.summary = TopicSummary("t1", 1, emptyList(), emptyList(), emptyList())
        fun entry(id: String, rating: FeedbackRating) = FeedbackEntry(
            StudentFeedback(id, "a$id", "t1", "s$id", FeedbackSubject.GRADING, rating, "", createdAt = 0),
            displayName = "An",
        )
        repository.feedback = Result.success(listOf(entry("1", FeedbackRating.YES), entry("2", FeedbackRating.NO)))
        val viewModel = DashboardViewModel(repository, repository, session, "t1")
        viewModel.load()
        runCurrent()

        assertEquals(RatingCounts(yes = 1, no = 1), viewModel.state.value.feedbackCounts[FeedbackSubject.GRADING])
        assertEquals(2, viewModel.state.value.feedback.size)

        repository.feedback = Result.failure(VivaApiException("Offline"))
        viewModel.load()
        runCurrent()
        assertNull(viewModel.state.value.error)
        assertTrue(viewModel.state.value.feedback.isEmpty())
    }

    @Test
    fun overrideSendsTheNoteWithTheVerdict() = runTest(dispatcher) {
        repository.attempt = Attempt(
            "a1",
            "t1",
            "s1",
            30_000,
            AttemptStatus.DONE,
            review = Review(listOf(PointResult("k1", Verdict.MISSING, emptyList(), "")), emptyList(), ""),
            createdAt = 0,
        )
        val player = object : AudioPlayer {
            override val positionMs = MutableStateFlow(0L)
            override val isPlaying = MutableStateFlow(false)
            override suspend fun load(path: String) = Unit
            override fun play(fromMs: Long, toMs: Long?) = Unit
            override fun stop() = Unit
        }
        val viewModel =
            AttemptDetailViewModel(
                AttemptRef("a1", "t1", "An"),
                repository,
                repository,
                session,
                player,
                RecordingFiles(TempAppDirs()),
            )
        runCurrent()
        viewModel.onNoteChange("k1", "Said it in class.")
        viewModel.onOverride("k1", Verdict.COVERED)
        viewModel.onOverride("k1", null)
        runCurrent()

        assertEquals(
            listOf(Triple("k1", Verdict.COVERED, "Said it in class."), Triple("k1", null, null)),
            repository.overrides,
        )
    }

    @Test
    fun movingPastTheEndChangesNothing() {
        val state = TopicEditorUiState()
            .applying(TopicEdit.AddPoint)
            .applying(TopicEdit.MovePoint(0, 1))
            .applying(TopicEdit.MovePoint(5, -1))
        assertEquals(listOf("k1"), state.points.map { it.id })
    }
}
