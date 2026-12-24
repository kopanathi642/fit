package com.kopanathi.fitx.ui

import android.Manifest
import android.content.pm.PackageManager
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kopanathi.fitx.camera.PoseCamera
import com.kopanathi.fitx.core.Body
import com.kopanathi.fitx.core.Catalog
import com.kopanathi.fitx.core.Effort
import com.kopanathi.fitx.core.Phase
import com.kopanathi.fitx.core.Planner
import com.kopanathi.fitx.core.Run
import com.kopanathi.fitx.data.State
import com.kopanathi.fitx.live.LiveUi
import com.kopanathi.fitx.live.Tone
import com.kopanathi.fitx.trainer.TrainerView
import kotlin.math.max

@Composable fun LiveScreen(m: Model, s: State) {
    val ui by m.live.ui.collectAsState()
    val run = ui.run
    val c = LocalContext.current
    var leaving by remember { mutableStateOf(false) }
    var typing by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }

    fun mayUseCamera() =
        ContextCompat.checkSelfPermission(c, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    var allowed by remember { mutableStateOf(mayUseCamera()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = mayUseCamera() }
    if (run == null) {
        LaunchedEffect(Unit) { m.home() }
        return
    }
    DisposableEffect(Unit) {
        val w = (c as? android.app.Activity)?.window
        w?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { w?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    BackHandler {
        if (run.phase == Phase.DONE) Unit else {
            m.live.pause(true)
            leaving = true
        }
    }
    if (run.phase == Phase.DONE) {
        Finish(m, s, ui, run)
        return
    }
    val wide = LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp }
    val cam = !ui.video && run.camera
    Column(Modifier.fillMaxSize().background(Ink.Night).statusBarsPadding().navigationBarsPadding()) {
        // what is happening now
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Tap(Icons.Close, "Leave workout") {
                m.live.pause(true)
                leaving = true
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                H(title(run), MaterialTheme.typography.titleLarge)
                P(under(run), style = MaterialTheme.typography.bodySmall)
            }
            Tap(Icons.Tune, "More options") {
                m.live.pause(true)
                menu = true
            }
            Gap(8)
            Tap(
                if (run.paused) Icons.Play else Icons.Pause,
                if (run.paused) "Continue" else "Pause",
                color = Ink.Night,
                back = Ink.Lime
            ) {
                m.live.pause(!run.paused)
            }
        }
        Bar(run.done.toFloat() / max(1, run.total), Modifier.padding(horizontal = 12.dp), height = 4.dp)
        Gap(8)
        // the person on the left, the trainer on the right
        Row(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 8.dp), Arrangement.spacedBy(6.dp)) {
            if (cam) CameraPane(m, s, ui, allowed, { allowed = it }, Modifier.weight(1f).fillMaxHeight())
            Box(Modifier.weight(if (cam) 1f else 2f).fillMaxHeight().clip(Cut)) {
                TrainerView(m.trainer, Modifier.fillMaxSize(), listOf(s.settings.gym, s.settings.trainer)) {
                    run(m.gym(s.settings), listOf("mode", "coach"), m.who(s))
                }
                if (run.phase != Phase.CAMERA && run.phase != Phase.REST) {
                    Angles(m, run.item?.id, Modifier.align(Alignment.TopEnd).padding(6.dp))
                }
                if (!cam && run.phase in setOf(Phase.WORK, Phase.DEMO)) run.item?.let { i ->
                    Glass(Modifier.align(Alignment.BottomCenter).padding(10.dp), pad = 10.dp) {
                        P(i.ex.steps[(run.clock / 5) % i.ex.steps.size], Ink.Ice, align = TextAlign.Center)
                    }
                }
            }
            if (wide) Column(Modifier.width(300.dp).fillMaxHeight().verticalScroll(rememberScrollState())) {
                Panel(m, ui, run, allowed) { typing = true }
            }
        }
        if (!wide) Panel(m, ui, run, allowed) { typing = true }
    }
    if (typing) Reps(m, ui, run) { typing = false }
    if (leaving) Sheet({
        leaving = false
        m.live.pause(false)
    }) {
        H("Leave this workout?", MaterialTheme.typography.titleLarge)
        Gap(6)
        P(
            when {
                run.done == 0 -> "You have not finished a set yet, so there is nothing to save."
                run.workout.assigned -> "Your finished sets are saved. You can continue any time today."
                else -> "Your finished sets go into your history."
            }
        )
        Gap(16)
        Go("Keep training", Modifier.fillMaxWidth()) {
            leaving = false
            m.live.pause(false)
        }
        Gap(8)
        Quiet(if (run.done == 0) "Leave" else "Save and leave", Modifier.fillMaxWidth().testTag("leave")) {
            leaving = false
            m.live.leave()
            m.home()
        }
        if (run.done > 0) {
            Gap(8)
            Quiet("I'm finished for today", Modifier.fillMaxWidth()) {
                leaving = false
                m.live.finishNow()
            }
        }
    }
    if (menu) Sheet({
        menu = false
        m.live.pause(false)
    }) {
        val i = run.item
        H("Options", MaterialTheme.typography.titleLarge)
        Gap(4)
        Toggle("Coach voice", "Messages always stay on the screen", !s.settings.silent) { on ->
            m.settings { it.copy(silent = !on) }
        }
        Toggle("Count reps aloud", null, s.settings.countAloud) { on -> m.settings { it.copy(countAloud = on) } }
        if (cam) Line("Use the ${if (s.settings.frontCamera) "back" else "front"} camera", icon = Icons.Turn) {
            m.settings { it.copy(frontCamera = !it.frontCamera) }
        }
        Line(
            if (cam) "Switch to video training" else "Train with AI Coach",
            if (cam) "No camera. Your sets are kept." else "Turn the camera on. Your sets are kept.",
            if (cam) Icons.Play else Icons.Camera
        ) {
            menu = false
            if (ui.video || !run.camera) m.live.toCoach(
                i?.id?.takeIf { x ->
                    run.workout.main.any { it.id == x }
                }
            ) else m.live.toVideo()
        }
        if (i != null && run.phase in setOf(Phase.WORK, Phase.DEMO, Phase.PRACTICE)) {
            Line("Skip this exercise", icon = Icons.Next) {
                menu = false
                m.live.pause(false)
                m.live.skipExercise()
            }
            if (run.sets.none {
                    it.exercise == i.id
                }
            ) Planner.swaps(i.id, s.profile ?: return@Sheet).filter { e ->
                run.workout.main.none { it.id == e.id }
            }.take(2).forEach { e ->
                Line("Swap for ${e.name.lowercase()}", "Trains the same muscles", Icons.Swap) {
                    menu = false
                    m.live.pause(false)
                    m.live.swap(m.item(e.id))
                }
            }
        }
    }
}

