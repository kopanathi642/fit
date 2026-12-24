package com.kopanathi.fitx.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kopanathi.fitx.core.Catalog
import com.kopanathi.fitx.core.DayState
import com.kopanathi.fitx.core.Goals
import com.kopanathi.fitx.core.Item
import com.kopanathi.fitx.core.Planner
import com.kopanathi.fitx.core.Streak
import com.kopanathi.fitx.data.State
import com.kopanathi.fitx.trainer.TrainerView
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale

@Composable fun Home(m: Model, s: State) {
    val p = s.profile ?: return
    val streak = remember(s.sessions, s.schedule, m.day) { m.streak(s) }
    val done = m.doneToday(s)
    val w = m.today(s)
    val train = Planner.isTraining(p, m.day)
    val run = s.run?.takeIf { it.workout.date == m.day.toString() && (it.sets.isNotEmpty() || it.active > 0) }
    val goal = Goals.progress(p, s.sessions, s.weights)
    Box(Modifier.fillMaxSize().background(Ink.Night)) {
        TrainerView(
            m.trainer,
            Modifier.fillMaxWidth().fillMaxSize(),
            listOf(s.look, s.settings.gym, s.settings.accent, s.settings.light, s.sessions.size, s.weights.size, done)
        ) {
            run(
                m.gym(s.settings),
                listOf("mode", "coach"),
                listOf("highlight", emptyList<String>()),
                listOf("look", m.body(s)),
                listOf("speed", 1),
                listOf("play", if (done) "celebrate" else "ready", emptyMap<String, Any>()),
                listOf("view", "front"),
                listOf("progress", if (done) 1 else (run?.done?.toFloat() ?: 0f) / (w?.sets ?: 1))
            )
        }
        Row(
            Modifier.fillMaxWidth().background(
                Brush.verticalGradient(listOf(Color(0xCC060A14), Color.Transparent))
            ).statusBarsPadding().padding(16.dp),
            Arrangement.SpaceBetween
        ) {
            Column(Modifier.weight(1f)) {
                val h = LocalTime.now().hour
                H(
                    "${if (h < 12) "Good morning" else if (h < 17) "Good afternoon" else "Good evening"}, ${p.name}",
                    MaterialTheme.typography.headlineSmall
                )
                P(
                    if (done) "Today's work is done. Enjoy it." else if (train) "Your workout is ready." else "Rest day. Your streak is safe."
                )
            }
            Row(
                Modifier.semantics(mergeDescendants = true) {
                    contentDescription = "Streak: ${streak.current} planned workouts in a row"
                },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    if (streak.atRisk) Icons.Clock else Icons.Flame,
                    null,
                    Modifier.size(28.dp),
                    if (streak.current > 0) Ink.Ember else Ink.Dim
                )
                Gap(4)
                H(
                    "${streak.current}",
                    MaterialTheme.typography.displaySmall,
                    if (streak.current > 0) Ink.Ember else Ink.Dim
                )
            }
        }
        Column(
            Modifier.align(
                Alignment.BottomCenter
            ).fillMaxWidth().background(
                Brush.verticalGradient(0f to Color.Transparent, .22f to Color(0xD9060A14), 1f to Ink.Night)
            ).padding(horizontal = 16.dp).padding(top = 48.dp, bottom = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    P("On the way to ${p.goal.label.lowercase()}", style = MaterialTheme.typography.bodySmall)
                    Gap(4)
                    Bar(goal.toFloat(), color = Ink.Lime)
                }
                Gap(12)
                H("${(goal * 100).toInt()}%", MaterialTheme.typography.titleLarge)
            }
            Gap(12)
            Week(streak, m.day)
            Gap(12)
            if (w != null) Glass(Modifier.fillMaxWidth(), onClick = { m.go(Route.TodayPlan) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        H(if (done) "Finished: ${w.title}" else w.title, MaterialTheme.typography.titleLarge)
                        P("${w.main.size} exercises, about ${w.minutes} minutes")
                    }
                    Icon(Icons.Right, "See today's plan", Modifier.size(22.dp), Ink.Fog)
                }
                if (!done) {
                    Gap(4)
                    P(w.why.firstOrNull() ?: "", style = MaterialTheme.typography.bodySmall, lines = 2)
                }
            }
            Gap(10)
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                when {
                    done -> Quiet("One more, just for fun", Modifier.weight(1f), Icons.Plus) {
                        m.change { it.copy(extra = true) }
                        m.go(Route.TodayPlan)
                    }
                    run != null -> Go(
                        if (run.done == 0) "Continue my workout" else "Continue, ${run.done} of ${run.total} sets done",
                        Modifier.weight(1f).testTag("startWorkout"),
                        Icons.Play
                    ) {
                        m.startToday(video = false)
                    }
                    else -> Go(
                        if (train) "Start with my AI trainer" else "Easy recovery session",
                        Modifier.weight(1f).testTag("startWorkout"),
                        Icons.Play
                    ) {
                        m.startToday(video = false)
                    }
                }
                Tap(Icons.Spark, "Ask the AI coach", Modifier.size(54.dp), Ink.Cyan) { m.coachOpen = true }
            }
        }
    }
}

