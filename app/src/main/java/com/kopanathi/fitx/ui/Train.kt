package com.kopanathi.fitx.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kopanathi.fitx.core.Catalog
import com.kopanathi.fitx.core.Exercise
import com.kopanathi.fitx.core.Pattern
import com.kopanathi.fitx.core.Trackers
import com.kopanathi.fitx.data.State
import com.kopanathi.fitx.trainer.Trainer3D
import com.kopanathi.fitx.trainer.TrainerView
import kotlinx.coroutines.delay

/** Library sections. Each is a real filter over the exercises. */
val Groups: LinkedHashMap<String, (Exercise) -> Boolean> = linkedMapOf(
    "All" to { _ ->
        true
    },
    "Upper body" to { e ->
        e.primary.any {
            it in setOf("chest_upper", "chest_lower", "lats", "traps", "shoulders", "biceps", "triceps", "forearms")
        } &&
            e.pattern !in setOf(Pattern.WARM, Pattern.STRETCH)
    },
    "Legs" to { e ->
        e.primary.any {
            it in setOf("quads", "hamstrings", "glutes", "calves", "hips", "adductors", "abductors")
        } &&
            e.pattern !in setOf(Pattern.WARM, Pattern.STRETCH, Pattern.CARDIO)
    },
    "Core" to { e ->
        e.pattern in setOf(Pattern.CORE_FRONT, Pattern.CORE_ROTATE, Pattern.CORE_STABLE, Pattern.BACK_EXT)
    },
    "Cardio" to { e ->
        e.pattern == Pattern.CARDIO
    },
    "Strength" to { e ->
        e.loaded || e.level >= 2 && e.pattern !in setOf(Pattern.CARDIO, Pattern.WARM, Pattern.STRETCH)
    },
    "No equipment" to { e ->
        e.gear.all { it == com.kopanathi.fitx.core.Gear.MAT || it == com.kopanathi.fitx.core.Gear.WALL }
    },
    "Quiet" to { e ->
        !e.noisy && e.pattern !in setOf(Pattern.WARM, Pattern.STRETCH)
    },
    "Warm-up" to { e -> e.pattern == Pattern.WARM }, "Stretching" to { e -> e.pattern == Pattern.STRETCH }
)

