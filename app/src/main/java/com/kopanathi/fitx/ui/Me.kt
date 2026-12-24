package com.kopanathi.fitx.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.kopanathi.fitx.BuildConfig
import com.kopanathi.fitx.core.Area
import com.kopanathi.fitx.core.Badges
import com.kopanathi.fitx.core.Catalog
import com.kopanathi.fitx.core.DayState
import com.kopanathi.fitx.core.Lang
import com.kopanathi.fitx.core.Planner
import com.kopanathi.fitx.core.Say
import com.kopanathi.fitx.core.Session
import com.kopanathi.fitx.core.Streaks
import com.kopanathi.fitx.core.Style
import com.kopanathi.fitx.core.Tier
import com.kopanathi.fitx.core.day
import com.kopanathi.fitx.data.CloudError
import com.kopanathi.fitx.data.Look
import com.kopanathi.fitx.data.State
import com.kopanathi.fitx.data.SyncState
import com.kopanathi.fitx.notify.Reminders
import com.kopanathi.fitx.trainer.TrainerView
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

private val short = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

// ------------------------------------------------------------------ progress
@Composable fun Progress(m: Model, s: State) {
    val p = s.profile ?: return
    val streak = remember(s.sessions, s.schedule, m.day) { m.streak(s) }
    val score = remember(s.sessions, s.schedule, m.day) { m.score(s) }
    var log by remember { mutableStateOf(false) }
    val done = s.sessions.filter { it.complete }
    Column(
        Modifier.fillMaxSize().background(
            Ink.Night
        ).statusBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp)
    ) {
        H("Progress", MaterialTheme.typography.displaySmall)
        Gap(14)
        Glass(Modifier.fillMaxWidth(), line = Ink.Ember.copy(alpha = .4f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Flame, null, Modifier.size(44.dp), if (streak.current > 0) Ink.Ember else Ink.Dim)
                Gap(14)
                Column(Modifier.weight(1f)) {
                    H("${streak.current} in a row", MaterialTheme.typography.headlineLarge)
                    P(if (streak.atRisk) "Finish today's workout to keep it." else "Best so far: ${streak.best}")
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row {
                        repeat(Streaks.MAX_SAVERS) {
                            Icon(
                                Icons.Shield,
                                null,
                                Modifier.size(22.dp),
                                if (it < streak.savers) Ink.Cyan else Ink.Raise
                            )
                        }
                    }
                    P(
                        "${streak.savers} streak ${if (streak.savers == 1) "saver" else "savers"}",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
            Gap(8)
            P(
                "You earn a saver after ${Streaks.SAVER_EVERY} planned workouts in a row. It covers one missed day by itself.",
                style = MaterialTheme.typography.bodySmall
            )
            Gap(12)
            Month(streak.days, m.day)
        }
        Gap(14)
        Glass(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TierMark(score.tier, 64)
                Gap(16)
                Column(Modifier.weight(1f)) {
                    H(score.tier.label, MaterialTheme.typography.headlineMedium, tierColor(score.tier))
                    P("${score.points} points" + (score.tier.next?.let { ", ${score.toNext} to ${it.label}" } ?: ""))
                    Gap(8)
                    Bar(score.part, color = tierColor(score.tier))
                }
            }
            Gap(10)
            P(
                "Points come from showing up on planned days. Harder or longer workouts earn nothing extra, and rest days never cost you.",
                style = MaterialTheme.typography.bodySmall
            )
        }
        Gap(22)
        H("This week", MaterialTheme.typography.headlineSmall)
        Gap(8)
        val mon = m.day.with(DayOfWeek.MONDAY).toString()
        val wk = s.sessions.filter { it.date >= mon }
        val before = s.sessions.filter {
            it.date < mon && it.date >= m.day.with(DayOfWeek.MONDAY).minusDays(7).toString()
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Stat("${wk.count { it.complete }}/${Planner.trainingDays(p).size}", "workouts")
            Stat("${wk.sumOf { it.reps }}", "reps")
            Stat("${wk.sumOf { it.activeSeconds } / 60}", "active min")
            Stat(
                wk.mapNotNull {
                    it.quality
                }.let { if (it.isEmpty()) "–" else "${it.average().roundToInt()}" },
                "form score",
                color = Ink.Cyan
            )
        }
        Gap(8)
        P(report(wk, before), Ink.Ice)
        Gap(22)
        H("Weight", MaterialTheme.typography.headlineSmall)
        Gap(8)
        if (s.weights.size > 1) Chart(
            s.weights.takeLast(20).map {
                day(it.date).format(short) to it.kg
            },
            p.targetKg,
            "Weight"
        ) else P("Log your weight once a week to see your line grow. Your character changes with it.")
        Gap(10)
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            Quiet("Log my weight", Modifier.weight(1f), Icons.Plus) { log = true }
            Quiet("Now and goal", Modifier.weight(1f), Icons.Person) { m.go(Route.History) }
        }
        Gap(22)
        H("What you trained", MaterialTheme.typography.headlineSmall)
        P("Sets in the last 14 days", style = MaterialTheme.typography.bodySmall)
        Gap(8)
        val from = m.day.minusDays(13).toString()
        val sets = s.sessions.filter { it.date >= from }.flatMap { it.sets }
        val by = Area.values().associateWith { a ->
            sets.count { x -> Catalog[x.exercise]?.primary?.any { it in a.muscles } == true }
        }
        val top = max(1, by.values.maxOrNull() ?: 1)
        by.forEach { (a, n) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                P(a.label, modifier = Modifier.size(92.dp, 22.dp))
                Bar(n.toFloat() / top, Modifier.weight(1f), if (n == 0) Ink.Dim else Ink.Lime)
                Gap(10)
                P("$n", Ink.Ice)
            }
        }
        Gap(22)
        H("Badges", MaterialTheme.typography.headlineSmall)
        Gap(8)
        Badges.all(s.sessions, streak, s.weights).sortedByDescending {
            it.earned
        }.forEach { b ->
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(40.dp).background(if (b.earned) Ink.Lime else Ink.Raise, CutSmall),
                    Alignment.Center
                ) {
                    Icon(
                        if (b.earned) Icons.Star else Icons.Lock,
                        null,
                        Modifier.size(20.dp),
                        if (b.earned) Ink.Night else Ink.Dim
                    )
                }
                Gap(12)
                Column(Modifier.weight(1f)) {
                    H(b.title, MaterialTheme.typography.titleMedium, if (b.earned) Ink.Ice else Ink.Fog)
                    P(b.text, style = MaterialTheme.typography.bodySmall)
                }
                if (!b.earned) P("${b.have}/${b.need}", style = MaterialTheme.typography.labelMedium)
            }
        }
        Gap(22)
        H("Recent workouts", MaterialTheme.typography.headlineSmall)
        if (done.isEmpty() && s.sessions.isEmpty()) {
            Gap(6)
            P("Your finished workouts will show up here.")
        }
        s.sessions.takeLast(8).reversed().forEach { x ->
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                Column(Modifier.weight(1f)) {
                    H(x.title, MaterialTheme.typography.titleMedium)
                    P(
                        "${day(
                            x.date
                        ).format(
                            short
                        )}, ${x.sets.size} sets, ${x.reps} reps" + if (!x.complete) ", not finished" else "",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                x.quality?.let { P("$it", Ink.Cyan) }
            }
            Rule()
        }
        Gap(80)
    }
    if (log) WeighIn(m, s) { log = false }
}