@Composable fun Week(streak: Streak, today: LocalDate) = Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
    val mon = today.with(DayOfWeek.MONDAY)
    for (i in 0L..6L) {
        val d = mon.plusDays(i)
        val st = streak.days[d] ?: if (d.isAfter(today)) DayState.FUTURE else DayState.NONE
        val name = d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
        Column(
            Modifier.semantics(mergeDescendants = true) {
                contentDescription = "$name, ${say(st)}"
            },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            P(name.take(1), if (d == today) Ink.Ice else Ink.Dim, MaterialTheme.typography.labelMedium)
            Gap(4)
            Box(
                Modifier.size(34.dp).background(
                    when (st) {
                        DayState.DONE -> Ink.Ember
                        DayState.SAVED -> Ink.Cyan.copy(alpha = .35f)
                        DayState.REST -> Ink.Raise
                        DayState.MISSED -> Color(0x33FF6B6B)
                        else -> Color(0x1AFFFFFF)
                    },
                    CutSmall
                ),
                Alignment.Center
            ) {
                when (st) {
                    DayState.DONE -> Icon(Icons.Flame, null, Modifier.size(18.dp), Ink.Night)
                    DayState.SAVED -> Icon(Icons.Shield, null, Modifier.size(16.dp), Ink.Cyan)
                    DayState.REST -> P("rest", Ink.Dim, MaterialTheme.typography.labelSmall)
                    DayState.TODAY -> Box(Modifier.size(8.dp).background(Ink.Lime, CircleShape))
                    DayState.MISSED -> Icon(Icons.Close, null, Modifier.size(14.dp), Ink.Rose)
                    else -> Unit
                }
            }
        }
    }
}

private fun say(s: DayState) = when (s) {
    DayState.DONE -> "workout done"
    DayState.REST -> "rest day"
    DayState.SAVED -> "saved by a streak saver"
    DayState.MISSED -> "missed"
    DayState.TODAY -> "today's workout is open"
    else -> "coming up"
}

