package app.learnmate.ui.sessionhome

import app.learnmate.data.api.LevelDto
import app.learnmate.data.api.PlanDto
import app.learnmate.data.api.PlanStepDto
import app.learnmate.data.api.ProgressDto
import app.learnmate.data.api.TestAnswerDto
import app.learnmate.data.api.TestDto
import app.learnmate.data.api.TestQuestionDto
import app.learnmate.data.assess.ChallengeKind
import app.learnmate.session.home.QuizState
import app.learnmate.session.home.SessionHomeUiState

private val progress =
    ProgressDto(
        points = 740,
        streakDays = 6,
        bestStreakDays = 9,
        completedSessions = 12,
        level = LevelDto(4, "Explorer", "Scholar", 600, 800, 60),
        badges = emptyList(),
        badgeCount = 5,
        completedChallenges = 3,
    )

private fun step(
    key: String,
    kind: String,
    status: String,
    n: Int? = null,
    topic: String? = null,
    points: Int = 0,
) = PlanStepDto(key, kind, status, n, topic, points = points)

private fun home(
    plan: PlanDto,
    challengeResult: Int? = null,
) = SessionHomeUiState(loading = false, childName = "Omar", plan = plan, progress = progress, challengeResult = challengeResult)

private fun plan(
    current: String?,
    testKind: String,
    steps: List<PlanStepDto>,
    examDate: String? = null,
    topic: String? = "Photosynthesis",
    chapters: Int = 1,
) = PlanDto(7, testKind, examDate, current, steps, "Science", topic, chapters)

private val warmupDone = step("warmup", "warmup", "done", 3, points = 10)

val mainSample =
    home(
        plan(
            "lesson",
            "daily",
            listOf(
                warmupDone,
                step("lesson", "lesson", "pending", topic = "Photosynthesis, 6 short steps"),
                step("test", "daily", "pending", 5),
            ),
        ),
    )

val surpriseSample =
    home(
        plan(
            "test",
            "surprise",
            listOf(
                warmupDone,
                step("lesson", "lesson", "done", topic = "Photosynthesis", points = 10),
                step("test", "surprise", "pending", 8),
            ),
            examDate = "2026-12-14",
        ),
    )

val testOnlySample =
    home(
        plan(
            "test",
            "test_only",
            listOf(warmupDone, step("test", "test_only", "pending", 10)),
            topic = "Fractions and Photosynthesis",
            chapters = 2,
        ),
    )

val weeklySample =
    home(
        plan(
            "lesson",
            "weekly",
            listOf(warmupDone, step("lesson", "lesson", "pending", topic = "Photosynthesis"), step("test", "weekly", "pending", 15)),
        ),
    )

val recapSample =
    home(
        plan(
            "lesson",
            "daily",
            listOf(warmupDone, step("lesson", "recap", "pending", topic = "Fractions and decimals"), step("test", "daily", "pending", 5)),
            topic = "Fractions and decimals",
        ),
    )

private val quizTest =
    TestDto(
        id = 40,
        sessionId = 7,
        kind = "warmup",
        status = "in_progress",
        total = 3,
        currentIndex = 0,
        pointsSoFar = 0,
        questions =
            listOf(
                TestQuestionDto(0, "Which gas do plants take in?", listOf("Oxygen", "Carbon dioxide", "Nitrogen", "Helium")),
            ),
    )

val quizSample =
    mainSample.copy(
        quiz =
            QuizState(
                ChallengeKind.WARMUP,
                quizTest,
                index = 0,
                selected = 1,
                feedback = TestAnswerDto(true, 1, "Plants take in carbon dioxide for photosynthesis.", null, 10, false, quizTest),
            ),
    )

val quizStartSample = mainSample.copy(quiz = QuizState(ChallengeKind.WARMUP, quizTest, index = 0))