private fun report(w: List<Session>, b: List<Session>): String {
    if (w.isEmpty()) return "Nothing yet this week. Your first workout is the one that counts most."
    val r = w.sumOf { it.reps }
    val r0 = b.sumOf { it.reps }
    val fix = w.mapNotNull { it.quality }.takeIf { it.isNotEmpty() }?.average()
    return (
        if (r0 ==
            0
        ) "You did $r reps this week." else if (r >
            r0
        ) "You did $r reps, ${r - r0} more than last week." else "You did $r reps. Last week it was $r0."
        ) +
        when {
            fix == null -> ""
            fix >= 85 -> " Your form was very clean."
            fix >= 70 -> " Your form was good. Watch the coach's corrections to push it higher."
            else -> " Slow down a little next week and let the coach guide your form."
        }
}

@Composable private fun Month(days: Map<LocalDate, DayState>, today: LocalDate) {
    val ym = YearMonth.from(today)
    val lead = ym.atDay(1).dayOfWeek.value - 1
    Column {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(5.dp)) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                P(it, Ink.Dim, MaterialTheme.typography.labelSmall, Modifier.weight(1f), TextAlign.Center)
            }
        }
        Gap(3)
        for (row in 0..((lead + ym.lengthOfMonth() - 1) / 7)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(5.dp)) {
                for (c in 0..6) {
                    val n = row * 7 + c - lead + 1
                    Box(
                        Modifier.weight(1f).aspectRatio(1.35f).padding(vertical = 2.dp).then(
                            if (n in 1..ym.lengthOfMonth()) Modifier.background(
                                when (days[ym.atDay(n)]) {
                                    DayState.DONE -> Ink.Ember
                                    DayState.SAVED -> Ink.Cyan.copy(alpha = .4f)
                                    DayState.REST -> Ink.Raise
                                    DayState.MISSED -> Color(0x40FF6B6B)
                                    else -> Color(0x14FFFFFF)
                                },
                                CutSmall
                            ) else Modifier
                        ),
                        Alignment.Center
                    ) {
                        if (n in 1..ym.lengthOfMonth()) P(
                            "$n",
                            if (days[
                                    ym.atDay(
                                        n
                                    )
                                ] == DayState.DONE
                            ) Ink.Night else if (ym.atDay(n) == today) Ink.Lime else Ink.Fog,
                            MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }
    }
}

fun tierColor(t: Tier) = when (t) {
    Tier.ROOKIE -> Color(0xFF9FB0C8)
    Tier.BRONZE -> Color(0xFFD08B5B)
    Tier.SILVER -> Color(0xFFD5DEEA)
    Tier.GOLD -> Color(0xFFFFCB57)
    Tier.PLATINUM -> Color(0xFF7FE3D4)
    Tier.DIAMOND -> Color(0xFF6BC7FF)
    Tier.ELITE -> Color(0xFFB79BFF)
    Tier.MASTER -> Color(0xFFFF7FB6)
    Tier.GRANDMASTER -> Color(0xFFFF7A59)
    Tier.LEGEND -> Ink.Lime
}

@Composable fun TierMark(t: Tier, size: Int) = Canvas(
    Modifier.size(size.dp).semantics { contentDescription = "${t.label} rank" }
) {
    val c = tierColor(t)
    val w = this.size.width
    val sides = 3 + (t.ordinal + 1) / 2

    fun poly(r: Float, turn: Float) = Path().apply {
        for (i in 0 until sides) {
            val a = turn + i * 6.2832f / sides - 1.5708f
            val x = w / 2 + kotlin.math.cos(a) * r
            val y = w / 2 + kotlin.math.sin(a) * r
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
    drawPath(poly(w * .48f, 0f), c.copy(alpha = .22f))
    drawPath(poly(w * .48f, 0f), c, style = Stroke(w * .045f))
    drawPath(poly(w * .27f, if (t.ordinal % 2 == 0) 0f else 3.1416f / sides), c)
}

@Composable private fun Chart(points: List<Pair<String, Double>>, target: Double, label: String) {
    val lo = minOf(points.minOf { it.second }, target) - 1
    val hi = maxOf(points.maxOf { it.second }, target) + 1
    Column(
        Modifier.semantics {
            contentDescription = "$label from ${kg(
                points.first().second
            )} to ${kg(points.last().second)}, target ${kg(target)}"
        }
    ) {
        Canvas(Modifier.fillMaxWidth().height(150.dp)) {
            fun y(v: Double) = (size.height * (1 - (v - lo) / (hi - lo))).toFloat()

            fun x(i: Int) = if (points.size == 1) 0f else size.width * i / (points.size - 1)
            var d = 0f
            while (d < size.width) {
                drawLine(Ink.Lime.copy(alpha = .5f), Offset(d, y(target)), Offset(d + 12, y(target)), 2f)
                d += 22
            }
            val path = Path()
            points.forEachIndexed { i, p ->
                if (i == 0) path.moveTo(x(i), y(p.second)) else path.lineTo(x(i), y(p.second))
            }
            drawPath(path, Ink.Ice, style = Stroke(5f))
            points.forEachIndexed { i, p ->
                drawCircle(Ink.Ice, 7f, Offset(x(i).coerceIn(7f, size.width - 7f), y(p.second)))
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            P("${points.first().first}, ${kg(points.first().second)}", style = MaterialTheme.typography.labelSmall)
            P("target ${kg(target)}", Ink.Lime, MaterialTheme.typography.labelSmall)
            P("${points.last().first}, ${kg(points.last().second)}", style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable private fun WeighIn(m: Model, s: State, close: () -> Unit) {
    var w by remember { mutableStateOf((s.weights.lastOrNull()?.kg ?: s.profile?.weightKg ?: 70.0).toFloat()) }
    var waist by remember { mutableStateOf("") }
    Sheet(close) {
        H("Log my weight", MaterialTheme.typography.titleLarge)
        Gap(8)
        Dial("Today", w, 35f..170f, kg((w * 10).roundToInt() / 10.0)) { w = it }
        Row(Modifier.fillMaxWidth(), Arrangement.Center) {
            Tap(Icons.Minus, "100 grams less") { w -= .1f }
            Gap(12)
            Tap(Icons.Plus, "100 grams more") { w += .1f }
        }
        Gap(10)
        Field(waist, "Waist in cm, if you like", keys = KeyboardOptions(keyboardType = KeyboardType.Number)) {
            waist = it.filter { c -> c.isDigit() || c == '.' }.take(5)
        }
        Gap(8)
        P(
            "One number says little. Weight moves up and down by 1 to 2 kg from water alone.",
            style = MaterialTheme.typography.bodySmall
        )
        Gap(14)
        Go("Save", Modifier.fillMaxWidth()) {
            m.weigh((w * 10).roundToInt() / 10.0, waist.toDoubleOrNull()?.takeIf { it in 40.0..200.0 })
            close()
        }
    }
}

/** Now and goal, side by side in 3D. */
@Composable fun NowAndGoal(m: Model, s: State) {
    val p = s.profile ?: return
    Column(Modifier.fillMaxSize().background(Ink.Night).statusBarsPadding().navigationBarsPadding()) {
        Top("Now and goal", { m.back() })
        TrainerView(m.trainer, Modifier.fillMaxWidth().weight(1f), listOf(s.weights.size, s.look)) {
            run(
                m.gym(),
                listOf("mode", "compare"),
                listOf("look", m.body(s)),
                listOf("goal", m.body(s, goal = true)),
                listOf("play", "ready", emptyMap<String, Any>()),
                listOf("view", "front"),
                listOf("progress", 0)
            )
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), Arrangement.SpaceEvenly) {
            Stat(kg(s.weights.lastOrNull()?.kg ?: p.weightKg), "you now")
            Stat(kg(p.targetKg), "your goal", color = Ink.Lime)
        }
        P(
            "The left body uses your last weight and your finished workouts. The right one is an illustration of your goal, not a promise.",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 20.dp)
        )
    }
}

// ------------------------------------------------------------------ profile
@Composable fun Me(m: Model, s: State) {
    val p = s.profile ?: return
    val c = LocalContext.current
    val acc by m.cloud.account.collectAsState()
    val sync by m.cloud.sync.collectAsState()
    val ask =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            if (ok) m.settings {
                it.copy(remind = true)
            } else m.notice = "Notifications are off for FitX. You can turn them on in your phone's settings."
        }
    Column(
        Modifier.fillMaxSize().background(
            Ink.Night
        ).statusBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp)
    ) {
        H(p.name, MaterialTheme.typography.displaySmall)
        P("${p.goal.label} goal, ${p.level.label.lowercase()}, ${Planner.trainingDays(p).size} days a week")
        Gap(16)
        Glass(Modifier.fillMaxWidth(), onClick = {
            m.go(Route.Studio)
        }, line = Ink.Lime.copy(alpha = .4f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Person, null, Modifier.size(28.dp), Ink.Lime)
                Gap(14)
                Column(Modifier.weight(1f)) {
                    H("My Studio", MaterialTheme.typography.titleLarge)
                    P("Your character, your clothes, your gym", style = MaterialTheme.typography.bodySmall)
                }
                Icon(Icons.Right, null, tint = Ink.Fog)
            }
        }
        Gap(14)
        Line("My plan and body", "Goals, days, equipment and limits", Icons.Dumbbell) {
            m.go(Route.Setup(edit = true))
        }
        Rule()
        Line(
            "Coach voice and language",
            "${s.settings.lang.label}, ${s.settings.style.label.lowercase()}, ${if (s.settings.silent) "silent" else if (s.settings.femaleVoice) "female voice" else "male voice"}",
            Icons.Voice
        ) {
            m.go(Route.VoiceSettings)
        }
        Rule()
        Toggle(
            "Training reminders",
            if (s.settings.remind) "On your training days at ${"%d:%02d".format(
                s.settings.remindAt / 60,
                s.settings.remindAt % 60
            )}" else "One reminder on your training days",
            s.settings.remind
        ) { on ->
            if (on &&
                !Reminders.allowed(
                    c
                ) &&
                Build.VERSION.SDK_INT >= 33
            ) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else m.settings {
                it.copy(remind = on)
            }
        }
        if (s.settings.remind) Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            listOf(6, 7, 8, 12, 17, 18, 19, 20, 21).forEach { h ->
                Pick("$h:00", s.settings.remindAt == h * 60) { m.settings { it.copy(remindAt = h * 60) } }
            }
        }
        Rule(Modifier.padding(top = 8.dp))
        if (acc == null) Line(
            "Save my progress",
            "Create an account, so you never lose your streak",
            Icons.Lock,
            Ink.Lime
        ) {
            m.go(Route.SignIn)
        } else Line(
            acc!!.email.ifBlank { "Signed in" },
            when (sync) {
                SyncState.DONE -> "Everything is backed up"
                SyncState.WAITING -> "Saving"
                SyncState.OFFLINE -> "Will back up when you are online. Tap to try now."
                SyncState.OFF -> "Tap to back up now"
            },
            Icons.Lock
        ) { m.cloud.soon() }
        Rule()
        Line("Privacy and data", "Export, delete, permissions", Icons.Shield) { m.go(Route.Privacy) }
        Rule()
        if (acc != null) Line("Sign out", icon = Icons.Close) {
            m.launch {
                m.cloud.signOut()
                m.stack.clear()
                m.stack += if (m.state.value.profile == null) Route.Welcome else Route.Main
            }
        }
        Gap(20)
        P(
            "FitX ${BuildConfig.VERSION_NAME}. FitX gives general fitness guidance, not medical advice.",
            Ink.Dim,
            MaterialTheme.typography.bodySmall
        )
        Gap(80)
    }
}

