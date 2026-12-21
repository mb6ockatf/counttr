package dev.counttr.training

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.counttr.domain.Curriculum
import dev.counttr.domain.NumericInput
import dev.counttr.history.AttemptInput
import dev.counttr.history.HistoryRepository
import dev.counttr.history.TrainingProgress
import kotlinx.coroutines.CancellationException

private enum class Page { Home, Course, Lesson, Drill }

@Composable
fun TrainingScreen(
    history: HistoryRepository, onPractice: (String) -> Unit, onImmersiveChange: (Boolean) -> Unit = {},
) {
    val progress by history.progress.collectAsState(initial = TrainingProgress())
    val browsing = rememberSaveableStateHolder()
    var page by rememberSaveable { mutableStateOf(Page.Home) }
    var fromCourse by rememberSaveable { mutableStateOf(false) }
    var lessonId by rememberSaveable { mutableStateOf(Curriculum.lessons.first().id) }
    fun back() {
        page = if (page == Page.Lesson && fromCourse) Page.Course else Page.Home
    }
    fun visit(id: String, viaCourse: Boolean) {
        lessonId = id
        fromCourse = viaCourse
        page = Page.Lesson
    }
    LaunchedEffect(Unit) { onImmersiveChange(false) }
    BackHandler(enabled = page != Page.Home, onBack = ::back)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
            when (page) {
                Page.Home, Page.Drill -> StudyHome(progress, openLesson = { visit(it.id, false) }, browse = { page = Page.Course })
                Page.Course -> browsing.SaveableStateProvider("course") {
                    CourseScreen(progress, openLesson = { visit(it.id, true) }, back = ::back)
                }
                Page.Lesson -> browsing.SaveableStateProvider(lessonId) {
                    TechniqueScreen(Curriculum.byId(lessonId), progress, back = ::back,
                        backLabel = if (fromCourse) "Course" else "Study", practice = { onPractice(lessonId) })
                }
            }
        }
    }
}