private fun title(r: Run) = when (r.phase) {
    Phase.CAMERA -> "Set up your camera"
    Phase.REST -> "Rest"
    else -> r.item?.ex?.name ?: "Workout"
}

private fun under(r: Run): String {
    val i = r.item
    return when (r.phase) {
        Phase.CAMERA -> "Stand your phone up, about 2 metres away"
        Phase.WARM -> "Warm-up ${r.at + 1} of ${r.workout.warm.size}"
        Phase.COOL -> "Cool-down ${r.at + 1} of ${r.workout.cool.size}"
        Phase.REST -> "Next: ${i?.ex?.name?.lowercase()}, set ${r.set} of ${i?.sets}"
        Phase.DEMO -> "Watch the movement"
        Phase.PRACTICE -> "One practice rep"
        else -> "Set ${r.set} of ${i?.sets}"
    }
}

/** Look at the trainer from another side, again from the start, or slower. */
@Composable private fun Angles(m: Model, item: String?, modifier: Modifier) = Column(
    modifier,
    Arrangement.spacedBy(6.dp)
) {
    var n by remember { mutableIntStateOf(0) }
    var slow by remember(item) { mutableStateOf(false) }
    val v = listOf("side", "front", "back")
    Tap(Icons.Turn, "Change the viewing angle", Modifier.size(40.dp)) {
        m.trainer.run(listOf("view", v[n % 3]))
        n++
    }
    Tap(Icons.Replay, "Show the movement again", Modifier.size(40.dp)) { m.trainer.run(listOf("restart")) }
    Tap(
        Icons.Slow,
        if (slow) "Normal speed" else "Slow motion",
        Modifier.size(40.dp),
        if (slow) Ink.Night else Ink.Ice,
        if (slow) Ink.Lime else Ink.Glass
    ) {
        slow = !slow
        m.trainer.run(listOf("speed", if (slow) .4 else 1.0))
    }
}