@Composable fun VoiceScreen(m: Model, s: State) {
    val x = s.settings
    val missing by m.speaker.missing.collectAsState()
    val talking by m.speaker.talking.collectAsState()
    val c = LocalContext.current
    val coach = remember(x.lang) { com.kopanathi.fitx.core.Coach(x.lang, s.profile?.name ?: "") }

    fun test() {
        m.speaker.say(coach.line(Say.ELBOWS_IN))
    }
    LaunchedEffect(x.lang, x.femaleVoice, x.style) { m.speaker.setup(x) }
    Column(
        Modifier.fillMaxSize().background(
            Ink.Night
        ).statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState())
    ) {
        Top("Coach voice", {
            m.speaker.hush()
            m.back()
        }) { Wave(talking) }
        Column(Modifier.padding(16.dp)) {
            P("Language")
            Gap(8)
            Flow { Lang.values().forEach { l -> Pick(l.label, x.lang == l) { m.settings { it.copy(lang = l) } } } }
            missing?.let {
                Gap(8)
                P(
                    "Your phone has no ${it.label} voice yet. Messages show in ${it.label}, and you can add the voice for free.",
                    Ink.Ember,
                    MaterialTheme.typography.bodySmall
                )
                Gap(6)
                Quiet("Add the voice") {
                    runCatching {
                        c.startActivity(Intent(android.speech.tts.TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA))
                    }.onFailure { m.notice = "Open your phone's settings and search for text-to-speech." }
                }
            }
            Gap(18)
            P("Voice")
            Gap(8)
            Flow {
                Pick("Female", x.femaleVoice) { m.settings { it.copy(femaleVoice = true) } }
                Pick("Male", !x.femaleVoice) { m.settings { it.copy(femaleVoice = false) } }
            }
            Gap(18)
            P("Style")
            Gap(8)
            Flow { Style.values().forEach { v -> Pick(v.label, x.style == v) { m.settings { it.copy(style = v) } } } }
            Gap(18)
            var rate by remember { mutableStateOf(x.rate.toFloat()) }
            Dial("Speed", rate, .7f..1.4f, "${(rate * 100).roundToInt()}%", onDone = {
                m.settings { it.copy(rate = rate.toDouble()) }
            }) { rate = it }
            var vol by remember { mutableStateOf(x.volume.toFloat()) }
            Dial("Volume", vol, .2f..1f, "${(vol * 100).roundToInt()}%", onDone = {
                m.settings { it.copy(volume = vol.toDouble()) }
            }) { vol = it }
            Quiet("Try the voice", Modifier.fillMaxWidth(), Icons.Voice) {
                m.speaker.setup(m.state.value.settings)
                test()
            }
            Gap(10)
            Toggle("Silent mode", "Every message still shows on the screen", x.silent) { v ->
                m.settings { it.copy(silent = v) }
            }
            Toggle("Count reps aloud", null, x.countAloud) { v -> m.settings { it.copy(countAloud = v) } }
        }
    }
}

