package com.kopanathi.fitx.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kopanathi.fitx.FitxApp
import com.kopanathi.fitx.core.Catalog
import com.kopanathi.fitx.core.Goals
import com.kopanathi.fitx.core.Item
import com.kopanathi.fitx.core.Planner
import com.kopanathi.fitx.core.Profile
import com.kopanathi.fitx.core.Ranks
import com.kopanathi.fitx.core.Score
import com.kopanathi.fitx.core.Sex
import com.kopanathi.fitx.core.Streak
import com.kopanathi.fitx.core.Streaks
import com.kopanathi.fitx.core.Today
import com.kopanathi.fitx.core.Weigh
import com.kopanathi.fitx.core.Workout
import com.kopanathi.fitx.data.CloudError
import com.kopanathi.fitx.data.Look
import com.kopanathi.fitx.data.Settings
import com.kopanathi.fitx.data.State
import com.kopanathi.fitx.live.Live
import com.kopanathi.fitx.live.Speaker
import com.kopanathi.fitx.notify.Reminders
import com.kopanathi.fitx.trainer.TrainerWeb
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

sealed class Route {
    data object Welcome : Route()

    data object SignIn : Route()

    data class Setup(val edit: Boolean = false) : Route()

    data object Main : Route()

    data class Detail(val id: String) : Route()

    data object Muscles : Route()

    data object TodayPlan : Route()

    data class LiveScreen(val video: Boolean) : Route()

    data object Studio : Route()

    data object VoiceSettings : Route()

    data object Privacy : Route()

    data object Policy : Route()

    data object History : Route()
}

enum class Tab(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    HOME(
        "Home",
        Icons.Home
    ),
    TRAIN("Training", Icons.Dumbbell),
    PROGRESS("Progress", Icons.Chart),
    PROFILE("Profile", Icons.Person)
}

class Model(app: Application) : AndroidViewModel(app) {
    private val fitx = app as FitxApp
    val store = fitx.store
    val cloud = fitx.cloud
    val state = store.state
    val trainer = TrainerWeb(app)
    val speaker = Speaker(app)
    val live = Live(viewModelScope, store, trainer, speaker)
    val stack = mutableStateListOf<Route>()
    var tab by mutableStateOf(Tab.HOME)
    var day: LocalDate by mutableStateOf(LocalDate.now())
        private set
    var options by mutableStateOf(Today())
        private set
    var notice by mutableStateOf<String?>(null)
    var coachOpen by mutableStateOf(false)
    var library by mutableStateOf(LibraryFilter())

    init {
        viewModelScope.launch {
            state.collectLatest { s ->
                if (!s.ready) return@collectLatest
                live.setup(s.settings, s.profile?.name ?: "")
                if (stack.isEmpty()) {
                    store.tidy(day.toString())
                    stack += if (s.profile == null) Route.Welcome else Route.Main
                }
                Reminders.plan(getApplication(), s.profile, s.settings)
            }
        }
    }

    override fun onCleared() {
        speaker.close()
    }

    fun go(r: Route) {
        if (stack.lastOrNull() != r) stack += r
    }

    fun back(): Boolean {
        if (stack.size > 1) {
            stack.removeAt(stack.lastIndex)
            return true
        }
        return false
    }

    fun home(t: Tab = Tab.HOME) {
        stack.clear()
        stack += Route.Main
        tab = t
    }

    fun refreshDay() {
        val d = LocalDate.now()
        if (d != day) {
            day = d
            options = Today()
        }
        if (state.value.ready && live.ui.value.run == null) launch { store.tidy(day.toString()) }
    }

    fun launch(f: suspend () -> Unit) = viewModelScope.launch {
        try {
            f()
        } catch (
            e: CloudError
        ) {
            if (!e.message.isNullOrBlank()) notice = e.message
        }
    }

    // ------------------------------------------------------------ today
    fun streak(s: State): Streak = Streaks.of(s.sessions, s.schedule, day, LocalTime.now().hour)

    fun score(s: State): Score = Ranks.score(s.sessions, s.schedule, day)

    fun today(s: State): Workout? {
        val p = s.profile ?: return null
        s.run?.let {
            if (it.workout.assigned && !options.extra && it.workout.date == day.toString()) return it.workout
        }
        return s.plans[if (options.extra) "$day-extra" else "$day"] ?: Planner.workout(p, day, s.sessions, options)
    }

    fun doneToday(s: State) = s.sessions.any { it.id == day.toString() && it.complete }

    /** Changes today's workout. A workout that already started keeps its finished sets, so it cannot be rebuilt. */
    fun change(f: (Today) -> Today) {
        val s = state.value
        val p = s.profile ?: return
        if (s.run?.sets?.isNotEmpty() == true &&
            s.run.workout.assigned &&
            s.run.workout.date == day.toString() &&
            !doneToday(
                s
            )
        ) {
            notice = "You already started this workout. Finish it, or swap single exercises."
            return
        }
        options = f(options)
        launch {
            store.run(null)
            store.plan(Planner.workout(p, day, s.sessions, options))
        }
    }