@Composable fun Train(m: Model, s: State) {
    val f = m.library
    val list = Catalog.all.filter { e ->
        (
            f.text.isBlank() ||
                e.name.contains(f.text.trim(), true) ||
                e.muscles.any {
                    Catalog.muscleNames[it]?.contains(f.text.trim(), true) == true
                }
            ) &&
            (f.muscle == null || f.muscle in e.muscles) &&
            Groups.getValue(
                f.group
            )(e) &&
            (f.level == 0 || e.level == f.level) &&
            (!f.favourites || e.id in s.settings.favourites)
    }
        .sortedByDescending { if (f.muscle != null && f.muscle in it.primary) 1 else 0 }
    LazyColumn(
        Modifier.fillMaxSize().background(Ink.Night).statusBarsPadding().testTag("library"),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 88.dp)
    ) {
        item {
            H("Training", MaterialTheme.typography.displaySmall)
            Gap(14)
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                Glass(
                    Modifier.weight(
                        1f
                    ),
                    color = Ink.Cyan.copy(alpha = .10f),
                    line = Ink.Cyan.copy(alpha = .45f),
                    onClick = {
                        if (m.doneToday(s)) m.go(Route.TodayPlan) else m.startToday(video = false)
                    }
                ) {
                    Icon(Icons.Camera, null, Modifier.size(26.dp), Ink.Cyan)
                    Gap(24)
                    H("Live AI trainer", MaterialTheme.typography.titleLarge)
                    P("Counts reps and corrects you through the camera", style = MaterialTheme.typography.bodySmall)
                }
                Glass(
                    Modifier.weight(
                        1f
                    ),
                    color = Ink.Lime.copy(alpha = .08f),
                    line = Ink.Lime.copy(alpha = .40f),
                    onClick = {
                        if (m.doneToday(s)) m.go(Route.TodayPlan) else m.startToday(video = true)
                    }
                ) {
                    Icon(Icons.Play, null, Modifier.size(26.dp), Ink.Lime)
                    Gap(24)
                    H("Video training", MaterialTheme.typography.titleLarge)
                    P("Follow the 3D demo at your own pace, no camera", style = MaterialTheme.typography.bodySmall)
                }
            }
            Gap(22)
            H("Exercise library", MaterialTheme.typography.headlineSmall)
            Gap(10)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Field(
                    f.text,
                    "Search by name or muscle",
                    Modifier.weight(1f),
                    KeyboardOptions(imeAction = ImeAction.Search),
                    end = if (f.text.isNotEmpty()) (
                        {
                            Tap(Icons.Close, "Clear search", Modifier.size(40.dp), Ink.Fog, Color.Transparent) {
                                m.library = f.copy(text = "")
                            }
                        }
                        ) else null
                ) { m.library = f.copy(text = it) }
                Gap(8)
                Tap(
                    if (f.favourites) Icons.Heart else Icons.HeartLine,
                    if (f.favourites) "Show all" else "Show favourites",
                    color = if (f.favourites) Ink.Rose else Ink.Ice
                ) {
                    m.library = f.copy(favourites = !f.favourites)
                }
            }
            Gap(10)
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                Pick(
                    f.muscle?.let {
                        Catalog.muscleNames[it]
                    } ?: "Muscle map",
                    f.muscle != null,
                    color = Ink.Cyan
                ) {
                    if (f.muscle != null) m.library = f.copy(muscle = null) else m.go(Route.Muscles)
                }
                listOf(1 to "Easy", 2 to "Medium", 3 to "Hard").forEach { (l, n) ->
                    Pick(n, f.level == l) { m.library = f.copy(level = if (f.level == l) 0 else l) }
                }
            }
            Gap(8)
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                Groups.keys.forEach { g -> Pick(g, f.group == g) { m.library = f.copy(group = g) } }
            }
            Gap(10)
        }
        if (list.isEmpty()) item {
            Gap(20)
            P("Nothing matches these filters.")
            Gap(10)
            Quiet("Clear filters") { m.library = LibraryFilter() }
        }
        items(list, key = { it.id }) { e ->
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button) {
                    m.go(Route.Detail(e.id))
                }.testTag("exercise_${e.id}").padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    H(e.name, MaterialTheme.typography.titleMedium)
                    P(
                        e.primary.joinToString(" and ") {
                            Catalog.muscleNames[it] ?: it
                        } + ", ${e.difficulty.lowercase()}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (Trackers.supported(
                        e.id
                    )
                ) Icon(Icons.Camera, "The camera can count this", Modifier.size(18.dp), Ink.Cyan)
                if (e.id in s.settings.favourites) {
                    Gap(8)
                    Icon(Icons.Heart, "Favourite", Modifier.size(16.dp), Ink.Rose)
                }
                Gap(6)
                Icon(Icons.Right, null, Modifier.size(20.dp), Ink.Dim)
            }
            Rule()
        }
    }
}