@Composable fun Privacy(m: Model, s: State) {
    val c = LocalContext.current
    val acc by m.cloud.account.collectAsState()
    var ask by remember { mutableStateOf(false) }
    var pass by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().background(
            Ink.Night
        ).statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState())
    ) {
        Top("Privacy and data", { m.back() })
        Column(Modifier.padding(16.dp)) {
            H("Your camera", MaterialTheme.typography.titleMedium)
            P(
                "Pictures are read on this phone to find your joints, then thrown away. They are never saved or sent. Google's body tracker may send technical numbers, such as speed and errors, but no pictures."
            )
            Gap(14)
            H("Your data", MaterialTheme.typography.titleMedium)
            P(
                if (acc ==
                    null
                ) "Everything is on this phone only." else "Your profile, workouts and measurements are on this phone and in your private FitX account."
            )
            Gap(14)
            Line("Read the privacy policy", "What FitX keeps, where and why", Icons.Shield) { m.go(Route.Policy) }
            Rule()
            Line("Export my data", "A file with everything FitX knows about you", Icons.Right) {
                m.launch {
                    val f = File(c.cacheDir, "exports").apply { mkdirs() }.resolve("fitx-data.json")
                    f.writeText(m.store.export())
                    val uri = FileProvider.getUriForFile(c, c.packageName + ".files", f)
                    c.startActivity(
                        Intent.createChooser(
                            Intent(
                                Intent.ACTION_SEND
                            ).setType(
                                "application/json"
                            ).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                            "Save or share"
                        )
                    )
                }
            }
            Rule()
            Line("App permissions", "Camera and notifications", Icons.Camera) {
                c.startActivity(
                    Intent(
                        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.fromParts("package", c.packageName, null)
                    )
                )
            }
            Rule()
            Line(
                if (acc == null) "Delete everything" else "Delete my account and data",
                "This cannot be undone",
                Icons.Close,
                Ink.Rose
            ) {
                ask = true
            }
        }
    }
    if (ask) Sheet({ if (!busy) ask = false }) {
        H(if (acc == null) "Delete everything?" else "Delete your account?", MaterialTheme.typography.titleLarge)
        Gap(6)
        P("Your plan, ${s.sessions.size} workouts, streak and character will be gone for good.")
        if (acc != null && !acc!!.google) {
            Gap(12)
            Field(pass, "Your password", secret = true, error = error) { pass = it }
        } else if (error != null) P(error!!, Ink.Rose)
        Gap(16)
        Go(
            if (busy) "Deleting" else "Delete for good",
            Modifier.fillMaxWidth(),
            color = Ink.Rose,
            enabled = !busy && (acc == null || acc!!.google || pass.length >= 6)
        ) {
            busy = true
            error = null
            m.launch {
                try {
                    if (acc == null) m.store.wipe(com.kopanathi.fitx.data.Store.LOCAL) else m.cloud.deleteAccount(
                        c,
                        pass.ifBlank {
                            null
                        }
                    )
                    ask = false
                    m.stack.clear()
                    m.stack += Route.Welcome
                } catch (
                    e: CloudError
                ) {
                    error = e.message
                } finally {
                    busy = false
                }
            }
        }
        Gap(8)
        Quiet("Keep my data", Modifier.fillMaxWidth()) { ask = false }
    }
}