    fun item(id: String): Item {
        val s = state.value
        val p = s.profile ?: Profile()
        val e = Catalog.need(id)
        val g = Planner.progress(e, p, s.sessions)
        return Item(id, g.sets, g.target, e.rest, g.weightKg, g.note)
    }

    /** Doing a finished workout again is welcome, but it counts as extra. */
    fun startToday(video: Boolean, jump: String? = null) {
        val s = state.value
        val w = today(s)?.let { if (it.assigned && doneToday(s)) it.copy(assigned = false) else it } ?: return
        val r = s.run?.takeIf { it.workout.date == day.toString() && it.workout.assigned == w.assigned }
        if (r != null) live.resume(r, camera = !video, video = video, jump = jump) else {
            if (w.assigned) launch { store.plan(w) }
            val half = s.sessions.firstOrNull {
                it.id == day.toString() && !it.complete && w.assigned && it.sets.isNotEmpty()
            }
            if (half != null) live.resume(
                com.kopanathi.fitx.core.Run(w, sets = half.sets, active = half.activeSeconds),
                camera = !video,
                video = video,
                jump = jump
            ) else if (jump != null) live.resume(
                com.kopanathi.fitx.core.Run(w),
                camera = !video,
                video = video,
                jump = jump
            ) else live.begin(w, camera = !video, video = video, hour = LocalTime.now().hour)
        }
        go(Route.LiveScreen(video))
    }

    /** One exercise from the library. If it is part of today's workout, it counts there. */
    fun trainOne(id: String) {
        val s = state.value
        val w = today(s)
        if (w != null && !doneToday(s) && w.main.any { it.id == id }) {
            startToday(video = false, jump = id)
            return
        }
        val i = item(id)
        val x =
            Workout(
                day.toString(),
                i.ex.name,
                emptyList(),
                listOf(i),
                emptyList(),
                listOf("One exercise you picked yourself."),
                assigned = false
            )
        live.resume(com.kopanathi.fitx.core.Run(x), camera = true, video = false, jump = id)
        go(Route.LiveScreen(false))
    }

    // ------------------------------------------------------------ the 3D body
    fun body(
        s: State = state.value,
        look: Look = s.look,
        p: Profile = s.profile ?: Profile(),
        goal: Boolean = false
    ): Map<String, Any?> {
        val kg = if (goal) p.targetKg else s.weights.lastOrNull()?.kg ?: p.weightKg
        val m = if (goal) p.goal.muscle else Goals.muscleNow(p, s.sessions)
        return look.toMap() + mapOf(
            "sex" to if (p.sex == Sex.FEMALE) "female" else "male",
            "heightCm" to p.heightCm,
            "weightKg" to kg,
            "muscle" to m,
            "age" to p.age
        )
    }

    fun gym(s: Settings = state.value.settings): List<Any?> = listOf(
        "gym",
        s.gym,
        mapOf("light" to s.light) + if (s.accent.isNotBlank()) mapOf("accent" to s.accent) else emptyMap()
    )

    /** The character that trains with the person: their own body, or one of the FitX trainers. */
    fun who(s: State = state.value): List<Any?> =
        if (s.settings.trainer == "me") listOf("look", body(s)) else listOf("trainer", s.settings.trainer)

    fun saveProfile(p: Profile, first: Boolean) = launch {
        val s = state.value
        val today = LocalDate.now().toString()
        val q = if (first) p.copy(startedOn = today, startKg = p.weightKg, seed = (1..Int.MAX_VALUE).random()) else p
        if (first || s.profile?.sex != q.sex) store.look(if (first) Look.start(q.sex == Sex.FEMALE) else s.look)
        store.profile(q, today)
        if (first || s.profile?.weightKg != q.weightKg) store.weigh(Weigh(today, q.weightKg))
        options = Today()
        store.plan(Planner.workout(q, day, state.value.sessions))
        home()
    }

    fun weigh(kg: Double, waist: Double?) = launch {
        store.weigh(Weigh(LocalDate.now().toString(), kg, waist))
        state.value.profile?.let { store.profile(it.copy(weightKg = kg), LocalDate.now().toString()) }
    }

    fun settings(f: (Settings) -> Settings) = launch { store.settings(f) }

    fun favourite(id: String) =
        settings { it.copy(favourites = if (id in it.favourites) it.favourites - id else it.favourites + id) }
}

data class LibraryFilter(
    val text: String = "",
    val muscle: String? = null,
    val group: String = "All",
    val gear: String = "Any",
    val level: Int = 0,
    val favourites: Boolean = false
)
