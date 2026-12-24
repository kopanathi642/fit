package com.kopanathi.fitx.live

import android.os.SystemClock
import com.kopanathi.fitx.core.Body
import com.kopanathi.fitx.core.Coach
import com.kopanathi.fitx.core.Cue
import com.kopanathi.fitx.core.Effort
import com.kopanathi.fitx.core.Item
import com.kopanathi.fitx.core.Phase
import com.kopanathi.fitx.core.Proof
import com.kopanathi.fitx.core.Run
import com.kopanathi.fitx.core.Say
import com.kopanathi.fitx.core.Session
import com.kopanathi.fitx.core.Setup
import com.kopanathi.fitx.core.Source
import com.kopanathi.fitx.core.Trackers
import com.kopanathi.fitx.core.Watcher
import com.kopanathi.fitx.core.Workout
import com.kopanathi.fitx.data.Settings
import com.kopanathi.fitx.data.Store
import com.kopanathi.fitx.trainer.TrainerWeb
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class Tone { INFO, FIX, GOOD, WARN }

data class LiveUi(
    val run: Run? = null,
    val video: Boolean = false,
    val reps: Int = 0,
    val hold: Int = 0,
    val message: String = "",
    val tone: Tone = Tone.INFO,
    val setup: Setup = Setup.NOBODY,
    val tracking: Boolean = false,
    val seenBody: Boolean = false,
    val problem: String? = null,
    val quality: Int? = null,
    val depth: Float = 0f,
    val fixes: Map<Cue, Int> = emptyMap(),
    val weightKg: Double = 0.0,
    val finished: Session? = null
) {
    val item get() = run?.item

    /** True when the camera itself can judge this exercise. */
    val byCamera get() = run?.let {
        it.camera && it.item?.let { i -> Trackers.supported(i.id) } == true
    } == true &&
        problem == null
}

/**
 * Runs a workout: the clock, the camera's rep counter, the coach's voice and the 3D trainer.
 * Reps only ever come from the camera watcher or from the person typing them in, never from the trainer's animation.
 */
