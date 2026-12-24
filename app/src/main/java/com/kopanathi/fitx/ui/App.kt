package com.kopanathi.fitx.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kopanathi.fitx.core.Area
import com.kopanathi.fitx.core.Energy
import com.kopanathi.fitx.core.Planner
import com.kopanathi.fitx.data.State
import kotlinx.coroutines.delay

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun App(m: Model) {
    val s by m.state.collectAsState()
    val route = m.stack.lastOrNull()
    Box(Modifier.fillMaxSize().background(Ink.Night).semantics { testTagsAsResourceId = true }) {
        if (!s.ready || route == null) Loading() else {
            BackHandler(m.stack.size > 1 || m.tab != Tab.HOME) { if (!m.back()) m.tab = Tab.HOME }
            when (route) {
                Route.Welcome -> Welcome(m)
                Route.SignIn -> SignIn(m)
                is Route.Setup -> Setup(m, route.edit)
                Route.Main -> Main(m, s)
                is Route.Detail -> Detail(m, s, route.id)
                Route.Muscles -> Muscles(m)
                Route.TodayPlan -> TodayPlan(m, s)
                is Route.LiveScreen -> LiveScreen(m, s)
                Route.Studio -> Studio(m, s)
                Route.VoiceSettings -> VoiceScreen(m, s)
                Route.Privacy -> Privacy(m, s)
                Route.Policy -> Policy(m)
                Route.History -> NowAndGoal(m, s)
            }
        }
        if (m.coachOpen && s.profile != null) CoachSheet(m, s)
        val note = m.notice
        LaunchedEffect(note) {
            if (note != null) {
                delay(4200)
                m.notice = null
            }
        }
        AnimatedVisibility(
            note != null,
            Modifier.align(
                Alignment.BottomCenter
            ).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 84.dp),
            fadeIn(),
            fadeOut()
        ) {
            Glass(color = Ink.Raise, line = Ink.Lime.copy(alpha = .5f), pad = 14.dp, onClick = {
                m.notice = null
            }) { P(note ?: "", Ink.Ice) }
        }
    }
}