@Composable fun Policy(m: Model) {
    val c = LocalContext.current
    val parts =
        remember {
            c.assets.open("privacy_policy.md").bufferedReader().readText().replace(
                "{name}",
                BuildConfig.CONTACT_NAME.ifBlank {
                    "the FitX developer"
                }
            ).replace(
                "{email}",
                BuildConfig.CONTACT_EMAIL.ifBlank {
                    "the contact address on our Google Play page"
                }
            ).split("\n\n").map { it.trim() }.filter { it.isNotBlank() }
        }
    Column(Modifier.fillMaxSize().background(Ink.Night).statusBarsPadding().navigationBarsPadding()) {
        Top("Privacy policy", { m.back() })
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
            parts.forEach { p ->
                if (p.startsWith("# ")) {
                    Gap(10)
                    H(p.substringBefore('\n').drop(2), MaterialTheme.typography.titleLarge)
                    Gap(4)
                    p.substringAfter('\n', "").takeIf { it.isNotBlank() }?.let { P(it, Ink.Ice) }
                } else P(p, Ink.Ice)
                Gap(10)
            }
        }
    }
}

// ------------------------------------------------------------------ studio
private val skins = listOf("#f1c9a5", "#e0ac7e", "#c98e62", "#b98056", "#9c6440", "#7c4a2d", "#5a3420", "#3f2417")
private val hairs = listOf("#17110d", "#2c1a10", "#4a2c17", "#7a4a26", "#b07a3f", "#8d8d8d", "#d9d9d9", "#7a1f1f")
private val cloths = listOf("#141a26", "#0d1119", "#e9edf2", "#7a1f2b", "#123c69", "#1f5a43", "#4b2a72", "#c65a1e")
private val trims = listOf("#b4f656", "#35f2ff", "#ff8a4c", "#ff4fd8", "#ffd257", "#ffffff")
private val eyes = listOf("#4a2f1c", "#2a1a10", "#6b4a24", "#4d6b3a", "#3d6a8c")
private val gyms =
    linkedMapOf(
        "lab" to "AI lab",
        "luxury" to "Luxury",
        "neon" to "Neon",
        "rooftop" to "Rooftop sunset",
        "classic" to "Bodybuilding",
        "home" to "Home",
        "nature" to "Outdoor",
        "bright" to "Bright studio"
    )

