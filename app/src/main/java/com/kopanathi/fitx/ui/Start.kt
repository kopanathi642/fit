package com.kopanathi.fitx.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.kopanathi.fitx.core.Area
import com.kopanathi.fitx.core.Gear
import com.kopanathi.fitx.core.Goal
import com.kopanathi.fitx.core.Goals
import com.kopanathi.fitx.core.Level
import com.kopanathi.fitx.core.Limit
import com.kopanathi.fitx.core.Physique
import com.kopanathi.fitx.core.Place
import com.kopanathi.fitx.core.Planner
import com.kopanathi.fitx.core.Profile
import com.kopanathi.fitx.core.Sex
import com.kopanathi.fitx.data.CloudError
import com.kopanathi.fitx.data.Look
import com.kopanathi.fitx.trainer.TrainerView
import java.time.DayOfWeek
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private val fade = Brush.verticalGradient(0f to Color.Transparent, .55f to Color(0xB3060A14), 1f to Ink.Night)

@Composable fun Welcome(m: Model) = Box(Modifier.fillMaxSize().background(Ink.Night)) {
    TrainerView(m.trainer, Modifier.fillMaxWidth().fillMaxHeight(.66f)) {
        run(
            listOf("gym", "lab", emptyMap<String, Any>()),
            listOf("mode", "coach"),
            listOf("trainer", "arjun"),
            listOf("highlight", emptyList<String>()),
            listOf("play", "goblet_squat", mapOf("speed" to .8)),
            listOf("view", "front"),
            listOf("progress", .72)
        )
    }
    Column(
        Modifier.align(
            Alignment.BottomCenter
        ).fillMaxWidth().background(fade).navigationBarsPadding().padding(20.dp).padding(top = 90.dp)
    ) {
        H("Train with a coach that watches, counts and corrects.", MaterialTheme.typography.displaySmall)
        Gap(10)
        P(
            "FitX builds a new workout for your body every training day. Your camera checks each rep, and your streak only grows when the work is done."
        )
        Gap(20)
        Go("Build my plan", Modifier.fillMaxWidth().testTag("start"), Icons.Spark) { m.go(Route.Setup()) }
        Gap(10)
        if (m.cloud.available) Quiet("I already have an account", Modifier.fillMaxWidth()) { m.go(Route.SignIn) }
    }
}

@Composable fun SignIn(m: Model) {
    val c = LocalContext.current
    val s = remember { m.state.value }
    var make by rememberSaveable { mutableStateOf(s.profile != null) }
    var name by rememberSaveable { mutableStateOf(s.profile?.name ?: "") }
    var email by rememberSaveable { mutableStateOf("") }
    var pass by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }

    fun act(f: suspend () -> Unit) {
        error = null
        info = null
        busy = true
        m.launch {
            try {
                f()
            } catch (
                e: CloudError
            ) {
                error = e.message?.ifBlank { null }
            } finally {
                busy = false
            }
        }
    }

    fun done() {
        if (m.state.value.profile == null) {
            m.stack.clear()
            m.stack += Route.Setup()
        } else m.home()
    }
    Column(
        Modifier.fillMaxSize().background(
            Ink.Night
        ).statusBarsPadding().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())
    ) {
        Top(if (make) "Create your account" else "Welcome back", { m.back() })
        Column(Modifier.padding(20.dp)) {
            P(
                if (make) "An account keeps your plan, history and character safe if you change phones." else "Sign in to bring your plan and history to this phone."
            )
            Gap(20)
            if (make) {
                Field(name, "Your name", keys = KeyboardOptions(imeAction = ImeAction.Next)) { name = it }
                Gap(12)
            }
            Field(
                email,
                "Email",
                Modifier.testTag("email"),
                KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next)
            ) {
                email = it
            }
            Gap(12)
            Field(
                pass,
                "Password",
                Modifier.testTag("password"),
                KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                secret = true,
                error = error
            ) {
                pass = it
            }
            if (info != null) {
                Gap(8)
                P(info!!, Ink.Lime)
            }
            Gap(20)
            Go(
                if (busy) "One moment" else if (make) "Create account" else "Sign in",
                Modifier.fillMaxWidth().testTag("submit"),
                enabled = !busy && email.contains('@') && pass.length >= 6
            ) {
                act {
                    if (make) m.cloud.signUp(name, email, pass) else m.cloud.signIn(email, pass)
                    done()
                }
            }
            Gap(10)
            if (m.cloud.googleReady) {
                Quiet("Continue with Google", Modifier.fillMaxWidth(), enabled = !busy) {
                    act {
                        m.cloud.google(c)
                        done()
                    }
                }
                Gap(10)
            }
            Quiet(
                if (make) "I already have an account" else "Create a new account",
                Modifier.fillMaxWidth(),
                enabled = !busy
            ) {
                make = !make
                error = null
            }
            if (!make) {
                Gap(6)
                Line("Forgot your password?", "We'll email you a link to set a new one.") {
                    if (!email.contains('@')) error = "Type your email first." else act {
                        m.cloud.resetPassword(email)
                        info = "Check your email for the link."
                    }
                }
            }
        }
    }
}