@Composable
fun DrillsScreen(
    history: HistoryRepository, requestedTopic: String? = null, onTopicConsumed: () -> Unit = {},
    onImmersiveChange: (Boolean) -> Unit = {},
) {
    val browsing = rememberSaveableStateHolder()
    var lessonId by rememberSaveable { mutableStateOf<String?>(null) }
    var drill by rememberSaveable { mutableStateOf<Drill?>(null) }
    var confirmLeave by rememberSaveable { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    val latestImmersive by rememberUpdatedState(onImmersiveChange)
    LaunchedEffect(drill != null) { latestImmersive(drill != null) }
    LaunchedEffect(requestedTopic) {
        if (requestedTopic != null) {
            lessonId = requestedTopic
            onTopicConsumed()
        }
    }
    DisposableEffect(Unit) { onDispose { latestImmersive(false) } }

    val current = drill
    val exercise = remember(current?.sessionId, current?.answered, current?.showFeedback) {
        current?.takeUnless { it.finishing || it.finished }?.exercise()
    }
    fun closeDrill() {
        drill = null
        confirmLeave = false
        error = false
    }
    fun back() {
        when {
            current == null || current.finished -> closeDrill()
            current.showFeedback && current.answered >= practiceLength -> drill = current.advance()
            current.pending == null && !current.finishing -> confirmLeave = true
        }
    }
    BackHandler(enabled = current != null && !confirmLeave) { back() }
    val tableId = lessonId?.takeIf { it in tableLessons }
    val recall = if (tableId != null && (current == null || current.finished)) {
        key(tableId) {
            remember(history, tableId) { history.lessonRecall(tableId) }.collectAsState(initial = null).value
        }
    } else emptyList()
    if (recall == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }

    fun start(mode: DrillMode, first: Int, last: Int, duration: Int, bonus: Int) {
        val topic = lessonId ?: Curriculum.lessons.first().id
        val (mastered, learning) = recall.partition { it.fastStreak >= 2 }
        drill = Drill(mode, topic, first, last, mastered.map { it.base }, learning.map { it.base },
            durationSeconds = duration, bonusSeconds = bonus)
        error = false
    }
    fun submit() {
        val active = drill ?: return
        val item = exercise ?: return
        if (active.pending != null || active.finishing || active.finished || active.showFeedback || confirmLeave) return
        val now = SystemClock.elapsedRealtime()
        if (active.expired(now)) drill = active.expire(now, item)
        else if (NumericInput.isValid(active.input)) {
            drill = active.copy(pending = Submission(active.input, (now - active.shown).coerceAtLeast(0), false))
        }
    }

    LaunchedEffect(current?.sessionId, current?.answered, current?.pending, current?.finishing, retry) {
        val active = current ?: return@LaunchedEffect
        if (active.finished) return@LaunchedEffect
        try {
            val submission = active.pending
            if (submission != null && exercise != null) {
                val table = exercise.lessonId in tableLessons && active.mode in setOf(DrillMode.Practice, DrillMode.Sprint)
                val right = !submission.timeout && exercise.accepts(submission.input)
                val attempt = AttemptInput(sessionId = active.sessionId, ordinal = active.answered,
                    mode = active.mode.storageName, exercise = exercise, input = submission.input,
                    correct = right, elapsedMs = submission.elapsedMs,
                    rangeStart = active.lower.takeIf { table }, rangeEnd = active.upper.takeIf { table },
                    durationSeconds = active.durationSeconds, bonusSeconds = active.bonusSeconds, allTopics = active.allTopics)
                val saved = history.record(attempt, completeSession = submission.timeout ||
                    (!active.timed && active.answered + 1 == practiceLength))
                drill = active.recordResult(exercise, saved.correct, saved.ratingAfter - saved.ratingBefore,
                    SystemClock.elapsedRealtime())
            } else if (active.finishing) {
                if (active.complete) history.finish(active.sessionId)
                drill = active.copy(finishing = false, finished = true)
                confirmLeave = false
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            error = true
        }
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
            if (current == null) {
                browsing.SaveableStateProvider("setup") {
                    DrillSetup(lessonId, recall, select = { lessonId = it }, start = ::start)
                }
            } else {
                when {
                    error -> Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Couldn’t save this round", style = MaterialTheme.typography.titleLarge)
                        Text("Your answer is still here.")
                        Button({ error = false; retry++ }) { Text("Try saving again") }
                    }
                    current.finished -> DrillSummary(current, onAgain = {
                        start(current.mode, current.lower, current.upper, current.durationSeconds, current.bonusSeconds)
                    },
                        onClose = ::closeDrill)
                    current.finishing || exercise == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                    else -> DrillScreen(current, exercise, onKey = { symbol -> drill = drill?.key(symbol) },
                        onSubmit = ::submit, onNext = { drill = drill?.takeIf { it.showFeedback }?.advance() ?: drill },
                        onExit = ::back, onExpiry = {
                            val active = drill
                            if (active != null && active.expired(SystemClock.elapsedRealtime())) {
                                drill = active.expire(SystemClock.elapsedRealtime(), exercise)
                                confirmLeave = false
                            }
                        })
                }
            }
        }
    }
    if (confirmLeave && current != null) {
        AlertDialog(onDismissRequest = { confirmLeave = false },
            title = { Text("End this round?") },
            text = { Text("Your submitted answers and rating changes are saved. An unfinished round is excluded from personal bests.") },
            dismissButton = { TextButton({ confirmLeave = false }) { Text("Keep training") } },
            confirmButton = { TextButton({
                confirmLeave = false
                if (current.answered == 0) closeDrill()
                else drill = current.copy(showFeedback = false, finished = true,
                    complete = current.mode == DrillMode.Practice && current.answered >= practiceLength)
            }) { Text("End round") } },
        )
    }
}