/** Today's workout with the reasons behind it, and every way to change it. */
@Composable fun TodayPlan(m: Model, s: State) {
    val p = s.profile ?: return
    val w = m.today(s) ?: return
    val started = s.run?.takeIf { it.workout.date == m.day.toString() }?.sets?.isNotEmpty() == true
    val o = m.options
    var swap by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().background(Ink.Night).statusBarsPadding()) {
        Top(w.title, { m.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            P("About ${w.minutes} minutes, ${w.sets} sets")
            if (m.doneToday(s) && w.assigned) {
                Gap(4)
                P("You already finished this today. Doing it again counts as extra work.", Ink.Lime)
            }
            Gap(14)
            Glass(Modifier.fillMaxWidth(), line = Ink.Cyan.copy(alpha = .35f)) {
                H("Why this workout", MaterialTheme.typography.titleMedium, Ink.Cyan)
                Gap(6)
                w.why.forEach { P(it, Ink.Ice, modifier = Modifier.padding(vertical = 3.dp)) }
            }
            Gap(18)
            if (!started) {
                H("Change today", MaterialTheme.typography.titleMedium)
                Gap(8)
                Flow {
                    Pick("I'm tired", o.energy == com.kopanathi.fitx.core.Energy.LOW, color = Ink.Cyan) {
                        m.change {
                            it.copy(
                                energy = if (it.energy ==
                                    com.kopanathi.fitx.core.Energy.LOW
                                ) com.kopanathi.fitx.core.Energy.NORMAL else com.kopanathi.fitx.core.Energy.LOW
                            )
                        }
                    }
                    Pick("Only 10 minutes", o.minutes == 10, color = Ink.Cyan) {
                        m.change { it.copy(minutes = if (it.minutes == 10) null else 10) }
                    }
                    Pick("No equipment", o.noGear, color = Ink.Cyan) { m.change { it.copy(noGear = !it.noGear) } }
                    Pick("Keep it quiet", o.quiet, color = Ink.Cyan) { m.change { it.copy(quiet = !it.quiet) } }
                }
                Gap(18)
            }
            Part("Warm-up", w.warm, m, null)
            Part("Main workout", w.main, m, if (started) null else { id -> swap = id })
            Part("Cool-down", w.cool, m, null)
            Gap(20)
        }
        Row(Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding(), Arrangement.spacedBy(10.dp)) {
            Go("AI trainer", Modifier.weight(1f), Icons.Camera) { m.startToday(video = false) }
            Quiet("Video", Modifier.weight(.7f), Icons.Play) { m.startToday(video = true) }
        }
    }
    swap?.let { id ->
        Sheet({ swap = null }) {
            H("Swap ${Catalog.need(id).name.lowercase()}", MaterialTheme.typography.titleLarge)
            Gap(4)
            P("These train the same muscles.")
            Gap(8)
            val l = Planner.swaps(id, p, o).filter { e -> w.main.none { it.id == e.id } }
            if (l.isEmpty()) P("Nothing else fits your equipment and limits today.")
            l.forEach { e ->
                Line(e.name, "${e.difficulty}, ${Catalog.muscleNames[e.primary.first()]?.lowercase()}") {
                    m.change {
                        it.copy(
                            swaps = it.swaps.filterValues { v ->
                                v != id
                            } + ((it.swaps.entries.firstOrNull { x -> x.value == id }?.key ?: id) to e.id)
                        )
                    }
                    swap = null
                }
            }
        }
    }
}

@Composable private fun Part(title: String, items: List<Item>, m: Model, onSwap: ((String) -> Unit)?) {
    H(title, MaterialTheme.typography.titleMedium)
    Gap(4)
    items.forEach { i ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                Line(
                    i.ex.name,
                    (
                        if (i.ex.timed) (
                            if (i.sets >
                                1
                            ) "${i.sets} sets of ${i.target} seconds" else "${i.target} seconds"
                            ) else "${i.sets} sets of ${i.target}"
                        ) +
                        (
                            if (i.weightKg > 0) ", ${kg(
                                i.weightKg
                            )}" else ""
                            ) + if (i.note.isNotBlank()) ". ${i.note}" else ""
                ) {
                    m.go(Route.Detail(i.id))
                }
            }
            if (onSwap != null) Tap(Icons.Swap, "Swap ${i.ex.name}", Modifier.size(44.dp), Ink.Fog, Color.Transparent) {
                onSwap(i.id)
            }
        }
        Rule()
    }
    Gap(18)
}