/** The body itself is the filter: turn it, tap a muscle, see what trains it. */
@Composable fun Muscles(m: Model) {
    var picked by remember { mutableStateOf(m.library.muscle) }
    var back by remember { mutableStateOf(false) }
    val state by m.trainer.state.collectAsState()
    DisposableEffect(Unit) {
        m.trainer.onMuscle = { picked = it }
        onDispose {
            m.trainer.onMuscle = {}
            m.trainer.run(listOf("highlight", emptyList<String>()), listOf("mode", "coach"))
        }
    }
    Column(Modifier.fillMaxSize().background(Ink.Night).statusBarsPadding()) {
        Top("Muscle map", { m.back() }) { Quiet(if (back) "Front" else "Back", icon = Icons.Turn) { back = !back } }
        TrainerView(m.trainer, Modifier.fillMaxWidth().weight(1f)) {
            val b = m.body()
            run(
                m.gym(),
                listOf("mode", "map"),
                listOf(
                    "look",
                    b +
                        mapOf(
                            "muscle" to .85, "top" to "long", "bottom" to "leggings", "topColor" to "#33405a",
                            "bottomColor" to "#33405a", "trim" to "#33405a", "skin" to "#5b6a84", "hair" to "bald",
                            "beard" to "none", "shoe" to "#33405a", "shoeSole" to "#28344c"
                        )
                ),
                listOf("play", "idle", emptyMap<String, Any>()),
                listOf("view", "front"),
                listOf("progress", 0)
            )
        }
        LaunchedEffect(picked) { m.trainer.run(listOf("highlight", listOfNotNull(picked), "#35f2ff")) }
        LaunchedEffect(back) { m.trainer.run(listOf("view", if (back) "back" else "front")) }
        Column(Modifier.fillMaxWidth().background(Ink.Deep).navigationBarsPadding().padding(16.dp)) {
            val n = picked?.let { Catalog.forMuscle(it).size } ?: 0
            H(
                picked?.let {
                    Catalog.muscleNames[it]
                } ?: if (state == Trainer3D.FAILED) "Choose a muscle" else "Tap a muscle",
                MaterialTheme.typography.titleLarge
            )
            Gap(8)
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                Catalog.muscleNames.forEach { (id, name) -> Pick(name, picked == id, color = Ink.Cyan) { picked = id } }
            }
            Gap(12)
            Go(
                if (picked == null) "Pick a muscle first" else "Show $n exercises",
                Modifier.fillMaxWidth(),
                enabled = picked != null
            ) {
                m.library = LibraryFilter(muscle = picked)
                m.home(Tab.TRAIN)
            }
        }
    }
}