private val dayNames =
    mapOf(
        DayOfWeek.MONDAY to "Mon",
        DayOfWeek.TUESDAY to "Tue",
        DayOfWeek.WEDNESDAY to "Wed",
        DayOfWeek.THURSDAY to "Thu",
        DayOfWeek.FRIDAY to "Fri",
        DayOfWeek.SATURDAY to "Sat",
        DayOfWeek.SUNDAY to "Sun"
    )

private fun <T> Set<T>.flip(x: T) = if (x in this) this - x else this + x

@Composable fun Setup(m: Model, edit: Boolean) {
    val old = remember { m.state.value.profile }
    var p by remember { mutableStateOf(old ?: Profile()) }
    var step by rememberSaveable { mutableIntStateOf(0) }
    var touchedTarget by remember { mutableStateOf(edit) }
    val last = 7
    val body = step in 1..3
    LaunchedEffect(p.goal, p.sex, p.heightCm, p.weightKg) {
        if (!touchedTarget) p = p.copy(
            targetKg = Goals.suggest(p)
        ) else p = p.copy(targetKg = Goals.clampTarget(p, p.targetKg))
    }
    val ok = when (step) {
        0 -> p.name.isNotBlank() && p.age in 18..90
        4 -> p.goals.isNotEmpty()
        6 -> p.days.isNotEmpty()
        else -> true
    }
    Column(Modifier.fillMaxSize().background(Ink.Night).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Tap(Icons.Back, "Back") { if (step > 0) step-- else m.back() }
            Gap(14)
            Bar((step + 1) / (last + 1f), Modifier.weight(1f))
            Gap(14)
            P("${step + 1} of ${last + 1}", style = MaterialTheme.typography.bodySmall)
        }
        if (body) Box(Modifier.fillMaxWidth().weight(.95f)) {
            val look =
                remember(p.sex) { if (old?.sex == p.sex) m.state.value.look else Look.start(p.sex == Sex.FEMALE) }
            TrainerView(
                m.trainer,
                Modifier.fillMaxSize(),
                Triple(p.sex, step, listOf(p.heightCm, p.weightKg, p.now, p.goal, p.targetKg))
            ) {
                val now = look.toMap() + mapOf(
                    "sex" to if (p.sex == Sex.FEMALE) "female" else "male",
                    "heightCm" to p.heightCm,
                    "weightKg" to p.weightKg,
                    "muscle" to p.now.muscle,
                    "age" to p.age
                )
                val goal = now + mapOf("weightKg" to p.targetKg, "muscle" to p.goal.muscle)
                run(
                    listOf("gym", "lab", emptyMap<String, Any>()),
                    listOf("highlight", emptyList<String>()),
                    listOf("progress", 0),
                    listOf("mode", if (step == 3) "compare" else "studio"),
                    listOf("look", now)
                )
                if (step == 3) run(listOf("goal", goal))
                run(listOf("play", "ready", emptyMap<String, Any>()), listOf("view", "front"))
            }
            if (step == 3) Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(8.dp),
                Arrangement.SpaceEvenly
            ) {
                Glass(pad = 8.dp) { P("You now, ${kg(p.weightKg)}", Ink.Ice, MaterialTheme.typography.labelMedium) }
                Glass(pad = 8.dp) { P("Goal, ${kg(p.targetKg)}", Ink.Lime, MaterialTheme.typography.labelMedium) }
            }
        }
        Column(Modifier.weight(1f).verticalScroll(remember(step) { ScrollState(0) }).padding(20.dp)) {
            when (step) {
                0 -> {
                    H("Let's get to know you", MaterialTheme.typography.headlineLarge)
                    Gap(6)
                    P("Your coach uses this to speak to you and to build a body that looks like yours.")
                    Gap(20)
                    Field(p.name, "Your first name", Modifier.testTag("name")) { p = p.copy(name = it.take(24)) }
                    Gap(20)
                    Dial("Age", p.age.toFloat(), 18f..80f, "${p.age}") { p = p.copy(age = it.roundToInt()) }
                    P("FitX is made for adults, 18 and over.", style = MaterialTheme.typography.bodySmall)
                    Gap(18)
                    P("Body type for your character")
                    Gap(8)
                    Flow {
                        Pick("Male", p.sex == Sex.MALE) { p = p.copy(sex = Sex.MALE) }
                        Pick("Female", p.sex == Sex.FEMALE) { p = p.copy(sex = Sex.FEMALE) }
                    }
                }
                1 -> {
                    H("Your height and weight", MaterialTheme.typography.headlineMedium)
                    Gap(4)
                    P("Your character changes with you as you move these.")
                    Gap(12)
                    Dial(
                        "Height",
                        p.heightCm.toFloat(),
                        140f..210f,
                        "${p.heightCm} cm (${p.heightCm * 100 / 254 / 12} ft ${p.heightCm * 100 / 254 % 12} in)"
                    ) {
                        p = p.copy(heightCm = it.roundToInt())
                    }
                    Dial("Weight", p.weightKg.toFloat(), 35f..170f, kg(p.weightKg)) {
                        p = p.copy(weightKg = (it * 2).roundToInt() / 2.0)
                    }
                }
                2 -> {
                    H("Which is closest to you now?", MaterialTheme.typography.headlineMedium)
                    Gap(4)
                    P("This sets how much muscle your character starts with.")
                    Gap(12)
                    Flow { Physique.values().forEach { x -> Pick(x.label, p.now == x) { p = p.copy(now = x) } } }
                }
                3 -> {
                    val t = Goals.timeline(p)
                    H("What are you working towards?", MaterialTheme.typography.headlineMedium)
                    Gap(10)
                    Flow {
                        Physique.goals.forEach { x ->
                            Pick(x.label, p.goal == x) {
                                touchedTarget = false
                                p = p.copy(goal = x)
                            }
                        }
                    }
                    Gap(12)
                    val h = Goals.healthyRange(p.heightCm)
                    Dial(
                        "Target weight",
                        p.targetKg.toFloat(),
                        h.start.toFloat()..maxOf(h.endInclusive + 8, p.weightKg).toFloat(),
                        kg(p.targetKg)
                    ) {
                        touchedTarget = true
                        p = p.copy(targetKg = Goals.clampTarget(p, (it * 2).roundToInt() / 2.0))
                    }
                    P("About ${t.lowWeeks} to ${t.highWeeks} weeks with your plan. ${t.text}", Ink.Ice)
                    Gap(4)
                    P(
                        "The picture shows what is possible, not a promise. Bodies change in their own way.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                4 -> {
                    H("Pick your goals", MaterialTheme.typography.headlineLarge)
                    Gap(4)
                    P("Choose one or two. They change your exercises, reps and rest.")
                    Gap(14)
                    Flow {
                        Goal.values().forEach { g ->
                            Pick(g.label, g in p.goals) { p = p.copy(goals = p.goals.flip(g)) }
                        }
                    }
                    Gap(24)
                    H("Any area you want to focus on?", MaterialTheme.typography.titleLarge)
                    Gap(4)
                    P("You can leave this empty for a balanced plan.")
                    Gap(10)
                    Flow {
                        Area.values().forEach { a ->
                            Pick(a.label, a in p.focus) { p = p.copy(focus = p.focus.flip(a)) }
                        }
                    }
                }
                5 -> {
                    H("How do you train?", MaterialTheme.typography.headlineLarge)
                    Gap(14)
                    Level.values().forEach { l ->
                        Glass(
                            Modifier.fillMaxWidth().padding(
                                bottom = 8.dp
                            ),
                            line = if (p.level == l) Ink.Lime else Ink.Line,
                            pad = 14.dp,
                            onClick = {
                                p = p.copy(level = l)
                            }
                        ) {
                            H(l.label, MaterialTheme.typography.titleMedium, if (p.level == l) Ink.Lime else Ink.Ice)
                            P(l.hint, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Gap(12)
                    P("Time for one workout")
                    Gap(8)
                    Flow {
                        listOf(10, 20, 30, 45, 60).forEach { x ->
                            Pick("$x min", p.minutes == x) { p = p.copy(minutes = x) }
                        }
                    }
                    Gap(18)
                    P("Where")
                    Gap(8)
                    Flow { Place.values().forEach { x -> Pick(x.label, p.place == x) { p = p.copy(place = x) } } }
                    if (p.place == Place.HOME) {
                        Gap(18)
                        P("What do you have?")
                        Gap(8)
                        Flow {
                            Gear.values().forEach { g ->
                                Pick(g.label, g in p.gear) { p = p.copy(gear = p.gear.flip(g)) }
                            }
                        }
                        Gap(8)
                        Toggle("Keep it quiet", "No jumping, for flats and early mornings", p.quiet) {
                            p = p.copy(quiet = it)
                        }
                    }
                }
                6 -> {
                    H("Which days suit you?", MaterialTheme.typography.headlineLarge)
                    Gap(4)
                    P("Rest days are part of the plan and keep your streak safe.")
                    Gap(14)
                    Flow {
                        DayOfWeek.values().forEach { d ->
                            Pick(dayNames.getValue(d), d in p.days) { p = p.copy(days = p.days.flip(d)) }
                        }
                    }
                    if (p.days.size == 7) {
                        Gap(10)
                        P("I'll keep Sunday free. A body needs one full rest day a week.", Ink.Ember)
                    }
                    Gap(24)
                    H("Does anything hurt or need care?", MaterialTheme.typography.titleLarge)
                    Gap(4)
                    P("I'll leave out moves that load these areas.")
                    Gap(10)
                    Flow {
                        Limit.values().forEach { l ->
                            Pick(l.label, l in p.limits, color = Ink.Ember) { p = p.copy(limits = p.limits.flip(l)) }
                        }
                    }
                }
                else -> {
                    val t = Goals.timeline(p)
                    H("Your plan is ready, ${p.name.trim()}", MaterialTheme.typography.headlineLarge)
                    Gap(10)
                    P(
                        "Goal: ${p.goal.label.lowercase()} build at ${kg(
                            p.targetKg
                        )}, in about ${t.lowWeeks} to ${t.highWeeks} weeks.",
                        Ink.Ice
                    )
                    Gap(16)
                    DayOfWeek.values().forEach { d ->
                        val on = d in Planner.trainingDays(p)
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                            P(
                                dayNames.getValue(d),
                                if (on) Ink.Lime else Ink.Dim,
                                modifier = Modifier.size(56.dp, 22.dp)
                            )
                            P(
                                if (on) Planner.splitFor(p, java.time.LocalDate.now().with(d)).title else "Rest",
                                if (on) Ink.Ice else Ink.Dim
                            )
                        }
                    }
                    Gap(18)
                    Glass(Modifier.fillMaxWidth(), line = Ink.Ember.copy(alpha = .5f)) {
                        H("Before you start", MaterialTheme.typography.titleMedium, Ink.Ember)
                        Gap(4)
                        P(
                            "FitX is not medical advice. If you are pregnant, have a heart condition, an injury or chest pain, talk to a doctor first. Stop if something hurts.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
        Go(
            if (step < last) "Continue" else if (edit) "Save my plan" else "Start training",
            Modifier.fillMaxWidth().padding(20.dp).testTag("next"),
            enabled = ok
        ) {
            if (step < last) step++ else m.saveProfile(p.copy(name = p.name.trim()), first = !edit)
        }
    }
}

fun kg(x: Double) = (if (x % 1.0 == 0.0) "%.0f" else "%.1f").format(java.util.Locale.US, x) + " kg"

@Composable fun Loading() = Box(Modifier.fillMaxSize().background(Ink.Night), Alignment.Center) {
    CircularProgressIndicator(color = Ink.Lime)
}
