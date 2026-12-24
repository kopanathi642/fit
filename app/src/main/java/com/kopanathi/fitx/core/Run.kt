package com.kopanathi.fitx.core

enum class Phase { READY, CAMERA, WARM, DEMO, PRACTICE, WORK, REST, COOL, DONE }

/**
 * One workout in progress. The video player and the live AI trainer share this state,
 * so moving between them never loses a finished set.
 */
data class Run(
    val workout: Workout,
    val phase: Phase = Phase.READY,
    val at: Int = 0,
    val set: Int = 1,
    val sets: List<SetLog> = emptyList(),
    val clock: Int = 0,
    val active: Int = 0,
    val paused: Boolean = false,
    val camera: Boolean = true,
    val skipped: Set<String> = emptySet(),
    val shown: Set<String> = emptySet(),
    /** The exercise to go to once the camera is set up. */
    val jump: String? = null
) {
    val item: Item? get() = when (phase) {
        Phase.WARM -> workout.warm.getOrNull(at)
        Phase.COOL -> workout.cool.getOrNull(at)
        Phase.DEMO, Phase.PRACTICE, Phase.WORK, Phase.REST -> workout.main.getOrNull(at)
        else -> null
    }
    val done get() = sets.size
    val total get() = workout.sets
    val complete get() = Proof.complete(workout, sets)

    fun finished(id: String, n: Int) = sets.any { it.exercise == id && it.set == n }

    /** The next set that is not finished or skipped, starting from the beginning so nothing is lost. */
    private fun nextSet(): Pair<Int, Int>? {
        workout.main.forEachIndexed { i, m ->
            if (m.id !in skipped) for (n in 1..m.sets) if (!finished(m.id, n)) return i to n
        }
        return null
    }

    private fun toWork(): Run {
        val n = nextSet() ?: return toCool()
        val id = workout.main[n.first].id
        val fresh = id !in shown
        return copy(
            phase = if (fresh) Phase.DEMO else Phase.WORK,
            at = n.first,
            set = n.second,
            clock = if (fresh) DEMO_SECONDS else 0,
            shown = shown + id
        )
    }

    private fun toWarm() = if (workout.warm.isEmpty() || sets.isNotEmpty()) toWork() else copy(
        phase = Phase.WARM,
        at = 0,
        clock = workout.warm[0].target
    )

    private fun toCool() = if (workout.cool.isEmpty()) copy(
        phase = Phase.DONE,
        clock = 0
    ) else copy(phase = Phase.COOL, at = 0, clock = workout.cool[0].target)

    fun begin(withCamera: Boolean) = copy(camera = withCamera, paused = false).let {
        if (withCamera) it.copy(phase = Phase.CAMERA, clock = 0) else it.toWarm()
    }

    private fun afterCamera(): Run {
        val a = copy(jump = null)
        return jump?.let(a::jumpTo)?.takeIf { it.phase != Phase.CAMERA } ?: a.toWarm()
    }

    fun cameraReady() = if (phase == Phase.CAMERA) afterCamera() else this

    /** Goes back to where the person stopped. With the camera on, they are asked to step into the picture first. */
    fun resume(withCamera: Boolean, to: String? = null): Run {
        val a = copy(camera = withCamera, paused = false, jump = null)
        val main = phase in setOf(Phase.DEMO, Phase.PRACTICE, Phase.WORK, Phase.REST)
        return when {
            phase == Phase.COOL && to == null -> a
            withCamera -> a.copy(phase = Phase.CAMERA, clock = 0, jump = to ?: if (main) item?.id else null)
            to != null -> a.jumpTo(to)
            phase == Phase.READY || phase == Phase.CAMERA -> a.toWarm()
            else -> a
        }
    }

    /** Carry on without the camera. Reps are then typed in. */
    fun withoutCamera() = copy(camera = false).let { if (phase == Phase.CAMERA) it.afterCamera() else it }

    fun withCamera() = copy(camera = true)

    fun jumpTo(id: String): Run {
        val i = workout.main.indexOfFirst { it.id == id }
        if (i < 0) return this
        val n = (1..workout.main[i].sets).firstOrNull { !finished(id, it) } ?: return this
        return copy(
            phase = Phase.DEMO,
            at = i,
            set = n,
            clock = DEMO_SECONDS,
            skipped = skipped - id,
            shown = shown + id,
            paused = false
        )
    }

    /** Called once a second. */
    fun tick(): Run {
        if (paused) return this
        return when (phase) {
            Phase.WARM -> {
                val c = clock - 1
                val a = copy(clock = c, active = active + 1)
                if (c > 0) a else if (at + 1 < workout.warm.size) a.copy(
                    at = at + 1,
                    clock = workout.warm[at + 1].target
                ) else a.toWork()
            }
            Phase.COOL -> {
                val c = clock - 1
                val a = copy(clock = c, active = active + 1)
                if (c > 0) a else if (at + 1 < workout.cool.size) a.copy(
                    at = at + 1,
                    clock = workout.cool[at + 1].target
                ) else a.copy(phase = Phase.DONE, clock = 0)
            }
            Phase.DEMO -> {
                val c = clock - 1
                if (c > 0) copy(clock = c) else afterDemo()
            }
            Phase.REST -> {
                val c = clock - 1
                if (c > 0) copy(clock = c) else toWork()
            }
            Phase.PRACTICE -> copy(clock = clock + 1).let { if (it.clock > 25) it.startSet() else it }
            Phase.WORK -> copy(clock = clock + 1, active = active + 1)
            else -> this
        }
    }

    private fun afterDemo(): Run {
        val e = item?.ex
        return if (camera &&
            set == 1 &&
            e != null &&
            !e.timed &&
            Trackers.supported(
                e.id
            )
        ) copy(phase = Phase.PRACTICE, clock = 0) else startSet()
    }

    fun startSet() = copy(phase = Phase.WORK, clock = 0)

    /** Skip what is on screen now: a demo, a rest, or one warm-up or cool-down move. */
    fun next(): Run = when (phase) {
        Phase.WARM -> if (at + 1 < workout.warm.size) copy(
            at = at + 1,
            clock = workout.warm[at + 1].target
        ) else toWork()
        Phase.COOL -> if (at + 1 < workout.cool.size) copy(
            at = at + 1,
            clock = workout.cool[at + 1].target
        ) else copy(phase = Phase.DONE, clock = 0)
        Phase.DEMO -> afterDemo()
        Phase.PRACTICE -> startSet()
        Phase.REST -> toWork()
        Phase.CAMERA -> afterCamera()
        else -> this
    }

    fun moreRest(s: Int = 15) = if (phase == Phase.REST) copy(clock = clock + s) else this

    fun pause(p: Boolean) = copy(paused = p)

    /** Saves the set that is running. A set that is already saved cannot be saved again. */
    fun finishSet(doneCount: Int, source: Source, quality: Int? = null, weightKg: Double = 0.0): Run {
        val i = workout.main.getOrNull(at) ?: return this
        if (phase != Phase.WORK || finished(i.id, set)) return this
        val log = SetLog(i.id, set, i.target, doneCount.coerceAtLeast(0), source, clock, quality, weightKg)
        val a = copy(sets = sets + log)
        val n = a.nextSet() ?: return a.toCool()
        return if (i.rest <= 0) a.toWork() else a.copy(
            phase = Phase.REST,
            clock = if (n.first != at) i.rest + 10 else i.rest,
            at = n.first,
            set = n.second
        )
    }

    fun skipExercise(): Run {
        val i = workout.main.getOrNull(at) ?: return this
        return copy(skipped = skipped + i.id).toWork()
    }

    fun swap(from: String, to: Item): Run {
        if (sets.any { it.exercise == from } || workout.main.any { it.id == to.id }) return this
        val w = workout.copy(main = workout.main.map { if (it.id == from) to else it })
        return copy(workout = w).let {
            if (phase in setOf(
                    Phase.DEMO,
                    Phase.PRACTICE,
                    Phase.WORK
                ) &&
                workout.main[at].id == from
            ) it.copy(
                phase = Phase.DEMO,
                clock = DEMO_SECONDS,
                shown = shown + to.id
            ) else it
        }
    }

    fun session(effort: Effort?, pain: Set<String>, now: Long, extraId: String): Session = Session(
        if (workout.assigned) workout.date else extraId, workout.date, workout.assigned, workout.title, sets, workout.sets, active, complete, effort, pain, now,
        workout.main.map {
            it.id
        }
    )

    fun toMap(): Map<String, Any?> = mapOf(
        "workout" to workout.toMap(), "phase" to phase.name, "at" to at, "set" to set,
        "sets" to sets.map {
            it.toMap()
        },
        "clock" to clock, "active" to active, "camera" to camera, "skipped" to skipped.toList(),
        "shown" to shown.toList()
    )

    companion object {
        const val DEMO_SECONDS = 9

        @Suppress("UNCHECKED_CAST")
        fun of(m: Map<String, Any?>): Run? {
            val w = (m["workout"] as? Map<String, Any?>)?.let(Workout::of) ?: return null
            if (w.main.isEmpty()) return null
            return Run(
                w, enumOr(m.str("phase"), Phase.READY), m.int("at") ?: 0, m.int("set") ?: 1,
                m.list("sets").mapNotNull {
                    (it as? Map<String, Any?>)?.let(SetLog::of)
                },
                m.int(
                    "clock"
                ) ?: 0,
                m.int(
                    "active"
                ) ?: 0,
                true, m["camera"] != false,
                m.list(
                    "skipped"
                ).filterIsInstance<String>().toSet(),
                m.list("shown").filterIsInstance<String>().toSet()
            )
        }
    }
}