/** The video player: a 3D demo with captions, speed, replay and any viewing angle. It never completes a workout. */
@Composable fun Detail(m: Model, s: State, id: String) {
    val e = Catalog[id] ?: return
    var playing by remember { mutableStateOf(true) }
    var speed by remember { mutableFloatStateOf(1f) }
    var view by remember { mutableStateOf(if (e.sideView) "side" else "front") }
    var captions by remember { mutableStateOf(true) }
    var line by remember { mutableIntStateOf(0) }
    val i = remember(id, s.sessions) { m.item(id) }
    LaunchedEffect(playing, speed, id) {
        while (playing) {
            delay((3600 / speed).toLong())
            line = (line + 1) % e.steps.size
        }
    }
    Column(Modifier.fillMaxSize().background(Ink.Night)) {
        Box(Modifier.fillMaxWidth().weight(1.05f)) {
            TrainerView(m.trainer, Modifier.fillMaxSize(), id) {
                run(
                    m.gym(),
                    listOf("mode", "coach"),
                    m.who(),
                    listOf("progress", 0),
                    listOf("speed", 1),
                    listOf("play", id, mapOf("cut" to true)),
                    listOf("highlight", e.primary, "#35f2ff")
                )
            }
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(16.dp), Arrangement.SpaceBetween) {
                Tap(Icons.Back, "Back") { m.back() }
                Tap(
                    if (id in s.settings.favourites) Icons.Heart else Icons.HeartLine,
                    if (id in s.settings.favourites) "Remove from favourites" else "Add to favourites",
                    color = if (id in s.settings.favourites) Ink.Rose else Ink.Ice
                ) {
                    m.favourite(id)
                }
            }
            if (captions) Glass(Modifier.align(Alignment.BottomCenter).padding(16.dp), pad = 10.dp) {
                P(e.steps[line], Ink.Ice, align = TextAlign.Center)
            }
        }
        Row(
            Modifier.fillMaxWidth().background(
                Ink.Deep
            ).padding(horizontal = 12.dp, vertical = 8.dp).horizontalScroll(rememberScrollState()),
            Arrangement.spacedBy(8.dp),
            Alignment.CenterVertically
        ) {
            Tap(
                if (playing) Icons.Pause else Icons.Play,
                if (playing) "Pause" else "Play",
                color = Ink.Night,
                back = Ink.Lime
            ) {
                playing = !playing
                m.trainer.run(listOf(if (playing) "resume" else "pause"))
            }
            Tap(Icons.Replay, "Replay from the start") {
                playing = true
                line = 0
                m.trainer.run(listOf("restart"))
            }
            Pick(
                when (speed) {
                    .5f -> "Half speed"
                    .25f -> "Slow motion"
                    else -> "Normal speed"
                },
                speed != 1f
            ) {
                speed = when (speed) {
                    1f -> .5f
                    .5f -> .25f
                    else -> 1f
                }
                m.trainer.run(listOf("speed", speed))
            }
            Pick(
                when (view) {
                    "side" -> "Side view"
                    "back" -> "Back view"
                    else -> "Front view"
                },
                false
            ) {
                view = when (view) {
                    "front" -> "side"
                    "side" -> "back"
                    else -> "front"
                }
                m.trainer.run(listOf("view", view))
            }
            Pick("Captions", captions) { captions = !captions }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp)) {
            H(e.name, MaterialTheme.typography.headlineLarge)
            Gap(4)
            P(e.purpose)
            Gap(16)
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Stat("${i.sets}", if (i.sets == 1) "set" else "sets")
                Stat("${i.target}", if (e.timed) "seconds" else "reps")
                Stat("${e.rest}", "seconds rest")
                Stat(e.difficulty, "level")
            }
            Gap(18)
            Fact(
                "Trains",
                e.primary.joinToString {
                    Catalog.muscleNames[it] ?: it
                } + if (e.secondary.isEmpty()) "" else ". Also ${e.secondary.joinToString {
                    (Catalog.muscleNames[it] ?: it).lowercase()
                }}"
            )
            Fact("You need", if (e.gear.isEmpty()) "Nothing, just some space" else e.gear.joinToString { it.label })
            H("How to do it", MaterialTheme.typography.titleLarge)
            Gap(6)
            e.steps.forEachIndexed { n, t ->
                Row(Modifier.padding(vertical = 4.dp)) {
                    H("${n + 1}", MaterialTheme.typography.titleMedium, Ink.Lime, Modifier.size(24.dp))
                    P(t, Ink.Ice)
                }
            }
            Gap(14)
            H("Watch out for", MaterialTheme.typography.titleLarge)
            Gap(6)
            e.mistakes.forEach { P(it, modifier = Modifier.padding(vertical = 2.dp)) }
            Gap(14)
            Fact("Breathing", e.breathing)
            e.easier?.let { x ->
                Line("Easier: ${Catalog.need(x).name}", "If this is too hard right now") { m.go(Route.Detail(x)) }
            }
            e.harder?.let { x ->
                Line("Harder: ${Catalog.need(x).name}", "When this feels easy") { m.go(Route.Detail(x)) }
            }
            Gap(10)
            P(
                if (Trackers.supported(
                        id
                    )
                ) "The camera can count and check this one." else "The camera can't judge this one reliably, so you enter your reps yourself.",
                if (Trackers.supported(id)) Ink.Cyan else Ink.Fog,
                MaterialTheme.typography.bodySmall
            )
        }
        if (e.pattern !in setOf(
                Pattern.WARM,
                Pattern.STRETCH
            )
        ) Go("Train with AI Coach", Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding(), Icons.Camera) {
            val r = m.live.ui.value.run
            if (r != null && r.workout.main.any { it.id == id }) {
                m.live.toCoach(id)
                m.back()
            } else m.trainOne(id)
        }
    }
}

@Composable private fun Fact(k: String, v: String) {
    P(k, style = MaterialTheme.typography.bodySmall)
    P(v, Ink.Ice, modifier = Modifier.padding(bottom = 14.dp))
}