@Composable private fun Colours(label: String, list: List<String>, now: String, set: (String) -> Unit) {
    P(label)
    Gap(6)
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
        list.forEachIndexed { i, h ->
            val on = h.equals(now, true)
            Box(
                Modifier.size(
                    44.dp
                ).background(
                    Color(android.graphics.Color.parseColor(h)),
                    CutSmall
                ).border(
                    if (on) 3.dp else 1.dp,
                    if (on) Ink.Lime else Ink.Line,
                    CutSmall
                ).clickable(role = Role.RadioButton) {
                    set(h)
                }.semantics {
                    contentDescription = "$label ${i + 1}"
                    selected = on
                }
            )
        }
    }
    Gap(14)
}

@Composable private fun Options(label: String, map: Map<String, String>, now: String, set: (String) -> Unit) {
    P(label)
    Gap(6)
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        map.forEach { (k, v) -> Pick(v, now == k) { set(k) } }
    }
    Gap(14)
}

/** Every change shows on the 3D body at once, and is kept only after Save. */
@Composable fun Studio(m: Model, s: State) {
    val p = s.profile ?: return
    val female = p.sex == com.kopanathi.fitx.core.Sex.FEMALE
    var l by remember { mutableStateOf(s.look) }
    var g by remember { mutableStateOf(s.settings) }
    var page by rememberSaveable { mutableStateOf("Face") }
    val changed = l != s.look || g != s.settings
    var leaving by remember { mutableStateOf(false) }

    fun out() {
        if (changed) leaving = true else m.back()
    }
    androidx.activity.compose.BackHandler { out() }
    Column(Modifier.fillMaxSize().background(Ink.Night).statusBarsPadding()) {
        Top("My Studio", { out() }) {
            Go("Save", enabled = changed) {
                m.launch {
                    m.store.look(l)
                    m.store.settings { x ->
                        x.copy(gym = g.gym, light = g.light, accent = g.accent, trainer = g.trainer)
                    }
                    m.notice = "Saved"
                }
            }
        }
        TrainerView(m.trainer, Modifier.fillMaxWidth().weight(1f), listOf(g.gym, g.light, g.accent)) {
            run(
                m.gym(g),
                listOf("mode", "studio"),
                listOf("highlight", emptyList<String>()),
                listOf("progress", .6),
                listOf("play", "ready", emptyMap<String, Any>())
            )
        }
        LaunchedEffect(l, g.trainer, page) {
            m.trainer.run(
                if (g.trainer == "me" || page != "Gym") listOf("look", m.body(s, l)) else listOf("trainer", g.trainer),
                listOf("view", if (page == "Face") "face" else "front")
            )
        }
        Row(
            Modifier.fillMaxWidth().background(Ink.Deep).padding(12.dp).horizontalScroll(rememberScrollState()),
            Arrangement.spacedBy(8.dp)
        ) {
            listOf("Face", "Body", "Clothes", "Gym").forEach { x -> Pick(x, page == x, color = Ink.Cyan) { page = x } }
        }
        Column(
            Modifier.fillMaxWidth().weight(
                .9f
            ).background(Ink.Deep).verticalScroll(remember(page) { ScrollState(0) }).padding(16.dp).navigationBarsPadding()
        ) {
            when (page) {
                "Face" -> {
                    Colours("Skin tone", skins, l.skin) { l = l.copy(skin = it) }
                    Options(
                        "Hair",
                        if (female) mapOf(
                            "ponytail" to "Ponytail",
                            "bun" to "Bun",
                            "bob" to "Straight",
                            "curly" to "Curly",
                            "buzz" to "Very short"
                        ) else mapOf(
                            "textured" to "Textured",
                            "fade" to "Fade",
                            "curly" to "Curly",
                            "buzz" to "Buzz cut",
                            "bald" to "Bald",
                            "bun" to "Bun"
                        ),
                        l.hair
                    ) {
                        l = l.copy(hair = it)
                    }
                    Colours("Hair colour", hairs, l.hairColor) { l = l.copy(hairColor = it) }
                    if (!female) Options(
                        "Beard",
                        mapOf("none" to "None", "stubble" to "Stubble", "short" to "Short", "full" to "Full"),
                        l.beard
                    ) {
                        l = l.copy(beard = it)
                    }
                    Options(
                        "Face shape",
                        mapOf(
                            "oval" to "Oval",
                            "round" to "Round",
                            "square" to "Square",
                            "rectangular" to "Long",
                            "diamond" to "Diamond",
                            "triangular" to "Wide jaw"
                        ),
                        l.head
                    ) {
                        l = l.copy(head = it)
                    }
                    Dial("Face features", l.face.toFloat(), 0f..1f, "") { l = l.copy(face = it.toDouble()) }
                    Adjust("Nose width", "nose-width", l) { l = it }
                    Adjust("Lips", "lips-size", l) { l = it }
                    Adjust("Chin", "chin-width", l) { l = it }
                    Colours("Eyes", eyes, l.eye) { l = l.copy(eye = it) }
                }
                "Body" -> {
                    P(
                        "Height, weight and muscle come from your real measurements, so your character stays honest. Fine-tune the shape here."
                    )
                    Gap(10)
                    listOf(
                        "Shoulders" to "shoulders", "Chest" to "chest", "Arms" to "arms", "Waist" to "waist",
                        "Hips" to "hips", "Thighs" to "thighs", "Calves" to "calves", "Leg length" to "upperleg",
                        "Neck" to "neck"
                    ).forEach { (n, k) ->
                        Adjust(n, k, l) { l = it }
                    }
                    Quiet("Reset shape", Modifier.fillMaxWidth()) {
                        l = l.copy(
                            sliders = l.sliders.filterKeys {
                                it in setOf("nose-width", "lips-size", "chin-width")
                            }
                        )
                    }
                }
                "Clothes" -> {
                    Options(
                        "Top",
                        if (female) mapOf(
                            "tank" to "Tank",
                            "tshirt" to "T-shirt",
                            "crop" to "Sports top",
                            "long" to "Long sleeve"
                        ) else mapOf("tshirt" to "T-shirt", "tank" to "Tank", "long" to "Long sleeve"),
                        l.top
                    ) {
                        l = l.copy(top = it)
                    }
                    Colours("Top colour", cloths, l.topColor) { l = l.copy(topColor = it) }
                    Options(
                        "Bottom",
                        mapOf("shorts" to "Shorts", "leggings" to if (female) "Leggings" else "Tights"),
                        l.bottom
                    ) {
                        l = l.copy(bottom = it)
                    }
                    Colours("Bottom colour", cloths, l.bottomColor) { l = l.copy(bottomColor = it) }
                    Colours("Trim and soles", trims, l.trim) { l = l.copy(trim = it) }
                    Colours("Shoes", listOf("#e9edf2", "#141a26", "#7a1f2b", "#123c69", "#c65a1e", "#b4f656"), l.shoe) {
                        l = l.copy(shoe = it)
                    }
                }
                else -> {
                    Options("Gym", gyms, g.gym) { g = g.copy(gym = it) }
                    Colours("Light colour", trims, g.accent) { g = g.copy(accent = it) }
                    if (g.accent.isNotBlank()) {
                        Quiet("Use the gym's own colour") { g = g.copy(accent = "") }
                        Gap(14)
                    }
                    Dial("Brightness", g.light.toFloat(), .6f..1.4f, "${(g.light * 100).roundToInt()}%") {
                        g = g.copy(light = (it * 20).roundToInt() / 20.0)
                    }
                    Options(
                        "Who trains with you",
                        mapOf("me" to "My look-alike", "arjun" to "Arjun", "maya" to "Maya"),
                        g.trainer
                    ) {
                        g = g.copy(trainer = it)
                    }
                }
            }
        }
    }
    if (leaving) Sheet({ leaving = false }) {
        H("Save your changes?", MaterialTheme.typography.titleLarge)
        Gap(16)
        Go("Save", Modifier.fillMaxWidth()) {
            leaving = false
            m.launch {
                m.store.look(l)
                m.store.settings { x -> x.copy(gym = g.gym, light = g.light, accent = g.accent, trainer = g.trainer) }
            }
            m.back()
        }
        Gap(8)
        Quiet("Discard", Modifier.fillMaxWidth()) {
            leaving = false
            m.back()
        }
    }
}

@Composable private fun Adjust(label: String, key: String, l: Look, set: (Look) -> Unit) {
    val v = (l.sliders[key] ?: 0.0).toFloat()
    Dial(
        label,
        v,
        -1f..1f,
        if (kotlin.math.abs(v) < .05f) "natural" else "${if (v > 0) "+" else ""}${(v * 100).roundToInt()}"
    ) { x ->
        val r = (x * 20).roundToInt() / 20.0
        set(l.copy(sliders = if (r == 0.0) l.sliders - key else l.sliders + (key to r)))
    }
}