@Composable private fun CameraPane(m: Model, s: State, ui: LiveUi, ok: Boolean, onAnswer: (Boolean) -> Unit, modifier: Modifier) {
    val c = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val body by m.live.body.collectAsState()
    var refused by remember { mutableStateOf(false) }
    val ask =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            onAnswer(it)
            refused = !it
            m.settings { x -> x.copy(cameraNoticeSeen = true) }
        }
    Box(modifier.clip(CutSmall).background(Ink.Deep)) {
        if (!ok) Column(
            Modifier.align(Alignment.Center).padding(14.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            H("Let your coach see you", MaterialTheme.typography.titleMedium, align = TextAlign.Center)
            Gap(6)
            P(
                "The camera counts reps and checks your movement. Pictures are read on this phone, then thrown away. Google's tracker may send technical numbers, never pictures.",
                style = MaterialTheme.typography.bodySmall,
                align = TextAlign.Center
            )
            Gap(12)
            Go(if (refused) "Open settings" else "Turn on camera", Modifier.testTag("allowCamera"), color = Ink.Cyan) {
                if (refused) c.startActivity(
                    android.content.Intent(
                        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.fromParts("package", c.packageName, null)
                    )
                ) else ask.launch(Manifest.permission.CAMERA)
            }
            Gap(8)
            Quiet("Train without it", Modifier.testTag("noCamera")) { m.live.withoutCamera() }
        }
        else {
            val view =
                remember {
                    PreviewView(c).apply {
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }
                }
            val front = s.settings.frontCamera
            DisposableEffect(front) {
                val p =
                    PoseCamera(c.applicationContext, { b, ms ->
                        m.live.onBody(b, ms)
                    }, { x -> view.post { m.live.cameraProblem(x) } })
                p.start(owner, view, front)
                onDispose { p.stop() }
            }
            AndroidView({ view }, Modifier.fillMaxSize())
            Skeleton(body, front, ui.tracking)
            val col = if (ui.tracking) Ink.Cyan else if (ui.seenBody) Ink.Ember else Ink.Fog
            Glass(
                Modifier.align(Alignment.TopStart).padding(6.dp),
                CutSmall,
                pad = 6.dp,
                line = col.copy(alpha = .6f)
            ) {
                P(
                    if (ui.tracking) "Tracking" else if (ui.seenBody) "Adjust position" else "Looking for you",
                    col,
                    MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}

private val bones =
    listOf(
        11 to 12, 11 to 13, 13 to 15, 12 to 14, 14 to 16, 11 to 23, 12 to 24, 23 to 24, 23 to 25, 25 to 27, 24 to 26,
        26 to 28, 27 to 31, 28 to 32
    )

/** Draws the joints that the camera found, on top of the camera picture. */
@Composable internal fun Skeleton(b: Body?, mirror: Boolean, on: Boolean) = Canvas(Modifier.fillMaxSize()) {
    val p = b ?: return@Canvas
    val k = max(size.width / p.aspect, size.height)
    val w = k * p.aspect
    val ox = (size.width - w) / 2
    val oy = (size.height - k) / 2

    fun at(i: Int): Offset {
        val q = p.p[i]
        return Offset(ox + (if (mirror) 1 - q.x else q.x) * w, oy + q.y * k)
    }
    val col = if (on) Ink.Cyan else Ink.Ember
    for ((a, z) in bones) {
        if (p.p[a].seen > .5f && p.p[z].seen > .5f) drawLine(
            col.copy(alpha = .75f),
            at(a),
            at(z),
            5f,
            StrokeCap.Round
        )
    }
    for (i in listOf(11, 12, 13, 14, 15, 16, 23, 24, 25, 26, 27, 28)) {
        if (p.p[i].seen > .5f) {
            drawCircle(Ink.Night, 9f, at(i))
            drawCircle(col, 6f, at(i))
        }
    }
}

@Composable private fun Panel(m: Model, ui: LiveUi, r: Run, allowed: Boolean, type: () -> Unit) =
    Column(Modifier.fillMaxWidth().padding(12.dp)) {
        val talking by m.live.speaker.talking.collectAsState()
        val i = r.item
        val tone = when (ui.tone) {
            Tone.FIX -> Ink.Ember
            Tone.GOOD -> Ink.Lime
            Tone.WARN -> Ink.Cyan
            else -> Ink.Ice
        }
        Row(
            Modifier.fillMaxWidth().semantics {
                liveRegion = LiveRegionMode.Polite
            },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Wave(talking, color = tone)
            Gap(12)
            AnimatedContent(ui.message, Modifier.weight(1f), {
                fadeIn() togetherWith fadeOut()
            }, label = "message") { P(it, tone, MaterialTheme.typography.bodyLarge, Modifier.testTag("coachMessage")) }
        }
        Gap(12)
        if (r.phase == Phase.CAMERA) {
            CameraHelp(m, allowed)
            return@Column
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val (part, big, small) = when (r.phase) {
                Phase.WORK -> if (i!!.ex.timed) Triple(
                    ui.hold.toFloat() / i.target,
                    "${ui.hold}",
                    "of ${i.target} s"
                ) else if (ui.byCamera) Triple(
                    ui.reps.toFloat() / i.target,
                    "${ui.reps}",
                    "of ${i.target}"
                ) else Triple(0f, "${i.target}", "reps")
                Phase.REST -> Triple(r.clock / 60f, "${r.clock}", "seconds")
                Phase.WARM, Phase.COOL -> Triple(1f - r.clock.toFloat() / (i?.target ?: 1), "${r.clock}", "seconds")
                Phase.DEMO -> Triple(1f - r.clock / Run.DEMO_SECONDS.toFloat(), "${r.clock}", "watch")
                Phase.PRACTICE -> Triple(ui.depth, "1", "practice")
                else -> Triple(0f, "", "")
            }
            Ring(part, 112.dp, if (r.phase == Phase.REST) Ink.Cyan else Ink.Lime) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    H(big, MaterialTheme.typography.displayMedium, modifier = Modifier.testTag("bigNumber"))
                    P(small, style = MaterialTheme.typography.labelMedium)
                }
            }
            Gap(16)
            Column(Modifier.weight(1f)) {
                when (r.phase) {
                    Phase.WARM, Phase.COOL -> {
                        P(i?.ex?.purpose ?: "")
                        Gap(10)
                        Quiet("Next move", Modifier.fillMaxWidth().testTag("skip"), Icons.Next) { m.live.next() }
                    }
                    Phase.DEMO -> Go("I'm ready", Modifier.fillMaxWidth().testTag("ready")) { m.live.next() }
                    Phase.PRACTICE -> Go("Start the set", Modifier.fillMaxWidth().testTag("ready")) { m.live.next() }
                    Phase.REST -> {
                        Go("Skip rest", Modifier.fillMaxWidth().testTag("skip")) { m.live.next() }
                        Gap(8)
                        Quiet("15 seconds more", Modifier.fillMaxWidth(), Icons.Plus) { m.live.moreRest() }
                    }
                    Phase.WORK -> {
                        val e = i!!.ex
                        if (e.timed) {
                            P("${(i.target - ui.hold).coerceAtLeast(0)} seconds left")
                            Gap(8)
                            Quiet("End this hold", Modifier.fillMaxWidth()) { m.live.endSet() }
                        } else if (ui.byCamera) {
                            Row {
                                Stat("${(i.target - ui.reps).coerceAtLeast(0)}", "left", Modifier.weight(1f))
                                Stat(
                                    ui.quality?.toString() ?: "–",
                                    "form score",
                                    Modifier.weight(1f),
                                    if (ui.quality == null) Ink.Dim else Ink.Cyan
                                )
                            }
                            Gap(6)
                            Quiet("Finish set", Modifier.fillMaxWidth()) {
                                if (ui.reps == 0) type() else m.live.endSet()
                            }
                        } else Go("Enter my reps", Modifier.fillMaxWidth().testTag("enterReps"), Icons.Check) { type() }
                        if (e.loaded) {
                            Gap(8)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Tap(Icons.Minus, "Less weight", Modifier.size(40.dp)) { m.live.weight(ui.weightKg - 1) }
                                P(
                                    if (ui.weightKg > 0) kg(ui.weightKg) else "Weight",
                                    Ink.Ice,
                                    modifier = Modifier.weight(1f),
                                    align = TextAlign.Center
                                )
                                Tap(Icons.Plus, "More weight", Modifier.size(40.dp)) { m.live.weight(ui.weightKg + 1) }
                            }
                        }
                    }
                    else -> Unit
                }
            }
        }
        ui.problem?.let {
            Gap(8)
            P(it, Ink.Ember, MaterialTheme.typography.bodySmall)
        }
    }

@Composable private fun CameraHelp(m: Model, ok: Boolean) {
    P(
        if (ok) "Stand back until your whole body fits in the picture, and clear some space around you." else "The camera is the coach's eye. You choose whether to use it."
    )
    if (ok) {
        Gap(12)
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            Quiet("Start anyway", Modifier.weight(1f).testTag("startAnyway")) { m.live.next() }
            Quiet("No camera", Modifier.weight(1f).testTag("withoutCamera")) { m.live.withoutCamera() }
        }
    }
}