@Composable private fun Main(m: Model, s: State) = Column(Modifier.fillMaxSize()) {
    Box(Modifier.weight(1f)) {
        when (m.tab) {
            Tab.HOME -> Home(m, s)
            Tab.TRAIN -> Train(m, s)
            Tab.PROGRESS -> Progress(m, s)
            Tab.PROFILE -> Me(m, s)
        }
        if (m.tab != Tab.HOME) Tap(
            Icons.Spark,
            "Ask the AI coach",
            Modifier.align(Alignment.BottomEnd).padding(16.dp).size(56.dp),
            Ink.Cyan,
            Ink.Raise
        ) {
            m.coachOpen = true
        }
    }
    Row(Modifier.fillMaxWidth().background(Ink.Deep).navigationBarsPadding(), Arrangement.SpaceAround) {
        Tab.values().forEach { t ->
            val on = m.tab == t
            Column(
                Modifier.weight(1f).clickable(role = Role.Tab) {
                    m.tab = t
                }.semantics {
                    selected = on
                }.testTag("tab_${t.name}").heightIn(min = 60.dp).padding(vertical = 8.dp),
                Arrangement.Center,
                Alignment.CenterHorizontally
            ) {
                Icon(t.icon, null, Modifier.size(24.dp), if (on) Ink.Lime else Ink.Dim)
                Gap(3)
                P(t.label, if (on) Ink.Lime else Ink.Dim, MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun Sheet(close: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(
            Modifier.fillMaxSize().semantics {
                testTagsAsResourceId = true
            }.clickable(
                remember {
                    MutableInteractionSource()
                },
                null,
                onClick = close
            ),
            Alignment.BottomCenter
        ) {
            Column(
                Modifier.fillMaxWidth().clickable(
                    remember {
                        MutableInteractionSource()
                    },
                    null
                ) {
                }.clip(
                    CutCornerShape(topEnd = 28.dp)
                ).background(
                    Ink.Deep
                ).imePadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
                content = content
            )
        }
    }

/** Answers come from this person's own plan and history, and most of them change something real. */
@Composable private fun CoachSheet(m: Model, s: State) {
    val p = s.profile ?: return
    val w = m.today(s)
    val chat =
        remember {
            mutableStateListOf<Pair<Boolean, String>>(false to "I know your plan, ${p.name}. What do you need?")
        }

    fun answer(q: String, a: String) {
        chat += true to q
        chat += false to a
    }
    Sheet({ m.coachOpen = false }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Spark, null, Modifier.size(24.dp), Ink.Cyan)
            Gap(10)
            H("AI coach", MaterialTheme.typography.headlineSmall)
        }
        Gap(10)
        Column(Modifier.fillMaxWidth().heightIn(max = 300.dp).verticalScroll(rememberScrollState(Int.MAX_VALUE))) {
            chat.forEach { (me, t) ->
                Box(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    if (me) Alignment.CenterEnd else Alignment.CenterStart
                ) {
                    Box(
                        Modifier.clip(
                            CutSmall
                        ).background(if (me) Ink.Lime.copy(alpha = .16f) else Ink.Raise).padding(12.dp)
                    ) {
                        P(t, Ink.Ice)
                    }
                }
            }
        }
        Gap(12)
        Flow {
            Pick("Why this workout?", false, color = Ink.Cyan) {
                answer(
                    "Why this workout?",
                    w?.why?.joinToString(" ") ?: "Today is a rest day. Your muscles grow while you rest."
                )
            }
            Pick("I'm tired today", false, color = Ink.Cyan) {
                m.change { it.copy(energy = Energy.LOW) }
                answer(
                    "I'm tired today",
                    "Then we do less. I cut the number of sets and kept the moves you know. Finishing it still keeps your streak."
                )
            }
            Pick("I only have 10 minutes", false, color = Ink.Cyan) {
                m.change { it.copy(minutes = 10) }
                answer(
                    "I only have 10 minutes",
                    "Done. Today's workout is now the 10-minute version. It counts just the same."
                )
            }
            Pick("No equipment here", false, color = Ink.Cyan) {
                m.change { it.copy(noGear = true) }
                answer("No equipment here", "No problem. Everything today now works with your own body weight.")
            }
            Pick("Keep it quiet", false, color = Ink.Cyan) {
                m.change { it.copy(quiet = true) }
                answer("Keep it quiet", "No jumping today. Your neighbours won't hear a thing.")
            }
            Area.values().filter {
                it in setOf(Area.LEGS, Area.CHEST, Area.BACK, Area.SHOULDERS)
            }.forEach { a ->
                Pick(
                    "My ${a.label.lowercase()} ${if (a.label.endsWith("s")) "are" else "is"} sore",
                    false,
                    color = Ink.Cyan
                ) {
                    m.change { it.copy(sore = it.sore + a) }
                    answer(
                        "My ${a.label.lowercase()} ${if (a.label.endsWith("s")) "are" else "is"} sore",
                        "Then ${a.label.lowercase()} can rest. I moved the work to other muscles. Light soreness is normal. Sharp pain is not, so stop if you feel that."
                    )
                }
            }
            Pick("How am I doing?", false, color = Ink.Cyan) {
                val st = m.streak(s)
                val g = com.kopanathi.fitx.core.Goals.timeline(p)
                answer(
                    "How am I doing?",
                    "You finished ${s.sessions.count { it.complete }.let { n -> if (n == 1) "1 workout" else "$n workouts" }} and your streak is ${st.current}. Your goal needs about ${g.lowWeeks} to ${g.highWeeks} weeks from here. " +
                        (
                            s.sessions.mapNotNull {
                                it.quality
                            }.takeLast(5).let {
                                if (it.isEmpty()) "Train with the camera once, and I can tell you about your form too." else "Your form score over the last workouts is ${it.average().toInt()}."
                            }
                            )
                )
            }
            Pick("What's next?", false, color = Ink.Cyan) {
                val n = Planner.next(p, m.day.plusDays(1))
                answer(
                    "What's next?",
                    "After today: ${Planner.splitFor(
                        p,
                        n
                    ).title.lowercase()} on ${n.dayOfWeek.name.lowercase().replaceFirstChar {
                        it.uppercase()
                    }}."
                )
            }
        }
        Gap(14)
        Go("See today's workout", Modifier.fillMaxWidth()) {
            m.coachOpen = false
            m.go(Route.TodayPlan)
        }
        Gap(8)
        P(
            "The coach follows fitness rules on your phone. It is not a doctor.",
            Ink.Dim,
            MaterialTheme.typography.bodySmall
        )
    }
}
