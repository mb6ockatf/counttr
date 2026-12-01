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
fun TrainingScreen(history: HistoryRepository, onImmersiveChange: (Boolean) -> Unit = {}) {
    val progress by history.progress.collectAsState(initial = TrainingProgress())
    val browsing = rememberSaveableStateHolder()
    var page by rememberSaveable { mutableStateOf(Page.Home) }
    var fromCourse by rememberSaveable { mutableStateOf(false) }
    var lessonId by rememberSaveable { mutableStateOf(Curriculum.lessons.first().id) }
    var drill by rememberSaveable { mutableStateOf<Drill?>(null) }
    var confirmLeave by rememberSaveable { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    val latestImmersive by rememberUpdatedState(onImmersiveChange)
    LaunchedEffect(page) { latestImmersive(page != Page.Home) }
    DisposableEffect(Unit) { onDispose { latestImmersive(false) } }

    val current = drill
    val exercise = remember(current?.sessionId, current?.answered, current?.showFeedback) {
        current?.takeUnless { it.finishing || it.finished }?.exercise()
    }
    fun closeDrill() {
        page = when (drill?.mode) {
            DrillMode.Benchmark -> Page.Home
            DrillMode.Mixed -> Page.Course
            else -> Page.Lesson
        }
        drill = null
        confirmLeave = false
        error = false
    }
    fun back() {
        when (page) {
            Page.Course -> page = Page.Home
            Page.Lesson -> page = if (fromCourse) Page.Course else Page.Home
            Page.Drill -> when {
                current == null || current.finished -> closeDrill()
                current.showFeedback && current.answered >= practiceLength -> drill = current.advance()
                current.pending == null && !current.finishing -> confirmLeave = true
            }
            Page.Home -> Unit
        }
    }
    BackHandler(enabled = page != Page.Home && !confirmLeave) { back() }
    fun start(mode: DrillMode, first: Int, last: Int) {
        drill = Drill(mode, lessonId, first, last, progress.tableMastery[lessonId].orEmpty().toList(),
            progress.tableNeedsPractice[lessonId].orEmpty().toList())
        page = Page.Drill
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
                    rangeStart = active.lower.takeIf { table }, rangeEnd = active.upper.takeIf { table })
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
            when (page) {
                Page.Home -> TrainHome(progress, openLesson = {
                    lessonId = it.id; fromCourse = false; page = Page.Lesson
                }, browse = { page = Page.Course }, startBenchmark = { start(DrillMode.Benchmark, 1, 100) })
                Page.Course -> browsing.SaveableStateProvider("course") {
                    CourseScreen(progress, openLesson = {
                        lessonId = it.id; fromCourse = true; page = Page.Lesson
                    }, mix = { start(DrillMode.Mixed, 1, 100) }, back = ::back)
                }
                Page.Lesson -> browsing.SaveableStateProvider(lessonId) {
                    TechniqueScreen(Curriculum.byId(lessonId), progress,
                        back = ::back, backLabel = if (fromCourse) "Course" else "Train", start = ::start)
                }
                Page.Drill -> if (current != null) {
                    when {
                        error -> Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Couldn’t save this round", style = MaterialTheme.typography.titleLarge)
                            Text("Your answer is still here.")
                            Button({ error = false; retry++ }) { Text("Try saving again") }
                        }
                        current.finished -> DrillSummary(current, onAgain = { start(current.mode, current.lower, current.upper) },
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