@Composable private fun Reps(m: Model, ui: LiveUi, r: Run, close: () -> Unit) {
    val i = r.item ?: return
    var n by remember { mutableIntStateOf(if (ui.reps > 0) ui.reps else i.target) }
    var error by remember { mutableStateOf<String?>(null) }
    Sheet(close) {
        H("How many did you do?", MaterialTheme.typography.titleLarge)
        Gap(16)
        Row(Modifier.fillMaxWidth(), Arrangement.Center, Alignment.CenterVertically) {
            Tap(Icons.Minus, "One less", Modifier.size(56.dp)) {
                n = max(0, n - 1)
                error = null
            }
            H(
                "$n",
                MaterialTheme.typography.displayLarge,
                modifier = Modifier.width(130.dp).testTag("repCount"),
                align = TextAlign.Center
            )
            Tap(Icons.Plus, "One more", Modifier.size(56.dp)) {
                n++
                error = null
            }
        }
        if (error != null) {
            Gap(8)
            P(error!!, Ink.Ember, align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
        Gap(16)
        Go("Save this set", Modifier.fillMaxWidth().testTag("saveSet")) {
            error = m.live.manual(n)
            if (error == null) close()
        }
    }
}

@Composable private fun Finish(m: Model, s: State, ui: LiveUi, r: Run) {
    var effort by remember { mutableStateOf<Effort?>(null) }
    var pain by remember { mutableStateOf(setOf<String>()) }
    var saved by remember { mutableStateOf(false) }
    val streak = m.streak(s)
    val x = remember(r) { r.session(null, emptySet(), 0, "") }
    LaunchedEffect(Unit) {
        m.live.save(null, emptySet())
        saved = true
    }
    val c = LocalContext.current
    BackHandler {
        m.live.leave()
        m.home()
    }
    Box(Modifier.fillMaxSize().background(Ink.Night)) {
        TrainerView(m.trainer, Modifier.fillMaxWidth().fillMaxHeight(.42f)) { run(m.who(s)) }
        Column(
            Modifier.align(
                Alignment.BottomCenter
            ).fillMaxWidth().fillMaxHeight(
                .62f
            ).background(Ink.Deep).verticalScroll(rememberScrollState()).padding(20.dp).navigationBarsPadding()
        ) {
            H(
                if (r.complete) "Workout complete" else if (r.done > 0) "Good effort" else "No sets this time",
                MaterialTheme.typography.displaySmall,
                modifier = Modifier.testTag("finished")
            )
            Gap(4)
            P(
                if (r.complete &&
                    r.workout.assigned
                ) "Your streak is now ${streak.current}. ${if (streak.current == 1) "A new one starts here." else "That is ${streak.current} planned workouts in a row."}" else if (r.complete) "Extra work saved to your history. Your streak stays at ${streak.current}." else if (r.done >
                    0
                ) "Your sets are saved. Finish ${(r.total * .8).toInt().coerceAtLeast(
                    1
                )} of ${r.total} sets to keep your streak. You can still continue today." else "Nothing was saved."
            )
            Gap(16)
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Stat("${r.done}/${r.total}", "sets")
                Stat("${x.reps}", "reps")
                Stat("${r.active / 60}:${"%02d".format(r.active % 60)}", "active time")
                Stat(
                    x.quality?.toString() ?: "–",
                    if (x.quality == null) "form not measured" else "form score",
                    color = Ink.Cyan
                )
            }
            if (ui.fixes.isNotEmpty()) {
                Gap(16)
                H("Work on this next time", MaterialTheme.typography.titleMedium)
                ui.fixes.entries.sortedByDescending {
                    it.value
                }.take(2).forEach {
                    P(
                        com.kopanathi.fitx.core.Say.of(it.key).en.first(),
                        Ink.Ember,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
            if (r.done > 0) {
                Gap(18)
                H("How did it feel?", MaterialTheme.typography.titleMedium)
                Gap(8)
                Flow { Effort.values().forEach { e -> Pick(e.label, effort == e) { effort = e } } }
                Gap(16)
                H("Did any move hurt?", MaterialTheme.typography.titleMedium)
                P("I'll leave it out for two weeks.", style = MaterialTheme.typography.bodySmall)
                Gap(8)
                Flow {
                    r.sets.map {
                        it.exercise
                    }.distinct().forEach { id ->
                        Pick(Catalog.need(id).name, id in pain, color = Ink.Rose) {
                            pain = if (id in pain) pain - id else pain + id
                        }
                    }
                }
            }
            Gap(20)
            if (!r.complete && r.done > 0) {
                Quiet("Keep going", Modifier.fillMaxWidth(), Icons.Play) {
                    m.live.resume(r.copy(phase = Phase.READY), camera = r.camera, video = ui.video)
                }
                Gap(8)
            }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                if (r.complete && streak.current > 0) {
                    Quiet("Share", Modifier.weight(1f).testTag("share"), Icons.Share) {
                        Share.streak(m, c, streak.current, s.profile?.name ?: "")
                    }
                }
                Go("Done", Modifier.weight(1.4f).testTag("done"), enabled = saved) {
                    val id = ui.finished?.id
                    m.launch { if (id != null) m.store.rate(id) { it.copy(effort = effort, pain = pain) } }
                    m.live.leave()
                    m.home()
                }
            }
        }
    }
}