class Live(
    private val scope: CoroutineScope,
    private val store: Store,
    private val trainer: TrainerWeb,
    val speaker: Speaker
) {
    private val _ui = MutableStateFlow(LiveUi())
    val ui: StateFlow<LiveUi> = _ui.asStateFlow()
    private val _body = MutableStateFlow<Body?>(null)
    val body: StateFlow<Body?> = _body.asStateFlow()
    private var clock: Job? = null
    private var watcher: Watcher? = null
    private val coach = Coach()
    private var settings = Settings()
    private var seenFor = 0L
    private var lastSeen = 0L
    private var lostSince = 0L
    private var saidLost = false
    private var lastSetup = Setup.GOOD
    private var setupSaidAt = 0L
    private var slowUntil = 0L
    private var switched = false
    private var cameraOn = false
    private var lastRepAt = 0L

    init {
        scope.launch { speaker.talking.collect { trainer.run(listOf("talk", it)) } }
        trainer.onFresh = { show() }
    }

    /** Puts the current movement back on a trainer page that had to be loaded again. */
    private fun show() {
        val r = run ?: return
        val i = r.item
        if (i == null || r.phase == Phase.REST) trainer.run(
            listOf("play", "ready", emptyMap<String, Any>())
        ) else play(i.id, if (r.phase in setOf(Phase.WARM, Phase.COOL)) emptyList() else i.ex.primary)
    }

    fun setup(s: Settings, name: String) {
        settings = s
        coach.lang = s.lang
        coach.name = name.trim().substringBefore(' ')
        speaker.setup(s)
    }

    private val run get() = _ui.value.run

    private fun name(i: Item?) = i?.ex?.name?.lowercase() ?: ""

    // ------------------------------------------------------------ starting and stopping
    fun begin(w: Workout, camera: Boolean, video: Boolean = false, hour: Int) {
        val r = Run(w)
        _ui.value = LiveUi(run = r, video = video)
        say(coach.hello(hour), Tone.INFO)
        set(r.begin(camera && !video), greet = true)
        tick()
    }

    /** Picks up a workout where it stopped, in either training mode, with every finished set kept. */
    fun resume(r: Run, camera: Boolean, video: Boolean, jump: String? = null) {
        val b = r.resume(camera && !video, jump)
        _ui.value = LiveUi(run = b, video = video)
        set(b, force = true)
        tick()
    }

    fun toCoach(id: String?) {
        val r = run ?: return
        speaker.hush()
        resume(r, camera = true, video = false, jump = id)
    }

    fun toVideo() {
        val r = run ?: return
        speaker.hush()
        _ui.update { it.copy(video = true) }
        set(r.withoutCamera(), force = true)
    }

    /** Follows the real time, so a slow phone does not make a plank or a rest longer. */
    private fun tick() {
        clock?.cancel()
        clock = scope.launch {
            var next = SystemClock.elapsedRealtime() + 1000
            while (isActive) {
                delay((next - SystemClock.elapsedRealtime()).coerceAtLeast(0))
                onSecond()
                next += 1000
                if (SystemClock.elapsedRealtime() - next > 4000) next = SystemClock.elapsedRealtime() + 1000
            }
        }
    }

    /** Today's workout can be continued later. An extra workout, or one that is done, goes straight into the history. */
    fun leave() {
        clock?.cancel()
        speaker.hush()
        watcher = null
        _body.value = null
        val r = run
        val saved = _ui.value.finished != null
        _ui.value = LiveUi()
        if (r == null) return
        scope.launch {
            if (r.phase != Phase.DONE && !saved && r.sets.isNotEmpty() && (r.complete || !r.workout.assigned)) keep(r)
            store.run(
                if (r.phase == Phase.DONE ||
                    r.complete ||
                    !r.workout.assigned ||
                    (r.sets.isEmpty() && r.active < 20)
                ) null else r.copy(
                    paused = true
                )
            )
        }
    }

    private suspend fun keep(r: Run): Session {
        val now = System.currentTimeMillis()
        val s = r.session(null, emptySet(), now, "extra-$now")
        store.finish(s)
        return s
    }

    fun background() {
        val r = run ?: return
        if (!r.paused && r.phase !in setOf(Phase.READY, Phase.DONE)) pause(true)
        speaker.hush()
    }

    fun pause(p: Boolean) {
        val r = run ?: return
        if (r.paused == p) return
        speaker.hush()
        _ui.update { it.copy(run = r.pause(p)) }
        trainer.run(listOf(if (p) "pause" else "resume"))
        if (p) {
            say(coach.line(Say.PAUSED), Tone.INFO)
            scope.launch { store.run(r.pause(true)) }
        } else say(coach.line(Say.RESUMED), Tone.INFO)
    }

    // ------------------------------------------------------------ one second at a time
    private fun onSecond() {
        val r = run ?: return
        if (r.paused) return
        val now = System.currentTimeMillis()
        val i = r.item
        if (slowUntil in 1 until now) {
            slowUntil = 0
            trainer.run(listOf("speed", 1.0))
        }
        if (r.phase == Phase.WORK && i != null) {
            val e = i.ex
            val byCam = _ui.value.byCamera
            if (e.timed && !byCam) {
                val t = r.clock + 1
                _ui.update { it.copy(hold = t) }
                trainer.run(listOf("progress", t.toFloat() / i.target))
                half(e.switchHalf, t, i.target)
                if (t >= i.target) {
                    set(r.copy(clock = t).finishSet(i.target, Source.TIMER))
                    return
                }
            }
            if (byCam && now - lastSeen > 4000 && !saidLost && r.clock > 5) {
                saidLost = true
                say(coach.line(Say.LOST), Tone.WARN)
            }
        }
        if (r.phase == Phase.REST && r.clock == 11) {
            say(coach.line(Say.REST_END), Tone.INFO)
            i?.let {
                trainer.run(
                    listOf("play", it.id, emptyMap<String, Any>()),
                    listOf("highlight", it.ex.primary, "#35f2ff")
                )
            }
        }
        if (r.phase in setOf(Phase.WARM, Phase.COOL) && i != null && i.ex.switchHalf && r.clock == i.target / 2) {
            say(coach.line(Say.SWITCH), Tone.INFO)
            trainer.run(listOf("play", i.id, mapOf("side" to "R")))
        }
        set(r.tick())
    }

    private fun half(switch: Boolean, t: Int, target: Int) {
        if (t == target / 2 && target >= 16) {
            if (switch) {
                switched = true
                say(coach.line(Say.SWITCH), Tone.INFO)
                run?.item?.let { trainer.run(listOf("play", it.id, mapOf("side" to "R"))) }
            } else say(coach.line(Say.HALF), Tone.INFO)
        }
    }

    /** Applies a new state and reacts when the workout moved on. */
    private fun set(n: Run, force: Boolean = false, greet: Boolean = false) {
        val o = run
        _ui.update { it.copy(run = n) }
        val moved =
            force ||
                greet ||
                o == null ||
                o.phase != n.phase ||
                o.at != n.at ||
                o.set != n.set ||
                o.item?.id != n.item?.id
        if (!moved) return
        if (!greet) speaker.hush()
        slowUntil = 0
        switched = false
        saidLost = false
        lastSeen = System.currentTimeMillis()
        val i = n.item
        val id = i?.id ?: "idle"
        if (n.phase == Phase.WORK || n.phase == Phase.PRACTICE) {
            watcher = if (Trackers.supported(id)) Watcher(id) else null
            _ui.update {
                it.copy(
                    reps = 0,
                    hold = 0,
                    quality = null,
                    depth = 0f,
                    weightKg = i?.weightKg?.takeIf { k ->
                        k > 0
                    } ?: it.weightKg.takeIf { _ -> i?.ex?.loaded == true } ?: 0.0
                )
            }
        } else watcher = null
        val hl = if (i != null &&
            n.phase in setOf(
                Phase.DEMO,
                Phase.PRACTICE,
                Phase.WORK
            )
        ) i.ex.primary else emptyList()
        when (n.phase) {
            Phase.CAMERA -> {
                trainer.run(
                    listOf("highlight", emptyList<String>()),
                    listOf("play", "explain", emptyMap<String, Any>()),
                    listOf("view", "front")
                )
                seenFor = 0
            }
            Phase.WARM -> {
                play(id, hl)
                say(coach.line(if (o?.phase == Phase.WARM) Say.THEN else Say.WARM, name(i)), Tone.INFO, now = !greet)
            }
            Phase.DEMO -> {
                play(id, hl)
                say(
                    coach.line(
                        Say.DEMO,
                        name(i)
                    ) + if (settings.lang == com.kopanathi.fitx.core.Lang.EN) " " + i!!.ex.steps.first() else "",
                    Tone.INFO
                )
            }
            Phase.PRACTICE -> {
                play(id, hl, .7)
                say(coach.line(Say.PRACTICE), Tone.INFO)
            }
            Phase.WORK -> {
                play(id, hl)
                trainer.run(listOf("progress", 0))
                val manual = !_ui.value.byCamera && i!!.ex.timed.not()
                say(
                    if (i!!.ex.timed) coach.line(
                        Say.HOLD,
                        t = i.target
                    ) else coach.line(
                        Say.SET,
                        n = n.set,
                        t = i.target
                    ) + if (manual) " " + coach.line(Say.MANUAL) else "",
                    Tone.INFO
                )
            }
            Phase.REST -> {
                trainer.run(
                    listOf("highlight", emptyList<String>()),
                    listOf("play", "ready", emptyMap<String, Any>()),
                    listOf("view", "front"),
                    listOf("progress", n.done.toFloat() / n.total)
                )
                val newMove = n.set == 1 || o?.item?.id != id
                say(coach.line(Say.SET_DONE) + if (newMove) " " + coach.line(Say.NEXT, name(i)) else "", Tone.GOOD)
            }
            Phase.COOL -> {
                play(id, hl)
                say(coach.line(if (o?.phase == Phase.COOL) Say.THEN else Say.COOL, name(i)), Tone.INFO)
            }
            Phase.DONE -> {
                clock?.cancel()
                trainer.run(
                    listOf("highlight", emptyList<String>()),
                    listOf("play", "celebrate", emptyMap<String, Any>()),
                    listOf("view", "front"),
                    listOf("progress", 1)
                )
                say(coach.line(Say.FINISH), Tone.GOOD)
            }
            Phase.READY -> Unit
        }
        if (n.phase != Phase.DONE) scope.launch {
            store.run(n)
            if (n.phase == Phase.COOL && o?.phase != Phase.COOL && n.workout.assigned && n.complete) keep(n)
        }
    }

    private fun play(id: String, hl: List<String>, speed: Double = 1.0) = trainer.run(
        listOf("speed", speed),
        listOf("play", id, mapOf("speed" to speed)),
        listOf("highlight", hl, "#35f2ff")
    )

    private fun say(text: String, tone: Tone, now: Boolean = true) {
        _ui.update { it.copy(message = text, tone = tone) }
        speaker.say(text, now)
    }

    // ------------------------------------------------------------ what the camera sees
    fun cameraProblem(p: String?) {
        _ui.update { it.copy(problem = p) }
        if (p != null && run?.phase == Phase.CAMERA) set(run!!.withoutCamera()) else if (p != null) run?.let {
            _ui.update { u -> u.copy(run = it.withoutCamera()) }
        }
    }

    fun onBody(b: Body?, ms: Long) {
        scope.launch { see(b, ms) }
    }

    private fun see(b: Body?, ms: Long) {
        _body.value = b
        val r = run ?: return
        if (r.paused || !r.camera) return
        val now = System.currentTimeMillis()
        when (r.phase) {
            Phase.CAMERA -> {
                val all = b != null && listOf(11, 12, 23, 24, 25, 26, 27, 28).all { b.ok(it, .5f) }
                val tall = b?.let { x ->
                    x.p.filter { it.seen > .5f }.map { it.y }.let { if (it.size < 6) 0f else it.max() - it.min() }
                } ?: 0f
                val setup = if (b ==
                    null
                ) Setup.NOBODY else if (!all) Setup.STEP_BACK else if (tall <
                    .35f
                ) Setup.COME_CLOSER else Setup.GOOD
                if (setup == Setup.GOOD) {
                    if (seenFor == 0L) seenFor = ms
                } else seenFor = 0L
                _ui.update { it.copy(setup = setup, seenBody = all, tracking = setup == Setup.GOOD) }
                if (setup == Setup.GOOD && ms - seenFor > 1500) {
                    say(coach.line(Say.SEEN), Tone.GOOD)
                    set(r.cameraReady(), greet = true)
                } else guide(setup, now)
            }
            Phase.PRACTICE -> {
                val w = watcher ?: return
                val v = w.see(b, ms)
                _ui.update {
                    it.copy(setup = v.setup, tracking = v.tracking, seenBody = b != null, depth = v.depth.toFloat())
                }
                if (v.tracking) lastSeen = now else guide(v.setup, now)
                v.cue?.let { correct(it) }
                if (v.newRep) {
                    val n = r.startSet()
                    set(n)
                    say(coach.line(Say.PRACTICE_OK), Tone.GOOD)
                }
            }
            Phase.WORK -> work(r, b, ms, now)
            else -> _ui.update { it.copy(seenBody = b != null, tracking = false) }
        }
    }

    private fun work(r: Run, b: Body?, ms: Long, now: Long) {
        val w = watcher ?: return
        val i = r.item ?: return
        val v = w.see(b, ms)
        if (v.tracking) {
            lastSeen = now
            saidLost = false
        } else if (now - lastSeen > 1500) guide(v.setup, now)
        val secs = (v.holdMs / 1000).toInt()
        val before = _ui.value
        _ui.update {
            it.copy(
                setup = v.setup,
                tracking = v.tracking,
                seenBody = b != null,
                reps = v.reps,
                hold = if (i.ex.timed) secs else it.hold,
                quality = v.quality,
                depth = v.depth.toFloat()
            )
        }
        if (i.ex.timed) {
            if (secs != before.hold) {
                trainer.run(listOf("progress", secs.toFloat() / i.target))
                half(false, secs, i.target)
                if (secs >= i.target) {
                    set(r.finishSet(i.target, Source.CAMERA, v.quality))
                    return
                }
            }
        } else if (v.newRep) {
            lastRepAt = now
            trainer.run(listOf("progress", v.reps.toFloat() / i.target))
            if (v.reps >= i.target) {
                set(r.finishSet(v.reps, Source.CAMERA, v.quality, _ui.value.weightKg))
                return
            }
            val left = i.target - v.reps
            if (i.ex.switchHalf && !switched && v.reps >= i.target / 2) {
                switched = true
                say(coach.line(Say.SWITCH), Tone.INFO)
                trainer.run(listOf("play", i.id, mapOf("side" to "R")))
            } else if (v.cue == null && v.fixed == null) {
                if (left == 3 && i.target > 6) say(
                    coach.line(Say.THREE),
                    Tone.GOOD
                ) else if (left == 1 && i.target > 4) say(
                    coach.line(Say.LAST),
                    Tone.GOOD
                ) else if (settings.countAloud && !speaker.talking.value) speaker.say(v.reps.toString())
            }
        }
        v.fixed?.let { say(coach.line(Say.FIXED), Tone.GOOD) }
        v.cue?.let { correct(it) }
    }

    /** Shows and says one correction, and lets the trainer slow down with the right body part marked. */
    private fun correct(c: Cue) {
        _ui.update { it.copy(fixes = it.fixes + (c to (it.fixes[c] ?: 0) + 1)) }
        say(coach.line(Say.of(c)), Tone.FIX)
        trainer.run(listOf("focus", c.region, 4), listOf("speed", .55))
        slowUntil = System.currentTimeMillis() + 4500
    }

    private fun guide(s: Setup, now: Long) {
        if (s == Setup.GOOD) return
        if (s != lastSetup && now - setupSaidAt > 2500 || now - setupSaidAt > 9000) {
            lastSetup = s
            setupSaidAt = now
            say(coach.line(Say.of(s)), Tone.WARN)
        }
    }

    // ------------------------------------------------------------ buttons
    fun next() {
        run?.let { set(it.next()) }
    }

    fun moreRest() {
        run?.let { _ui.update { u -> u.copy(run = it.moreRest()) } }
    }

    fun skipExercise() {
        run?.let { set(it.skipExercise()) }
    }

    fun weight(kg: Double) {
        _ui.update { it.copy(weightKg = kg.coerceIn(0.0, 200.0)) }
    }

    fun withoutCamera() {
        run?.let { set(it.withoutCamera(), force = true) }
    }

    fun useCamera() {
        _ui.update { it.copy(problem = null, video = false) }
        run?.let { set(it.withCamera(), force = true) }
    }

    /** Saves a set typed in by hand. Returns a reason when it cannot be right. */
    fun manual(reps: Int): String? {
        val r = run ?: return null
        val i = r.item ?: return null
        if (r.phase != Phase.WORK) return null
        Proof.manualProblem(i.ex, reps, r.clock)?.let { return it }
        set(r.finishSet(reps, Source.MANUAL, null, _ui.value.weightKg))
        return null
    }

    /** Ends a camera set early with the reps that were really counted. */
    fun endSet() {
        val r = run ?: return
        val u = _ui.value
        val i = r.item ?: return
        if (r.phase != Phase.WORK) return
        val n = if (i.ex.timed) u.hold else u.reps
        if (n > 0) set(
            r.finishSet(n, if (u.byCamera) Source.CAMERA else Source.TIMER, u.quality, u.weightKg)
        ) else set(r.skipExercise())
    }

    fun swap(to: Item) {
        val r = run ?: return
        val from = r.item?.id ?: return
        set(r.swap(from, to), force = true)
    }

    fun finishNow() {
        val r = run ?: return
        set(r.copy(phase = Phase.DONE, clock = 0))
    }

    suspend fun save(effort: Effort?, pain: Set<String>): Session? {
        val r = run ?: return null
        if (r.sets.isEmpty()) {
            store.run(null)
            return null
        }
        _ui.value.finished?.let { return it }
        val s = keep(r)
        if (effort != null || pain.isNotEmpty()) store.rate(s.id) { it.copy(effort = effort, pain = pain) }
        store.run(null)
        _ui.update { it.copy(finished = s) }
        return s
    }
}
